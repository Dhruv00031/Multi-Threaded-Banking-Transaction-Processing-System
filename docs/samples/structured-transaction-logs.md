# Sanitized Structured Transaction Log Samples

These entries demonstrate the application's structured transaction log format.
They are synthetic examples, not captured production credentials or actual
customer records. Account and transaction identifiers are fictional.

The implementation logs the attempt ID, transaction ID, source/destination
account identifiers, worker thread, operation, result, duration and error
category. Success, business rejection, duplicate, executor rejection, uncertain
outcome and unexpected-failure paths use appropriate DEBUG, INFO, WARN or ERROR
levels.

## Successful deposit

```text
2026-12-18T10:15:00.100+05:30  INFO  banking-worker-1
attemptId=ATT-DEMO-SUCCESS-001
transactionId=TXN-DEMO-SUCCESS-001
sourceAccountId=null
destinationAccountId=ACC-DEMO-001
threadName=banking-worker-1
operation=DEPOSIT
result=SUCCESS
durationMs=12
errorCategory=NONE
```

This illustrates the worker success path. The successful `transaction_audit`
and `transaction_attempts` rows are persisted separately from this log line.

## Insufficient-funds withdrawal

```text
2026-12-18T10:16:01.220+05:30  WARN  banking-worker-3
attemptId=ATT-DEMO-REJECT-001
transactionId=TXN-DEMO-REJECT-001
sourceAccountId=ACC-DEMO-001
destinationAccountId=null
threadName=banking-worker-3
operation=WITHDRAWAL
result=REJECTED
durationMs=8
errorCategory=InsufficientBalanceException
```

This example is a business rejection. It remains committed as a rejected
financial transaction plus independent failure and audit records.

## Duplicate transaction identifier

```text
2026-12-18T10:17:02.340+05:30  WARN  banking-worker-2
attemptId=ATT-DEMO-DUPLICATE-001
transactionId=TXN-DEMO-DUPLICATE-001
sourceAccountId=null
destinationAccountId=ACC-DEMO-001
threadName=banking-worker-2
operation=DEPOSIT
result=DUPLICATE
durationMs=4
errorCategory=DuplicateTransactionException
```

The duplicate attempt creates no second balance update.

## Executor rejection

```text
2026-12-18T10:18:03.450+05:30  WARN  main
attemptId=ATT-DEMO-NOT-ACCEPTED-001
transactionId=TXN-DEMO-NOT-ACCEPTED-001
sourceAccountId=null
destinationAccountId=ACC-DEMO-001
threadName=main
operation=DEPOSIT
result=NOT_ACCEPTED
durationMs=0
errorCategory=RejectedExecutionException
```

The submitting thread remains separate from the worker thread. The API maps
this outcome to HTTP 503 and records a `REQUEST_REJECTED` attempt.

## Interrupted submitter with uncertain outcome

```text
2026-12-18T10:19:04.560+05:30  WARN  main
attemptId=ATT-DEMO-UNCERTAIN-001
transactionId=TXN-DEMO-UNCERTAIN-001
sourceAccountId=ACC-DEMO-001
destinationAccountId=ACC-DEMO-002
threadName=main
operation=TRANSFER
result=OUTCOME_UNKNOWN
durationMs=125
errorCategory=InterruptedException
```

This is intentionally not described as cancellation or rollback. The client
must inspect the transaction ID before resubmitting.

## Unexpected worker failure

```text
2026-12-18T10:20:05.670+05:30  ERROR  banking-worker-4
attemptId=ATT-DEMO-FAILED-001
transactionId=TXN-DEMO-FAILED-001
sourceAccountId=ACC-DEMO-001
destinationAccountId=ACC-DEMO-002
threadName=banking-worker-4
operation=TRANSFER
result=FAILED
durationMs=18
errorCategory=IllegalStateException
```

The unexpected exception path attempts independent failure/audit and attempt
recording under the implementation's existing transaction policies.

## Request validation rejection

```text
2026-12-18T10:21:06.780+05:30  WARN  http-nio-8080-exec-1
attemptId=ATT-DEMO-VALIDATION-001
transactionId=TXN-DEMO-VALIDATION-001
sourceAccountId=unavailable
destinationAccountId=unavailable
threadName=http-nio-8080-exec-1
operation=UNKNOWN
result=REQUEST_REJECTED
durationMs=0
errorCategory=ValidationFailure
```

No actual passwords, session cookies, CSRF values, database credentials,
customer personal data or database host values are included.
