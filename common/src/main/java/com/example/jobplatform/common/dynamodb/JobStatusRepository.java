package com.example.jobplatform.common.dynamodb;

import com.example.jobplatform.common.model.JobStatusEnum;
import com.example.jobplatform.common.model.ServiceId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JobStatusRepository {

    private final DynamoDbTable<JobStatus> table;

    public JobStatusRepository(DynamoDbEnhancedClient enhancedClient,
                               @Value("${aws.dynamodb.job-status-table}") String tableName) {
        this.table = enhancedClient.table(tableName, TableSchema.fromBean(JobStatus.class));
    }

    /** Insert or fully overwrite a status row. Timestamps are filled automatically. */
    public void save(JobStatus s) {
        String now = Instant.now().toString();
        if (s.getStatus() != null && JobStatusEnum.RUNNING.name().equals(s.getStatus())
                && s.getStartedAt() == null) {
            s.setStartedAt(now);
        }
        if (s.getStatus() != null && isTerminal(s.getStatus()) && s.getCompletedAt() == null) {
            s.setCompletedAt(now);
        }
        table.putItem(s);
    }

    public void markRunning(String executionId, String jobId, ServiceId serviceId) {
        JobStatus s = new JobStatus();
        s.setExecutionId(executionId);
        s.setJobId(jobId);
        s.setServiceId(serviceId.value());
        s.setStatus(JobStatusEnum.RUNNING.name());
        s.setStartedAt(Instant.now().toString());
        table.putItem(s);
    }

    public void markSuccess(String executionId, String jobId, ServiceId serviceId,
                            Long recordsProcessed, String s3Url) {
        JobStatus s = new JobStatus();
        s.setExecutionId(executionId);
        s.setJobId(jobId);
        s.setServiceId(serviceId.value());
        s.setStatus(JobStatusEnum.SUCCESS.name());
        s.setRecordsProcessed(recordsProcessed);
        s.setS3Url(s3Url);
        s.setCompletedAt(Instant.now().toString());
        table.putItem(s);
    }

    public void markFailed(String executionId, String jobId, ServiceId serviceId, String errorMessage) {
        JobStatus s = new JobStatus();
        s.setExecutionId(executionId);
        s.setJobId(jobId);
        s.setServiceId(serviceId.value());
        s.setStatus(JobStatusEnum.FAILED.name());
        s.setErrorMessage(truncate(errorMessage, 4000));
        s.setCompletedAt(Instant.now().toString());
        table.putItem(s);
    }

    public Optional<JobStatus> find(String executionId, ServiceId serviceId) {
        Key key = Key.builder()
                .partitionValue(executionId)
                .sortValue(serviceId.value())
                .build();
        return Optional.ofNullable(table.getItem(key));
    }

    /** All per‑service status rows for one execution. */
    public List<JobStatus> findAllByExecution(String executionId) {
        QueryConditional qc = QueryConditional.keyEqualTo(
                Key.builder().partitionValue(executionId).build());
        return table.query(qc).items().stream().toList();
    }

    public void markSkipped(String executionId, String jobId,
                            ServiceId serviceId, String reason) {
        JobStatus s = new JobStatus();
        s.setExecutionId(executionId);
        s.setJobId(jobId);
        s.setServiceId(serviceId.value());
        s.setStatus(JobStatusEnum.SKIPPED.name());
        s.setErrorMessage(truncate(reason, 4000));
        s.setCompletedAt(Instant.now().toString());
        table.putItem(s);
    }

    private static boolean isTerminal(String status) {
        try {
            return JobStatusEnum.valueOf(status).isTerminal();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}