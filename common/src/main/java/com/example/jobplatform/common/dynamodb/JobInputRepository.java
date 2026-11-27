package com.example.jobplatform.common.dynamodb;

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
public class JobInputRepository {

    private final DynamoDbTable<JobInput> table;

    public JobInputRepository(DynamoDbEnhancedClient enhancedClient,
                              @Value("${aws.dynamodb.job-input-table}") String tableName) {
        this.table = enhancedClient.table(tableName, TableSchema.fromBean(JobInput.class));
    }

    public Optional<JobInput> find(String jobId, String serviceId) {
        Key key = Key.builder().partitionValue(jobId).sortValue(serviceId).build();
        return Optional.ofNullable(table.getItem(key));
    }

    public List<JobInput> findAllByJobId(String jobId) {
        QueryConditional qc = QueryConditional.keyEqualTo(
                Key.builder().partitionValue(jobId).build());
        return table.query(qc).items().stream().toList();
    }

    /** Full scan — cheap at ~144 items; used by the trigger API to list jobs. */
    public List<JobInput> scanAll() {
        return table.scan().items().stream().toList();
    }

    public void save(JobInput input) {
        input.setUpdatedAt(Instant.now().toString());
        table.putItem(input);
    }

    /**
     * Advance the date range for one (jobId, serviceId).
     * Services call this after successfully processing a window.
     */
    public void updateDateRange(String jobId, String serviceId, String dateFrom, String dateTo) {
        JobInput existing = find(jobId, serviceId)
                .orElseThrow(() -> new IllegalStateException(
                        "No JobInput for jobId=" + jobId + ", serviceId=" + serviceId));
        existing.setDateFrom(dateFrom);
        existing.setDateTo(dateTo);
        existing.setUpdatedAt(Instant.now().toString());
        table.putItem(existing);
    }
}