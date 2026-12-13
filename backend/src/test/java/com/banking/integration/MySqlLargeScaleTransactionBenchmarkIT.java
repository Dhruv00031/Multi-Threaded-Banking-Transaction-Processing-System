package com.banking.integration;

import com.banking.dto.DepositRequest;
import com.banking.dto.TransactionResponse;
import com.banking.dto.TransferRequest;
import com.banking.dto.WithdrawalRequest;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.exception.AccountNotFoundException;
import com.banking.exception.DuplicateTransactionException;
import com.banking.exception.InactiveAccountException;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.InvalidTransactionException;
import com.banking.exception.TransactionProcessingUnavailableException;
import com.banking.model.Transaction;
import com.banking.performance.BalanceReconciliation;
import com.banking.performance.BenchmarkBalanceReconciler;
import com.banking.performance.BenchmarkDatabaseGuard;
import com.banking.performance.BenchmarkDatabaseMonitor;
import com.banking.performance.BenchmarkOperation;
import com.banking.performance.BenchmarkOutcome;
import com.banking.performance.BenchmarkOutcomeAccumulator;
import com.banking.performance.BenchmarkOutcomeCounts;
import com.banking.performance.BenchmarkResultWriter;
import com.banking.performance.BenchmarkRunIdentity;
import com.banking.performance.BenchmarkRunResult;
import com.banking.performance.BenchmarkWorkload;
import com.banking.performance.BenchmarkWorkloadGenerator;
import com.banking.performance.DatabaseCounterSnapshot;
import com.banking.performance.HikariPoolSampler;
import com.banking.performance.LatencyStatistics;
import com.banking.performance.PoolObservations;
import com.banking.service.TransactionExecutor;
import com.banking.service.TransactionExecutorStats;
import com.banking.service.TransactionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "banking.transaction.executor.queue-capacity=100",
        "banking.transaction.executor.shutdown-timeout-seconds=30",
        "spring.datasource.hikari.maximum-pool-size=10",
        "spring.datasource.hikari.connection-timeout=30000"
})
@EnabledIfEnvironmentVariable(named = "DB_LARGE_SCALE_BENCHMARK", matches = "true")
class MySqlLargeScaleTransactionBenchmarkIT {

    private static final int CLIENT_CONCURRENCY = 40;
    private static final int QUEUE_CAPACITY = 100;
    private static final int WARMUP_OPERATION_COUNT = 20;
    private static final int CUSTOMER_COUNT = BenchmarkWorkloadGenerator.CUSTOMER_COUNT;
    private static final int ACCOUNT_COUNT = BenchmarkWorkloadGenerator.ACCOUNT_COUNT;
    private static final BigDecimal OPENING_BALANCE =
            BenchmarkWorkloadGenerator.OPENING_BALANCE;
    private static final long CLIENT_TIMEOUT_MINUTES = 45;
    private static final long EXECUTOR_IDLE_TIMEOUT_MINUTES = 5;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private TransactionExecutor transactionExecutor;

    @Autowired
    private HikariDataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Value("${spring.datasource.hikari.maximum-pool-size:10}")
    private int hikariMaximumPoolSize;

    @Value("${spring.datasource.hikari.connection-timeout:30000}")
    private long hikariConnectionTimeoutMilliseconds;

    @Value("${banking.transaction.executor.shutdown-timeout-seconds:30}")
    private int shutdownTimeoutSeconds;

