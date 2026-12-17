# Final verification evidence

Verification date: 2026-12-16

This report records checks run for the final banking-system regression and
security review. Real MySQL integration tests have now been manually executed
and the Surefire reports are available locally. The supplementary smoke
benchmark was not run.

## Status summary

| Area | Status | Evidence |
|---|---|---|
| Regular Maven suite | PASS | 89 tests, 0 failures, 0 errors, 0 skipped |
| MySQL integration suite | PASS | 14 tests, 0 failures, 0 errors, 0 skipped |
| Combined regular and integration suites | PASS | 103 tests, 0 failures, 0 errors, 0 skipped |
| Backend packaging | PASS | Spring Boot executable JAR packaged |
| Frontend JavaScript syntax | PASS | `node --check` passed for all 17 static JavaScript files |
| Patch whitespace | PASS | `git diff --check` |
| Benchmark evidence preservation | PASS | The JSON, CSV, performance analysis, and large-dataset SQL evidence files have no changes |
| Local credential-pattern scan | PASS | No likely credential patterns found in tracked source, configuration, SQL, scripts, logs, or documentation; no values were printed |
| MySQL integration tests | PASS | Five verified Surefire report classes against `banking_test_db` |
| Customer ownership regression | PASS | Authorized transfer, unauthorized debit prevention and recipient history passed |
| Manual report reconciliation | NOT RUN | Previously recorded SQL evidence was inspected but not re-executed in this phase |
| Browser matrix | NOT RUN | No browser-driven test suite was available; no frontend files were changed |
| 100-operation MySQL smoke benchmark | BLOCKED | No isolated output destination or authorized smoke-run copy was used; existing benchmark evidence was preserved |

The local credential scan is a source-pattern check, not a replacement for the
repository host's secret-scanning service. Authentication tests use
runtime-generated dummy passwords and BCrypt hashes; no actual credentials
were printed or added.

## Changes and integrity review

- Added a shared test-only MySQL guard. It rejects a configured JDBC URL that
  does not name `banking_test_db` before opening a database connection, then
  verifies both the active JDBC URL and `SELECT DATABASE()` using the same
  connection. The integration cleanup methods do nothing unless this guard
  passed.
- Applied the guard to the concurrent transaction, rollback, executor
  saturation, reporting, performance, customer-ownership, and large-scale
  benchmark integration tests. This prevents the application's default
  `banking_db` URL from being used by opted-in test fixtures or cleanup.
- Added `MySqlCustomerOwnershipIT`. It provisions UUID-isolated test identities
  with runtime-generated passwords and BCrypt hashes, authenticates through
  the customer login endpoint with CSRF, allows a legitimate transfer, rejects
  a debit from another customer's source account, checks balances and
  REJECTED/REQUEST_REJECTED records, and verifies the recipient can see the
  legitimate incoming transfer. This test passed in the real-MySQL report set.
- Corrected stale README and benchmark-guide wording that contradicted the
  recorded four-configuration benchmark comparison.
- No production transaction code, database schema, migration, frontend code,
  or measured benchmark results were changed. No database cleanup, migration,
  commit, or push was performed.

The ownership path was inspected: the customer portal derives the owner from
the authenticated username, and the worker-thread transaction processor
checks that owner against the locked source account. Existing unit and MVC
tests covering transaction processing, authentication, role separation,
sessions, and CSRF passed in the regular Maven suite. The real-MySQL ownership
regression passed in the integration suite.

The recorded 50,000-operation benchmark and SQL-plan evidence remains in
`docs/performance/benchmark-results.json`,
`docs/performance/benchmark-results.csv`,
`docs/performance/performance-analysis.md`, and
`docs/performance/large-dataset-query-analysis.txt`. These previously verified
measurements were reviewed, not rerun or altered here.

## Commands run

From `D:\Newgen project`:

```powershell
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml test
```

Result: `BUILD SUCCESS`; 89 tests passed, with 0 failures, 0 errors, and 0
skipped.

