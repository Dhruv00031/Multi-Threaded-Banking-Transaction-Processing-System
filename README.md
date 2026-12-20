# Multi-Threaded Banking Transaction Processing System

A Java 17 and Spring Boot banking transaction system that demonstrates safe
concurrent deposits, withdrawals, transfers, database integrity, customer
ownership, reporting and historical performance analysis.

## Project overview

The application simulates concurrent banking operations while preserving
financial correctness under load. It combines a Spring Boot REST backend,
Spring JDBC with MySQL 8.4/InnoDB, HikariCP, Spring Security and a
HTML/CSS/Vanilla JavaScript interface.

This repository implements the assignment foundation and additional customer
and administrator authentication, reporting, audit views and benchmark
analytics. It is not presented as production-ready.

## Problem statement

Several request channels may submit deposits, withdrawals or transfers at the
same time. The implementation must prevent lost updates, duplicate monetary
effects, negative balances and untraceable failures while remaining auditable.

## Core objectives

- Process transactions concurrently through a bounded worker pool.
- Preserve atomic debit and credit operations.
- Use database row locks and deterministic transfer lock ordering.
- Enforce idempotency and record transaction outcomes.
- Provide structured audit, failure and attempt records.
- Support SQL reports and repeatable performance evidence.
- Separate administrator and customer capabilities.

## Key features

Assignment functionality:

- Deposits, withdrawals and account-to-account transfers.
- Valid account, amount, status and sufficient-funds validation.
- Pessimistic account locking with `SELECT ... FOR UPDATE`.
- Atomic Spring `@Transactional` monetary operations.
- Duplicate transaction-ID protection at application and database levels.
- Independent failure and attempt recording.
- SLF4J structured logging and custom API exceptions.
- Five financial SQL reports and read-only report APIs.
- JUnit, Mockito, concurrency integration and MySQL integration tests.
- 50,000-operation benchmark runs with 1, 5, 10 and 20 workers.

Additional implemented enhancements:

- Database-backed customer and administrator users.
- BCrypt passwords and HTTP-session authentication.
- CSRF protection and role-based authorization.
- Customer profile, account and transaction history views.
- Server-side source-account ownership enforcement.
- Administrator audit, attempt and historical benchmark views.

## Technology stack

| Area | Technology |
|---|---|
| Language/runtime | Java 17 |
| Application | Spring Boot 3.4.0 |
| Security | Spring Security |
| Database access | Spring JDBC, JdbcTemplate |
| Database | MySQL 8.4, InnoDB |
| Connection pool | HikariCP |
| Build | Maven |
| Testing | JUnit 5, Mockito, Spring Test |
| Frontend | HTML, CSS, Vanilla JavaScript |
| Logging | SLF4J/Logback |


## Quick Start for Evaluators

New reviewers can follow the
[Evaluator Quick Start Guide](docs/reviewer-quickstart.md)
to independently configure, run, test and evaluate the system.

The guide covers:

- Prerequisites and repository setup.
- MySQL database initialization.
- Administrator and customer account provisioning.
- Application startup and frontend demonstration.
- Automated Java, JavaScript and MySQL tests.
- Reproduction of 50,000-transaction benchmarks.
- Benchmark evidence and balance reconciliation.

The automated benchmark generates its own simulated
customers and bank accounts. Administrator and customer
login credentials are not required for benchmark execution.


## System architecture

Financial requests follow:

`Browser/API client -> controller -> TransactionService -> bounded executor ->
Spring-managed TransactionProcessor -> account lock and JDBC transaction ->
MySQL InnoDB -> Future result`.

Read-only profile, account, report and monitoring requests do not pass through
the banking executor. They use controllers and services directly.

See [architecture documentation](docs/architecture.md) for the complete
Mermaid diagrams and concurrency boundaries.

## Multithreaded transaction processing

`TransactionExecutor` uses a fixed `ThreadPoolExecutor` with the default
configuration of five workers and a bounded queue of 100 tasks. Queue
capacity, worker count and shutdown timeout are configurable through:

- `TRANSACTION_WORKER_COUNT=5`
- `TRANSACTION_QUEUE_CAPACITY=100`
- `TRANSACTION_SHUTDOWN_TIMEOUT_SECONDS=30`

Worker threads are named `banking-worker-1`, `banking-worker-2`, and so on.
An `AbortPolicy` rejects overflow; the HTTP API maps executor rejection to
HTTP 503. `Future.get()` returns the worker result to the synchronous REST
caller. A client interruption marks the attempt uncertain and does not claim
that the database transaction was cancelled.

The real `@Transactional` call occurs inside the Spring-managed
`TransactionProcessor` invoked by a worker. Account locks use
`SELECT ... FOR UPDATE` and transfers lock all participating accounts in
sorted account-ID order. Row locks coordinate database operations across
processes and threads; Java synchronization is not used to serialize the
whole banking system.

## Financial integrity guarantees

- Monetary values use `DECIMAL(19,2)`.
- Account balance updates enforce a nonnegative database check constraint.
- Transfers debit and credit in one Spring database transaction.
- A duplicate `transaction_id` is checked by application logic and enforced
  by the `PRIMARY KEY` on `transactions`.
- Pending, success, failure and rejection states are persisted deliberately.
- REQUIRES_NEW components independently persist failure and attempt details.
- Rollback is verified by an injected two-update transfer failure test.
- A real-MySQL 7,000/5,000 withdrawal race passed across 10 rounds.

## Database design

The normalized schema contains customers, accounts, transactions,
`transaction_audit`, `failed_transactions`, `transaction_attempts`,
`admin_users` and `customer_users`.

See [database design](docs/database-design.md) for table relationships,
constraints, monetary columns and the ER diagram.

`transaction_attempts` has no foreign key to `transactions`. It is intentionally
independent because it records request outcomes that may be duplicates,
rejected, uncertain or otherwise unable to produce a committed financial
transaction.

## Customer portal

Customers authenticate through `/api/customer/auth/login`. The server resolves
the authenticated username to the linked customer and applies the customer
ID to account, history and transfer operations. The customer transfer path
verifies source ownership while the source account row is locked. Frontend
dropdown restrictions are not considered an ownership control.

Customer APIs expose profile, owned accounts, account detail and paginated
transaction history.

## Administrator portal

Administrators use the common login page or `/api/auth/login`. Administrator
pages and APIs require `ROLE_ADMIN` and include reports, audit records,
transaction attempts and historical benchmark analytics.

Customer and administrator identities are stored in separate credential
tables. Bootstrap provisioning is disabled by default.

## Authentication and authorization

- `/login.html` is the common login page and customer is selected by default.
- `/api/customer/auth/login` authenticates customers.
- `/api/auth/login` authenticates administrators.
- Passwords use BCrypt.
- Sessions use HttpOnly cookies, a 30-minute timeout and SameSite=Lax.
- Customer login rotates the session ID; Spring session fixation protection
  and maximum-session-count settings apply.
- CSRF is enabled. State-changing requests require a valid CSRF token.
- Administrative routes require `ROLE_ADMIN`.
- Customer routes require `ROLE_CUSTOMER`.
- The filter chain is deny-by-default for unmatched routes.

See [security design](docs/security.md).

## SQL reporting

The five assignment reports are implemented in
[`database/reports.sql`](database/reports.sql) and the read-only Report API:

1. Top 10 accounts by successful transaction volume.
2. Financial failures grouped by reason.
3. Successful transaction amounts grouped by day and type.
4. Accounts exceeding a transaction threshold.
5. Complete customer transaction history with pagination and filters.

For optimizer evidence and limitations, see
[SQL analysis](docs/sql-analysis.md) and
[benchmark SQL guide](docs/performance/benchmark-guide.md).

## Performance benchmark summary

