# Reproducible large-scale transaction benchmark

The opt-in integration runner measures a deterministic mixed workload using
the existing Spring `TransactionService` and real MySQL. The runner is test
code; it adds no production workload-generation endpoint. The runner has not
been executed against MySQL in this development session, so no 50,000-
transaction results or comparative performance claims are available yet.

## Workload and controlled configuration

Each run generates the same workload from seed `42`, independently of its
unique database IDs:

| Property | Configuration |
|---|---:|
| Operations | 100 smoke run, 1,000 controlled run, or 50,000 benchmark |
| Mix | 40% deposits, 30% withdrawals, 30% transfers |
| Logical customers | 500 |
| Benchmark accounts | 1,000 |
| Opening balance per account | 100,000.00 |
| Operation amount | 100.00 through 1,000.00 |
| Client callers | 40 synchronized callers |
| Banking workers | 1, 5, 10, or 20 |
| Banking task queue | Bounded capacity 100 |
| Hikari maximum connections | 10 |
| Hikari connection timeout | 30 seconds |
| Warm-up | 20 deposits on an additional benchmark-only account |

Debit workload is distributed across accounts so its total planned withdrawals
and transfer outflows remain below each source account's opening balance.
Transfer destinations differ from their sources. The workload fingerprint
hashes the operation sequence, type, amount, and logical account indexes; it
does not include per-run IDs. Thus, runs with the same operation count must
report the same fingerprint.

The test captures end-to-end request latency (including queue wait), worker
duration from transaction audit records, success and failure classifications,
executor counters, Hikari pool observations, available database-wide InnoDB
lock/deadlock counters, and persisted balance reconciliation. Database-wide
counters can include unrelated sessions and must be interpreted accordingly.
Throughput uses the measured monotonic elapsed nanoseconds. Percentiles use
nearest-rank selection.

Each run writes actual results to `docs/performance/benchmark-results.json`,
`benchmark-results.csv`, and `performance-analysis.md`. The JSON is the
detailed record; CSV is convenient for analysis; Markdown compares only
completed, reconciled runs. These files are created only after an explicitly
enabled MySQL run and are not pre-populated with example measurements.

## Requirements and running a single configuration

Use the isolated `banking_test_db` database with the application schema,
indexes, and `transaction_attempts` table already installed. Do not use
`banking_db` or any database containing real/customer data. The test verifies
both `DB_URL` and `SELECT DATABASE()` before creating fixtures, refuses to
start if any `BENCH-%` data remain, and retains run records for verification.
It does not automatically retry transactions or clean up rows.

From the repository root in PowerShell, configure the database credentials in
the current process, then run one configuration. The password is requested
without echo and is not placed in a source file:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_USERNAME = 'root'
$securePassword = Read-Host 'MySQL password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password

& .\backend\scripts\Invoke-LargeScaleBenchmark.ps1 `
  -Operations 100 `
  -WorkerCount 1 `
  -ConfirmBenchmark `
  -MavenExecutable 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd'
```

The script requires `-ConfirmBenchmark`, requires the dedicated database URL,
sets the required queue, worker, and opt-in variables for the child test, and
restores its process environment overrides on exit. Maven can be set to
`mvn.cmd` if it is already on `PATH`. The `-Operations` choices are 100, 1,000,
and 50,000; supported `-WorkerCount` choices are 1, 5, 10, and 20.

Start with 100 operations to verify local connectivity and configuration.
Only after reviewing that run should a 1,000- or 50,000-operation run be
explicitly started. Each command runs one worker configuration only. No script
automatically launches the 200,000 operations needed for a four-configuration
50,000-operation comparison.

For a comparable 1/5/10/20-worker series, run one configuration at a time.
Before starting the next one, preserve its generated evidence, inspect and
clean only the completed run using the guarded procedure below, and confirm
that the benchmark namespace is empty. The next run recreates all 1,000
accounts at the same opening balance and regenerates the same workload
fingerprint. Never clean a run while any request or executor task might still
be active.

## Large-data query analysis

After a completed run and before cleanup, copy its exact printed prefix and
recorded time range into `database/benchmark_query_analysis.sql`. Set the
customer to that run's `C0000` customer and select a half-open date range
covering its measured transactions. In a MySQL client connected to
`banking_test_db`, source the script:

```text
mysql> SOURCE D:/Newgen project/database/benchmark_query_analysis.sql;
```

It reports the selected run's transaction count and daily totals, then runs
read-only `EXPLAIN` plans for customer history and daily aggregation. The
customer-history query uses `UNION` to deduplicate transfers between two
accounts owned by the same customer. `SHOW WARNINGS` follows each `EXPLAIN` so
MySQL's actual notes can be captured. Preserve the plan output alongside the
run result files; do not infer measured speedups from estimated rows or
possible keys.

## Deliberate cleanup after evidence capture

Only use `database/cleanup_benchmark_run.sql` after preserving the JSON/CSV/
Markdown results and query-plan evidence. Connect interactively to
`banking_test_db`, set the exact token from the run prefix in both script
variables, and source it:

```text
mysql> USE banking_test_db;
mysql> SOURCE D:/Newgen project/database/cleanup_benchmark_run.sql;
```

The script allows deletes only when the selected database is exactly
`banking_test_db`, the prefix is exactly `BENCH-` plus 12 lowercase hex
characters and a trailing hyphen, and the confirmation exactly matches
`DELETE <run-prefix>`. Otherwise the prepared statements are no-ops. It shows
the target counts before deletion, deletes attempts/failures/audit/transactions
before accounts/customers, and displays remaining counts. It starts a
transaction but deliberately does not commit: inspect the final output and
issue `COMMIT;` only if authorization is true and all remaining counts are
zero; otherwise issue `ROLLBACK;`. A cleanup mistake must not be solved by
deleting all `BENCH-%` rows.

## Current evidence

The regular Maven tests cover deterministic workload generation, workload
fingerprints, operation classification, percentile/rate calculations, balance
reconciliation, guarded database selection, and result-file output. They do
not execute the MySQL benchmark. Run outcomes and comparative performance
remain unverified until the opt-in commands above are executed against the
dedicated database.