Surefire XML and text reports under `backend/target/surefire-reports` were
inspected. The aggregate report result is 14 integration tests, 0 failures,
0 errors, and 0 skipped. The five report classes and individual counts are
recorded in
[`docs/testing/evidence/mysql-integration/summary.md`](./evidence/mysql-integration/summary.md).
Combined with the 89 regular tests, the verified suite total is 103 tests.

```powershell
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml -DskipTests package
```

Result: `BUILD SUCCESS`; the executable Spring Boot JAR was produced. Tests
were not rerun by this packaging command; the regular suite result above is
from the separate `test` command.

The following checks also passed:

```powershell
$files = Get-ChildItem .\backend\src\main\resources\static\js -Filter *.js -File
foreach ($file in $files) { node --check $file.FullName }
git diff --check
```

## Manual MySQL integration test instructions

Only run these tests against a dedicated, disposable MySQL database named
`banking_test_db`, with the required schema and `transaction_attempts` table
already installed. Do not run them against `banking_db`. The guard will reject
the default application URL before test fixtures are created.

From PowerShell at the repository root, set credentials for the dedicated test
database without putting the password in a command history or source file:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_USERNAME = '<dedicated-test-user>'
$securePassword = Read-Host 'MySQL test-database password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
$env:DB_INTEGRATION_TESTS = 'true'

& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml `
  '-Dtest=MySqlCustomerOwnershipIT,MySqlTransactionRollbackIT,MySqlConcurrentTransactionIT,MySqlExecutorSaturationIT,MySqlReportsIT' `
  test
```

The concurrency class includes the synchronized 7,000/5,000 withdrawal race
repeated for 10 rounds, along with concurrent deposit, withdrawal, transfer,
and duplicate-ID cases. This report was verified from the existing Surefire
reports rather than by rerunning the suite.

## Safe smoke-benchmark instructions

The 100-operation smoke benchmark was deliberately not run. The existing
`banking_test_db` contains retained `BENCH-` records, which make the benchmark
runner stop before setup; no cleanup was authorized. The runner also writes
its JSON, CSV, and Markdown output directly into the repository's
`docs/performance` directory. Run it only from a new isolated project copy and
against a fresh disposable MySQL instance whose database is named
`banking_test_db`. Do not remove or overwrite the recorded benchmark evidence.

After confirming that `$runRoot` does not exist and that the disposable MySQL
instance is isolated, prepare a copy that excludes the existing evidence:

```powershell
$runRoot = 'D:\banking-smoke-run'
if (Test-Path $runRoot) { throw 'Choose a new, empty smoke-run directory.' }
New-Item -ItemType Directory -Path $runRoot | Out-Null
robocopy 'D:\Newgen project' $runRoot /E `
  /XD 'D:\Newgen project\.git' `
      'D:\Newgen project\backend\target' `
      'D:\Newgen project\docs\performance' | Out-Null
if ($LASTEXITCODE -ge 8) { throw 'The isolated project copy failed.' }
New-Item -ItemType Directory -Path (Join-Path $runRoot 'docs\performance') | Out-Null
Set-Location $runRoot
```

Install the schema and required migrations manually in the fresh disposable
database first. Then set `DB_URL` to that isolated MySQL instance (using its
actual port), set `DB_USERNAME`, and load `DB_PASSWORD` using the secure prompt
shown above. Run one small configuration:

```powershell
$env:DB_LARGE_SCALE_BENCHMARK = 'true'
$env:LARGE_SCALE_BENCHMARK_OPERATIONS = '100'
$env:TRANSACTION_WORKER_COUNT = '5'

& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml `
  '-Dtest=MySqlLargeScaleTransactionBenchmarkIT' `
  test
```

This command was not run. The smoke result would be written only under the
isolated copy's `docs/performance` directory; it includes 20 warm-up operations
and is not comparable to the official 50,000-operation runs.
