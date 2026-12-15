-- Repeatable customer-ownership isolation fixture.
-- Run manually and only against banking_test_db.
-- This script creates missing fixture records only; it does not reset balances,
-- overwrite existing records, create customer login credentials, or touch LOAD fixtures.

USE banking_test_db;

DROP PROCEDURE IF EXISTS create_customer_isolation_fixture;

DELIMITER $$
CREATE PROCEDURE create_customer_isolation_fixture()
BEGIN
    IF DATABASE() <> 'banking_test_db' THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Refusing to run: this fixture may only be executed against banking_test_db';
    END IF;

    INSERT INTO customers (customer_id, full_name, email, phone)
    SELECT 'ISO-CUST-002', 'Isolation Test Customer',
           'isolation.customer002@example.test', NULL
    WHERE NOT EXISTS (
        SELECT 1
        FROM customers
        WHERE customer_id = 'ISO-CUST-002'
           OR email = 'isolation.customer002@example.test'
    );

    INSERT INTO accounts (
        account_id,
        customer_id,
        account_type,
        balance,
        status
    )
    SELECT 'ISO-ACC-002',
           'ISO-CUST-002',
           'SAVINGS',
           10000.00,
           'ACTIVE'
    WHERE EXISTS (
        SELECT 1
        FROM customers
        WHERE customer_id = 'ISO-CUST-002'
    )
      AND NOT EXISTS (
        SELECT 1
        FROM accounts
        WHERE account_id = 'ISO-ACC-002'
    );
END$$
DELIMITER ;

CALL create_customer_isolation_fixture();
DROP PROCEDURE create_customer_isolation_fixture;

-- Verification: missing fixture rows indicate a setup conflict or a failed guard.
SELECT customer_id,
       full_name,
       email,
       phone,
       created_at
FROM customers
WHERE customer_id = 'ISO-CUST-002';

SELECT account_id,
       customer_id,
       account_type,
       balance,
       status,
       created_at
FROM accounts
WHERE account_id = 'ISO-ACC-002';

SELECT c.customer_id,
       c.full_name,
       a.account_id,
       a.account_type,
       a.balance,
       a.status
FROM customers c
JOIN accounts a ON a.customer_id = c.customer_id
WHERE c.customer_id = 'ISO-CUST-002'
  AND a.account_id = 'ISO-ACC-002';
