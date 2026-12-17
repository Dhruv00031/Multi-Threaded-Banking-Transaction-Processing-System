# Demonstration Guide

This guide is a manual, read-only-safe walkthrough. It does not reset balances,
drop tables or generate an uncontrolled workload. Use `banking_db` for the main
demonstration and `banking_test_db` only for isolated MySQL acceptance tests.

## 1. Prepare MySQL

Start MySQL 8.4 and open a client. Confirm the intended database before every
command:

```sql
SELECT DATABASE();
USE banking_db;
SHOW TABLES;
```

For a fresh database, execute:

```text
mysql> USE banking_db;
mysql> SOURCE database/schema.sql;
mysql> SOURCE database/indexes.sql;
mysql> SOURCE database/sample-data.sql;
mysql> SOURCE database/admin_users_migration.sql;
mysql> SOURCE database/customer_users_migration.sql;
mysql> SOURCE database/transaction_attempts_migration.sql;
```

Do not execute cleanup or benchmark scripts during demonstration setup.

## 2. Verify the main database read-only

```sql
USE banking_db;

SELECT 'customers' AS table_name, COUNT(*) AS row_count FROM customers
UNION ALL
SELECT 'accounts', COUNT(*) FROM accounts
UNION ALL
SELECT 'transactions', COUNT(*) FROM transactions
UNION ALL
SELECT 'failed_transactions', COUNT(*) FROM failed_transactions
UNION ALL
SELECT 'transaction_audit', COUNT(*) FROM transaction_audit
UNION ALL
SELECT 'transaction_attempts', COUNT(*) FROM transaction_attempts
UNION ALL
SELECT 'admin_users', COUNT(*) FROM admin_users
UNION ALL
SELECT 'customer_users', COUNT(*) FROM customer_users;

SELECT admin_id, username, full_name, role, enabled
FROM admin_users
ORDER BY username;

SELECT customer_id, full_name, email, phone
FROM customers
ORDER BY customer_id;

SELECT c.customer_id,
       c.full_name,
       a.account_id,
       a.account_type,
       a.balance,
       a.status
FROM customers c
JOIN accounts a ON a.customer_id = c.customer_id
ORDER BY c.customer_id, a.account_id;

SELECT cu.username,
       cu.customer_id,
       cu.role,
       cu.enabled
FROM customer_users cu
ORDER BY cu.username;

SELECT customer_id, COUNT(*) AS account_count,
       SUM(balance) AS owned_balance
FROM accounts
GROUP BY customer_id
ORDER BY customer_id;
```

These queries intentionally omit password hashes and credentials.

## 3. Configure the application securely

Set the database URL, username and password outside source-controlled files:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_db'
$env:DB_USERNAME = 'root'
$securePassword = Read-Host 'MySQL password' -AsSecureString
$env:DB_PASSWORD =
  (New-Object System.Net.NetworkCredential('', $securePassword)).Password

$env:TRANSACTION_WORKER_COUNT = '5'
$env:TRANSACTION_QUEUE_CAPACITY = '100'
$env:TRANSACTION_SHUTDOWN_TIMEOUT_SECONDS = '30'
$env:ADMIN_BOOTSTRAP_ENABLED = 'false'
$env:CUSTOMER_BOOTSTRAP_ENABLED = 'false'
$env:SESSION_COOKIE_SECURE = 'false'
```

Provision users only by following the setup guide. The bootstrap variables
require database-backed customer/admin migrations and must be disabled after
provisioning.

## 4. Start Spring Boot

```powershell
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml spring-boot:run
```

Portable alternative:

```powershell
mvn -f backend/pom.xml spring-boot:run
```

Open `http://localhost:8080/login.html`.

## 5. Customer login

Customer login is selected by default. Sign in using an existing manually
provisioned customer username and password. Expected:

- successful response returns the customer role and customer ID;
- the browser enters `/customer.html`;
- no password hash or credential is displayed.

Do not use real credentials in screenshots or logs.

## 6. Customer account enquiry

Open **My Accounts**. Verify:

- each displayed account belongs to the logged-in customer;
- account IDs, types, balances and statuses match MySQL read-only queries;
- unauthorized account IDs return no owned account data.

## 7. Customer fund transfer

Use an isolated account pair with a small demonstration amount.

1. Select an owned active source account.
2. Enter a destination account ID.
3. Enter a positive amount with at most two decimal places.
4. Review the transfer.
5. Confirm once.
6. Copy the transaction reference shown in the receipt.

Expected:

- source balance decreases;
- destination balance increases;
- status is `SUCCESS`;
- an audit record and a successful attempt record are present.

Repeat the following negative checks without changing security or balances:

- insufficient balance;
- zero or malformed amount;
- source equals destination;
- nonexistent destination.

A same-account or malformed request should fail before transfer processing.
Insufficient and nonexistent outcomes should be verified through the backend
response and MySQL records.

## 8. Transaction history

Open **Transaction History**. Verify newest-first ordering, pagination and
incoming/outgoing transfer visibility. Use the copied transaction reference
to correlate the UI with MySQL:

```sql
SELECT transaction_id, transaction_type, amount,
       source_account_id, destination_account_id, status, created_at
FROM transactions
WHERE transaction_id = '<transaction-reference>';

SELECT * FROM transaction_attempts
WHERE transaction_id = '<transaction-reference>'
ORDER BY created_at;
```

## 9. Administrator login

Sign out of the customer session before switching users. Sign in through
**Admin Login** using an existing administrator. Verify the administrator
identity displayed in the top bar.

## 10. Administrator operations

Demonstrate account/customer enquiry and one controlled deposit, withdrawal
and transfer using isolated accounts. Verify:

- HTTP success and returned updated balance;
- transaction status;
- transaction audit record;
- attempt record;
- failure record for a rejection.

Open transaction enquiry and executor monitoring. On the monitor page,
confirm configured workers, pool size, active workers, queue size, queue
capacity, submitted/completed/rejected tasks.

## 11. Mandatory concurrent withdrawal scenario

Use the existing opt-in integration test rather than a public reset endpoint:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_USERNAME = '<test-database-user>'
$securePassword = Read-Host 'Test-database password' -AsSecureString
$env:DB_PASSWORD =
  (New-Object System.Net.NetworkCredential('', $securePassword)).Password
$env:DB_INTEGRATION_TESTS = 'true'

& mvn -f backend/pom.xml `
  '-Dtest=MySqlConcurrentTransactionIT' test
```

The test uses an isolated account initialized to 10,000.00 and repeats
7,000.00 versus 5,000.00 withdrawals for ten rounds. Evidence should show
exactly one success and one insufficient-funds rejection per round, a final
balance of 3,000.00 or 5,000.00, and no negative balance.

Do not create a reset endpoint or rerun an uncontrolled workload.

## 12. SQL reports

From MySQL, execute the report script or the relevant report API:

```text
mysql> USE banking_test_db;
mysql> SOURCE database/reports.sql;
```

Demonstrate:

- top 10 accounts;
- failure reasons;
- daily totals;
- accounts exceeding N transactions;
- complete customer history.

Compare report totals with the transaction tables, not with benchmark evidence
unless the data belongs to that benchmark fixture.

## 13. Audit, attempts and benchmark analytics

In administrator pages, verify:

- transaction audit rows;
- transaction attempt outcomes;
- historical benchmark comparison;
- throughput, elapsed time and latency tables;
- benchmark charts labeled as historical evidence.

Preserved benchmark evidence is in
`docs/performance/benchmark-results.json`,
`docs/performance/benchmark-results.csv` and
`docs/performance/performance-analysis.md`.

## 14. Automated evidence

Run the regular suite:

```powershell
mvn -f backend/pom.xml test
```

Final regular evidence: 89 tests passed. The 14 real-MySQL integration tests
remain separate, environment-gated evidence and were not rerun for this guide.

## 15. Owner-reported main-database evidence

The project owner reported:

- `bank-admin` was provisioned as the administrator.
- `customer1` was linked to CUST-1001 and ACC-1001.
- `customer2` was linked to CUST-1002 and ACC-1002.
- Initial balances were ACC-1001 9000.00, ACC-1002 9500.00 and
  ACC-1003 25000.00.
- The ACC-1001 to ACC-1002 customer transfer of 500.00 produced balances
  8500.00 and 10000.00.
- MySQL verification showed one success, one insufficient-balance rejection,
  two duplicate attempts and one nonexistent-account rejection. Invalid
  attempts did not change balances.
- Administrator operations were deposit 1000.00 into ACC-1001, withdrawal
  500.00 from ACC-1001 and transfer 500.00 from ACC-1002 to ACC-1001.
- Final reported balances were 9500.00 in both ACC-1001 and ACC-1002.

These entries are project-owner evidence, not independent AI-executed
browser or database verification. Do not include passwords or hashes in
screenshots or presentation notes.

## 16. Architecture explanation

Explain that browser/API requests enter controllers and services. Financial
requests are submitted to a bounded worker pool. The `@Transactional` method
starts in the Spring-managed worker bean, not in the submitting thread.
Account locks, duplicate protection and balance updates occur in MySQL.
Admin/report/monitoring requests read directly and do not pass through the
financial worker pool.

## 17. Shut down

Stop Spring Boot with `Ctrl+C`. Stop MySQL only if no other process depends on
it. Do not delete or reset database records.

## Troubleshooting

| Symptom | Check |
|---|---|
| Application cannot start | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` and MySQL listener |
| Wrong database selected | Run `SELECT DATABASE();` and verify the URL |
| Login returns 401 | Credential provisioning and customer/admin credential tables |
| Login returns 500 due connection failure | Do not treat it as an invalid credential; verify MySQL and credentials |
| CSRF 403 | Fetch `/api/auth/csrf` and send the configured header |
| Unauthorized account 404 | This is the ownership check or missing account |
| No report rows | Check fixture/data and date timezone boundaries |
| Benchmark page unavailable | Use complete checkout with preserved JSON evidence |
