-- Query-plan analysis examples for MySQL 8 and the mandatory reports.
-- Use EXPLAIN for compatibility with MySQL 8.0.16+. EXPLAIN ANALYZE can be
-- substituted on MySQL 8.0.18+ to execute the SELECT and show actual timings.
-- Run against banking_test_db after installing the schema and report index.
-- No plan output or performance measurement is asserted by this file.

-- Query 1: Customer history page. The customer-account lookup and source /
-- destination account indexes help find candidate transaction IDs. UNION
-- deduplicates transfers between two accounts belonging to one customer.
EXPLAIN
WITH customer_transactions AS (
    SELECT t.transaction_id
    FROM accounts a
    JOIN transactions t ON t.source_account_id = a.account_id
    WHERE a.customer_id = 'LOAD-CUST-001'
    UNION
    SELECT t.transaction_id
    FROM accounts a
    JOIN transactions t ON t.destination_account_id = a.account_id
    WHERE a.customer_id = 'LOAD-CUST-001'
)
SELECT t.transaction_id,
       t.transaction_type,
       t.amount,
       t.source_account_id,
       t.destination_account_id,
       t.status,
       t.description,
       t.created_at
FROM customer_transactions ct
JOIN transactions t ON t.transaction_id = ct.transaction_id
WHERE t.transaction_type = 'DEPOSIT'
  AND t.status = 'SUCCESS'
  AND t.created_at >= TIMESTAMP '2026-11-28 00:00:00'
  AND t.created_at < TIMESTAMP '2026-12-14 00:00:00'
ORDER BY t.created_at DESC, t.transaction_id DESC
LIMIT 20 OFFSET 0;

-- Query 2: Successful transaction aggregation over a date range. The
-- status/created_at/type index can support the status equality and range.
EXPLAIN
SELECT DATE(t.created_at) AS transaction_date,
       t.transaction_type,
       COUNT(*) AS successful_transaction_count,
       SUM(t.amount) AS total_successful_transaction_amount
FROM transactions t
WHERE t.status = 'SUCCESS'
  AND t.created_at >= TIMESTAMP '2026-01-01 00:00:00'
  AND t.created_at < TIMESTAMP '2027-01-01 00:00:00'
GROUP BY DATE(t.created_at), t.transaction_type
ORDER BY transaction_date DESC, t.transaction_type ASC;

-- Query 3: Account activity aggregation. A full table/index scan can be
-- reasonable when the report aggregates most successful transactions; inspect
-- estimated rows and temporary-table/filesort use with the real dataset.
EXPLAIN
WITH account_activity AS (
    SELECT transaction_id, source_account_id AS account_id, amount
    FROM transactions
    WHERE status = 'SUCCESS'
      AND transaction_type IN ('WITHDRAWAL', 'TRANSFER')
      AND source_account_id IS NOT NULL
    UNION
    SELECT transaction_id, destination_account_id AS account_id, amount
    FROM transactions
    WHERE status = 'SUCCESS'
      AND transaction_type IN ('DEPOSIT', 'TRANSFER')
      AND destination_account_id IS NOT NULL
)
SELECT a.account_id,
       a.customer_id,
       c.full_name,
       COUNT(*) AS successful_transaction_count,
       SUM(aa.amount) AS total_successful_transaction_amount
FROM account_activity aa
JOIN accounts a ON a.account_id = aa.account_id
JOIN customers c ON c.customer_id = a.customer_id
GROUP BY a.account_id, a.customer_id, c.full_name
ORDER BY successful_transaction_count DESC, a.account_id ASC
LIMIT 10;

-- Record new plan output in docs/sql-analysis.md when repeating this analysis
-- with representative data. Do not infer actual timings from estimates.
