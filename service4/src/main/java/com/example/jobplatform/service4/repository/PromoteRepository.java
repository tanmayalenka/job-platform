package com.example.jobplatform.service4.repository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PromoteRepository {

    private static final Logger log = LoggerFactory.getLogger(PromoteRepository.class);

    private final JdbcTemplate jdbc;

    public PromoteRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Copies all rows from staging_table_2 for one executionId into main_table,
     * then deletes them from staging — atomically.
     *
     * Why ON DUPLICATE KEY UPDATE?
     *   main_table.source_id is UNIQUE. A retried execution (or an overlapping window)
     *   must not fail with a duplicate‑key error. Instead we update in place.
     *
     * Why useAffectedRows=true in the JDBC URL?
     *   MySQL's default is to count an update as 2 rows affected (1 delete + 1 insert).
     *   useAffectedRows=true makes it count 1, which is what we want for reporting.
     *
     * @return number of rows affected in main_table (inserts + updates)
     */
    @Transactional(rollbackFor = Exception.class)
    public int promoteAndCleanup(String executionId) {
        String insertSql = """
            INSERT INTO main_table (source_id, data, execution_id, processed_at)
            SELECT source_id, data, execution_id, CURRENT_TIMESTAMP(3)
              FROM staging_table_2
             WHERE execution_id = ?
            ON DUPLICATE KEY UPDATE
                data         = VALUES(data),
                execution_id = VALUES(execution_id),
                processed_at = CURRENT_TIMESTAMP(3)
            """;

        int promoted = jdbc.update(insertSql, executionId);

        String deleteSql = "DELETE FROM staging_table_2 WHERE execution_id = ?";
        int deleted = jdbc.update(deleteSql, executionId);

        log.info("Promote executionId={} promoted={} stagingDeleted={}",
                executionId, promoted, deleted);

        if (deleted != promoted) {
            // This is informational, not a bug: rows in staging that collided with
            // existing source_ids are counted once as updates, so promoted == deleted
            // in practice. Warn if they diverge so we notice data drift.
            log.warn("Promote counts differ — executionId={} promoted={} deleted={}",
                    executionId, promoted, deleted);
        }
        return promoted;
    }

    /** Preview count without executing the promote — useful for dry runs / tests. */
    public int countStaged(String executionId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM staging_table_2 WHERE execution_id = ?",
                Integer.class, executionId);
        return n == null ? 0 : n;
    }
}