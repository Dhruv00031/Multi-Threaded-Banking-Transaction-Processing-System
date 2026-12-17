# System Architecture

## Logical layers

The application uses a layered Spring Boot architecture:

1. HTML/CSS/Vanilla JavaScript frontend.
2. Spring Security filter chain for authentication, authorization, CSRF and
   sessions.
3. REST controllers and bean validation.
4. Request DTOs and response records.
5. Business services.
6. One Spring-managed bounded transaction executor.
7. Spring-managed worker-thread `TransactionProcessor`.
8. Spring JDBC repositories using `JdbcTemplate`.
9. HikariCP.
10. MySQL 8.4/InnoDB.

```mermaid
flowchart TB
    Browser["Browser / HTML CSS JavaScript"]
    Security["Spring Security filter chain"]
    Controllers["REST controllers"]
    Services["Business services"]
    Executor["TransactionExecutor<br/>ThreadPoolExecutor<br/>bounded queue"]
    Processor["TransactionProcessor<br/>worker thread"]
    Repositories["Spring JDBC repositories"]
    Hikari["HikariCP"]
    MySQL["MySQL 8.4 / InnoDB"]

    Browser --> Security
    Security --> Controllers
    Controllers --> Services
    Services -->|financial operation| Executor
    Executor --> Processor
    Processor --> Repositories
    Repositories --> Hikari
    Hikari --> MySQL
    Services -->|read-only account, profile, report, audit, monitoring| Repositories
```

The transaction executor is not a gateway for every API. Account, customer,
report, authentication, audit and benchmark reads call services and repositories
directly. Financial operations pass through `TransactionService` and
`TransactionExecutor`.

## Financial transaction path

```mermaid
sequenceDiagram
    actor Client
    participant Controller as TransactionController
    participant Service as TransactionService
    participant Executor as TransactionExecutor
    participant Worker as BankingWorker
    participant Processor as TransactionProcessor
    participant Recorder as Attempt and failure recorders
    participant DB as MySQL InnoDB

    Client->>Controller: POST deposit, withdrawal or transfer
    Controller->>Service: validated request
    Service->>Executor: submit Callable
    alt queue and workers accept task
        Executor-->>Worker: FutureTask
        Worker->>Processor: process TransactionCommand
        Processor->>DB: @Transactional start
        Processor->>DB: SELECT account rows FOR UPDATE
        Processor->>DB: validate, update and audit
        alt successful transfer or operation
            Processor->>DB: commit
            Processor-->>Worker: ProcessingResult
        else business rejection
            Processor->>DB: persist rejected status and audit
            Processor->>DB: commit rejection
        else unexpected failure
            Processor->>DB: rollback monetary changes
            Worker->>Recorder: REQUIRES_NEW failure and attempt records
        end
        Worker-->>Service: Future result or exception
        Service-->>Controller: response or business exception
        Controller-->>Client: 201 / 4xx / 409 / 503
    else executor rejects
        Executor-->>Service: RejectedExecutionException
        Service-->>Controller: HTTP 503
    end
```

The submitting thread creates the `Callable` and waits for `Future.get()`.
It does not hold an active Spring/JDBC transaction or MySQL row lock while
waiting. The Spring `@Transactional` method is invoked on the worker through
the Spring-managed `TransactionProcessor` bean.

## Thread pool and transaction boundaries

`TransactionExecutor` builds a fixed `ThreadPoolExecutor` with an
`ArrayBlockingQueue`. Defaults are five core/maximum workers, queue capacity
100 and shutdown timeout 30 seconds. It uses `AbortPolicy`, so an overflow
returns `RejectedExecutionException` rather than silently discarding work.
Accepted tasks can execute concurrently across `banking-worker-*` threads.

The shutdown sequence calls `shutdown()`, waits for the configured timeout,
then cancels not-started tasks with `shutdownNow()` if termination is exceeded.
An interrupted shutdown restores the calling thread's interrupt flag.

HikariCP is Spring Boot-backed and fixed at a maximum pool size of 10 in the
large-scale benchmark harness. The pool size is separate from the banking
worker count.

## Pessimistic locking and concurrency

Deposits, withdrawals and transfers lock affected account rows using
`SELECT ... FOR UPDATE`. The processor sorts transfer account IDs and acquires
locks in that order. This removes a common source of transfer lock cycles but
does not make deadlocks impossible.

Because the row lock is held in MySQL from the transaction method, a second
withdrawal reads the updated balance after waiting for the first transaction
to commit or reject. This prevents lost updates and successful negative
balances.

The database constraint `balance >= 0` provides a final nonnegative safety
check even if application balance validation is bypassed.

## Mandatory concurrent withdrawal sequence

```mermaid
sequenceDiagram
    participant A as Request thread A
    participant B as Request thread B
    participant Q as Banking executor
    participant WA as Banking worker A
    participant WB as Banking worker B
    participant DB as MySQL account row

    A->>Q: submit 7000.00 withdrawal
    B->>Q: submit 5000.00 withdrawal
    Q->>WA: first task
    Q->>WB: second task
    WA->>DB: BEGIN
    WA->>DB: SELECT account FOR UPDATE
    DB-->>WA: balance 10000.00
    WB->>DB: SELECT account FOR UPDATE
    WA->>DB: deduct 7000.00
    WA->>DB: update status and commit
    DB-->>WB: updated balance 3000.00 or 5000.00
    alt request arriving second
        WB->>DB: check balance
        DB-->>WB: insufficient funds for 5000.00
        WB->>DB: persist REJECTED and commit
    else 5000.00 request wins first
        WB->>DB: deduct 5000.00
        WB->>DB: commit, balance 5000.00
        WA->>DB: second check sees 5000.00
        WA->>DB: persist REJECTED
    end
```

Both valid outcomes are documented:

- 7,000.00 succeeds: final balance 3,000.00.
- 5,000.00 succeeds: final balance 5,000.00.

The mandatory MySQL integration test repeated the synchronized race for ten
rounds and passed. It did not record which actual amount won in every round,
so the evidence does not claim a particular worker won a round.

## Transaction lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING: application inserts primary-keyed request
    PENDING --> SUCCESS: validation passes and balance updates commit
    PENDING --> REJECTED: inactive account or insufficient funds
    PENDING --> FAILED: unexpected processor failure
    SUCCESS --> [*]
    REJECTED --> [*]
    FAILED --> [*]

    PENDING --> DUPLICATE_ATTEMPT: repeated transaction ID
    DUPLICATE_ATTEMPT --> [*]

    PENDING --> REQUEST_REJECTED: executor rejects before worker execution
    REQUEST_REJECTED --> [*]

    PENDING --> UNCERTAIN: submitter interrupted or outcome cannot be confirmed
    UNCERTAIN --> [*]
```

The diagram distinguishes financial transaction statuses from attempt outcomes.
`PENDING` is a persisted financial row. `TransactionAttemptOutcome` is
separate and can be `SUCCESS`, `REJECTED`, `DUPLICATE`, `REQUEST_REJECTED`,
`FAILED` or `UNCERTAIN`.

Balance updates commit together with the successful financial status and audit
when the transaction method completes. A transfer debit and credit roll back
if the credit or later update fails. Business rejections are committed as
`REJECTED` records and independent failure/audit records. Independent
`REQUIRES_NEW` services record failure and attempt details when an unexpected
worker failure occurs.

An uncertain result means the client cannot confirm the outcome from that
request alone. The client should re-query the transaction ID; this repository
does not claim cancellation or rollback for an interrupted worker.
