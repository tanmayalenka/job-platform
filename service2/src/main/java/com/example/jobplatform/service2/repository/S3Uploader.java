package com.example.jobplatform.service2.repository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.LocalDate;

@Repository
public class S3Uploader {

    private static final Logger log = LoggerFactory.getLogger(S3Uploader.class);

    private final S3Client s3;
    private final String bucket;

    public S3Uploader(S3Client s3,
                      @Value("${aws.s3.bucket}") String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    /**
     * Upload CSV bytes to year=/month=/day=/ partition.
     *
     * @param jobId       job definition ID
     * @param executionId this execution (ensures uniqueness on retries with different IDs)
     * @param partitionOn the date used to build the folder partition (typically dateTo)
     * @param bytes       CSV body
     * @return s3://bucket/key URI
     */
    public String upload(String jobId, String executionId,
                         LocalDate partitionOn, byte[] bytes) {

        String key = buildKey(jobId, executionId, partitionOn);

        PutObjectRequest req = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType("text/csv")
                .contentLength((long) bytes.length)
                .metadata(java.util.Map.of(
                        "job-id", jobId,
                        "execution-id", executionId))
                .build();

        s3.putObject(req, RequestBody.fromBytes(bytes));

        String uri = "s3://" + bucket + "/" + key;
        log.info("Uploaded {} bytes to {} (jobId={}, executionId={})",
                bytes.length, uri, jobId, executionId);
        return uri;
    }

    /**
     * Deterministic key so a Step Functions retry overwrites the same object
     * rather than creating duplicates.
     */
    String buildKey(String jobId, String executionId, LocalDate partitionOn) {
        return String.format("year=%d/month=%02d/day=%02d/%s-%s.csv",
                partitionOn.getYear(),
                partitionOn.getMonthValue(),
                partitionOn.getDayOfMonth(),
                safe(jobId), safe(executionId));
    }

    private String safe(String s) {
        return s == null ? "unknown" : s.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}