The official real-MySQL 50,000-operation runs were measured once per
configuration. The historical measurement evidence is preserved separately
from warm-up and from later application authentication/ownership changes.
The benchmark is not claimed to have been rerun after those changes.

| Workers | Successful transactions | Elapsed seconds | Successful TPS |
|---:|---:|---:|---:|
| 1 | 50,000 | 351.827 | 142.115 |
| 5 | 50,000 | 257.532 | 194.150 |
| 10 | 50,000 | 243.264 | 205.538 |
| 20 | 50,000 | 260.316 | 192.074 |

Ten workers produced the highest observed throughput. Five and ten workers
showed gains followed by diminishing returns at twenty workers. HikariCP was
fixed at 10 connections and the benchmark observed Hikari waiting threads and
database-wide InnoDB row-lock counters. CPU and disk I/O bottlenecks were not
independently measured.

The result is historical local evidence, not a production capacity claim.
Authoritative values remain in
[`docs/performance/benchmark-results.json`](docs/performance/benchmark-results.json).
The supplementary post-change smoke benchmark remains BLOCKED/NOT RUN.

See [final performance interpretation](docs/performance/final-large-scale-results.md).

## Automated testing results

| Suite | Verified result |
|---|---|
| Regular Maven tests | 89 passed |
| Real-MySQL integration tests | 14 passed |
| Combined | 103 passed |

Both suites reported zero failures, errors and skipped tests. The Surefire
integration evidence is summarized in
[final verification](docs/testing/final-verification.md) and
[sanitized MySQL evidence](docs/testing/evidence/mysql-integration/summary.md).

The project owner also reported manual `banking_db` verification:

- Administrator `bank-admin` and customers `customer1` / `customer2` are
  provisioned and linked to their stated accounts.
- Customer transfer of 500.00 from ACC-1001 to ACC-1002 changed balances from
  9000.00/9500.00 to 8500.00/10000.00.
- Owner-reported MySQL checks confirmed one success, one insufficient-balance
  rejection, two duplicate attempts, one nonexistent-account rejection and no
  balance changes for invalid attempts.
- Administrator deposit 1000.00, withdrawal 500.00 and transfer 500.00 were
  reported, with subsequent final balances of 9500.00 in ACC-1001 and
  ACC-1002.

These are project-owner-reported results, not independent AI-executed browser
or database verification. Remaining browser acceptance cases are NOT RUN or
UNCONFIRMED. The executable JAR and all 17 frontend
JavaScript syntax checks passed.

## Prerequisites

- Java 17 JDK
- Maven
- MySQL 8.4 or compatible MySQL 8 release
- PowerShell or a terminal that supports the documented commands
- A dedicated `banking_test_db` database for integration tests

## Database setup

Create databases and initialize them manually. Do not point opt-in tests at
real or demonstration banking data.

```sql
CREATE DATABASE banking_db;
CREATE DATABASE banking_test_db;
```

For a fresh database:

```text
mysql> USE banking_db;
mysql> SOURCE database/schema.sql;
mysql> SOURCE database/indexes.sql;
mysql> SOURCE database/sample-data.sql;
```

Apply authentication migrations explicitly when upgrading an existing database:

```text
mysql> USE banking_db;
mysql> SOURCE database/admin_users_migration.sql;
mysql> SOURCE database/customer_users_migration.sql;
mysql> SOURCE database/transaction_attempts_migration.sql;
```

The complete instructions are in [setup guide](docs/setup-guide.md).

