# Banking Transaction Processing System

A Java 17 and Spring Boot banking backend using Spring JDBC, `JdbcTemplate`,
and MySQL. Deposit, withdrawal, and transfer requests are processed by a
bounded multithreaded executor. The same Spring Boot application serves a
professional HTML, CSS, and Vanilla JavaScript frontend without npm or a
separate frontend server.

## Database setup

Use MySQL 8.0.16 or later. Create the database, then execute the scripts from
the repository root in order:

```sql
CREATE DATABASE banking_db;
```

1. `database/schema.sql`
2. `database/sample-data.sql`
3. `database/indexes.sql`

For an already initialized database, apply the non-destructive transaction
attempt migration explicitly to the selected database:

```sql
USE banking_db; -- or banking_test_db
SOURCE database/transaction_attempts_migration.sql;
SHOW CREATE TABLE transaction_attempts;
```

The migration is safe to repeat and does not reset balances or alter existing
financial tables. It must not be run automatically or against an unintended
database. PowerShell users can open MySQL separately and execute the same
script after selecting `banking_db` or `banking_test_db`.

## Administrator authentication

The application uses database-backed Spring Security session authentication
for `ROLE_ADMIN` and `ROLE_CUSTOMER`. The common login page defaults to
Customer Login and provides an Admin Login option. Administrator pages and
existing banking APIs remain restricted to `ROLE_ADMIN`; only the customer
dashboard and `/api/customer/**` are available to customers. The server
denies unspecified routes.

### Database migration

Fresh installations receive `admin_users` through `database/schema.sql`.
Existing databases must apply the repeatable migration manually; it does not
execute automatically and does not modify banking tables:

```text
mysql> USE banking_db;
mysql> SOURCE D:/Newgen project/database/admin_users_migration.sql;
mysql> SHOW CREATE TABLE admin_users;
```

Use `banking_test_db` for test database provisioning instead. Do not put
credentials in migration SQL or Git.

### Initial administrator provisioning

Provisioning is opt-in and disabled by default. Set environment variables in
the current process, then start the application:

```powershell
$securePassword = Read-Host 'New administrator password' -AsSecureString
$env:ADMIN_BOOTSTRAP_ENABLED = 'true'
$env:ADMIN_USERNAME = 'bank-admin'
$env:ADMIN_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
$env:ADMIN_FULL_NAME = 'Bank Operations Administrator'

& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml spring-boot:run
```

The password must contain at least 12 characters. It is BCrypt-hashed before
database insertion. Existing usernames are left unchanged and their passwords
are not overwritten. Provisioning disabled is the normal startup mode.

Authentication endpoints:

| Method | URL | Access | Format |
|---|---|---|---|
| `GET` | `/api/auth/csrf` | Public | JSON token and header name |
| `POST` | `/api/auth/login` | Public login processing | Form fields `username` and `password` |
| `GET` | `/api/auth/me` | Any authenticated role | Read-only JSON identity |
| `POST` | `/api/auth/logout` | Administrator | CSRF-protected; invalidates session |

Example login:

```powershell
$csrf = Invoke-RestMethod -Uri 'http://localhost:8080/api/auth/csrf' `
  -SessionVariable session
$password = Read-Host 'Administrator password'
$body = "username=$([Uri]::EscapeDataString('bank-admin'))&password=$([Uri]::EscapeDataString($password))"
Invoke-RestMethod -Uri 'http://localhost:8080/api/auth/login' `
  -Method Post -WebSession $session `
  -Headers @{ $csrf.headerName = $csrf.token } `
  -ContentType 'application/x-www-form-urlencoded' -Body $body
```

State-changing requests require the CSRF header. Logout:

```powershell
$csrf = Invoke-RestMethod -Uri 'http://localhost:8080/api/auth/csrf' `
  -WebSession $session
Invoke-RestMethod -Uri 'http://localhost:8080/api/auth/logout' `
  -Method Post -WebSession $session `
  -Headers @{ $csrf.headerName = $csrf.token }
```

HTTP development uses a non-secure session cookie. Production HTTPS should set
`SESSION_COOKIE_SECURE=true`. Sessions expire after 30 minutes by default.
Passwords and session identifiers are never stored in browser storage.

Detailed security behavior is in
[docs/security-design.md](./docs/security-design.md); the `admin_users` entity
is documented in [docs/er-diagram.md](./docs/er-diagram.md).

### Customer login and portal

The customer credential table is separate from administrator credentials.
Run the safe migration manually after the base schema has created `customers`:

```text
mysql> USE banking_db;
mysql> SOURCE database/customer_users_migration.sql;
mysql> SHOW CREATE TABLE customer_users;
```

For explicit commands in both databases, start the MySQL client from the
repository root and run the appropriate block:

```text
mysql> USE banking_test_db;
mysql> SOURCE database/customer_users_migration.sql;
mysql> SHOW CREATE TABLE customer_users;

mysql> USE banking_db;
mysql> SOURCE database/customer_users_migration.sql;
mysql> SHOW CREATE TABLE customer_users;
```

The table links to an existing customer through `customer_id VARCHAR(36)`,
enforces one login per customer, and stores only BCrypt hashes. It does not
create customers or financial accounts. `user_id` is `CUS-` plus a UUID
(40 characters), matched by both `database/schema.sql` and the migration.

Customer provisioning is opt-in. Confirm that both IDs exist in the selected
database, and set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` for that database.
Then run the following from the repository root. Each non-web
invocation provisions one existing customer and exits; the two sample IDs are
from the sample data:

