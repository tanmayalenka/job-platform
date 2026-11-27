package com.example.jobplatform.service3.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public class Staging2Writer {

    private static final Logger log = LoggerFactory.getLogger(Staging2Writer.class);

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();
    private final int jdbcBatchSize;

    public Staging2Writer(JdbcTemplate jdbc,
                          @Value("${service3.staging.batch-size:500}") int jdbcBatchSize) {
        this.jdbc = jdbc;
        this.jdbcBatchSize = jdbcBatchSize;
    }

    public int insertBatch(String executionId, String jobId, List<Map<String, String>> rows) {
        if (rows.isEmpty()) return 0;

        String sql = """
            INSERT INTO staging_table_2 (execution_id, job_id, source_id, data)
            VALUES (?, ?, ?, ?)
            """;

        jdbc.batchUpdate(sql, rows, jdbcBatchSize, (ps, row) -> {
            ps.setString(1, executionId);
            ps.setString(2, jobId);
            ps.setString(3, extractSourceId(row));
            ps.setString(4, toJson(row));
        });

        log.debug("Inserted {} rows into staging_table_2 (executionId={})",
                rows.size(), executionId);
        return rows.size();
    }

    public void deleteByExecutionId(String executionId) {
        int deleted = jdbc.update(
                "DELETE FROM staging_table_2 WHERE execution_id = ?", executionId);
        if (deleted > 0) {
            log.info("Cleared {} existing rows for executionId={}", deleted, executionId);
        }
    }

    public int countByExecutionId(String executionId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM staging_table_2 WHERE execution_id = ?",
                Integer.class, executionId);
        return n == null ? 0 : n;
    }

    private String extractSourceId(Map<String, String> row) {
        String id = row.get("id");
        if (id == null) id = row.get("source_id");
        if (id == null) id = row.get("ID");
        if (id == null || id.isBlank()) id = "row-" + Math.abs(row.hashCode());
        return id.length() > 255 ? id.substring(0, 255) : id;
    }

    private String toJson(Map<String, String> row) {
        try {
            return mapper.writeValueAsString(row);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot serialize row", e);
        }
    }
}