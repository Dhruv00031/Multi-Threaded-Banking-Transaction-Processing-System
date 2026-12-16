# Administrator reports and analytics

The reports, historical performance, audit, attempts, and executor-monitor
pages are administrator-only. `SecurityConfig` protects the HTML routes and
their API routes with `ROLE_ADMIN`; customer authorization and CSRF behavior
are unchanged. The customer portal does not link to these pages.

## Financial reports

`/reports.html` calls the existing read-only report API and renders its returned
rows. It does not duplicate SQL logic or filter a partial browser-side dataset.

| Report | API | Filters and meaning |
|---|---|---|
| Top 10 accounts by activity | `GET /api/reports/top-accounts` | Successful per-account participation, as defined by the existing `UNION`; a transfer can count for both accounts. |
| Failure reasons | `GET /api/reports/failure-reasons` | Persisted `failed_transactions` joined to `FAILED` or `REJECTED` transactions. It is not a transaction-attempt count. |
| Daily successful amounts | `GET /api/reports/daily-transactions` | Optional `fromDate` and `toDate` ISO dates; the end date is inclusive. Amounts are reported by type, not as net system-balance growth. |
| High-volume accounts | `GET /api/reports/high-volume-accounts` | `minTransactions` is nonnegative and exclusive (`count > N`); zero-based `page`, `size` from 1 to 100. |
| Customer history | `GET /api/reports/customers/{customerId}/transactions` | Required customer ID; optional transaction type, status, inclusive date range, and bounded page/size. Ordering and transaction deduplication remain backend-defined. |

The history table displays the transaction reference, type, amount, status,
timestamp, and source/destination account IDs from the existing response.

## Historical performance dashboard

`/performance.html` reads `GET /api/admin/performance/benchmarks`. Its source
is the verified JSON evidence at
[`performance/benchmark-results.json`](./performance/benchmark-results.json).
`scripts/Prepare-PerformanceDashboardSnapshot.ps1` projects only the approved
benchmark metrics into
`backend/src/main/resources/benchmark/benchmark-results.json`. The script has
fixed repository-relative paths, validates candidate run integrity, and does
not modify original JSON, CSV, Markdown, SQL-plan evidence, execute benchmarks,
or access arbitrary paths. Run it from the repository root when the evidence
changes:

```powershell
.\scripts\Prepare-PerformanceDashboardSnapshot.ps1
```

The checked-in sanitized classpath resource makes a fresh checkout usable
without a separate build step. Maven includes that resource in the application
artifact. There is no public file-serving route or user-supplied path. The
backend selects only passed, reconciled runs with matching operation counts
and workload fingerprints, then calculates speedup against the matching
one-worker baseline and parallel efficiency. The official cohort comprises
the four 50,000-operation runs; the 100- and 1,000-operation verification runs
remain separate. Warm-ups are excluded because the reported `operationCount`
and throughput use measured operations only.

The dashboard reports the verified values, including latency percentiles,
peak connection-waiting threads, and database-wide row-lock counter deltas.
The interpretation retains the evidence limitations: one run per worker
configuration, database-wide lock counters, unavailable deadlock counters,
CPU/disk I/O not independently measured, and local rather than production
capacity. The ten-worker run has the highest observed throughput in this
comparison; this is historical TPS, not live service throughput. Live
executor-only metrics remain on `/monitor.html`.

Missing, malformed, or incompatible packaged evidence returns HTTP 503 with a
generic message and no success-shaped fallback values. An administrator can
refresh the page to retry after restoring and rebuilding with valid evidence.

## Audit and attempts

`/audit.html` uses two independent, read-only APIs:

* `GET /api/admin/audit` supports exact `transactionId` and `eventType`
  filters, zero-based `page`, and `size` from 1 to 100 (default 20).
* `GET /api/admin/attempts` supports exact `transactionId`, operation and
  outcome filters, and the same bounded pagination.

Both use parameterized SQL and deterministic timestamp/identifier ordering.
Audit details are omitted. Attempt database failure text is not selected for
the response; error categories are allowlisted and failure reasons are
generalized by outcome. The response excludes passwords, hashes, session and
CSRF identifiers, authentication request data, and stack traces. Attempt
records are not represented as committed transactions. No schema or index
changes were required.

## Manual browser verification

1. From the repository root, run
   `.\scripts\Prepare-PerformanceDashboardSnapshot.ps1`, then build with
   `D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd -f .\backend\pom.xml package`.
2. Start the backend with the project's configured database environment and
   open `http://localhost:8080/`. Sign in with an already provisioned admin
   account; do not put credentials in the repository or browser URLs.
3. Open Reports. Refresh all five reports, try daily date bounds, use a
   threshold of zero and a larger threshold, page high-volume results, and
   search a known test customer with type/status/date filters. Confirm empty
   results and invalid date ranges are clearly handled.
4. Open Performance Analytics. Confirm the four official worker counts, total
   200,000 measured operations, 10-worker maximum observed throughput, and
   the latency/connection/row-lock visualizations. Confirm the page labels the
   figures historical and does not start a benchmark.
5. Open Audit and Attempts. Search a known transaction reference, filter
   event/operation/outcome, and page results. Confirm audit and attempt sections
   remain distinct and no raw failure details or stack traces appear.
6. Open System Monitor. Refresh manually, toggle periodic refresh, and switch
   browser tabs to confirm polling pauses while hidden. Confirm task completion
   is not described as successful banking transaction completion.
7. Sign out and verify a direct visit to each admin page redirects to login.
   Sign in through a customer account and verify the same pages and `/api/admin`
   and `/api/reports` requests are forbidden. Existing automated MVC tests
   cover these role boundaries; live browser verification must be performed
   separately for a deployment.

These are verification instructions only; no live browser session or database
was used for this implementation.