```powershell
function Invoke-CustomerProvision {
  param([string]$CustomerId, [string]$Username)
  $env:CUSTOMER_BOOTSTRAP_ENABLED = 'true'
  $env:CUSTOMER_BOOTSTRAP_CUSTOMER_ID = $CustomerId
  $env:CUSTOMER_BOOTSTRAP_USERNAME = $Username
  $securePassword = Read-Host "Password for $Username (12+ characters)" -AsSecureString
  $env:CUSTOMER_BOOTSTRAP_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
  try {
    & 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
      -f .\backend\pom.xml spring-boot:run `
      '-Dspring-boot.run.arguments=--spring.main.web-application-type=none'
    if ($LASTEXITCODE -ne 0) { throw "Customer provisioning failed for $CustomerId" }
  } finally {
    $env:CUSTOMER_BOOTSTRAP_PASSWORD = $null
    $env:CUSTOMER_BOOTSTRAP_ENABLED = $null
    $env:CUSTOMER_BOOTSTRAP_CUSTOMER_ID = $null
    $env:CUSTOMER_BOOTSTRAP_USERNAME = $null
  }
}

Invoke-CustomerProvision -CustomerId 'CUST-1001' -Username 'customer-one'
Invoke-CustomerProvision -CustomerId 'CUST-1002' -Username 'customer-two'
```

The password must be at least 12 characters and at most 72 UTF-8 bytes.
Existing customer mappings are preserved; username conflicts with administrator
or customer credentials are rejected. There is no public registration flow.

| Method | URL | Request |
|---|---|---|
| `POST` | `/api/auth/login` | Admin form fields `username`, `password` |
| `POST` | `/api/customer/auth/login` | Customer form fields `username`, `password` |
| `GET` | `/api/auth/me` | Shared authenticated identity; customer ID only for a customer |
| `POST` | `/api/auth/logout` | Shared authenticated route; CSRF-protected |
| `GET` | `/api/customer/profile` | Authenticated customer's own profile |
| `GET` | `/api/customer/accounts` | Own linked account balances |
| `GET` | `/api/customer/accounts/{accountId}` | Own account only |
| `GET` | `/api/customer/transactions?page=0&size=20` | Own history, size capped at 100 |
| `POST` | `/api/customer/transfers` | Existing transfer JSON; CSRF required |

Both login endpoints use `Content-Type: application/x-www-form-urlencoded`
with exactly `username` and `password` fields; no role is accepted from the
client. Admin login uses `/api/auth/login`, and customer login uses
`/api/customer/auth/login`. A successful customer response includes
`username`, `fullName`, `role: "ROLE_CUSTOMER"` and that customer's
`customerId`; credentials and hashes are never returned.

Customer transfer JSON:

```json
{
  "transactionId": "TXN-customer-generated-unique-id",
  "sourceAccountId": "ACC-1001",
  "destinationAccountId": "ACC-1002",
  "amount": 25.00,
  "description": "Optional transfer note"
}
```

Customer transfer responses contain the transaction result but omit account
balances and other-participant account identifiers.

The server derives customer identity from the authenticated session principal.
Transfer source ownership is verified against the locked source account inside
the existing worker-thread database transaction. A customer can send funds to
a valid destination account but cannot deposit, withdraw, access global
transactions or reporting, or use administrator routes. Inaccessible and
nonexistent account IDs produce the same account-not-found response.

For isolation verification, provision two customer logins linked to different
existing customer records, sign in as customer one, then request customer
two's account using `GET /api/customer/accounts/{accountId}` and attempt a
transfer from it. Both must be rejected; verify that neither account balance
changed. Also verify the selected user's own profile/accounts, transfer to a
valid other customer's destination, and that customer credentials fail at
`/api/auth/login` while administrator credentials fail at
`/api/customer/auth/login`. State-changing requests require the CSRF token from
`GET /api/auth/csrf`.

### Transaction-attempt traceability

The original financial tables do not represent all handled requests:

- Request validation can fail before a `transactions` row is valid.
- A missing account cannot be referenced through an existing foreign key.
- A duplicate attempt must not create a second monetary transaction.
- Executor rejection and interrupted/uncertain requests may have no committed
  financial transaction.

The `transaction_attempts` table is therefore a separate append-only record of
request handling. It has no foreign key to accounts or transactions. It uses
`attempt_id` for each handled request and stores the supplied `transaction_id`
separately. A single financial transaction ID may therefore be associated with
one successful or business-rejected financial attempt and several duplicate
attempt records.

The outcome values are `SUCCESS`, `REJECTED`, `DUPLICATE`,
`REQUEST_REJECTED`, `FAILED`, and `UNCERTAIN`. Worker and request threads
store only sanitized identifiers, an operation, thread name, duration, error
category, and sanitized reason. Raw request bodies, credentials, and
descriptions are not stored.

Attempt recording has these lifecycle rules:

- Monetary transaction `SUCCESS` and business `REJECTED` records are written
  after the Spring transactional worker call returns and the financial result
  is known.
- `DUPLICATE`, account validation, invalid request, and unexpected worker
  failures record a separate attempt using a proxied Spring transaction.
- Executor rejection and interrupted waiting record `REQUEST_REJECTED` or
  `UNCERTAIN`; an interrupted request is never labelled as a confirmed failure.
- An attempt-persistence exception is logged at `ERROR` with
  `errorCategory=ATTEMPT_PERSISTENCE_FAILURE`. It does not throw back through
  the transaction or change the financial result.
- A complete database outage or partial record loss remains a known
  traceability limitation; no durable attempt can be claimed during such an
  outage.

The attempt table is not a replacement for `transactions`,
`transaction_audit`, or `failed_transactions`. Audit records remain part of
the financial transaction lifecycle, while attempt records describe handled
HTTP/request attempts.

The separate attempt insert normally starts as a `REQUIRES_NEW` transaction
after a successful or rolled-back worker operation. This avoids sharing JDBC
connections or transaction contexts with account-lock-holding work.
Persistence adds one bounded database write per handled monetary request and
can affect throughput, latency, connection-pool occupancy, and index
maintenance. These effects are design considerations only. The
[large-dataset query analysis](./docs/performance/benchmark-guide.md) records
50,020 persisted transactions for run `97272b2723cb`, but ordinary
`EXPLAIN` evidence does not provide measured throughput or index speedups.

The sample data uses reserved `.test` email addresses and is for local
development only. Scripts are not run automatically by the application.

Configure these environment variables before starting the backend:

| Variable | Default |
| --- | --- |
| `DB_URL` | `jdbc:mysql://localhost:3306/banking_db` |
| `DB_USERNAME` | `root` |
| `DB_PASSWORD` | No default; required |
| `TRANSACTION_WORKER_COUNT` | `5` |
| `TRANSACTION_QUEUE_CAPACITY` | `100` |
| `TRANSACTION_SHUTDOWN_TIMEOUT_SECONDS` | `30` |
| `ADMIN_BOOTSTRAP_ENABLED` | `false` |
| `ADMIN_USERNAME` | Empty unless provisioning is enabled |
| `ADMIN_PASSWORD` | Empty unless provisioning is enabled |
| `ADMIN_FULL_NAME` | `Administrator` |
| `SESSION_COOKIE_SECURE` | `false` |