    @Test
    void runsOneOptInReproducibleMySqlBenchmarkForConfiguredWorkerCount() throws Exception {
        String databaseName = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        BenchmarkDatabaseGuard.requireDedicatedTestDatabase(datasourceUrl, databaseName);
        requireBenchmarkTablesAndCleanNamespace();

        TransactionExecutorStats initialStats = transactionExecutor.getStats();
        int workerCount = initialStats.configuredWorkerCount();
        if (!List.of(1, 5, 10, 20).contains(workerCount)) {
            throw new IllegalStateException(
                    "TRANSACTION_WORKER_COUNT must configure 1, 5, 10, or 20 workers");
        }
        if (initialStats.queueCapacity() != QUEUE_CAPACITY) {
            throw new IllegalStateException("Benchmark requires queue capacity 100");
        }
        if (hikariMaximumPoolSize != 10
                || dataSource.getMaximumPoolSize() != hikariMaximumPoolSize) {
            throw new IllegalStateException("Benchmark requires a fixed Hikari maximum pool of 10");
        }

        int operationCount = configuredOperationCount();
        BenchmarkWorkload workload = new BenchmarkWorkloadGenerator().generate(operationCount);
        BenchmarkRunIdentity identity = BenchmarkRunIdentity.create();
        System.out.printf(
                "BENCHMARK_RUN_ID=%s RUN_PREFIX=%s WORKERS=%d OPERATIONS=%d "
                        + "FINGERPRINT=%s%n",
                identity.token(),
                identity.prefix(),
                workerCount,
                operationCount,
                workload.fingerprint());

        long fixtureSetupStart = System.nanoTime();
        List<String> accountIds = createFixtures(identity);
        long fixtureSetupMilliseconds = elapsedMilliseconds(fixtureSetupStart);
        Map<String, String> fixtureAccountStatuses = accountStatuses(identity);
        if (accountIds.size() != ACCOUNT_COUNT
                || fixtureAccountStatuses.size() != ACCOUNT_COUNT
                || fixtureAccountStatuses.values().stream().anyMatch(
                status -> !"ACTIVE".equals(status))) {
            throw new IllegalStateException("Benchmark fixture did not create 1000 active accounts");
        }

        long warmupStart = System.nanoTime();
        runWarmup(identity);
        long warmupMilliseconds = elapsedMilliseconds(warmupStart);
        if (!awaitExecutorIdle(EXECUTOR_IDLE_TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
            throw new IllegalStateException("Banking transaction executor did not become idle after warm-up");
        }

        String mysqlVersion = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
        BenchmarkDatabaseMonitor databaseMonitor = new BenchmarkDatabaseMonitor(jdbcTemplate);
        DatabaseCounterSnapshot databaseCountersBefore = databaseMonitor.snapshot();
        TransactionExecutorStats executorBefore = transactionExecutor.getStats();

        ClientMeasurement measurement;
        PoolObservations poolObservations;
        try (HikariPoolSampler poolSampler = new HikariPoolSampler(dataSource)) {
            poolSampler.start();
            measurement = runMeasuredWorkload(identity, workload);
            poolObservations = poolSampler.stopAndSnapshot();
        }
        boolean executorIdle = awaitExecutorIdle(
                EXECUTOR_IDLE_TIMEOUT_MINUTES,
                TimeUnit.MINUTES);
        TransactionExecutorStats executorAfter = transactionExecutor.getStats();
        DatabaseCounterSnapshot databaseCountersAfter = databaseMonitor.snapshot();
        DatabaseCounterSnapshot databaseCounterDeltas =
                databaseMonitor.delta(databaseCountersBefore, databaseCountersAfter);

        long verificationStart = System.nanoTime();
        Verification verification = verifyPersistedResults(
                identity,
                workload,
                accountIds,
                measurement,
                executorBefore,
                executorAfter,
                executorIdle);
        long integrityVerificationMilliseconds = elapsedMilliseconds(verificationStart);

        String status = determineStatus(measurement, verification);
        String details = String.join("; ", verification.issues());
        if (measurement.fatalError() != null) {
            details = append(details, measurement.fatalError());
        }
        BenchmarkRunResult result = toResult(
                identity,
                workload,
                databaseName,
                mysqlVersion,
                workerCount,
                fixtureSetupMilliseconds,
                warmupMilliseconds,
                integrityVerificationMilliseconds,
                measurement,
                verification,
                executorBefore,
                executorAfter,
                poolObservations,
                databaseCountersBefore,
                databaseCountersAfter,
                databaseCounterDeltas,
                status,
                details);
        Path resultsDirectory = resultsDirectory();
        new BenchmarkResultWriter(resultsDirectory, objectMapper).append(result);

        System.out.printf(
                "BENCHMARK_RESULT status=%s runId=%s workers=%d submitted=%d completed=%d "
                        + "committed=%d rejected=%d executorRejected=%d unexpected=%d uncertain=%d "
                        + "elapsedMs=%d successfulTPS=%.3f attemptedTPS=%.3f "
                        + "balanceReconciled=%s results=%s%n",
                status,
                identity.token(),
                workerCount,
                measurement.submittedOperations(),
                measurement.completedClientRequests(),
                verification.committedSuccesses(),
                measurement.outcomes().businessRejected(),
                measurement.outcomes().executorRejected(),
                measurement.outcomes().unexpectedFailures(),
                measurement.outcomes().uncertain(),
                TimeUnit.NANOSECONDS.toMillis(measurement.elapsedNanos()),
                result.successfulTransactionsPerSecond(),
                result.attemptedOperationsPerSecond(),
                verification.reconciliation().passed(),
                resultsDirectory.toAbsolutePath());

        assertEquals("PASSED", status,
                "Benchmark did not pass integrity checks: " + details);
    }

    private List<String> createFixtures(BenchmarkRunIdentity identity) {
        List<Object[]> customers = new ArrayList<>(CUSTOMER_COUNT);
        for (int index = 0; index < CUSTOMER_COUNT; index++) {
            customers.add(new Object[]{
                    identity.customerId(index),
                    "Benchmark Customer " + index,
                    "bench-" + identity.token() + "-" + index + "@example.test"
            });
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO customers (customer_id, full_name, email) VALUES (?, ?, ?)",
                customers);

        List<Object[]> accounts = new ArrayList<>(ACCOUNT_COUNT);
        for (int index = 0; index < ACCOUNT_COUNT; index++) {
            accounts.add(new Object[]{
                    identity.accountId(index),
                    identity.customerId(index / 2),
                    "SAVINGS",
                    OPENING_BALANCE,
                    "ACTIVE"
            });
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO accounts "
                        + "(account_id, customer_id, account_type, balance, status) "
                        + "VALUES (?, ?, ?, ?, ?)",
                accounts);
        jdbcTemplate.update(
                "INSERT INTO accounts "
                        + "(account_id, customer_id, account_type, balance, status) "
                        + "VALUES (?, ?, 'SAVINGS', ?, 'ACTIVE')",
                identity.warmupAccountId(),
                identity.customerId(0),
                OPENING_BALANCE);

        return java.util.stream.IntStream.range(0, ACCOUNT_COUNT)
                .mapToObj(identity::accountId)
                .toList();
    }

    private void runWarmup(BenchmarkRunIdentity identity) {
        for (int index = 0; index < WARMUP_OPERATION_COUNT; index++) {
            TransactionResponse response = transactionService.deposit(new DepositRequest(
                    identity.warmupTransactionId(index),
                    identity.warmupAccountId(),
                    new BigDecimal("1.00"),
                    "Benchmark warm-up"));
            if (response.status() != TransactionStatus.SUCCESS) {
                throw new IllegalStateException("A benchmark warm-up deposit was not successful");
            }
        }
    }

    private ClientMeasurement runMeasuredWorkload(
            BenchmarkRunIdentity identity,
            BenchmarkWorkload workload) throws InterruptedException {
        AtomicInteger nextIndex = new AtomicInteger();
        AtomicBoolean stopScheduling = new AtomicBoolean();
        LongAdder submittedOperations = new LongAdder();
        LongAdder completedRequests = new LongAdder();
        BenchmarkOutcomeAccumulator outcomes = new BenchmarkOutcomeAccumulator();
        ConcurrentMap<String, BenchmarkOutcome> outcomesByTransactionId =
                new ConcurrentHashMap<>();
        List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch clientsReady = new CountDownLatch(CLIENT_CONCURRENCY);
        CountDownLatch startClients = new CountDownLatch(1);
        AtomicInteger clientThreadNumber = new AtomicInteger();
        ThreadFactory clientThreadFactory = task ->
                new Thread(task, "benchmark-client-" + clientThreadNumber.incrementAndGet());
        ThreadPoolExecutor clients = new ThreadPoolExecutor(
                CLIENT_CONCURRENCY,
                CLIENT_CONCURRENCY,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(CLIENT_CONCURRENCY),
                clientThreadFactory,
                new ThreadPoolExecutor.AbortPolicy());
        List<Future<?>> clientTasks = new ArrayList<>(CLIENT_CONCURRENCY);
        String fatalError = null;
        long elapsedNanos = 0;
        Instant startedAt = null;
        Instant finishedAt = null;

        try {
            for (int client = 0; client < CLIENT_CONCURRENCY; client++) {
                clientTasks.add(clients.submit(() -> {
                    clientsReady.countDown();
                    if (!startClients.await(60, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting at benchmark start gate");
                    }
                    while (!stopScheduling.get()) {
                        int index = nextIndex.getAndIncrement();
                        if (index >= workload.operations().size()) {
                            return null;
                        }
                        BenchmarkOperation operation = workload.operations().get(index);
                        String transactionId = identity.transactionId(operation.sequence());
                        long requestStart = System.nanoTime();
                        submittedOperations.increment();
                        BenchmarkOutcome outcome = invokeService(
                                identity,
                                operation,
                                transactionId);
                        outcomes.record(outcome);
                        outcomesByTransactionId.put(transactionId, outcome);
                        latencies.add(System.nanoTime() - requestStart);
                        completedRequests.increment();
                    }
                    return null;
                }));
            }

            if (!clientsReady.await(60, TimeUnit.SECONDS)) {
                fatalError = "Client threads did not reach the synchronized start gate";
                stopScheduling.set(true);
            } else {
                long measurementStart = System.nanoTime();
                startedAt = Instant.now();
                startClients.countDown();
                long deadline = measurementStart
                        + TimeUnit.MINUTES.toNanos(CLIENT_TIMEOUT_MINUTES);
                for (Future<?> clientTask : clientTasks) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0) {
                        fatalError = "Client workload exceeded the 45-minute timeout";
                        stopScheduling.set(true);
                        break;
                    }
                    try {
                        clientTask.get(remaining, TimeUnit.NANOSECONDS);
                    } catch (TimeoutException exception) {
                        fatalError = "Client workload exceeded the 45-minute timeout";
                        stopScheduling.set(true);
                        break;
                    } catch (ExecutionException exception) {
                        fatalError = "Client worker failed: "
                                + exception.getCause().getClass().getSimpleName();
                        stopScheduling.set(true);
                        break;
                    }
                }
                elapsedNanos = System.nanoTime() - measurementStart;
                finishedAt = Instant.now();
            }
        } finally {
            startClients.countDown();
            clients.shutdown();
            if (!clients.awaitTermination(2, TimeUnit.MINUTES)) {
                stopScheduling.set(true);
                clients.shutdownNow();
                if (!clients.awaitTermination(30, TimeUnit.SECONDS)) {
                    fatalError = append(
                            fatalError,
                            "Client executor did not terminate within the bounded shutdown period");
                }
            }
            if (startedAt == null) {
                startedAt = Instant.now();
                finishedAt = startedAt;
            } else if (finishedAt == null) {
                finishedAt = Instant.now();
            }
        }

        List<String> transactionIds = java.util.stream.IntStream
                .range(0, workload.operations().size())
                .mapToObj(identity::transactionId)
                .toList();
        return new ClientMeasurement(
                workload.operations().size(),
                submittedOperations.sum(),
                completedRequests.sum(),
                outcomes.snapshot(),
                Map.copyOf(outcomesByTransactionId),
                transactionIds,
                List.copyOf(latencies),
                elapsedNanos,
                startedAt,
                finishedAt,
                fatalError);
    }

