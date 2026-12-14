-- Read-only analysis for one completed large-scale benchmark run.
-- Replace the token and time range using the run's printed prefix and timestamps.
-- Run only against banking_test_db after preserving the benchmark result files.

USE banking_test_db;

SET @benchmark_run_prefix = 'BENCH-REPLACE_WITH_12_HEX_TOKEN-';
SET @benchmark_customer_id = CONCAT(@benchmark_run_prefix, 'C0000');
SET @benchmark_from = '2026-01-01 00:00:00';
SET @benchmark_to_exclusive = '2026-01-02 00:00:00';

-- Read-only session and run verification. Replace the benchmark prefix and
-- derive the date range only after reviewing these values. The completed
-- benchmark run was BENCH-97272b2723cb- with customer
-- BENCH-97272b2723cb-C0000. Its UTC measurement window was
-- 2026-12-13T17:53:59.197833300Z to 2026-12-13T17:59:51.025126700Z.
SELECT @@session.time_zone AS session_time_zone,
       @@global.time_zone AS global_time_zone,
       @@system_time_zone AS system_time_zone;

SELECT MIN(created_at) AS earliest_transaction_timestamp,
       MAX(created_at) AS latest_transaction_timestamp
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%');

SELECT COUNT(*) AS total_recorded_transactions
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%');

SELECT COUNT(*) AS transactions_in_selected_date_range
FROM transactions
WHERE transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
  AND created_at >= @benchmark_from
  AND created_at < @benchmark_to_exclusive;

SELECT customer_id,
       full_name,
       EXISTS (
           SELECT 1
           FROM accounts a
           WHERE a.customer_id = c.customer_id
       ) AS has_accounts
FROM customers c
WHERE customer_id = @benchmark_customer_id;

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

-- Query plan for top 10 accounts by successful transaction volume.
-- Restrict each branch to this benchmark run and date range. The UNION
-- deduplicates a transfer/account pair and counts it once per participating
-- account. Deposits use destination accounts; withdrawals use source accounts;
-- transfers contribute to both source and destination accounts.
EXPLAIN
WITH account_activity AS (
    SELECT t.transaction_id,
           t.source_account_id AS account_id,
           t.amount
    FROM transactions t
    WHERE t.transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
      AND t.status = 'SUCCESS'
      AND t.transaction_type IN ('WITHDRAWAL', 'TRANSFER')
      AND t.source_account_id IS NOT NULL
      AND t.created_at >= @benchmark_from
      AND t.created_at < @benchmark_to_exclusive
    UNION
    SELECT t.transaction_id,
           t.destination_account_id AS account_id,
           t.amount
    FROM transactions t
    WHERE t.transaction_id LIKE CONCAT(@benchmark_run_prefix, '%')
      AND t.status = 'SUCCESS'
      AND t.transaction_type IN ('DEPOSIT', 'TRANSFER')
      AND t.destination_account_id IS NOT NULL
      AND t.created_at >= @benchmark_from
      AND t.created_at < @benchmark_to_exclusive
)
SELECT a.account_id,
       a.customer_id,
       c.full_name AS customer_name,
       COUNT(*) AS successful_transaction_count,
       SUM(aa.amount) AS total_successful_transaction_amount
FROM account_activity aa
JOIN accounts a ON a.account_id = aa.account_id
JOIN customers c ON c.customer_id = a.customer_id
GROUP BY a.account_id, a.customer_id, c.full_name
ORDER BY successful_transaction_count DESC, a.account_id ASC
LIMIT 10;
SHOW WARNINGS;
