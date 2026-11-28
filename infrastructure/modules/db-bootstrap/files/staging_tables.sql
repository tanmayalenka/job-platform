-- staging_table_1: Service 1 output (from external paginated API)
CREATE TABLE IF NOT EXISTS staging_table_1 (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    execution_id  VARCHAR(128) NOT NULL,
    job_id        VARCHAR(128) NOT NULL,
    source_id     VARCHAR(255) NOT NULL,
    raw_data      JSON NOT NULL,
    ingested_at   TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_execution (execution_id),
    INDEX idx_job (job_id),
    UNIQUE KEY uk_execution_source (execution_id, source_id)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- staging_table_2: Service 3 output (from CSV in S3)
CREATE TABLE IF NOT EXISTS staging_table_2 (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    execution_id  VARCHAR(128) NOT NULL,
    job_id        VARCHAR(128) NOT NULL,
    source_id     VARCHAR(255) NOT NULL,
    data          JSON NOT NULL,
    ingested_at   TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_execution (execution_id)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- main_table: Service 4 output (promoted from staging_table_2)
CREATE TABLE IF NOT EXISTS main_table (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_id     VARCHAR(255) NOT NULL UNIQUE,
    data          JSON NOT NULL,
    execution_id  VARCHAR(128),
    processed_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;