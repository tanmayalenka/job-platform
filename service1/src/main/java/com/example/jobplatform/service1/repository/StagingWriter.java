package com.example.jobplatform.service1.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public class StagingWriter {

    private static final Logger log = LoggerFactory.getLogger(StagingWriter.class);

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();
    private final int batchSize;

    public StagingWriter(JdbcTemplate jdbc,
                         @Value("${service1.staging.batch-size:500}") int batchSize) {
        this.jdbc = jdbc;
        this.batchSize = batchSize;
    }

    /**
     * Insert a page of records into staging_table_1.
     * Idempotency: caller should have called deleteByExecutionId first.
     *
     * @return number of rows inserted (== items.size() on success)
     */
    public int insertBatch(String executionId, String jobId, List<Map<String, Object>> items) {
        if (items.isEmpty()) return 0;

        String sql = """
            INSERT INTO staging_table_1 (execution_id, job_id, source_id, raw_data)
            VALUES (?, ?, ?, ?)
            """;

        jdbc.batchUpdate(sql, items, batchSize, (ps, item) -> {
            ps.setString(1, executionId);
            ps.setString(2, jobId);
            ps.setString(3, extractSourceId(item));
            ps.setString(4, toJson(item));
        });

        log.debug("Inserted {} rows into staging_table_1 (executionId={})",
                items.size(), executionId);
        return items.size();
    }

    /** Removes any prior rows for this execution — called at the start of each run. */
    public void deleteByExecutionId(String executionId) {
        int deleted = jdbc.update(
                "DELETE FROM staging_table_1 WHERE execution_id = ?", executionId);
        if (deleted > 0) {
            log.info("Cleared {} existing rows for executionId={}", deleted, executionId);
        }
    }

    public int countByExecutionId(String executionId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM staging_table_1 WHERE execution_id = ?",
                Integer.class, executionId);
        return n == null ? 0 : n;
    }

    private String extractSourceId(Map<String, Object> item) {
        Object id = item.get("id");
        if (id == null) id = item.get("source_id");
        if (id == null) id = item.hashCode();
        String s = id.toString();
        return s.length() > 255 ? s.substring(0, 255) : s;
    }

    private String toJson(Map<String, Object> item) {
        try {
            return mapper.writeValueAsString(item);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot serialize record", e);
        }
    }
}