## Environment variable configuration

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3306/banking_db` | JDBC URL |
| `DB_USERNAME` | `root` | Database username |
| `DB_PASSWORD` | no default | Database password |
| `TRANSACTION_WORKER_COUNT` | `5` | Banking worker count |
| `TRANSACTION_QUEUE_CAPACITY` | `100` | Bounded queue capacity |
| `TRANSACTION_SHUTDOWN_TIMEOUT_SECONDS` | `30` | Graceful shutdown wait |
| `ADMIN_BOOTSTRAP_ENABLED` | `false` | One-time administrator provisioning |
| `CUSTOMER_BOOTSTRAP_ENABLED` | `false` | One-time customer provisioning |
| `SESSION_COOKIE_SECURE` | `false` | Set true behind HTTPS |

Set database credentials outside source-controlled files. Do not commit a
password.

## Administrator and customer provisioning

Provisioning is opt-in and disabled by default. Administrator bootstrap
requires `ADMIN_BOOTSTRAP_ENABLED`, `ADMIN_USERNAME`, `ADMIN_PASSWORD` and
`ADMIN_FULL_NAME`. Customer bootstrap requires an existing customer ID,
`CUSTOMER_BOOTSTRAP_CUSTOMER_ID`, username and password.

After successful provisioning, disable both bootstrap flags and restart the
application. The project owner reports that `bank-admin`, `customer1` and
`customer2` now exist in `banking_db`; independent AI re-verification was not
performed.

## Application startup

From the repository root:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_db'
$env:DB_USERNAME = 'root'
$securePassword = Read-Host 'MySQL password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password

& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml spring-boot:run
```

The absolute Maven path is machine-specific. If Maven is on `PATH`, use
`mvn -f backend/pom.xml spring-boot:run`.

Package and run:

```powershell
mvn -f backend/pom.xml -DskipTests package
java -jar backend\target\banking-backend-0.0.1-SNAPSHOT.jar
```

Open `http://localhost:8080/login.html`.

## API overview

Major route groups:

- `/api/auth/*`, `/api/customer/auth/login` - authentication and sessions.
- `/api/customer/*` - customer profile, owned accounts and transfers.
- `/api/accounts/*`, `/api/customers/*` - administrator account/customer lookup.
- `/api/transactions/*` - administrator financial operations and transaction enquiry.
- `/api/reports/*` - administrator reports.
- `/api/admin/audit`, `/api/admin/attempts`, `/api/admin/performance/benchmarks`
  - administrator audit and analytics.

See [API reference](docs/api-reference.md).

## Project directory structure

```text
backend/src/main/java/com/banking/  Controllers, security, services,
                                    repositories and domain DTOs/models
backend/src/main/resources/static/   HTML, CSS and JavaScript frontend
backend/src/test/java/com/banking/   Regular and opt-in integration tests
database/                            Schema, migrations, data and SQL reports
docs/                                Architecture, setup and evidence
docs/performance/                    Official benchmark and SQL-plan evidence
docs/testing/                        Final verification and sanitized evidence
```

## Documentation navigation

- [Architecture](docs/architecture.md)
- [Database design](docs/database-design.md)
- [Security](docs/security.md)
- [API reference](docs/api-reference.md)
- [Setup guide](docs/setup-guide.md)
- [Testing guide](docs/testing-guide.md)
- [SQL analysis](docs/sql-analysis.md)
- [Assignment compliance](docs/assignment-compliance.md)
- [Final benchmark results](docs/performance/final-large-scale-results.md)
- [Final verification](docs/testing/final-verification.md)
- [Sanitized structured log samples](docs/samples/structured-transaction-logs.md)
- [Final submission checklist](docs/submission-checklist.md)
- [Final integration report](docs/final-integration-report.md)

## Known limitations

- Benchmark runs are historical, local and measured once per configuration.
- The supplementary post-change smoke benchmark is NOT RUN.
- Browser/manual acceptance is NOT RUN.
- Main-database administrator/customer identities are owner-reported and
  should be independently rechecked before submission.
- No public customer self-registration, MFA or password recovery.
- In-memory executor tasks are not durable across application failure.
- Deadlock counters were unavailable for the benchmark.
- No external banking network integration is implemented.

## Future enhancements

Future work could add durable transaction queues, distributed tracing,
Micrometer metrics, repeated benchmark confidence intervals, OpenAPI
documentation, MFA, password recovery and deployment automation. These are
not claimed as current functionality.
