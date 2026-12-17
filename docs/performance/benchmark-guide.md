# Reproducible large-scale transaction benchmark

The opt-in integration runner measures a deterministic mixed workload using
the existing Spring `TransactionService` and real MySQL. The runner is test code; it adds no production workload-generation endpoint.
Run `97272b2723cb` records 50,000 measured operations plus 20 warm-up
operations against `banking_test_db`. The run produced 50,020 persisted
transactions and has verified large-dataset query evidence. The separate
official four-run worker comparison is summarized below and detailed in
[`final-large-scale-results.md`](./final-large-scale-results.md).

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

It first reports the session/global/system time zones, the earliest and latest
stored timestamps for the selected run, the total recorded transaction count,
the count inside the selected date range, and whether the selected benchmark
customer exists. It then reports the run's transaction count and daily totals
and runs three read-only `EXPLAIN` plans:

1. Customer transaction history, which uses `UNION` to deduplicate transfers
   touching two accounts owned by the same customer.
2. Daily successful transaction aggregation by transaction type.
3. Top 10 account volume, which uses the reporting `UNION` logic to count
   deposits on destination accounts, withdrawals on source accounts, and
   transfers once for each participating account.

`SHOW WARNINGS` follows each `EXPLAIN` so MySQL's actual notes can be captured.
The account-volume plan applies the same run prefix, date range, and
`SUCCESS` filter to both account branches and orders ties deterministically
by account ID. Preserve the plan output alongside the run result files; do not
infer measured speedups from estimated rows or possible keys.

For the completed `97272b2723cb` run, set the reusable variables in the script
before running the plans. The evidence script already showed the stored local
timestamp bounds and selected range:

```sql
SET @benchmark_run_prefix = 'BENCH-97272b2723cb-';
SET @benchmark_customer_id = 'BENCH-97272b2723cb-C0000';
SET @benchmark_from = '2026-12-13 23:23:58';
SET @benchmark_to_exclusive = '2026-12-13 23:29:52';
```

Before setting `@benchmark_from` and `@benchmark_to_exclusive`, review
`@@session.time_zone`, `@@global.time_zone`, and the earliest/latest
`created_at` values returned by the verification queries. MySQL `TIMESTAMP`
values are session-conversion-sensitive, so do not assume UTC strings from the
benchmark start/finish values are the stored session-local timestamps. Set a
half-open range that covers the run transactions after the verification output
shows their actual stored bounds, for example by narrowing from the returned
minimum and maximum timestamps. The recorded UTC measurement window was
`2026-12-13T17:53:59.197833300Z` through
`2026-12-13T17:59:51.025126700Z`; it is measurement evidence, not a substitute
for MySQL session-timezone conversion or the stored `created_at` values.

### Verified large-dataset plan evidence

The completed `97272b2723cb` analysis is preserved in
[`large-dataset-query-analysis.txt`](./large-dataset-query-analysis.txt).
For `banking_test_db`, manual execution reported 50,020 persisted transactions:
50,000 measured benchmark operations plus 20 warm-up operations. The all-date
range contained the full 50,020 rows. All three `EXPLAIN` statements completed
with zero SQL errors, and the only warnings were informational Note Code 1003
rewritten-query notes.

The recorded successful totals were 20,020 deposits totaling `11028157.56`,
15,000 withdrawals totaling `8273373.05`, and 15,000 transfers totaling
`8276849.56`.

Customer history used `idx_accounts_customer`,
`idx_transactions_source_created`, and
`idx_transactions_destination_created`; final transaction lookup used
`PRIMARY`, with 303 estimated derived rows and temporary-table/filesort work.
Daily aggregation used `PRIMARY` range access, estimated 23,808 rows,
considered but did not select `idx_transactions_status_created_type`, and
observed temporary-table/filesort work. Top-account-volume used `PRIMARY`
range scans for both transaction branches, estimated 23,808 rows per branch,
used `PRIMARY`/`eq_ref` account and customer joins, and observed `UNION`
deduplication plus temporary-table/filesort work.

Compared with the earlier 101-recorded-transaction dataset, these access
methods and estimated rows changed. The benchmark-prefix and date-range
predicates also differ from the earlier reporting query, so the plan changes
must not be attributed solely to dataset size. Ordinary `EXPLAIN` estimates
do not demonstrate measured index speedups.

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

## Final verified four-run evidence

The official 50,000-operation comparison completed all four configurations:

| Workers | Successful transactions | Elapsed seconds | Successful TPS |
|---:|---:|---:|---:|
| 1 | 50,000 | 351.827 | 142.115 |
| 5 | 50,000 | 257.532 | 194.150 |
| 10 | 50,000 | 243.264 | 205.538 |
| 20 | 50,000 | 260.316 | 192.074 |

Ten workers produced the highest throughput and shortest elapsed time.
See [final-large-scale-results.md](./final-large-scale-results.md) for the
complete latency, speedup, parallel-efficiency, database-bottleneck,
integrity, and limitation interpretation.

## Administrator performance visualization

The administrator portal displays the official comparable runs from the
read-only `GET /api/admin/performance/benchmarks` endpoint at
`/performance.html`. The tracked
`backend/src/main/resources/benchmark/benchmark-results.json` file is a
sanitized derivative of the authoritative
`docs/performance/benchmark-results.json`. Refresh it with
`.\scripts\Prepare-PerformanceDashboardSnapshot.ps1` from the repository root.
The preparation script uses fixed paths, keeps only allowlisted performance
fields, validates that comparable passed and reconciled runs exist, and never
modifies the original evidence. Maven packages the sanitized file as a
classpath resource. The endpoint returns only the fields needed for charts and
the comparison table, and selects runs with matching operation counts and
workload fingerprints that passed balance reconciliation. Warm-up operations
and earlier 100- and 1,000-operation verification runs are excluded from the
official comparison.

If the evidence is absent, malformed, or has no compatible completed runs, the
endpoint returns HTTP 503 and the page reports that evidence is unavailable;
it never substitutes example or fallback metrics. The dashboard is historical
only. Live executor state remains separate on `/monitor.html`.

These four runs are separate from the earlier 100/500/1,000-operation
historical measurements. Each 50,000-operation configuration was measured
once; Hikari and InnoDB observations are local and database-wide as
applicable. The generated JSON, CSV, and Markdown evidence files retain their
recorded values and can support later read-only frontend visualization.
