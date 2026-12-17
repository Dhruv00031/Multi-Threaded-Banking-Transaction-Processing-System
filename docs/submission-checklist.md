# Submission Checklist

## Required source and database artifacts

- [ ] Complete Java 17/Maven source repository.
- [ ] `database/schema.sql`.
- [ ] `database/indexes.sql`.
- [ ] `database/sample-data.sql`.
- [ ] Authentication and attempt migrations.
- [ ] Reporting SQL and query-analysis SQL.
- [ ] No database credentials committed.
- [ ] No benchmark records or cleanup placeholders altered.

## Required documentation

- [ ] `README.md`.
- [ ] `docs/architecture.md`.
- [ ] `docs/database-design.md` and `docs/er-diagram.md`.
- [ ] `docs/security.md`.
- [ ] `docs/api-reference.md`.
- [ ] `docs/setup-guide.md`.
- [ ] `docs/demo-guide.md`.
- [ ] `docs/browser-acceptance.md`.
- [ ] `docs/assignment-compliance.md`.
- [ ] `docs/final-verification.md`.
- [ ] `docs/testing-guide.md`.
- [ ] `docs/performance/final-large-scale-results.md`.

## Verified evidence

- [ ] 89 regular tests passed.
- [ ] 14 real-MySQL integration tests passed.
- [ ] 103 combined tests recorded.
- [ ] Mandatory withdrawal race evidence preserved.
- [ ] Rollback, duplicate, ownership and reporting evidence preserved.
- [ ] Benchmark JSON, CSV and Markdown evidence preserved.
- [ ] Large-dataset SQL evidence preserved.

## Manual demonstration tasks remaining

- [ ] Verify `banking_db` identity tables without exposing hashes.
- [ ] Recheck `bank-admin`, `customer1` and `customer2` login mappings.
- [ ] Demonstrate customer profile and owned accounts.
- [ ] Demonstrate all customer transfer rejection cases.
- [ ] Demonstrate administrator operations and report pages.
- [ ] Demonstrate live executor monitoring.
- [ ] Demonstrate logout and session behavior.
- [ ] Complete final browser acceptance rows.
- [ ] Demonstrate the isolated mandatory concurrency test.
- [ ] Present the benchmark as historical evidence.

## Submission hygiene

- [ ] No tracked `backend/target/**` files.
- [ ] No tracked JAR or log files.
- [ ] No private keys or credentials.
- [ ] Cleanup SQL contains placeholder authorization values.
- [ ] Relative links validated.
- [ ] Static resource references validated.
- [ ] `git diff --check` passed.
- [ ] No commit or push performed.
