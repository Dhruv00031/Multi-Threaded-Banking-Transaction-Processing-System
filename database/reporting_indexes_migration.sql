-- Adds the index used by date-filtered successful daily transaction reports.
-- Safe to apply repeatedly. Select banking_test_db or banking_db explicitly
-- before running. It does not drop indexes or modify financial data.

SET @report_index_exists = (
    SELECT COUNT(*)
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'transactions'
      AND index_name = 'idx_transactions_status_created_type'
);

SET @report_index_sql = IF(
    @report_index_exists = 0,
    CONCAT(
        'CREATE INDEX idx_transactions_status_created_type ',
        'ON transactions (status, created_at, transaction_type)'
    ),
    'SELECT ''idx_transactions_status_created_type already exists'' AS migration_status'
);

PREPARE report_index_statement FROM @report_index_sql;
EXECUTE report_index_statement;
DEALLOCATE PREPARE report_index_statement;
