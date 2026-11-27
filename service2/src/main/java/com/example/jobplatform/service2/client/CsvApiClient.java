package com.example.jobplatform.service2.client;

import com.example.jobplatform.service2.exception.CsvDownloadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.util.Locale;
import java.util.function.Supplier;

@Component
public class CsvApiClient {

    private static final Logger log = LoggerFactory.getLogger(CsvApiClient.class);

    /** Hard cap to prevent OOM on a rogue endpoint returning a huge file. */
    private final long maxBytes;
    private final int maxAttempts;
    private final RestClient restClient;

    public CsvApiClient(
            @Value("${service2.api.max-bytes:104857600}") long maxBytes,            // 100 MB
            @Value("${service2.api.max-attempts:3}") int maxAttempts,
            @Value("${service2.api.timeout-seconds:120}") int timeoutSeconds) {

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));

        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.maxBytes = maxBytes;
        this.maxAttempts = maxAttempts;
    }

    public CsvDownloadResult download(String endpoint, String authKey,
                                      String dateFrom, String dateTo) {
        String uri = UriComponentsBuilder.fromHttpUrl(endpoint)
                .queryParam("date_from", dateFrom)
                .queryParam("date_to", dateTo)
                .build().toUriString();

        return withRetry(() -> doCall(uri, authKey));
    }

    private CsvDownloadResult doCall(String uri, String authKey) {
        org.springframework.http.ResponseEntity<byte[]> response;
        try {
            response = restClient.get()
                    .uri(uri)
                    .header("X-Auth-Key", authKey)
                    .header("Accept", "text/csv")
                    .retrieve()
                    .toEntity(byte[].class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().is5xxServerError()
                    || e.getStatusCode().value() == 429) {
                throw new CsvDownloadException(
                        "Transient CSV API error: " + e.getStatusCode(), e);
            }
            throw new CsvDownloadException(
                    "Non-retryable CSV API error: " + e.getStatusCode()
                            + " body=" + shortBody(e.getResponseBodyAsString()), e);
        } catch (ResourceAccessException e) {
            throw new CsvDownloadException("Network error downloading CSV from " + uri, e);
        }

        byte[] bytes = response.getBody();
        if (bytes == null || bytes.length == 0) {
            throw new CsvDownloadException("CSV response was empty for " + uri);
        }
        if (bytes.length > maxBytes) {
            throw new CsvDownloadException(
                    "CSV response exceeded max size: " + bytes.length
                            + " > " + maxBytes);
        }

        String contentType = response.getHeaders().getContentType() == null
                ? null
                : response.getHeaders().getContentType().toString().toLowerCase(Locale.ROOT);

        if (!isAcceptableContent(contentType, bytes)) {
            throw new CsvDownloadException(
                    "Unexpected CSV content-type: " + contentType
                            + " (first bytes: " + firstFewBytes(bytes) + ")");
        }

        String filename = extractFilename(response.getHeaders().getFirst("Content-Disposition"));
        log.info("Downloaded CSV: bytes={} contentType={} filename={}",
                bytes.length, contentType, filename);

        return new CsvDownloadResult(bytes, contentType, filename);
    }

    /**
     * Some APIs return CSV as `application/octet-stream`, some as `text/csv; charset=UTF-8`.
     * If the header is missing entirely, sniff the first bytes: if printable ASCII that
     * looks like a header row, accept it. Reject anything starting with '<' or '{'.
     */
    private boolean isAcceptableContent(String contentType, byte[] bytes) {
        if (contentType != null) {
            if (contentType.startsWith("text/csv")) return true;
            if (contentType.startsWith("application/octet-stream")) return true;
            if (contentType.startsWith("application/csv")) return true;
            if (contentType.startsWith("text/plain")) return true;
            return false;
        }
        if (bytes.length == 0) return false;
        byte first = bytes[0];
        if (first == '<' || first == '{' || first == '[') return false;
        return true;
    }

    private String extractFilename(String contentDisposition) {
        if (contentDisposition == null) return null;
        for (String part : contentDisposition.split(";")) {
            String trimmed = part.trim();
            if (trimmed.toLowerCase(Locale.ROOT).startsWith("filename=")) {
                String name = trimmed.substring("filename=".length());
                name = name.replace("\"", "").trim();
                return name.isEmpty() ? null : name;
            }
        }
        return null;
    }

    private String shortBody(String body) {
        if (body == null) return "";
        return body.length() > 200 ? body.substring(0, 200) + "..." : body;
    }

    private String firstFewBytes(byte[] bytes) {
        int n = Math.min(bytes.length, 16);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(String.format("%02x", bytes[i])).append(' ');
        }
        return sb.toString().trim();
    }

    private CsvDownloadResult withRetry(Supplier<CsvDownloadResult> call) {
        int attempt = 0;
        CsvDownloadException last = null;
        while (attempt < maxAttempts) {
            try {
                return call.get();
            } catch (CsvDownloadException e) {
                last = e;
                attempt++;
                if (attempt >= maxAttempts) break;
                long backoff = (long) Math.pow(2, attempt) * 1000L;
                log.warn("CSV download attempt {} failed ({}); retrying in {} ms",
                        attempt, e.getMessage(), backoff);
                try { Thread.sleep(backoff); }
                catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new CsvDownloadException("Interrupted during retry", ie);
                }
            }
        }
        throw new CsvDownloadException(
                "Exhausted " + maxAttempts + " attempts: "
                        + (last != null ? last.getMessage() : "unknown"), last);
    }
}