    private BenchmarkOutcome invokeService(
            BenchmarkRunIdentity identity,
            BenchmarkOperation operation,
            String transactionId) {
        String sourceAccount = operation.sourceAccountIndex() == null
                ? null
                : identity.accountId(operation.sourceAccountIndex());
        String destinationAccount = operation.destinationAccountIndex() == null
                ? null
                : identity.accountId(operation.destinationAccountIndex());
        try {
            TransactionResponse response = switch (operation.type()) {
                case DEPOSIT -> transactionService.deposit(new DepositRequest(
                        transactionId,
                        destinationAccount,
                        operation.amount(),
                        "Deterministic mixed benchmark workload"));
                case WITHDRAWAL -> transactionService.withdraw(new WithdrawalRequest(
                        transactionId,
                        sourceAccount,
                        operation.amount(),
                        "Deterministic mixed benchmark workload"));
                case TRANSFER -> transactionService.transfer(new TransferRequest(
                        transactionId,
                        sourceAccount,
                        destinationAccount,
                        operation.amount(),
                        "Deterministic mixed benchmark workload"));
            };
            return response.status() == TransactionStatus.SUCCESS
                    ? BenchmarkOutcome.SUCCESS
                    : BenchmarkOutcome.BUSINESS_REJECTED;
        } catch (DuplicateTransactionException exception) {
            return BenchmarkOutcome.DUPLICATE;
        } catch (AccountNotFoundException
                 | InactiveAccountException
                 | InsufficientBalanceException
                 | InvalidTransactionException exception) {
            return BenchmarkOutcome.BUSINESS_REJECTED;
        } catch (TransactionProcessingUnavailableException exception) {
            return exception.getMessage().contains("outcome may be unknown")
                    ? BenchmarkOutcome.UNCERTAIN
                    : BenchmarkOutcome.EXECUTOR_REJECTED;
        } catch (RuntimeException exception) {
            return BenchmarkOutcome.UNEXPECTED_FAILURE;
        }
    }

