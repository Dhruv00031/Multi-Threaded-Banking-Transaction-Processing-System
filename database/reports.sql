-- Mandatory read-only reports for the banking transaction system.
-- Run against an initialized MySQL 8 database. Dates are interpreted in the
-- MySQL session timezone because transactions.created_at is TIMESTAMP.

-- Report 1: Top 10 accounts by successful transaction volume.
-- A transaction is counted at most once for an account. Transfers contribute
-- once to each participating account. The account amount is activity per
-- account, not unique system-wide monetary volume.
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
       c.full_name AS customer_name,
       COUNT(*) AS successful_transaction_count,
       SUM(aa.amount) AS total_successful_transaction_amount
FROM account_activity aa
JOIN accounts a ON a.account_id = aa.account_id
JOIN customers c ON c.customer_id = a.customer_id
GROUP BY a.account_id, a.customer_id, c.full_name
ORDER BY successful_transaction_count DESC, a.account_id ASC
LIMIT 10;

-- Report 2: Financial transaction failures grouped by actual failure category
-- and reason. Only FAILED or REJECTED transaction rows are included. Duplicate
-- API attempts live in transaction_attempts and are intentionally excluded.
SELECT ft.error_category,
       ft.failure_reason,
       t.status AS transaction_status,
       COUNT(DISTINCT ft.transaction_id) AS failed_transaction_count
FROM failed_transactions ft
JOIN transactions t ON t.transaction_id = ft.transaction_id
WHERE t.status IN ('FAILED', 'REJECTED')
GROUP BY ft.error_category, ft.failure_reason, t.status
ORDER BY failed_transaction_count DESC,
         ft.error_category ASC,
         ft.failure_reason ASC,
         t.status ASC;

-- Report 3: Daily successful transaction amount by type. The lower boundary is
-- inclusive; the upper boundary is exclusive. Set the upper boundary to the
-- start of the day after an inclusive user-selected toDate.
SET @from_date = NULL;          -- Example: '2026-01-01 00:00:00'
SET @to_date_exclusive = NULL;  -- Example: '2026-02-01 00:00:00'

SELECT DATE(t.created_at) AS transaction_date,
       t.transaction_type,
       COUNT(*) AS successful_transaction_count,
       SUM(t.amount) AS total_successful_transaction_amount
FROM transactions t
WHERE t.status = 'SUCCESS'
  AND (@from_date IS NULL OR t.created_at >= @from_date)
  AND (@to_date_exclusive IS NULL OR t.created_at < @to_date_exclusive)
GROUP BY DATE(t.created_at), t.transaction_type
ORDER BY transaction_date DESC, t.transaction_type ASC;

-- Report 4: Accounts with more than a configurable number of successful
-- transactions. Each transaction is unique per account; both transfer
-- participants receive one account-level activity row.
SET @min_transactions = 100;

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
       c.full_name AS customer_name,
       COUNT(*) AS successful_transaction_count,
       SUM(aa.amount) AS total_successful_transaction_amount
FROM account_activity aa
JOIN accounts a ON a.account_id = aa.account_id
JOIN customers c ON c.customer_id = a.customer_id
GROUP BY a.account_id, a.customer_id, c.full_name
HAVING COUNT(*) > @min_transactions
ORDER BY successful_transaction_count DESC, a.account_id ASC;

-- Report 5: Complete transaction history associated with any account owned by
-- a customer. UNION removes duplicate transaction IDs when both endpoints
-- belong to that customer. Set optional variables to NULL to omit a filter.
SET @customer_id = 'CUST-1001'; -- Use LOAD-CUST-001 for the banking_test_db fixture.
SET @history_transaction_type = NULL; -- DEPOSIT, WITHDRAWAL, TRANSFER, or NULL
SET @history_status = NULL;           -- PENDING, SUCCESS, FAILED, REJECTED, or NULL
SET @history_from_date = NULL;        -- Inclusive lower bound
SET @history_to_date_exclusive = NULL;
SET @history_page_size = 20;
SET @history_offset = 0;

-- Pagination values are bound parameters because MySQL does not accept
-- session variables directly in LIMIT/OFFSET. Advance @history_offset by
-- @history_page_size and repeat until a page is empty to retrieve all rows.
SET @customer_history_sql = '
WITH customer_transactions AS (
    SELECT t.transaction_id
    FROM accounts a
    JOIN transactions t ON t.source_account_id = a.account_id
    WHERE a.customer_id = @customer_id
    UNION
    SELECT t.transaction_id
    FROM accounts a
    JOIN transactions t ON t.destination_account_id = a.account_id
    WHERE a.customer_id = @customer_id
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
WHERE (@history_transaction_type IS NULL
       OR t.transaction_type = @history_transaction_type)
  AND (@history_status IS NULL OR t.status = @history_status)
  AND (@history_from_date IS NULL OR t.created_at >= @history_from_date)
  AND (@history_to_date_exclusive IS NULL
       OR t.created_at < @history_to_date_exclusive)
ORDER BY t.created_at DESC, t.transaction_id DESC
LIMIT ? OFFSET ?';

PREPARE customer_history_statement FROM @customer_history_sql;
EXECUTE customer_history_statement
    USING @history_page_size, @history_offset;
-- For each next page before deallocating:
-- SET @history_offset = @history_offset + @history_page_size;
-- EXECUTE customer_history_statement USING @history_page_size, @history_offset;
DEALLOCATE PREPARE customer_history_statement;
