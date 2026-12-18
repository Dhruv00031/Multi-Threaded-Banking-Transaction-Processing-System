# Assignment Compliance Matrix

The original assignment PDFs are available locally:

- `docs/Assignment_Banking_Transaction_System.pdf`
- `docs/Assignment_Banking_Transaction_System_Candidate_Briefing.pdf`

They were reviewed. This matrix maps the implemented repository to their
mandatory and optional requirements without inventing scoring rules.

| Requirement | Implementation and evidence | Status |
|---|---|---|
| Java 17 and Maven/Gradle | `backend/pom.xml`, Java 17 compiler setting | Complete |
| MySQL-backed transaction system | `database/schema.sql`, Spring JDBC repositories | Complete |
| JDBC or JPA usage | JdbcTemplate/Spring JDBC throughout repositories | Complete |
| Multithreaded bounded execution | `TransactionExecutor`, `ArrayBlockingQueue`, fixed pool, Callable/Future | Complete |
| Deposit | `TransactionProcessor`, `/api/transactions/deposit` | Complete |
| Withdrawal | `TransactionProcessor`, `/api/transactions/withdraw` | Complete |
| Account-to-account transfer | atomic debit/credit in `TransactionProcessor` | Complete |
| Invalid account/amount/status/balance rejection | processor validation and custom exceptions | Complete |
| Database transaction boundary | `@Transactional` on `TransactionProcessor.process` | Complete |
| Pessimistic locking | `AccountRepository.findByIdForUpdate` with `FOR UPDATE` | Complete |
| Deterministic transfer lock ordering | sorted account IDs in `TransactionProcessor.lockAccounts` | Complete |
| Lost-update/negative-balance prevention | row locks and `balance >= 0` constraint | Complete |
| Atomicity and rollback | Spring `@Transactional` transfer debit/credit and rollback integration test | Verified pass |
| Transaction audit trail | transaction, audit, failure and attempt records | Verified pass |
| Structured logging | SLF4J timestamp/ID/account/thread/result/duration/error categories; sanitized samples at `docs/samples/structured-transaction-logs.md` | Complete |
| Mandatory 10,000/7,000/5,000 race | `MySqlConcurrentTransactionIT`, 10 rounds | Verified pass |
| Duplicate transaction ID | application check plus transactions primary key | Verified pass |
| Successful/failed/rejected auditability | transactions, audit, failure and attempt tables | Complete |
| Independent failure/attempt recording | REQUIRES_NEW recorders | Complete |
| SLF4J structured logging | transaction, worker and API logging | Complete |
| Custom exceptions | account, duplicate, inactive, insufficient, invalid and unavailable exceptions | Complete |
| JUnit 5 tests | 89 regular tests | Verified pass |
| MySQL integration tests | 14 real-MySQL tests | Verified pass |
| Top 10 account report | `database/reports.sql`, report API | Complete |
| Failure reason report | `database/reports.sql`, report API | Complete |
| Daily amount report | `database/reports.sql`, report API | Complete |
| High-volume account report | `database/reports.sql`, report API | Complete |
| Customer transaction history | prepared statement and report API | Complete |
| At least three SQL EXPLAIN analyses | customer, daily and account-volume plans | Verified |
| 50,000 operations at 1, 5, 10, 20 workers | JSON/CSV/Markdown benchmark evidence | Complete |
| Performance bottleneck analysis | final benchmark document | Complete |
| Architecture diagram | `docs/architecture.md` Mermaid | Complete |
| ER diagram | `docs/database-design.md` and `docs/er-diagram.md` | Complete |
| Setup README | root README and `docs/setup-guide.md` | Complete |
| Unit/concurrency integration tests | JUnit/Mockito and opt-in MySQL test suite | Complete |
| Sample structured evidence | `docs/samples/structured-transaction-logs.md` plus sanitized integration summary | Complete |
| Design note | architecture, concurrency and database documents | Complete |

## Assignment-required final benchmark

The authoritative JSON result was preserved. Measured totals:

| Workers | Successful | Elapsed seconds | TPS |
|---:|---:|---:|---:|
| 1 | 50,000 | 351.827 | 142.115 |
| 5 | 50,000 | 257.532 | 194.150 |
| 10 | 50,000 | 243.264 | 205.538 |
| 20 | 50,000 | 260.316 | 192.074 |

All four official runs passed. Each was measured once. The 200,000-transaction
measured workload is preserved separately from warm-up and verification runs.

## Optional enhancements

The following are implemented beyond the original mandatory foundation:

- Spring Boot REST API.
- HTML/CSS/Vanilla JavaScript frontend.
- Spring Security with separate customer/admin credentials.
- BCrypt password hashing.
- CSRF and session management.
- Customer ownership restrictions.
- Administrator audit and attempt views.
- Historical benchmark analytics prepared for read-only visualization.

Optional technology such as Docker, Testcontainers, Micrometer and OpenAPI
is not claimed unless present.

## Remaining verification

- Manual browser acceptance: PARTIALLY OWNER-REPORTED; remaining checks NOT RUN.
- Supplementary post-change 100-operation smoke benchmark: BLOCKED/NOT RUN.
- Main-database identities: owner reported `bank-admin`, `customer1` and
  `customer2`; independent AI re-verification was not performed.

These items do not invalidate the verified source, MySQL and regular test
evidence, but they remain explicitly unresolved.