    private Verification verifyPersistedResults(
            BenchmarkRunIdentity identity,
            BenchmarkWorkload workload,
            List<String> accountIds,
            ClientMeasurement measurement,
            TransactionExecutorStats executorBefore,
            TransactionExecutorStats executorAfter,
            boolean executorIdle) {
        List<String> issues = new ArrayList<>();
        if (!executorIdle) {
            issues.add("Banking executor did not become idle before verification");
        }
        if (measurement.fatalError() != null) {
            issues.add(measurement.fatalError());
        }
        if (measurement.completedClientRequests() != measurement.outcomes().total()) {
            issues.add("Client completion count does not equal classified outcomes");
        }
        if (measurement.submittedOperations() != measurement.completedClientRequests()) {
            issues.add("Some submitted client requests did not complete");
        }

        String transactionPattern = identity.prefix() + "T%";
        List<Transaction> persistedTransactions = jdbcTemplate.query(
                """
                        SELECT transaction_id, transaction_type, amount, source_account_id,
                               destination_account_id, status, description, created_at
                        FROM transactions
                        WHERE transaction_id LIKE ?
                        ORDER BY transaction_id
                        """,
                (resultSet, rowNumber) -> new Transaction(
                        resultSet.getString("transaction_id"),
                        TransactionType.valueOf(resultSet.getString("transaction_type")),
                        resultSet.getBigDecimal("amount"),
                        resultSet.getString("source_account_id"),
                        resultSet.getString("destination_account_id"),
                        TransactionStatus.valueOf(resultSet.getString("status")),
                        resultSet.getString("description"),
                        resultSet.getTimestamp("created_at").toLocalDateTime()),
                transactionPattern);
        Map<String, Long> statuses = groupCounts(
                "SELECT status AS group_key, COUNT(*) AS row_count "
                        + "FROM transactions WHERE transaction_id LIKE ? GROUP BY status",
                transactionPattern);
        Map<String, BigDecimal> actualBalances = accountBalances(identity);
        Map<String, String> actualAccountStatuses = accountStatuses(identity);

        BalanceReconciliation reconciliation = new BenchmarkBalanceReconciler().reconcile(
                workload,
                identity,
                measurement.transactionIds(),
                accountIds,
                OPENING_BALANCE,
                persistedTransactions,
                actualBalances,
                measurement.outcomesByTransactionId());
        issues.addAll(reconciliation.violations());
        if (actualAccountStatuses.size() != ACCOUNT_COUNT
                || actualAccountStatuses.values().stream().anyMatch(
                status -> !"ACTIVE".equals(status))) {
            issues.add("Benchmark accounts are missing or no longer ACTIVE");
        }

        long persistedTransactionRows = countRows(
                "SELECT COUNT(*) AS row_count FROM transactions WHERE transaction_id LIKE ?",
                transactionPattern);
        long distinctTransactionIds = countRows(
                "SELECT COUNT(DISTINCT transaction_id) AS row_count "
                        + "FROM transactions WHERE transaction_id LIKE ?",
                transactionPattern);
        long auditRows = countRows(
                "SELECT COUNT(*) AS row_count FROM transaction_audit WHERE transaction_id LIKE ?",
                transactionPattern);
        long distinctAuditedIds = countRows(
                "SELECT COUNT(DISTINCT transaction_id) AS row_count "
                        + "FROM transaction_audit WHERE transaction_id LIKE ?",
                transactionPattern);
        long failedRows = countRows(
                "SELECT COUNT(*) AS row_count FROM failed_transactions WHERE transaction_id LIKE ?",
                transactionPattern);
        Map<String, Long> attemptOutcomes = groupCounts(
                "SELECT outcome AS group_key, COUNT(*) AS row_count "
                        + "FROM transaction_attempts WHERE transaction_id LIKE ? GROUP BY outcome",
                transactionPattern);
        long attemptRows = attemptOutcomes.values().stream().mapToLong(Long::longValue).sum();
        long distinctAttemptIds = countRows(
                "SELECT COUNT(DISTINCT transaction_id) AS row_count "
                        + "FROM transaction_attempts WHERE transaction_id LIKE ?",
                transactionPattern);
        long expectedFailedRows = statuses.getOrDefault("REJECTED", 0L)
                + statuses.getOrDefault("FAILED", 0L);

        if (persistedTransactionRows != distinctTransactionIds) {
            issues.add("Persisted financial transaction IDs are not unique");
        }
        if (auditRows != persistedTransactionRows || distinctAuditedIds != persistedTransactionRows) {
            issues.add("Audit records do not match persisted financial transactions");
        }
        if (failedRows != expectedFailedRows) {
            issues.add("Failure record count does not match failed/rejected transactions");
        }
        if (attemptRows != measurement.submittedOperations()
                || distinctAttemptIds != attemptRows) {
            issues.add("Each submitted operation must have exactly one persisted attempt");
        }
        if (!attemptOutcomes.equals(attemptOutcomeCounts(measurement.outcomes()))) {
            issues.add("Persisted attempt outcomes do not match classified client outcomes");
        }

        long executorSubmittedDelta =
                executorAfter.submittedTaskCount() - executorBefore.submittedTaskCount();
        long executorCompletedDelta =
                executorAfter.completedTaskCount() - executorBefore.completedTaskCount();
        long executorRejectedDelta =
                executorAfter.rejectedTaskCount() - executorBefore.rejectedTaskCount();
        if (executorSubmittedDelta + executorRejectedDelta
                != measurement.submittedOperations()) {
            issues.add("Executor submitted/rejected counters do not reconcile with client requests");
        }
        if (executorSubmittedDelta != executorCompletedDelta) {
            issues.add("Executor accepted/completed task counters do not reconcile");
        }
        if (executorRejectedDelta != measurement.outcomes().executorRejected()) {
            issues.add("Executor rejection counter does not match client outcomes");
        }

        long completedOutcomes = measurement.outcomes().total();
        if (completedOutcomes > measurement.operationCount()) {
            issues.add("More client outcomes were recorded than planned operations");
        }
        return new Verification(
                List.copyOf(issues),
                reconciliation,
                statuses,
                persistedTransactionRows,
                statuses.getOrDefault("SUCCESS", 0L),
                statuses.getOrDefault("REJECTED", 0L),
                statuses.getOrDefault("FAILED", 0L),
                statuses.getOrDefault("PENDING", 0L),
                auditRows,
                failedRows,
                attemptRows,
                executorSubmittedDelta,
                executorCompletedDelta,
                executorRejectedDelta,
                workerProcessingStatistics(identity));
    }