For example, set `DB_PASSWORD` in the terminal or IDE run configuration. Do not
put a real password in source control. `DB_URL` can point to a dedicated
database if preferred.

## Start the backend

From the repository root in PowerShell:

```powershell
Set-Location .\backend
mvn spring-boot:run
```

If Maven is not on `PATH`, use its absolute executable path:

```powershell
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' spring-boot:run
```

The API listens on `http://localhost:8080`. The same Maven commands can run
tests from the `backend` directory. Executor environment variables may be set
in the terminal or IDE run configuration; worker count, queue capacity, and
shutdown timeout must be positive integers.

## REST API

All responses use JSON. Replace path IDs with actual IDs. The sample database
includes `ACC-1001`, `ACC-1002`, `ACC-1003`, and customers `CUST-1001` through
`CUST-1003`.

| Method | URL | Request body | Success |
| --- | --- | --- | --- |
| `GET` | `/api/accounts/{accountId}` | None | `200` with account |
| `GET` | `/api/customers/{customerId}` | None | `200` with customer |
| `POST` | `/api/transactions/deposit` | Deposit JSON below | `201` with transaction result |
| `POST` | `/api/transactions/withdraw` | Withdrawal JSON below | `201` with transaction result |
| `POST` | `/api/transactions/transfer` | Transfer JSON below | `201` with transaction result |
| `GET` | `/api/transactions/{transactionId}` | None | `200` with stored transaction |
| `GET` | `/api/transactions/executor/stats` | None | `200` with thread pool statistics |

### Transaction requests

Deposit (`POST /api/transactions/deposit`):

```json
{
  "transactionId": "TXN-10001",
  "accountId": "ACC-1001",
  "amount": 125.50,
  "description": "Cash deposit"
}
```

Withdrawal (`POST /api/transactions/withdraw`):

```json
{
  "transactionId": "TXN-10002",
  "accountId": "ACC-1001",
  "amount": 25.00,
  "description": "ATM withdrawal"
}
```

Transfer (`POST /api/transactions/transfer`):

```json
{
  "transactionId": "TXN-10003",
  "sourceAccountId": "ACC-1001",
  "destinationAccountId": "ACC-1002",
  "amount": 100.00,
  "description": "Rent"
}
```

`description` is optional. Transaction IDs are limited to 64 characters and
may be used once. Account IDs are limited to 36 characters. Amounts must be
positive and fit `DECIMAL(19,2)`.

Example successful transfer response (`201 Created`; balances are illustrative):

```json
{
  "transactionId": "TXN-10003",
  "transactionType": "TRANSFER",
  "status": "SUCCESS",
  "amount": 100.00,
  "sourceAccountId": "ACC-1001",
  "destinationAccountId": "ACC-1002",
  "sourceBalance": 9900.00,
  "destinationBalance": 7600.00,
  "createdAt": "2026-01-01T12:00:00"
}
```

Deposits populate `destinationBalance`; withdrawals populate `sourceBalance`.
Fields that do not apply are `null`. Transaction lookup returns the stored
fields `transactionId`, `transactionType`, `amount`, `sourceAccountId`,
`destinationAccountId`, `status`, `description`, and `createdAt`.

Account lookup returns `accountId`, `customerId`, `accountType`, `balance`,
`status`, and `createdAt`. Customer lookup returns `customerId`, `fullName`,
`email`, `phone`, and `createdAt`.

### HTTP errors

Errors use this consistent shape:

```json
{
  "timestamp": "2026-01-01T12:00:00",
  "status": 404,
  "error": "Not Found",
  "message": "The requested resource was not found",
  "path": "/api/unknown"
}
```

