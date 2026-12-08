-- Idempotent MySQL migration script for existing databases:
-- 1. Drop legacy columns documents.download_count, documents.total_copies, documents.available_copies
-- 2. Drop legacy table document_borrows
-- 3. Create reading_histories table

SET @db_name = DATABASE();

-- Drop documents.download_count if present
SET @sql_drop_download_count = (
    SELECT IF(
        EXISTS(
            SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 'documents'
              AND COLUMN_NAME = 'download_count'
        ),
        'ALTER TABLE documents DROP COLUMN download_count',
        'SELECT 1'
    )
);
PREPARE stmt_drop_download_count FROM @sql_drop_download_count;
EXECUTE stmt_drop_download_count;
DEALLOCATE PREPARE stmt_drop_download_count;

-- Drop documents.total_copies if present
SET @sql_drop_total_copies = (
    SELECT IF(
        EXISTS(
            SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 'documents'
              AND COLUMN_NAME = 'total_copies'
        ),
        'ALTER TABLE documents DROP COLUMN total_copies',
        'SELECT 1'
    )
);
PREPARE stmt_drop_total_copies FROM @sql_drop_total_copies;
EXECUTE stmt_drop_total_copies;
DEALLOCATE PREPARE stmt_drop_total_copies;

-- Drop documents.available_copies if present
SET @sql_drop_available_copies = (
    SELECT IF(
        EXISTS(
            SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
            WHERE TABLE_SCHEMA = @db_name
              AND TABLE_NAME = 'documents'
              AND COLUMN_NAME = 'available_copies'
        ),
        'ALTER TABLE documents DROP COLUMN available_copies',
        'SELECT 1'
    )
);
PREPARE stmt_drop_available_copies FROM @sql_drop_available_copies;
EXECUTE stmt_drop_available_copies;
DEALLOCATE PREPARE stmt_drop_available_copies;

-- Drop legacy document_borrows table
DROP TABLE IF EXISTS document_borrows;

-- Create reading_histories table
CREATE TABLE IF NOT EXISTS reading_histories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    last_page INT NOT NULL DEFAULT 1,
    total_pages INT NULL,
    last_read_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_reading_histories_user_document UNIQUE (user_id, document_id),
    CONSTRAINT fk_reading_histories_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_reading_histories_document FOREIGN KEY (document_id) REFERENCES documents (id)
);