    private List<Long> workerProcessingStatistics(BenchmarkRunIdentity identity) {
        return jdbcTemplate.query(
                "SELECT duration_ms FROM transaction_audit "
                        + "WHERE transaction_id LIKE ? AND duration_ms IS NOT NULL "
                        + "ORDER BY duration_ms",
                (resultSet, rowNumber) -> resultSet.getLong("duration_ms"),
                identity.prefix() + "T%");
    }

    private Map<String, Long> attemptOutcomeCounts(BenchmarkOutcomeCounts outcomes) {
        Map<String, Long> counts = new HashMap<>();
        addIfPositive(counts, TransactionAttemptOutcome.SUCCESS.name(), outcomes.successful());
        addIfPositive(counts, TransactionAttemptOutcome.REJECTED.name(), outcomes.businessRejected());
        addIfPositive(counts, TransactionAttemptOutcome.DUPLICATE.name(), outcomes.duplicate());
        addIfPositive(
                counts,
                TransactionAttemptOutcome.REQUEST_REJECTED.name(),
                outcomes.executorRejected());
        addIfPositive(counts, TransactionAttemptOutcome.FAILED.name(), outcomes.unexpectedFailures());
        addIfPositive(counts, TransactionAttemptOutcome.UNCERTAIN.name(), outcomes.uncertain());
        return counts;
    }