| Status | Meaning |
| --- | --- |
| `400 Bad Request` | Missing/malformed body, invalid fields or amount, or same-account transfer |
| `404 Not Found` | Unknown endpoint, account, customer, or transaction |
| `409 Conflict` | Duplicate transaction ID, insufficient balance, or inactive account |
| `503 Service Unavailable` | Executor is shut down, full, or the waiting request was interrupted |
| `500 Internal Server Error` | Unexpected backend failure; response does not include internal exception details |

For a rejected transaction such as insufficient funds or an inactive account,
the transaction is stored as `REJECTED` with a failure record and audit event.
Validation failures and invalid same-account transfers are rejected before
processing and do not change balances. Request validation, missing accounts,
duplicate IDs, and executor rejections do not create a second transaction
record: validation and foreign-key constraints prevent records for some of
these cases, duplicate IDs already refer to the original transaction, and
executor-rejected work is never accepted for processing.

The application uses SLF4J with Spring Boot's default Logback backend. Worker
logs use key-value fields for transaction ID, relevant account IDs, worker
thread, operation, result, duration, and error category. Successful committed
transactions are logged at `INFO`, business/duplicate/executor rejections at
`WARN`, and unexpected processor failures at `ERROR`; request validation
rejections are logged at `WARN` without logging amount or description.
Application logs are separate from the durable `transaction_audit` and
`failed_transactions` business records.

If a caller is interrupted while waiting for an accepted transaction, the
worker is not cancelled. The transaction may still complete, so the `503`
response identifies the outcome as unknown and advises checking the transaction
ID before retrying. Do not retry with a new transaction ID until the original
ID's stored status is checked.

### Multithreaded processing

The synchronous REST endpoints submit one `Callable` per request to a
Spring-managed `ThreadPoolExecutor` and wait for its `Future`. The HTTP request
thread does not open a database transaction or hold account locks while it
waits. The callable invokes the injected Spring `TransactionProcessor` bean on
a worker, so its `@Transactional` boundary starts on that worker. JDBC
connections and transaction contexts are acquired there and are never passed
between threads.

```text
HTTP request
    |
    v
TransactionController -> TransactionService -> bounded executor queue
                                                |
                         +----------------------+----------------------+
                         v                      v                      v
                  banking-worker-1       banking-worker-2       banking-worker-N
                         |                      |                      |
                         +----------------------+----------------------+
                                                |
                                                v
                                  Spring TransactionProcessor
                           @Transactional + account row locks
                                                |
                           TransactionFailureRecorder (REQUIRES_NEW)
                                                |
                                                v
                                      MySQL through JdbcTemplate
                                                |
                         Future result/exception -> synchronous HTTP response
```

By default, the pool has five fixed workers and an `ArrayBlockingQueue` with
capacity 100. Override these using `TRANSACTION_WORKER_COUNT`,
`TRANSACTION_QUEUE_CAPACITY`, and `TRANSACTION_SHUTDOWN_TIMEOUT_SECONDS`.
Workers are named `banking-worker-1`, `banking-worker-2`, and so on. When all
workers and queue slots are occupied, the explicit `AbortPolicy` rejects
additional work; the API responds with `503`, and no transaction is retried or
silently discarded. Database row locking with `SELECT ... FOR UPDATE`, sorted
account lock ordering, duplicate transaction IDs, and atomic transfers remain
the responsibility of the existing transactional processor.

The `GET /api/transactions/executor/stats` endpoint exposes executor activity
only; it does not return account or customer data. Example response:

```json
{
  "configuredWorkerCount": 5,
  "currentPoolSize": 5,
  "activeWorkerCount": 2,
  "queueSize": 3,
  "queueCapacity": 100,
  "submittedTaskCount": 48,
  "completedTaskCount": 45,
  "rejectedTaskCount": 0
}
```

Submitted/completed/rejected values count executor tasks, not successful
banking transactions. Completed tasks include tasks that ended with an
exception; accepted queued tasks cancelled during a forced shutdown remain
submitted but are not counted as completed. The bounded in-memory queue is not
durable and is lost on an application crash. On normal shutdown Spring stops
new submissions and allows
accepted tasks to finish for the configured interval; if that interval expires
or shutdown is interrupted, queued tasks that did not start are cancelled and
the condition is logged. Running worker tasks are interrupted on forced
shutdown; their database operation outcome depends on where processing was
interrupted.

## Read-only SQL reports

The five required MySQL reports are implemented in `database/reports.sql` and
exposed through read-only endpoints:

| Method and URL | Result |
|---|---|
| `GET /api/reports/top-accounts` | Top 10 accounts by successful per-account transaction activity |
| `GET /api/reports/failure-reasons` | Financial failures grouped by category, reason, and status |
| `GET /api/reports/daily-transactions?fromDate=2026-01-01&toDate=2026-01-31` | Successful daily amounts by transaction type |
| `GET /api/reports/high-volume-accounts?minTransactions=100&page=0&size=20` | Accounts with more than N successful transactions |
| `GET /api/reports/customers/{customerId}/transactions?page=0&size=20` | Paginated customer-associated history; optional filters include transaction type, status, and date range |

Pages are zero-based, default to 20 rows, and are limited to 100. Date
`toDate` is inclusive at the API boundary and converted to an exclusive
next-day bound. Dates use the MySQL/JDBC session timezone. Transfers contribute
to both participating accounts for account activity, but contribute once to
system-wide daily totals. A transfer between two accounts belonging to one
customer appears once in that customer's history. Report definitions,
parameter behavior, query/index rationale, migration guidance, and query-plan
instructions are documented in
[`docs/sql-analysis.md`](./docs/sql-analysis.md).

