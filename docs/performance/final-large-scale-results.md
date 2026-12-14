# Final Verified 50,000-Operation Benchmark Results

The following comparison is for the four official real-MySQL runs. It is not
merged with the earlier 100-, 500-, or 1,000-operation benchmark evidence.
Each 50,000-operation configuration was measured once.

## Architecture and methodology

All runs used the existing Spring JDBC `TransactionService`, a 40-thread
synchronized client executor, the banking executor, 1,000 benchmark accounts,
500 benchmark customers, a HikariCP maximum pool of 10, and a bounded banking
queue of 100. The deterministic seed-42 workload contained 20,000 deposits,
15,000 withdrawals, and 15,000 transfers. Amounts ranged from 100.00 through
1,000.00. The logical workload fingerprint was identical for all four runs:
`02dd378a4cbe17ef08e43068a903b587f71ec80f0d048bbb472c5c39971805a1`.

End-to-end elapsed time is from the synchronized start gate until the 50,000
client requests finish. Successful TPS is 50,000 divided by that elapsed
time. End-to-end latency includes banking-executor queue wait and synchronous
database work. Worker-processing duration is captured from transaction audit
records. The measured balance and transaction reconciliation is separate from
the execution-time comparison.

## Official four-run comparison

| Workers | Elapsed seconds | Successful TPS | Speedup | Parallel efficiency | Average latency ms | P50 ms | P95 ms | P99 ms |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 351.827 | 142.115 | 1.000 | 100.000% | 281.322 | 258.904 | 399.885 | 494.602 |
| 5 | 257.532 | 194.150 | 1.366 | 27.323% | 205.888 | 164.722 | 363.551 | 822.327 |
| 10 | 243.264 | 205.538 | 1.446 | 14.463% | 194.485 | 129.494 | 585.207 | 886.767 |
| 20 | 260.316 | 192.074 | 1.352 | 6.758% | 208.123 | 82.150 | 728.735 | 1234.013 |

The 10-worker configuration produced the highest throughput, 205.538 TPS,
and the shortest elapsed time, 243.264 seconds. Compared with one worker,
throughput increased 36.61% at five workers and 5.87% from five to ten
workers. Ten to twenty workers reduced throughput by approximately 6.55%.

Parallel efficiency falls because throughput did not scale linearly with
worker count. Five workers delivered a 36.61% throughput gain over one worker,
but only 27.323% of ideal linear efficiency. Ten workers provided the best
observed throughput but 14.463% parallel efficiency; twenty workers showed
diminishing returns and less throughput. Tail latency reveals a trade-off:
the median improved as workers increased, while P95 and P99 generally worsened
at higher concurrency, with 20 workers showing the worst P95 and P99 in this
comparison.

## Financial integrity

All four runs were marked `PASSED`. There were 50,000 successful persisted
transactions, 50,000 audit records, and 50,000 attempt records per measured
run. No unexpected failures, business rejections, duplicate attempts, executor
rejections, uncertain outcomes, account balance mismatches, or negative balances
occurred.

The expected and actual final system balance was `102754764.51` for every
run. The total official measured financial workload was 200,000 successful
transactions, excluding warm-up and preliminary verification operations.

## Database bottlenecks

HikariCP had a fixed maximum pool of 10 connections. Peak sampled threads
awaiting a connection were:

| Workers | Peak Hikari threads awaiting connection | Additional row-lock waits | Accumulated row-lock wait ms |
|---:|---:|---:|---:|
| 1 | 0 | 0 | 0 |
| 5 | 28 | 231 | 3753 |
| 10 | 30 | 313 | 7333 |
| 20 | 31 | 292 | 7413 |

The waiting threads and database-wide InnoDB row-lock counters indicate that
fixed database connection capacity and account-row contention can become
material at higher concurrency. Additional transactions can wait for one of
10 JDBC connections and for InnoDB account locks. Transaction commits and
persisted audit/attempt recording add database work. Banking-worker scheduling,
database scheduling, and client-side contention may also affect throughput.

These counters are database-wide snapshots, not process-only measurements.
Deadlock counters were unavailable, so this document does not report a
deadlock count or claim there were none. CPU utilization and disk I/O were not
independently measured, so no CPU or disk-I/O bottleneck is attributed.

## SQL analysis

The verified large-dataset analysis for run `97272b2723cb` has 50,020
persisted transactions: 50,000 measured operations plus 20 warm-up operations.
All three benchmark `EXPLAIN` statements completed successfully with zero SQL
errors. Only informational Note Code 1003 rewritten-query notes were emitted.

- Customer history used account/source/destination indexes and `PRIMARY`,
  estimated 303 derived rows, and observed temporary-table and filesort work.
- Daily aggregation used `PRIMARY` range access, estimated 23,808 rows,
  considered but did not select `idx_transactions_status_created_type`, and
  showed temporary-table/filesort work.
- Top-account-volume used `PRIMARY` range scans for both branches, estimated
  23,808 rows per branch, used `PRIMARY`/`eq_ref` joins, and observed UNION
  deduplication with temporary-table/filesort work.

The benchmark run-prefix and date-range predicates affected plan selection;
ordinary EXPLAIN estimates do not prove measured index performance.

## Evidence and limitations

Measured evidence is preserved in:

- `docs/performance/benchmark-results.json`
- `docs/performance/benchmark-results.csv`
- `docs/performance/performance-analysis.md`
- `docs/performance/large-dataset-query-analysis.txt`

Each worker configuration was measured once on this local environment. There
is no repetition analysis or confidence interval. These local results do not
establish production capacity, optimize the executor/connection-pool settings,
or demonstrate a production SLO. CPU scheduling, disk I/O, host load, MySQL
configuration, and unrelated database activity can affect future runs.

The JSON/CSV/Markdown files contain actual measured values and should be used
as the data source for later read-only frontend visualization. No frontend
benchmark endpoint or visualization is implemented here.