    private void addIfPositive(Map<String, Long> counts, String key, long value) {
        if (value > 0) {
            counts.put(key, value);
        }
    }

    private Map<String, Long> groupCounts(String sql, String pattern) {
        Map<String, Long> counts = new HashMap<>();
        jdbcTemplate.query(sql, resultSet -> {
            counts.put(
                    resultSet.getString("group_key"),
                    resultSet.getLong("row_count"));
        }, pattern);
        return counts;
    }

    private long countRows(String sql, String pattern) {
        Long count = pattern == null
                ? jdbcTemplate.queryForObject(sql, Long.class)
                : jdbcTemplate.queryForObject(sql, Long.class, pattern);
        return count == null ? 0 : count;
    }

    private Map<String, BigDecimal> accountBalances(BenchmarkRunIdentity identity) {
        Map<String, BigDecimal> balances = new HashMap<>();
        jdbcTemplate.query(
                "SELECT account_id, balance FROM accounts WHERE account_id LIKE ?",
                resultSet -> {
                    balances.put(
                            resultSet.getString("account_id"),
                            resultSet.getBigDecimal("balance"));
                },
                identity.prefix() + "A%");
        return balances;
    }

    private Map<String, String> accountStatuses(BenchmarkRunIdentity identity) {
        Map<String, String> statuses = new HashMap<>();
        jdbcTemplate.query(
                "SELECT account_id, status FROM accounts WHERE account_id LIKE ?",
                resultSet -> {
                    statuses.put(
                            resultSet.getString("account_id"),
                            resultSet.getString("status"));
                },
                identity.prefix() + "A%");
        return statuses;
    }