For an existing schema, apply `database/reporting_indexes_migration.sql`
explicitly to add the `idx_transactions_status_created_type` index for
date-filtered daily reporting. Fresh installs already receive it from
`database/indexes.sql`. The migration checks for the index before creating it
and does not modify transaction data. Three `EXPLAIN` statements are provided
in `database/query_analysis.sql`. Final manual verification against
`banking_test_db` is recorded in
[`docs/sql-execution-results-final.txt`](./docs/sql-execution-results-final.txt)
and summarized in [`docs/sql-analysis.md`](./docs/sql-analysis.md). All five
standalone reports and all three EXPLAIN queries completed with zero SQL
execution errors. The previous date-conversion warnings no longer appear;
the three EXPLAIN statements emit informational Note Code 1003 rewritten-query
messages.

A separate large-dataset verification was completed for benchmark run
`97272b2723cb` in `banking_test_db`. The run retained 50,020 persisted
transactions: 20,020 deposits totaling `11028157.56`, 15,000 withdrawals
totaling `8273373.05`, and 15,000 transfers totaling `8276849.56`. The 50,020
total includes 50,000 measured operations plus 20 warm-up operations.
Its three benchmark `EXPLAIN` statements also completed with zero SQL errors;
all warnings were informational Note Code 1003 messages.

The customer-history plan used account and source/destination indexes plus
`PRIMARY`, estimated 303 derived rows, and observed temporary-table/filesort
work. The daily plan used `PRIMARY` range access, estimated 23,808 rows, and
considered but did not select the composite reporting index. The top-account
plan used `PRIMARY` range scans for both branches, estimated 23,808 rows per
branch, and used `eq_ref` account/customer joins. Its account-prefix filtering
and date-range predicates influence these choices; plan changes should not be
attributed solely to the larger dataset or interpreted as measured index
speedups.

The verified report data includes `LOAD-ACC-001` with 101 successful
transactions totaling `10500.00`, 100 deposits totaling `10000.00` on
2026-11-28, and one deposit of `500.00` on 2026-12-13. Failure reporting
returned no records, and the first customer-history page returned 20 records
for `LOAD-CUST-001`. Use that ID to reproduce the test-database history; the
standalone report's demonstration default remains `CUST-1001`.

The original SQL evidence dataset contained only 101 recorded transactions.
These query plans do not establish production-scale performance or measured
index improvement. Run `97272b2723cb` later provided 50,020 persisted
transactions for a separate large-dataset plan analysis.

## Testing

Run the unit, MVC, and executor tests from `backend`:

```powershell
mvn test
```

If Maven is not on `PATH`, replace `mvn` with the absolute `mvn.cmd` path shown
above. Tests cover transaction calculations, invalid amounts, lock and rejection
outcomes, Spring transaction rollback invocation, named worker execution,
bounded queue rejection, executor metrics, exception propagation, graceful
shutdown, parallel independent tasks, MVC validation, and API error handling.
The multithreaded unit tests use latches for deterministic task coordination.

### Optional real-MySQL rollback integration test

`MySqlTransactionRollbackIT` uses the configured MySQL database and should be
run against a local or dedicated test database with the schema already
installed. It inserts UUID-based customer/account rows, deliberately throws
after the debit update and before the credit update, checks both original
balances and the separate failed/audit records, then removes only the rows it
created.

In PowerShell, from `backend`, configure the database environment variables
without putting credentials in source files, opt in, and run the test:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_USERNAME = 'root'
$securePassword = Read-Host 'MySQL password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
$env:DB_INTEGRATION_TESTS = 'true'
mvn -Dtest=MySqlTransactionRollbackIT test
```

Use the absolute Maven executable instead of `mvn` if it is not on `PATH`.
Without `DB_INTEGRATION_TESTS=true`, the integration test is skipped. Do not
point it at a database containing conflicting generated `IT*` IDs; its
cleanup is restricted to the unique IDs created in that test invocation.

### Opt-in MySQL concurrency integration tests

The real-MySQL concurrency tests use a separate client-side `ExecutorService`
and latches to start requests together. They do not use the banking executor to
orchestrate client requests. The test contexts pin the banking pool to five
workers and a queue capacity of 100 for these workloads. Tests create uniquely
named customers, accounts, and transaction IDs, query MySQL for final balances
and persisted records, and clean up only their own rows after the executor is
idle. If the executor does not become idle before the cleanup timeout, cleanup
is skipped rather than deleting rows while processing may still be in flight.

Run the rollback, concurrency, and saturation integration tests from `backend`
with `DB_INTEGRATION_TESTS=true`, a pre-created dedicated test database, and
the normal `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` environment variables:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_INTEGRATION_TESTS = 'true'
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  '-Dtest=MySqlTransactionRollbackIT,MySqlConcurrentTransactionIT,MySqlExecutorSaturationIT' test
```

The new attempt table must exist before these integration tests run. Apply
it explicitly with the MySQL client, for example for `banking_test_db`:

```powershell
$mysql = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
& $mysql --host=localhost --port=3306 --user=root --password `
  --database=banking_test_db `
  --execute='SOURCE D:/Newgen project/database/transaction_attempts_migration.sql'
& $mysql --host=localhost --port=3306 --user=root --password `
  --database=banking_test_db `
  --execute='SHOW CREATE TABLE transaction_attempts'
```

Do not place a real password in scripts or source control. Use `Read-Host
-AsSecureString` or an IDE secret when running the migration interactively.

