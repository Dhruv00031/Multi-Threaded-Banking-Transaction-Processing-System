-- Guarded, manual cleanup for one completed benchmark run.
-- Review docs/performance/benchmark-guide.md before using this script.
-- The script never commits. Inspect the final counts, then COMMIT or ROLLBACK.

USE banking_test_db;

-- Replace the run token, then copy the exact prefix into the confirmation.
SET @benchmark_run_prefix = 'BENCH-REPLACE_WITH_12_HEX_TOKEN-';
SET @cleanup_confirmation = 'DELETE BENCH-REPLACE_WITH_12_HEX_TOKEN-';
SET @cleanup_authorized =
    DATABASE() = 'banking_test_db'
    AND @benchmark_run_prefix REGEXP '^BENCH-[0-9a-f]{12}-$'
    AND @cleanup_confirmation = CONCAT('DELETE ', @benchmark_run_prefix);

SELECT DATABASE() AS selected_database,
       @benchmark_run_prefix AS run_prefix,
       @cleanup_authorized AS cleanup_authorized;

SELECT 'transaction_attempts' AS table_name, COUNT(*) AS matching_rows
FROM transaction_attempts
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'failed_transactions', COUNT(*)
FROM failed_transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'transaction_audit', COUNT(*)
FROM transaction_audit
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'transactions', COUNT(*)
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'accounts', COUNT(*)
FROM accounts
WHERE account_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'customers', COUNT(*)
FROM customers
WHERE customer_id LIKE CONCAT(@benchmark_run_prefix, '%');

START TRANSACTION;

-- Each statement becomes a harmless DO 0 unless both the selected database,
-- exact run-prefix format, and explicit confirmation are valid.
SET @cleanup_sql = IF(
    @cleanup_authorized,
    CONCAT(
        'DELETE FROM transaction_attempts WHERE transaction_id LIKE ',
        QUOTE(CONCAT(@benchmark_run_prefix, '%'))),
    'DO 0');
PREPARE benchmark_cleanup FROM @cleanup_sql;
EXECUTE benchmark_cleanup;
DEALLOCATE PREPARE benchmark_cleanup;

SET @cleanup_sql = IF(
    @cleanup_authorized,
    CONCAT(
        'DELETE FROM failed_transactions WHERE transaction_id LIKE ',
        QUOTE(CONCAT(@benchmark_run_prefix, '%'))),
    'DO 0');
PREPARE benchmark_cleanup FROM @cleanup_sql;
EXECUTE benchmark_cleanup;
DEALLOCATE PREPARE benchmark_cleanup;

SET @cleanup_sql = IF(
    @cleanup_authorized,
    CONCAT(
        'DELETE FROM transaction_audit WHERE transaction_id LIKE ',
        QUOTE(CONCAT(@benchmark_run_prefix, '%'))),
    'DO 0');
PREPARE benchmark_cleanup FROM @cleanup_sql;
EXECUTE benchmark_cleanup;
DEALLOCATE PREPARE benchmark_cleanup;

SET @cleanup_sql = IF(
    @cleanup_authorized,
    CONCAT(
        'DELETE FROM transactions WHERE transaction_id LIKE ',
        QUOTE(CONCAT(@benchmark_run_prefix, '%'))),
    'DO 0');
PREPARE benchmark_cleanup FROM @cleanup_sql;
EXECUTE benchmark_cleanup;
DEALLOCATE PREPARE benchmark_cleanup;

SET @cleanup_sql = IF(
    @cleanup_authorized,
    CONCAT(
        'DELETE FROM accounts WHERE account_id LIKE ',
        QUOTE(CONCAT(@benchmark_run_prefix, '%'))),
    'DO 0');
PREPARE benchmark_cleanup FROM @cleanup_sql;
EXECUTE benchmark_cleanup;
DEALLOCATE PREPARE benchmark_cleanup;

SET @cleanup_sql = IF(
    @cleanup_authorized,
    CONCAT(
        'DELETE FROM customers WHERE customer_id LIKE ',
        QUOTE(CONCAT(@benchmark_run_prefix, '%'))),
    'DO 0');
PREPARE benchmark_cleanup FROM @cleanup_sql;
EXECUTE benchmark_cleanup;
DEALLOCATE PREPARE benchmark_cleanup;

SELECT 'transaction_attempts' AS table_name, COUNT(*) AS remaining_rows
FROM transaction_attempts
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'failed_transactions', COUNT(*)
FROM failed_transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'transaction_audit', COUNT(*)
FROM transaction_audit
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'transactions', COUNT(*)
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'accounts', COUNT(*)
FROM accounts
WHERE account_id LIKE CONCAT(@benchmark_run_prefix, '%')
UNION ALL
SELECT 'customers', COUNT(*)
FROM customers
WHERE customer_id LIKE CONCAT(@benchmark_run_prefix, '%');

-- If authorized and every remaining_rows value is zero, issue COMMIT manually.
-- Otherwise issue ROLLBACK. Preserve result files before cleanup.
