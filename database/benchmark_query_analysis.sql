-- Read-only analysis for one completed large-scale benchmark run.
-- Replace the token and time range using the run's printed prefix and timestamps.
-- Run only against banking_test_db after preserving the benchmark result files.

USE banking_test_db;

SET @benchmark_run_prefix = 'BENCH-REPLACE_WITH_12_HEX_TOKEN-';
SET @benchmark_customer_id = CONCAT(@benchmark_run_prefix, 'C0000');
SET @benchmark_from = '2026-01-01 00:00:00';
SET @benchmark_to_exclusive = '2026-01-02 00:00:00';

-- Confirm the run scope and the number of financial transactions being analyzed.
SELECT DATABASE() AS selected_database,
       @benchmark_run_prefix AS run_prefix,
       @benchmark_customer_id AS customer_id,
       @benchmark_from AS from_inclusive,
       @benchmark_to_exclusive AS to_exclusive,
       COUNT(*) AS recorded_transactions
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%');

-- Read-only daily totals for the run and selected time range.
SELECT DATE(created_at) AS transaction_date,
       transaction_type,
       status,
       COUNT(*) AS transaction_count,
       SUM(amount) AS total_amount
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
  AND created_at >= @benchmark_from
  AND created_at < @benchmark_to_exclusive
GROUP BY DATE(created_at), transaction_type, status
ORDER BY transaction_date, transaction_type, status;

-- Query plan for a customer's transaction history. UNION deduplicates
-- transactions that touch two accounts owned by the same customer.
EXPLAIN
WITH customer_transactions AS (
    SELECT t.transaction_id
    FROM accounts a
    JOIN transactions t ON t.source_account_id = a.account_id
    WHERE a.customer_id = @benchmark_customer_id
    UNION
    SELECT t.transaction_id
    FROM accounts a
    JOIN transactions t ON t.destination_account_id = a.account_id
    WHERE a.customer_id = @benchmark_customer_id
)
SELECT t.transaction_id,
       t.transaction_type,
       t.amount,
       t.source_account_id,
       t.destination_account_id,
       t.status,
       t.created_at
FROM customer_transactions ct
JOIN transactions t ON t.transaction_id = ct.transaction_id
WHERE t.transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
  AND t.created_at >= @benchmark_from
  AND t.created_at < @benchmark_to_exclusive
ORDER BY t.created_at DESC, t.transaction_id DESC
LIMIT 20 OFFSET 0;
SHOW WARNINGS;

-- Query plan for daily transaction aggregation on the same run scope.
EXPLAIN
SELECT DATE(created_at) AS transaction_date,
       transaction_type,
       COUNT(*) AS successful_transaction_count,
       SUM(amount) AS total_successful_transaction_amount
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
  AND status = 'SUCCESS'
  AND created_at >= @benchmark_from
  AND created_at < @benchmark_to_exclusive
GROUP BY DATE(created_at), transaction_type
ORDER BY transaction_date DESC, transaction_type ASC;
SHOW WARNINGS;
