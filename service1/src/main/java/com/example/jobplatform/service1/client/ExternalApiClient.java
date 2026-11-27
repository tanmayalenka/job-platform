package com.example.jobplatform.service1.client;

import com.example.jobplatform.service1.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class ExternalApiClient {

    private static final Logger log = LoggerFactory.getLogger(ExternalApiClient.class);

    private final RestClient restClient;
    private final ObjectMapper mapper = new ObjectMapper();
    private final int maxAttempts;

    public ExternalApiClient(
            @Value("${service1.api.max-attempts:3}") int maxAttempts,
            @Value("${service1.api.timeout-seconds:30}") int timeoutSeconds) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.maxAttempts = maxAttempts;
    }

    /**
     * Fetch a single page.
     *
     * @param pageToken if non-null, sent as ?page_token=...
     * @param offset    if pageToken is null, sent as ?offset=... (0 for first page)
     */
    public ApiPage fetchPage(String endpoint,
                             String authKey,
                             String dateFrom,
                             String dateTo,
                             int pageSize,
                             String pageToken,
                             int offset) {

        String uri = UriComponentsBuilder.fromHttpUrl(endpoint)
                .queryParam("date_from", dateFrom)
                .queryParam("date_to", dateTo)
                .queryParam("page_size", pageSize)
                .queryParamIfPresent("page_token", java.util.Optional.ofNullable(pageToken))
                .queryParam("offset", offset)
                .build().toUriString();

        return withRetry(() -> doCall(uri, authKey));
    }

    private ApiPage doCall(String uri, String authKey) {
        String raw;
        try {
            raw = restClient.get()
                    .uri(uri)
                    .header("X-Auth-Key", authKey)
                    .header("Accept", "application/json")
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().is5xxServerError()
                    || e.getStatusCode().value() == 429) {
                throw new ApiException("Transient API error: " + e.getStatusCode(), e);
            }
            throw new ApiException("Non-retryable API error: " + e.getStatusCode()
                    + " body=" + e.getResponseBodyAsString(), e);
        } catch (ResourceAccessException e) {
            throw new ApiException("Network error calling " + uri, e);
        }

        return parse(raw);
    }

    private ApiPage parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ApiPage(List.of(), null);
        }
        try {
            JsonNode root = mapper.readTree(raw);
            JsonNode itemsNode = root.path("items");
            List<Map<String, Object>> items = new ArrayList<>();
            if (itemsNode.isArray()) {
                for (JsonNode item : itemsNode) {
                    items.add(mapper.convertValue(item, Map.class));
                }
            }
            String next = root.hasNonNull("nextPageToken")
                    ? root.get("nextPageToken").asText()
                    : null;
            return new ApiPage(items, next);
        } catch (Exception e) {
            throw new ApiException("Cannot parse API response", e);
        }
    }

    private ApiPage withRetry(java.util.function.Supplier<ApiPage> call) {
        int attempt = 0;
        ApiException last = null;
        while (attempt < maxAttempts) {
            try {
                return call.get();
            } catch (ApiException e) {
                last = e;
                attempt++;
                if (attempt >= maxAttempts) break;
                long backoff = (long) Math.pow(2, attempt) * 500L;
                log.warn("API attempt {} failed ({}); retrying in {} ms",
                        attempt, e.getMessage(), backoff);
                try { Thread.sleep(backoff); }
                catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new ApiException("Interrupted during retry", ie);
                }
            }
        }
        throw new ApiException("Exhausted " + maxAttempts + " attempts: "
                + (last != null ? last.getMessage() : "unknown"), last);
    }
}