The scenarios verify actual MySQL state:

| Scenario | Requests | Expected result |
| --- | ---: | --- |
| Concurrent deposits | 50 deposits of 100 to an account starting at 10,000 | Balance 15,000; all 50 successful and audited |
| Concurrent withdrawals | 20 withdrawals of 100 from an account starting at 1,000 | 10 successful, 10 insufficient-funds rejections; balance 0 |
| Mandatory competing withdrawals | 7,000 and 5,000 withdrawals against 10,000, repeated in 10 synchronized rounds | Exactly one success and one insufficient-funds rejection per round; final balance 3,000 or 5,000 |
| Opposing transfers | 25 transfers of 100 in each direction between accounts starting at 10,000 each | All 50 successful; final balances 10,000 each |
| Duplicate transaction ID | 12 simultaneous identical deposits | Exactly one deposit applied and one successful record; other requests return duplicate errors |
| Executor saturation | Two occupied workers and two queued tasks | Next banking request receives an unavailable error; balance and transaction table remain unchanged |

Transfers acquire account row locks in sorted account-ID order. This reduces
the chance of two opposing transfers forming a lock cycle; it does not eliminate
every possible MySQL deadlock or lock timeout. The concurrency test includes
bounded waits and checks worker thread names in audit records. The database
non-negative-balance constraint is checked against real MySQL using only the
isolated test account.

The mandatory competing-withdrawal scenario uses a test-owned account and
unique transaction IDs for each round. Each round verifies one `SUCCESS`,
one `REJECTED`, one insufficient-balance failure record, two worker audit
records, and the reconciled nonnegative final balance before resetting the
account for the next round. The account reset is a test-only SQL update after
the prior round's workers have completed.

### Opt-in MySQL report integration tests

`MySqlReportsIT` verifies the reporting SQL against real MySQL with
UUID-isolated fixture records. It checks account activity, successful daily
totals, financial failure grouping, customer history and transfer
deduplication, filters, and pagination. It cleans up only rows created by its
own test invocation. Use the dedicated `banking_test_db` database with the
schema and `transaction_attempts` table installed; report-index migration is
recommended before evaluating query plans.

From `backend`, with `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` configured:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_INTEGRATION_TESTS = 'true'
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  '-Dtest=MySqlReportsIT' test
```

This command is provided for manual verification; no MySQL report test or
query-plan execution is claimed unless its run is separately recorded.

The negative-balance assertion accounts for the Spring JDBC exception
translation observed with MySQL 8.4: error 3819 and SQLSTATE `HY000` are
surfaced as `UncategorizedSQLException`. The test inspects the underlying
`SQLException` for that error code and the
`chk_accounts_balance_nonnegative` constraint name, then confirms the
isolated account balance remains zero.

### Previously reported local verification results

The following results were reported from local runs using the dedicated
`banking_test_db` database, before the Phase 7A mandatory withdrawal scenario
was added:

| Verification | Result |
| --- | --- |
| Regular automated tests | 24 passed |
| MySQL concurrency integration tests | 4 passed |
| MySQL executor saturation test | 1 passed |
| MySQL rollback regression test | 1 passed |
| Performance benchmark transactions | 3,200 completed successfully across six workloads |
| Business rejections / executor rejections / unexpected failures in benchmark | 0 / 0 / 0 |

In Phase 7A, the regular Maven suite was rerun with 25 passing tests. The
new ten-round mandatory withdrawal integration scenario has compiled but has
not yet been run against MySQL; see the commands below and in the Phase 7A
report.

Benchmark configuration: 10 client threads, 5 banking worker threads, and a
queue capacity of 100.

| Transactions per workload | Independent accounts (TPS) | Shared account (TPS) |
| ---: | ---: | ---: |
| 100 | 105.37 | 78.86 |
| 500 | 207.07 | 160.13 |
| 1,000 | 317.64 | 133.92 |

Shared-account throughput is lower because each transaction must acquire the
same account row lock. While one transaction holds that lock, other workers
requesting the same account wait; independent-account workloads permit more
database transactions to proceed concurrently. The size of this contention
effect depends on transaction mix, MySQL configuration, and the host machine.

### Opt-in performance benchmark

`MySqlTransactionPerformanceIT` is a measurement utility, not a performance
SLO test. It warms the application with 20 transactions, then measures
workloads of 100, 500, and 1,000 deposits on independent accounts and on a
shared account. It uses 10 client workers and the test executor configuration
of five banking workers and a queue capacity of 100, so the benchmark is
controlled rather than an intentional saturation test.

Set `DB_PERFORMANCE_TESTS=true` and run it against a dedicated, schema-initialized
MySQL test database:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_PERFORMANCE_TESTS = 'true'
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  '-Dtest=MySqlTransactionPerformanceIT' test
```

The report includes submitted, successful, business-rejected,
executor-rejected, and unexpected counts; total elapsed time; transactions per
second; average, minimum, maximum, P50, P95, and P99 end-to-end response
latencies; and average audited processor duration. End-to-end timing starts
immediately before the synchronous service call and includes waiting in the
banking executor queue. The audit duration is recorded inside the worker and
does not include time waiting in that executor queue; it does include database
work such as account-lock acquisition. Throughput is completed workload
transactions divided by total workload elapsed seconds. The test has no
hardcoded throughput or latency thresholds and prints measurements only when
actually run. Percentiles use nearest-rank selection. The table above records
the reported local TPS measurements; these are not production performance
guarantees or capacity targets.