    private String determineStatus(
            ClientMeasurement measurement,
            Verification verification) {
        if (!verification.issues().isEmpty()) {
            return "INTEGRITY_FAILED";
        }
        if (measurement.fatalError() != null
                || measurement.completedClientRequests() != measurement.operationCount()
                || measurement.outcomes().uncertain() > 0) {
            return "INCOMPLETE";
        }
        if (measurement.outcomes().unexpectedFailures() > 0) {
            return "COMPLETED_WITH_FAILURES";
        }
        if (measurement.outcomes().businessRejected() > 0
                || measurement.outcomes().duplicate() > 0
                || measurement.outcomes().executorRejected() > 0) {
            return "COMPLETED_WITH_REJECTIONS";
        }
        return "PASSED";
    }

    private BenchmarkRunResult toResult(
            BenchmarkRunIdentity identity,
            BenchmarkWorkload workload,
            String databaseName,
            String mysqlVersion,
            int workerCount,
            long fixtureSetupMilliseconds,
            long warmupMilliseconds,
            long integrityVerificationMilliseconds,
            ClientMeasurement measurement,
            Verification verification,
            TransactionExecutorStats executorBefore,
            TransactionExecutorStats executorAfter,
            PoolObservations poolObservations,
            DatabaseCounterSnapshot databaseCountersBefore,
            DatabaseCounterSnapshot databaseCountersAfter,
            DatabaseCounterSnapshot databaseCounterDeltas,
            String status,
            String integrityDetails) {
        LatencyStatistics endpointLatency = measurement.latenciesNanos().isEmpty()
                ? null
                : LatencyStatistics.fromNanoseconds(measurement.latenciesNanos());
        LatencyStatistics workerDuration = verification.workerDurationMilliseconds().isEmpty()
                ? null
                : LatencyStatistics.fromNanoseconds(
                verification.workerDurationMilliseconds().stream()
                        .map(milliseconds -> TimeUnit.MILLISECONDS.toNanos(milliseconds))
                        .toList());
        long elapsedNanos = Math.max(1L, measurement.elapsedNanos());
        double successfulTps = LatencyStatistics.operationsPerSecond(
                verification.committedSuccesses(),
                elapsedNanos);
        double attemptedTps = LatencyStatistics.operationsPerSecond(
                measurement.submittedOperations(),
                elapsedNanos);
        return new BenchmarkRunResult(
                identity.token(),
                identity.prefix(),
                status,
                integrityDetails,
                measurement.startedAt().toString(),
                measurement.finishedAt().toString(),
                System.getProperty("java.version"),
                mysqlVersion,
                databaseName,
                workerCount,
                CLIENT_CONCURRENCY,
                executorAfter.queueCapacity(),
                measurement.operationCount(),
                (int) BenchmarkWorkloadGenerator.DEFAULT_SEED,
                workload.fingerprint(),
                CUSTOMER_COUNT,
                ACCOUNT_COUNT,
                OPENING_BALANCE.toPlainString(),
                workload.depositCount(),
                workload.withdrawalCount(),
                workload.transferCount(),
                WARMUP_OPERATION_COUNT,
                shutdownTimeoutSeconds,
                Runtime.getRuntime().availableProcessors(),
                Runtime.getRuntime().maxMemory(),
                fixtureSetupMilliseconds,
                warmupMilliseconds,
                TimeUnit.NANOSECONDS.toMillis(measurement.elapsedNanos()),
                integrityVerificationMilliseconds,
                measurement.submittedOperations(),
                measurement.completedClientRequests(),
                measurement.outcomes(),
                verification.persistedTransactions(),
                verification.committedSuccesses(),
                verification.persistedBusinessRejections(),
                verification.persistedFailures(),
                verification.persistedPendingTransactions(),
                verification.auditRecords(),
                verification.failedTransactionRecords(),
                verification.attemptRecords(),
                verification.executorSubmittedDelta(),
                verification.executorCompletedDelta(),
                verification.executorRejectedDelta(),
                successfulTps,
                attemptedTps,
                endpointLatency,
                workerDuration,
                hikariMaximumPoolSize,
                hikariConnectionTimeoutMilliseconds,
                poolObservations,
                databaseCountersBefore,
                databaseCountersAfter,
                databaseCounterDeltas,
                verification.reconciliation().passed(),
                verification.reconciliation().expectedSystemBalance(),
                verification.reconciliation().actualSystemBalance(),
                verification.reconciliation().violations().size(),
                (int) verification.reconciliation().actualBalances().values().stream()
                        .filter(balance -> balance.signum() < 0)
                        .count());
    }

