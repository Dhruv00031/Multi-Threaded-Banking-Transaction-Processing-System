# SQL Reporting and Query Analysis

This note documents the five required reports, their definitions, supporting
indexes, and repeatable query-plan commands. The evidence below records the
manual results supplied for `banking_test_db`; no query timings or index
performance gains are inferred from `EXPLAIN`.

## Financial/reporting definitions

The five executable report queries are in [`../database/reports.sql`](../database/reports.sql).

1. **Top 10 accounts by transaction volume** counts only `SUCCESS` transactions.
   A deposit belongs to its destination account, a withdrawal to its source
   account, and a transfer once to each endpoint. `UNION` deduplicates a
   transaction/account pair. The displayed sum is account-side activity and
   must not be added across accounts as unique system-wide monetary volume.
2. **Failures by reason** joins `failed_transactions` to `transactions` and
   includes only financial rows whose status is `FAILED` or `REJECTED`.
   Distinct transaction IDs prevent repeat failure rows from inflating a
   category/reason/status group. `transaction_attempts` is deliberately not
   included.
3. **Daily amount by type** includes successful deposits, withdrawals, and
   transfers. Each transfer contributes once to the system total. The date
   predicate is a half-open range: `created_at >= fromInclusive` and
   `created_at < toExclusive`.
4. **Accounts over N transactions** counts distinct successful per-account
   activity and applies `HAVING COUNT(*) > N`. Transfers contribute to both
   participating accounts.
5. **Customer history** returns all financial statuses for any account owned
   by the customer. Source and destination account matches are combined with
   `UNION`, so transfers between two accounts belonging to one customer appear
   once. Transaction attempts without valid customer/account association are
   reported separately in `transaction_attempts`.

The `transactions.created_at` column is MySQL `TIMESTAMP`. Date API values are
calendar dates in the configured MySQL/JDBC session timezone: `fromDate` is
inclusive and `toDate` is inclusive at the API boundary, converted to an
exclusive start-of-next-day bound. Keep the database/JDBC timezone consistent
when comparing reports across systems.

## API and pagination

All endpoints are read-only and use the application's existing database:

| Endpoint | Behavior |
|---|---|
| `GET /api/reports/top-accounts` | At most 10 successful per-account rankings |
| `GET /api/reports/failure-reasons` | Financial `FAILED`/`REJECTED` groups |
| `GET /api/reports/daily-transactions?fromDate=2026-01-01&toDate=2026-01-31` | Successful daily totals; both dates optional |
| `GET /api/reports/high-volume-accounts?minTransactions=100&page=0&size=20` | Accounts with count strictly greater than N |
| `GET /api/reports/customers/CUST-1001/transactions?page=0&size=20&transactionType=TRANSFER&status=SUCCESS&fromDate=2026-01-01&toDate=2026-01-31` | Customer-linked transactions and optional filters |

Page numbering is zero-based. Page size defaults to 20 and is limited to 100.
High-volume `minTransactions` must be nonnegative. Invalid enum/date query
parameters, reversed dates, invalid page values, and oversized page sizes
return HTTP 400. A valid customer with no transactions receives an empty page;
an unknown customer receives HTTP 404. Sort order is deterministic.

Example page response:

```json
{
  "content": [
    {
      "transactionId": "TXN-10003",
      "transactionType": "TRANSFER",
      "amount": 100.00,
      "sourceAccountId": "ACC-1001",
      "destinationAccountId": "ACC-1002",
      "status": "SUCCESS",
      "description": "Rent",
      "createdAt": "2026-01-01T12:00:00"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

Amounts are mapped to Java `BigDecimal`. These local demonstration APIs are
not authenticated/authorized public banking APIs.

## Index review

Existing indexes in `database/indexes.sql`:

| Index | Query supported / assessment |
|---|---|
| `idx_accounts_customer(customer_id)` | Resolves all accounts owned by a customer in history query CTEs. |
| `idx_transactions_source_created(source_account_id, created_at)` | Customer outgoing history lookup; account-leading key supports source-account equality. |
| `idx_transactions_destination_created(destination_account_id, created_at)` | Customer incoming history lookup, including incoming transfers. |
| `idx_transactions_created_at(created_at)` | General time-based transaction reads and date ranges. |
| `idx_transactions_type_status_created(transaction_type, status, created_at)` | Queries filtering by transaction type and status, then time. |
| `idx_transaction_audit_transaction_time(transaction_id, event_timestamp)` | Future per-transaction audit retrieval. |
| `idx_failed_transactions_transaction(transaction_id)` | Failure-to-transaction lookup and joins. |
| Transaction-attempt indexes | Future attempt lookups by time, transaction ID, and outcome. |

Added `idx_transactions_status_created_type(status, created_at,
transaction_type)` for the daily successful report. Its leading status equality
and timestamp range support the report's filter; transaction type is available
after the range for grouping. It does not cover `amount`, so table lookups may
still occur. Adding `amount` would enlarge the index and increase write/storage
cost, so it was not added without plan evidence. Existing source/destination
indexes support both history branches, while the customer index supports
customer-to-account lookup.

Indexes increase storage and impose maintenance on every transaction write.
Do not add further covering indexes until representative query plans and the
50,000-transaction benchmark show a need. No existing index was dropped.

For already initialized databases, apply the conditional, non-destructive
index migration explicitly. It checks `information_schema` and skips creation
if the named index exists:

```sql
USE banking_test_db;
SOURCE database/reporting_indexes_migration.sql;
SHOW INDEX FROM transactions
WHERE Key_name = 'idx_transactions_status_created_type';
```

Repeat with `USE banking_db` only when intentionally updating that database.
Fresh installations should run `database/indexes.sql` once and do not need the
migration.

## EXPLAIN evidence

[`../database/query_analysis.sql`](../database/query_analysis.sql) contains
three `EXPLAIN` statements: customer history, daily aggregation, and account
activity ranking. Run against `banking_test_db`:

```sql
USE banking_test_db;
SOURCE database/query_analysis.sql;
```

MySQL 8.0.18+ can use `EXPLAIN ANALYZE` to execute and report actual iterator
rows/timing; the supplied file uses compatible `EXPLAIN` statements.

### Recorded manual evidence

The primary evidence is
[`sql-execution-results-final.txt`](./sql-execution-results-final.txt), captured
after running `reports.sql` and `query_analysis.sql` against
`banking_test_db`. All five standalone reports and all three `EXPLAIN` queries
executed successfully, with zero SQL execution errors. The earlier six date-
conversion warnings no longer appeared. Three `EXPLAIN` statements emitted
Note Code 1003 rewritten-query messages, which are informational.

| Report | Observed result |
|---|---|
| Top accounts | `LOAD-ACC-001`, customer `LOAD-CUST-001`: 101 successful transactions, total `10500.00`. |
| Daily successful amounts | `2026-11-28`: DEPOSIT, 100 transactions, `10000.00`; `2026-12-13`: DEPOSIT, 1 transaction, `500.00`. |
| Failure reasons | No matching records. |
| High-volume accounts | `LOAD-ACC-001`: 101 successful transactions, `10500.00`. |
| Customer history | The initial empty result used `CUST-1001`, which did not match the test fixture. With `LOAD-CUST-001`, the first page returned 20 records. |

| Query plan | Observed plan |
|---|---|
| Daily aggregation | Access type `ALL`, estimated 101 rows, no selected index. The possible keys included the composite status/date/type index. The plan reported `Using where`, `Using temporary`, and `Using filesort`. |
| Account transaction volume | Accounts used `type=index` with `idx_accounts_customer`; customers used `eq_ref` with `PRIMARY`; the derived result used `ref` with `auto_key1`; the source branch used `range` with `idx_transactions_source_created`; the UNION branch used `type=ALL` (estimated 101 rows). Temporary tables and filesort were observed. |
| Customer history | The transaction table used `range` on `idx_transactions_created_at` with a backward index scan. The customer-account branches used `idx_accounts_customer`, `idx_transactions_source_created`, and `idx_transactions_destination_created`. The derived transaction lookup used `eq_ref` with an automatic distinct key. `UNION` deduplication used a temporary table. |

### Verified 50,000-operation large-dataset evidence

The primary large-dataset evidence is
[`large-dataset-query-analysis.txt`](./performance/large-dataset-query-analysis.txt).
It records manual execution against `banking_test_db` for run
`97272b2723cb` (`BENCH-97272b2723cb-`). The run contains 50,000 measured
benchmark operations and 20 additional warm-up operations, represented by
50,020 persisted transactions in the database. All three benchmark
`EXPLAIN` statements completed successfully, with zero SQL errors. Each
emitted only a Note Code 1003 informational rewritten-query note.

The stored transaction totals for the run were:

| Transaction type | Count | Total amount |
|---|---:|---:|
| DEPOSIT | 20,020 | `11028157.56` |
| WITHDRAWAL | 15,000 | `8273373.05` |
| TRANSFER | 15,000 | `8276849.56` |

The customer-history plan used `idx_accounts_customer`,
`idx_transactions_source_created`, and `idx_transactions_destination_created`.
It used `PRIMARY` for the final transaction lookup and estimated 303 derived
rows. `UNION` deduplication, a temporary table, and filesort were observed.

The daily-aggregation plan used range access on `PRIMARY`, estimated 23,808
rows, considered the composite reporting
`idx_transactions_status_created_type` index but did not select it, and
reported temporary-table and filesort work.

The top-account-volume plan used `PRIMARY` range scans for both transaction
branches, estimated 23,808 rows per branch, and used `PRIMARY` with `eq_ref`
for account/customer joins. It observed `UNION` deduplication, temporary
tables, and filesort.

Compared with the earlier 101-recorded-transaction dataset, these plans show
changes in estimated rows and access methods. The large-dataset queries also
restrict transactions by the benchmark run prefix and selected date range;
those filter expressions and prefix-key shape affect optimizer choices.
Therefore, the plan differences cannot be attributed solely to dataset size.
Ordinary `EXPLAIN` rows and key choices are estimates, not measured index
speedups or execution timings.

The official 50,000-operation four-worker comparison is documented separately
from this SQL plan evidence in
[`final-large-scale-results.md`](./performance/final-large-scale-results.md).

The original `banking_test_db` demonstration dataset contained only 101
recorded transactions. A full scan can
be reasonable for this small dataset: the optimizer may estimate that reading
the table directly costs less than traversing an index and fetching matching
rows. Aggregation reports also process a large fraction of qualifying
transactions. These estimates do not establish that a full scan is optimal at
larger volumes.

Although the daily plan listed
`idx_transactions_status_created_type` as a possible key, it did not select
it. These results therefore do **not** demonstrate a measured performance
improvement from that index. Large-dataset evidence has now been added from
run `97272b2723cb`; no performance timings or index gains are claimed from
ordinary `EXPLAIN` estimates.

### SQL warning investigation

The final execution evidence confirms the prior six date-conversion warnings
are gone. Each of the three `EXPLAIN` statements reports a Note Code 1003
containing MySQL's rewritten form of the query. These are informational
optimizer notes; all three plans completed successfully. No SQL execution
errors were reported.

For future verification, capture diagnostics immediately after each statement:

```sql
-- Run one report/EXPLAIN statement, then immediately:
SHOW WARNINGS;
```

In the interactive MySQL client, enable warning display before sourcing a
script so later `SET` statements do not replace the previous statement's
diagnostics:

```text
mysql> \W
mysql> SOURCE D:/Newgen project/database/reports.sql;
mysql> SOURCE D:/Newgen project/database/query_analysis.sql;
```

Alternatively, start the client with `--show-warnings`. Save the diagnostic
`Level`, `Code`, and `Message` for each statement.

### Manual script verification

From the MySQL client, select the dedicated database, enable automatic warning
display, and source each script. `\W` is a MySQL client command, not SQL:

```text
mysql> USE banking_test_db;
mysql> \W
mysql> SOURCE D:/Newgen project/database/reports.sql;
mysql> SOURCE D:/Newgen project/database/query_analysis.sql;
```

For customer history, the standalone query uses prepared pagination with
bound page size/offset values. It deduplicates IDs with `UNION`, applies the
optional customer/type/status/date filters, and orders by timestamp and
transaction ID. To retrieve all matching history, execute successive pages by
advancing `@history_offset` by `@history_page_size` and executing the prepared
statement again until a page is empty; the corresponding commands are included
beside the query in `reports.sql`. Its normal demonstration customer is
`CUST-1001`; set `@customer_id = 'LOAD-CUST-001'` when using the recorded
`banking_test_db` fixture.

## Test evidence

`MySqlReportsIT` is opt-in via `DB_INTEGRATION_TESTS=true`. It creates unique
customer/account/transaction fixture rows, checks precomputed totals, checks
incoming/outgoing and same-customer transfers, rejected-vs-success totals,
pagination, filters, empty and missing customer cases, and deletes only its
own rows. Regular unit tests cover service validation, date boundaries,
pagination metadata, and customer not-found handling.

Thirty-five regular automated tests had previously passed. The manual
verification report also records `BUILD SUCCESS` for the MySQL integration
suite. The final SQL execution evidence records all five reports and all three
EXPLAIN queries completing successfully. It is linked above; its measured
original reporting dataset contains only 101 transactions and is not
representative of the 50,000-operation benchmark. The separate large-dataset
analysis for run `97272b2723cb` is preserved in
[`docs/performance/large-dataset-query-analysis.txt`](./performance/large-dataset-query-analysis.txt).