The performance test creates its own isolated accounts and transaction IDs,
verifies persisted transaction/audit counts and balances, and cleans up those
rows after processing finishes. It does not report database credentials or
modify sample accounts.

### Opt-in reproducible 50,000-operation mixed benchmark

`MySqlLargeScaleTransactionBenchmarkIT` is a separate, explicitly enabled
real-MySQL runner. It supports a 100-operation smoke run, a 1,000-operation
controlled run, and the required 50,000-operation mixed workload, with 1, 5,
10, or 20 banking workers. Its workload is deterministic (40% deposits, 30%
withdrawals, 30% transfers), uses 40 synchronized client callers, a bounded
queue of 100, and a fixed Hikari maximum pool of 10. Every run creates unique
fixtures with the same opening balances and writes integrity-checked evidence
to `docs/performance/` only when explicitly run.

See [docs/performance/benchmark-guide.md](./docs/performance/benchmark-guide.md)
for exact PowerShell commands, result metrics, large-data `EXPLAIN` steps, and
the guarded manual cleanup procedure. Start with the 100-operation run. The
runner executes one worker configuration at a time; it does not automatically
start a four-run 200,000-operation comparison. Run `97272b2723cb` has 50,000
measured operations and 20 warm-up operations, with verified SQL plans, but no
measured 1/5/10/20-worker throughput comparison is claimed.

#### Final verified 1/5/10/20-worker comparison

The historical 100/500/1,000-operation results above remain separate from the
official 50,000-operation comparison. The verified mandatory runs were:

| Workers | Successful transactions | Elapsed seconds | Successful TPS | Speedup | Parallel efficiency |
|---:|---:|---:|---:|---:|---:|
| 1 | 50,000 | 351.827 | 142.115 | 1.000 | 100.000% |
| 5 | 50,000 | 257.532 | 194.150 | 1.366 | 27.323% |
| 10 | 50,000 | 243.264 | 205.538 | 1.446 | 14.463% |
| 20 | 50,000 | 260.316 | 192.074 | 1.352 | 6.758% |

Ten workers achieved the best observed throughput. Throughput increased
36.61% from one to five workers and 5.87% from five to ten, while ten to
twenty workers showed a 6.55% decrease. The median latency improved through
higher concurrency, but P95/P99 tail latency rose: P95/P99 were 399.885/494.602 ms
at one worker, 363.551/822.327 ms at five, 585.207/886.767 ms at ten, and
728.735/1234.013 ms at twenty.

All runs passed financial integrity checks: 50,000 audit records and 50,000
attempt records per run, no failed outcome categories, no account mismatches,
and expected/actual system balance `102754764.51`. HikariCP was fixed at 10
connections. Peak threads awaiting a connection were 0, 28, 30, and 31 for
1/5/10/20 workers; additional database-wide InnoDB row-lock waits were 0,
231, 313, and 292, with accumulated row-lock wait times of 0, 3753, 7333,
and 7413 ms. These observations indicate connection-pool and row-lock
contention at higher concurrency. CPU scheduling, transaction commits, audit
recording, and lock wait costs may contribute, but CPU utilization and disk
I/O were not independently measured. Deadlock counters were unavailable.

Each configuration was measured once. The local results do not establish
production capacity or repeatable SLO behavior. Full interpretation, timing
methodology, SQL evidence, and limitations are documented in
[docs/performance/final-large-scale-results.md](./docs/performance/final-large-scale-results.md).

### Concurrent API load script

The PowerShell 7 script
[`backend/scripts/Invoke-BankingLoadTest.ps1`](./backend/scripts/Invoke-BankingLoadTest.ps1)
sends concurrent deposit requests to the running API. It requires an explicit
account ID and the `-ConfirmWrites` opt-in because it changes that account's
balance. It creates unique transaction IDs, captures HTTP status codes and
latencies, summarizes success/rejection/failure counts and latency percentiles,
and reads executor statistics before and after the run. It does not log
credentials or response bodies. Use a dedicated test account, not sample data.
It now requires an administrator username and secure-string password, logs in
through `/api/auth/login`, obtains and sends CSRF tokens, and logs out after
capturing the post-run executor statistics.

From the repository root, for example:

```powershell
pwsh .\backend\scripts\Invoke-BankingLoadTest.ps1 `
  -AccountId 'YOUR-DEDICATED-TEST-ACCOUNT' `
  -TransactionCount 100 `
  -Concurrency 10 `
  -Amount 1.00 `
  -Username 'YOUR-ADMIN-USERNAME' `
  -Password (Read-Host 'Administrator password' -AsSecureString) `
  -ResultsPath .\api-load-results.csv `
  -ConfirmWrites
```

The script categorizes HTTP 201 as successful, 4xx/503 responses as rejected,
and other statuses or transport failures as failed. These are HTTP response
categories; a 503 that reports an unknown outcome should be checked by
transaction ID before retrying. Percentiles use nearest-rank selection over
the measured per-request latencies. The script was corrected for PowerShell
7.4.21 by using `-OperationTimeoutSeconds` for web requests; its parallel
`ForEach-Object` call retains `$using:` variable capture and configurable
`-ThrottleLimit`, without `-ArgumentList`. The script was manually run, but
exact response counts and latency measurements were not recorded and are
therefore not reported here.

## Frontend application

The frontend is served by Spring Boot static resource support and is available
at <http://localhost:8080/> after the backend starts. No Node.js, npm, build
tool, frontend framework, or separate development server is required.