    private int configuredOperationCount() {
        String configured = System.getenv("LARGE_SCALE_BENCHMARK_OPERATIONS");
        int operationCount = configured == null || configured.isBlank()
                ? BenchmarkWorkloadGenerator.MAXIMUM_OPERATION_COUNT
                : Integer.parseInt(configured);
        if (!List.of(100, 1_000, 50_000).contains(operationCount)) {
            throw new IllegalArgumentException(
                    "LARGE_SCALE_BENCHMARK_OPERATIONS must be 100, 1000, or 50000");
        }
        return operationCount;
    }

    private void requireBenchmarkTablesAndCleanNamespace() {
        long existingCustomers = countRows(
                "SELECT COUNT(*) FROM customers WHERE customer_id LIKE 'BENCH-%'",
                null);
        long existingAccounts = countRows(
                "SELECT COUNT(*) FROM accounts WHERE account_id LIKE 'BENCH-%'",
                null);
        long existingTransactions = countRows(
                "SELECT COUNT(*) FROM transactions WHERE transaction_id LIKE 'BENCH-%'",
                null);
        long existingAudits = countRows(
                "SELECT COUNT(*) FROM transaction_audit WHERE transaction_id LIKE 'BENCH-%'",
                null);
        long existingFailures = countRows(
                "SELECT COUNT(*) FROM failed_transactions WHERE transaction_id LIKE 'BENCH-%'",
                null);
        long existingAttempts = countRows(
                "SELECT COUNT(*) FROM transaction_attempts WHERE transaction_id LIKE 'BENCH-%'",
                null);
        if (existingCustomers + existingAccounts + existingTransactions + existingAudits
                + existingFailures + existingAttempts > 0) {
            throw new IllegalStateException(
                    "Benchmark-owned rows already exist; capture their evidence and use the "
                            + "guarded cleanup procedure before starting another run");
        }
    }

    private boolean awaitExecutorIdle(long timeout, TimeUnit unit) throws InterruptedException {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (System.nanoTime() < deadline) {
            TransactionExecutorStats stats = transactionExecutor.getStats();
            if (stats.activeWorkerCount() == 0
                    && stats.queueSize() == 0
                    && stats.submittedTaskCount() == stats.completedTaskCount()) {
                return true;
            }
            TimeUnit.MILLISECONDS.sleep(10);
        }
        return false;
    }

    private Path resultsDirectory() throws IOException {
        Path current = Path.of("").toAbsolutePath();
        Path repositoryRoot;
        if (Files.exists(current.resolve("backend").resolve("pom.xml"))) {
            repositoryRoot = current;
        } else if (Files.exists(current.resolve("pom.xml"))
                && current.getFileName().toString().equalsIgnoreCase("backend")) {
            repositoryRoot = current.getParent();
        } else {
            throw new IOException(
                    "Run Maven from the repository root or backend directory to locate docs/performance");
        }
        return repositoryRoot.resolve("docs").resolve("performance");
    }

    private long elapsedMilliseconds(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    private String append(String existing, String next) {
        if (existing == null || existing.isBlank()) {
            return next;
        }
        return existing + "; " + next;
    }

    private record ClientMeasurement(
            int operationCount,
            long submittedOperations,
            long completedClientRequests,
            BenchmarkOutcomeCounts outcomes,
            Map<String, BenchmarkOutcome> outcomesByTransactionId,
            List<String> transactionIds,
            List<Long> latenciesNanos,
            long elapsedNanos,
            Instant startedAt,
            Instant finishedAt,
            String fatalError) {
    }

    private record Verification(
            List<String> issues,
            BalanceReconciliation reconciliation,
            Map<String, Long> transactionStatuses,
            long persistedTransactions,
            long committedSuccesses,
            long persistedBusinessRejections,
            long persistedFailures,
            long persistedPendingTransactions,
            long auditRecords,
            long failedTransactionRecords,
            long attemptRecords,
            long executorSubmittedDelta,
            long executorCompletedDelta,
            long executorRejectedDelta,
            List<Long> workerDurationMilliseconds) {
    }
}
