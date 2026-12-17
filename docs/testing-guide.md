# Testing Guide

## Verified final totals

The final verified result was:

| Suite | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| Regular Maven | 89 | 0 | 0 | 0 |
| Real-MySQL integration | 14 | 0 | 0 | 0 |
| Combined | 103 | 0 | 0 | 0 |

The detailed evidence is in
[final verification](testing/final-verification.md) and
[sanitized MySQL integration summary](testing/evidence/mysql-integration/summary.md).

## Regular tests

```powershell
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml test
```

If Maven is on `PATH`, use `mvn -f backend/pom.xml test`. The absolute path is
machine-specific and is not portable.

## JavaScript syntax

```powershell
Get-ChildItem .\backend\src\main\resources\static\js `
  -Filter *.js -File |
  ForEach-Object { node --check $_.FullName }
```

All 17 JavaScript files passed final syntax validation.

## Real-MySQL integration suite

Prepare `banking_test_db`, apply the schema, authentication migrations and
attempt-table migration manually. Use secure environment variables:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_USERNAME = '<test-database-user>'
$securePassword = Read-Host 'Test-database password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
$env:DB_INTEGRATION_TESTS = 'true'

& mvn -f backend/pom.xml `
  '-Dtest=MySqlCustomerOwnershipIT,MySqlTransactionRollbackIT,MySqlConcurrentTransactionIT,MySqlExecutorSaturationIT,MySqlReportsIT' `
  test
```

The exact integration command was also recorded in the final evidence report.
Do not enable integration tests with a JDBC URL that selects `banking_db`.

## Database safety guard

Each opted-in integration class verifies the configured JDBC URL and
`SELECT DATABASE()` before creating fixtures. The guard requires:

- configured URL: `jdbc:mysql://host/banking_test_db`
- active database: `banking_test_db`

Fixtures and cleanup are also isolated with UUID-derived customers,
accounts and transaction IDs. Cleanup is skipped if a guard or worker-idle
check fails.

## Verified integration scenarios

### Customer ownership

`MySqlCustomerOwnershipIT` passed:

- authenticated customer transfer success;
- unauthorized source-account debit rejection;
- balance reconciliation;
- REJECTED/audit/failure/attempt evidence;
- recipient visibility of the legitimate incoming transfer.

### Rollback

`MySqlTransactionRollbackIT` passed:

- injected failure between debit and credit updates;
- debit and credit balances remained unchanged;
- transaction status was `FAILED`;
- failure and audit records remained independently persisted.

### Concurrent transactions

`MySqlConcurrentTransactionIT` passed five methods:

- 50 concurrent deposits preserved the 15,000.00 balance;
- concurrent withdrawals rejected excess requests without negative balance;
- opposing transfers preserved both balances;
- 12 duplicate deposit requests applied the balance once; and
- the synchronized 7,000.00/5,000.00 race passed for ten rounds.

### Mandatory withdrawal race

Opening balance: 10,000.00.

Each round had exactly one success and one insufficient-funds rejection.
The final balance was either 3,000.00 or 5,000.00 depending on which valid
withdrawal won. The evidence does not identify which actual worker won in
each round.

### Executor saturation

`MySqlExecutorSaturationIT` passed:

- two workers occupied;
- bounded queue filled;
- next request returned transaction unavailable;
- rejected request changed neither balance nor transaction records.

### SQL reports

`MySqlReportsIT` passed six methods covering:

- top account ranking;
- failure grouping;
- daily successful totals;
- high-volume account threshold/pagination;
- customer history and transfer deduplication;
- type/status/date filters and empty pages.

## Surefire evidence

Use Maven Surefire text/XML reports for class-level evidence:

```text
backend/target/surefire-reports/com.banking.integration.MySqlCustomerOwnershipIT.txt
backend/target/surefire-reports/com.banking.integration.MySqlTransactionRollbackIT.txt
backend/target/surefire-reports/com.banking.integration.MySqlConcurrentTransactionIT.txt
backend/target/surefire-reports/com.banking.integration.MySqlExecutorSaturationIT.txt
backend/target/surefire-reports/com.banking.integration.MySqlReportsIT.txt
```

Do not copy raw XML or credential-bearing logs into documentation.

## Browser and benchmark status

- Browser acceptance matrix: NOT RUN.
- 100-operation supplementary post-change smoke benchmark: BLOCKED/NOT RUN.
- Official 50,000-operation real-MySQL benchmark evidence: preserved and
  historical.
- No benchmark should be rerun for this documentation-only phase.
