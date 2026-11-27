package com.example.jobplatform.service3.client;

import com.example.jobplatform.service3.exception.S3DownloadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Component
public class S3CsvDownloader {

    private static final Logger log = LoggerFactory.getLogger(S3CsvDownloader.class);

    private final S3Client s3;
    private final long maxBytes;

    public S3CsvDownloader(S3Client s3,
                           @Value("${service3.s3.max-bytes:104857600}") long maxBytes) {
        this.s3 = s3;
        this.maxBytes = maxBytes;
    }

    /**
     * Download an object from an s3://bucket/key URI.
     */
    public byte[] download(String s3Url) {
        S3Location loc = parseS3Url(s3Url);
        try {
            ResponseBytes<GetObjectResponse> resp = s3.getObjectAsBytes(
                    GetObjectRequest.builder()
                            .bucket(loc.bucket())
                            .key(loc.key())
                            .build());

            byte[] bytes = resp.asByteArray();
            if (bytes.length == 0) {
                throw new S3DownloadException("S3 object is empty: " + s3Url);
            }
            if (bytes.length > maxBytes) {
                throw new S3DownloadException(
                        "S3 object exceeds max size (" + bytes.length + " > " + maxBytes + "): " + s3Url);
            }
            log.info("Downloaded s3 object: {} ({} bytes)", s3Url, bytes.length);
            return bytes;

        } catch (S3Exception e) {
            throw new S3DownloadException(
                    "S3 download failed for " + s3Url + ": " + e.awsErrorDetails().errorMessage(), e);
        } catch (S3DownloadException e) {
            throw e;
        } catch (Exception e) {
            throw new S3DownloadException("Unexpected S3 error for " + s3Url, e);
        }
    }

    /** Parse `s3://bucket/some/key/path` → (bucket, key). */
    static S3Location parseS3Url(String url) {
        if (url == null || !url.startsWith("s3://")) {
            throw new S3DownloadException("Invalid s3 URL (must start with s3://): " + url);
        }
        String rest = url.substring("s3://".length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) {
            throw new S3DownloadException("Invalid s3 URL (missing bucket or key): " + url);
        }
        return new S3Location(rest.substring(0, slash), rest.substring(slash + 1));
    }

    record S3Location(String bucket, String key) {}
}