```text
backend/src/main/resources/static/
  login.html
  index.html
  customer.html
  accounts.html
  customers.html
  deposit.html
  withdrawal.html
  transfer.html
  transactions.html
  monitor.html
  reports.html
  performance.html
  audit.html
  css/styles.css
  css/login.css
  js/
    api.js
    charts.js
    common.js
    validation.js
    login.js
    customer.js
    dashboard.js
    accounts.js
    customers.js
    deposit.js
    withdrawal.js
    transfer.js
    transactions.js
    monitor.js
    reports.js
    performance.js
    audit.js
```

### Frontend pages

| Page | Purpose |
| --- | --- |
| Common Login | Customer login selected by default; separate Admin Login option and role-verified redirect |
| Customer Portal | Customer-owned overview, balances, linked accounts, paginated history, profile, and confirmed transfers |
| Dashboard | Quick account lookup, service shortcuts, and live executor summary |
| Accounts | Account ID lookup and actual account fields |
| Customers | Customer ID lookup and actual customer fields |
| Deposit | Account verification, review, confirmation, and deposit receipt |
| Withdrawal | Balance lookup, review, confirmation, and withdrawal receipt |
| Fund Transfer | Both-account lookup, same-account and amount validation, review, and receipt |
| Transaction Enquiry | Lookup of one transaction by its stored transaction ID |
| System Monitor | Live executor fields, utilization bars, manual refresh, and optional polling |
| Financial Reports | Five SQL-backed reports with supported date, threshold, and customer-history filters |
| Performance Analytics | Historical verified benchmark comparison; not live throughput |
| Audit and Attempts | Separate paginated audit and attempt records with safe response fields |

JavaScript uses relative same-origin Fetch API URLs. `api.js` centralizes
JSON requests, CSRF headers, HTTP status handling, and network errors.
`common.js` provides shared formatting, status indicators, administrator
identity/logout, connectivity checks, active navigation, and sensitive-page
cache handling. The customer portal uses only `/api/customer/profile`,
`/api/customer/accounts`, `/api/customer/transactions`, and
`/api/customer/transfers`; its account list is returned already restricted by
the authenticated backend identity. The customer site does not fetch global
accounts and filter them in the browser.
`validation.js` provides required, length, decimal-precision, and positive
amount checks in addition to the backend validation. Money-modifying pages
generate unique transaction IDs, require a review step, disable submission
while processing, and do not retry POST requests.

If a browser loses connectivity after a POST is sent, the interface retains
the transaction ID and instructs the operator to check that ID before retrying.
It does not claim that the transaction failed or was rolled back solely because
the browser connection was lost.

The administrator transaction enquiry uses the existing
`GET /api/transactions/{transactionId}` endpoint. Customer transaction history
uses the customer-specific paginated API and displays only its safe response
fields; it does not infer counterparty details. The reports portal calls the
five read-only `/api/reports/**` endpoints and preserves their server-side SQL
filters and pagination. Failure-reason reporting counts persisted failed or
rejected financial transaction records; the Audit and Attempts page keeps
attempt outcomes separate and does not present them as committed transactions.

The performance dashboard packages a sanitized derivative of
`docs/performance/benchmark-results.json` at
`backend/src/main/resources/benchmark/benchmark-results.json`. Refresh this
allowlisted snapshot with
`.\scripts\Prepare-PerformanceDashboardSnapshot.ps1`; the script has fixed
source/output paths and never changes the original measurement files. The
admin-only `GET /api/admin/performance/benchmarks` endpoint returns a further
allowlisted projection of comparable, passed, balance-reconciled measurements;
it does not expose arbitrary filesystem access or trigger a benchmark. Missing,
malformed, or incompatible evidence produces an explicit service-unavailable
response, not placeholder metrics. See
[`docs/admin-analytics.md`](./docs/admin-analytics.md) and the
[benchmark guide](./docs/performance/benchmark-guide.md).

### Frontend verification

Start the backend and open <http://localhost:8080/>:

```powershell
cd backend
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' spring-boot:run
```

Verify with an isolated test account rather than modifying demonstration
balances unintentionally. Use the browser developer console to confirm static
resources, API responses, and navigation. The backend development/static server
can be stopped with `Ctrl+C`.

## Current scope and limitations

- The application uses Spring JDBC and MySQL; it does not use JPA/Hibernate.
- Transaction updates use Spring `@Transactional`, InnoDB row locks via
  `SELECT ... FOR UPDATE`, and deterministic account-ID lock ordering.
- The integration test verifies rollback against real MySQL; mocked tests
  alone do not prove database rollback.
- Executor tasks and their queue are in-memory; crashes can lose accepted
  queued work, so this is not a durable job-processing system.
- Opt-in MySQL tests exercise the listed concurrency cases, but do not cover
  every interleaving, database failure mode, or production workload.
- The five assignment reports and read-only APIs, bounded admin audit and
  attempt listings, and historical benchmark visualization are implemented.
  The opt-in 50,000-operation mixed-workload harness is implemented, and run
  `97272b2723cb` has verified large-dataset SQL-plan evidence. The four
  official 50,000-operation worker comparisons are complete, with 10 workers
  achieving the highest observed local throughput.
- Performance measurements depend on the local JVM, database, hardware,
  configuration, and data. They are not production capacity guarantees.
- The benchmark configurations were each measured once. InnoDB lock counters
  are database-wide; CPU scheduling and disk I/O were not independently
  measured. The historical benchmark predates customer authentication and
  ownership enforcement and is not a production-capacity guarantee.
- Production deployment configuration and repeated benchmark confidence
  intervals are not implemented.
