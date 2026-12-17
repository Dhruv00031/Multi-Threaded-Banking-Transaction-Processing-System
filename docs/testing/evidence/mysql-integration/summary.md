# Sanitized MySQL integration evidence

## Summary

Source: Surefire text and XML reports under `backend/target/surefire-reports`.
No raw XML or system-property values are copied here.

Database: `banking_test_db`

| Suite | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| Regular Maven suite | 89 | 0 | 0 | 0 |
| MySQL integration suite | 14 | 0 | 0 | 0 |
| Combined | 103 | 0 | 0 | 0 |

## Verified integration classes

| Test class | Tests | Failures | Errors | Skipped | Verified elapsed seconds |
|---|---:|---:|---:|---:|---:|
| `MySqlCustomerOwnershipIT` | 1 | 0 | 0 | 0 | 5.454 |
| `MySqlTransactionRollbackIT` | 1 | 0 | 0 | 0 | 7.068 |
| `MySqlConcurrentTransactionIT` | 5 | 0 | 0 | 0 | 17.344 |
| `MySqlExecutorSaturationIT` | 1 | 0 | 0 | 0 | 3.034 |
| `MySqlReportsIT` | 6 | 0 | 0 | 0 | 2.993 |

## Test coverage confirmed by passing reports

### Customer ownership

`authenticatedCustomerCannotDebitAnotherCustomersAccountAndIncomingTransferRemainsVisible`
passed. It verified an authenticated customer's legitimate transfer, rejection
of another customer's source account, balance reconciliation, rejected
transaction/audit/failure/attempt records, and visibility of the valid incoming
transfer in the recipient's customer history.

### Transaction rollback

`mysqlRollsBackDebitAndPersistsFailureRecordsSeparately` passed. The test
verified both balances remain unchanged after an injected credit-side failure,
the transaction is marked `FAILED`, and independent failure and audit records
are persisted.

### Concurrent transaction processing

All five methods passed:

- `concurrentDepositsDoNotLoseUpdatesAndAreAuditedByWorkers`
- `concurrentWithdrawalsRejectInsufficientFundsWithoutGoingNegative`
- `competingSevenThousandAndFiveThousandWithdrawalsNeverBothSucceed`
- `opposingConcurrentTransfersPreserveBalancesAndUseWorkerAudits`
- `concurrentDuplicateIdsOnlyApplyOneDepositAndDoNotCreateFailureRecords`

The mandatory withdrawal race ran for 10 synchronized rounds. In every round,
a `7,000.00` withdrawal and a `5,000.00` withdrawal competed against
`10,000.00`. Exactly one withdrawal succeeded and exactly one was rejected for
insufficient funds. The reconciled balance was `3,000.00` or `5,000.00`, and
no negative balance occurred.

The duplicate-ID test demonstrated that only one identical deposit is applied
and duplicate requests do not create financial failure records.

### Executor saturation

`saturatedExecutorRejectsBankingRequestWithoutChangingBalance` passed. With two
workers occupied and two queued tasks, the next banking request was rejected
as unavailable. The account balance and transaction table remained unchanged.

### Reporting

All six `MySqlReportsIT` methods passed, covering top accounts, failure
grouping, daily successful transactions, high-volume pagination, customer
history and transfer deduplication, and type/status/date filtering.

## Sensitive data check

The evidence in this document contains only test class names, pass/fail counts,
timings, and sanitized test assertions. It does not contain database URLs,
credentials, passwords, password hashes, system properties, session values,
customer personal data, or raw Surefire XML.
