package com.banking.performance;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class BenchmarkResultWriter {

    private static final String CSV_HEADER = String.join(",",
            "runId", "runPrefix", "status", "workerCount", "clientConcurrency",
            "queueCapacity", "operationCount", "seed", "workloadFingerprint",
            "customerCount", "accountCount", "openingBalance",
            "depositOperations", "withdrawalOperations", "transferOperations",
            "shutdownTimeoutSeconds", "runtimeAvailableProcessors",
            "runtimeMaximumMemoryBytes",
            "submitted", "completedClientRequests", "successful", "businessRejected",
            "duplicate", "executorRejected", "unexpectedFailures", "uncertain",
            "persistedTransactions", "auditRecords", "failedTransactionRecords",
            "attemptRecords", "elapsedMilliseconds", "successfulTPS", "attemptedTPS",
            "averageLatencyMs", "minLatencyMs", "maxLatencyMs", "p50LatencyMs",
            "p95LatencyMs", "p99LatencyMs", "averageWorkerDurationMs",
            "executorSubmittedDelta", "executorCompletedDelta", "executorRejectedDelta",
            "hikariMaximumPoolSize", "hikariConnectionTimeoutMs", "poolMaxActive",
            "poolMaxTotal", "poolMaxWaiters", "mysqlVersion", "databaseName",
            "rowLockWaitsDelta", "rowLockTimeMsDelta", "deadlocksDelta",
            "balanceReconciled", "expectedSystemBalance", "actualSystemBalance",
            "accountBalanceMismatchCount", "negativeBalanceCount",
            "fixtureSetupMs", "warmupMs", "integrityVerificationMs");

    private final Path directory;
    private final ObjectMapper objectMapper;

    public BenchmarkResultWriter(Path directory, ObjectMapper objectMapper) {
        this.directory = Objects.requireNonNull(directory, "directory");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
    }

    public synchronized void append(BenchmarkRunResult result) throws IOException {
        Files.createDirectories(directory);
        Path jsonPath = directory.resolve("benchmark-results.json");
        Path csvPath = directory.resolve("benchmark-results.csv");
        List<BenchmarkRunResult> results = readExistingResults(jsonPath);
        results.add(result);
        writeJsonAtomically(jsonPath, results);
        appendCsv(csvPath, result);
        writeAnalysis(directory.resolve("performance-analysis.md"), results);
    }

    private List<BenchmarkRunResult> readExistingResults(Path path) throws IOException {
        if (!Files.exists(path)) {
            return new ArrayList<>();
        }
        return objectMapper.readValue(path.toFile(),
                new TypeReference<List<BenchmarkRunResult>>() { });
    }

    private void writeJsonAtomically(
            Path destination,
            List<BenchmarkRunResult> results) throws IOException {
        Path temporary = Files.createTempFile(directory, "benchmark-results-", ".tmp");
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), results);
            try {
                Files.move(temporary, destination,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void appendCsv(Path path, BenchmarkRunResult result) throws IOException {
        boolean writeHeader = !Files.exists(path) || Files.size(path) == 0;
        try (var writer = Files.newBufferedWriter(
                path,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            if (writeHeader) {
                writer.write(CSV_HEADER);
                writer.newLine();
            }
            writer.write(csvRow(result));
            writer.newLine();
        }
    }

    private String csvRow(BenchmarkRunResult result) {
        BenchmarkOutcomeCounts outcomes = result.clientOutcomes();
        LatencyStatistics endToEnd = result.endToEndLatency();
        LatencyStatistics worker = result.workerProcessingDuration();
        PoolObservations pool = result.poolObservations();
        String averageLatency = endToEnd == null
                ? ""
                : decimal(endToEnd.averageMilliseconds());
        String minimumLatency = endToEnd == null
                ? ""
                : decimal(endToEnd.minimumMilliseconds());
        String maximumLatency = endToEnd == null
                ? ""
                : decimal(endToEnd.maximumMilliseconds());
        String p50Latency = endToEnd == null ? "" : decimal(endToEnd.p50Milliseconds());
        String p95Latency = endToEnd == null ? "" : decimal(endToEnd.p95Milliseconds());
        String p99Latency = endToEnd == null ? "" : decimal(endToEnd.p99Milliseconds());
        String averageWorkerDuration = worker == null
                ? ""
                : decimal(worker.averageMilliseconds());
        return String.join(",",
                cell(result.runId()),
                cell(result.runPrefix()),
                cell(result.status()),
                number(result.workerCount()),
                number(result.clientConcurrency()),
                number(result.queueCapacity()),
                number(result.operationCount()),
                number(result.seed()),
                cell(result.workloadFingerprint()),
                number(result.customerCount()),
                number(result.accountCount()),
                cell(result.openingBalance()),
                number(result.depositOperations()),
                number(result.withdrawalOperations()),
                number(result.transferOperations()),
                number(result.shutdownTimeoutSeconds()),
                number(result.runtimeAvailableProcessors()),
                number(result.runtimeMaximumMemoryBytes()),
                number(result.totalSubmittedOperations()),
                number(result.completedClientRequests()),
                number(outcomes.successful()),
                number(outcomes.businessRejected()),
                number(outcomes.duplicate()),
                number(outcomes.executorRejected()),
                number(outcomes.unexpectedFailures()),
                number(outcomes.uncertain()),
                number(result.persistedTransactions()),
                number(result.auditRecords()),
                number(result.failedTransactionRecords()),
                number(result.attemptRecords()),
                number(result.measuredElapsedMilliseconds()),
                decimal(result.successfulTransactionsPerSecond()),
                decimal(result.attemptedOperationsPerSecond()),
                averageLatency,
                minimumLatency,
                maximumLatency,
                p50Latency,
                p95Latency,
                p99Latency,
                averageWorkerDuration,
                number(result.executorSubmittedDelta()),
                number(result.executorCompletedDelta()),
                number(result.executorRejectedDelta()),
                number(result.hikariMaximumPoolSize()),
                number(result.hikariConnectionTimeoutMilliseconds()),
                number(pool.maximumActiveConnections()),
                number(pool.maximumTotalConnections()),
                number(pool.maximumThreadsAwaitingConnection()),
                cell(result.mysqlVersion()),
                cell(result.databaseName()),
                counterDelta(result.databaseCounterDeltas(), "Innodb_row_lock_waits"),
                counterDelta(result.databaseCounterDeltas(), "Innodb_row_lock_time"),
                counterDelta(result.databaseCounterDeltas(), "Innodb_deadlocks"),
                Boolean.toString(result.balanceReconciled()),
                decimal(result.expectedSystemBalance()),
                decimal(result.actualSystemBalance()),
                number(result.accountBalanceMismatchCount()),
                number(result.negativeBalanceCount()),
                number(result.fixtureSetupMilliseconds()),
                number(result.warmupMilliseconds()),
                number(result.integrityVerificationMilliseconds()));
    }

    private String counterDelta(DatabaseCounterSnapshot snapshot, String name) {
        return snapshot.available() && snapshot.counters().containsKey(name)
                ? number(snapshot.counters().get(name))
                : "";
    }

    private void writeAnalysis(Path path, List<BenchmarkRunResult> results) throws IOException {
        List<BenchmarkRunResult> comparable = results.stream()
                .filter(result -> "PASSED".equals(result.status()))
                .filter(BenchmarkRunResult::balanceReconciled)
                .toList();
        StringBuilder markdown = new StringBuilder()
                .append("# Large-Scale Benchmark Results\n\n")
                .append("Generated from recorded runs at ")
                .append(Instant.now())
                .append(". Only completed runs with reconciled balances are ")
                .append("included in the comparison. No unmeasured values are ")
                .append("filled in.\n\n")
                .append("| Run | Workers | Client threads | Operations | Fingerprint | ")
                .append("Successes | Business rejected | Duplicate | Executor rejected | ")
                .append("Unexpected | Uncertain | Elapsed ms | Success TPS | Attempted TPS | ")
                .append("Avg ms | P95 ms | P99 ms | Integrity |\n")
                .append("|---|---:|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|\n");

        for (BenchmarkRunResult result : comparable) {
            markdown.append('|').append(result.runId())
                    .append('|').append(result.workerCount())
                    .append('|').append(result.clientConcurrency())
                    .append('|').append(result.operationCount())
                    .append('|').append(result.workloadFingerprint())
                    .append('|').append(result.committedSuccesses())
                    .append('|').append(result.clientOutcomes().businessRejected())
                    .append('|').append(result.clientOutcomes().duplicate())
                    .append('|').append(result.clientOutcomes().executorRejected())
                    .append('|').append(result.clientOutcomes().unexpectedFailures())
                    .append('|').append(result.clientOutcomes().uncertain())
                    .append('|').append(result.measuredElapsedMilliseconds())
                    .append('|').append(decimal(result.successfulTransactionsPerSecond()))
                    .append('|').append(decimal(result.attemptedOperationsPerSecond()))
                    .append('|').append(decimal(result.endToEndLatency().averageMilliseconds()))
                    .append('|').append(decimal(result.endToEndLatency().p95Milliseconds()))
                    .append('|').append(decimal(result.endToEndLatency().p99Milliseconds()))
                    .append("|reconciled|\n");
        }

        appendComparativeMetrics(markdown, comparable);
        List<BenchmarkRunResult> incomplete = results.stream()
                .filter(result -> !("PASSED".equals(result.status())
                        && result.balanceReconciled()))
                .toList();
        if (!incomplete.isEmpty()) {
            markdown.append("\n## Incomplete or failed runs\n\n");
            for (BenchmarkRunResult result : incomplete) {
                markdown.append("- `").append(result.runId()).append("`: ")
                        .append(result.status()).append("; ")
                        .append(result.integrityDetails()).append('\n');
            }
        }
        Files.writeString(path, markdown, StandardCharsets.UTF_8);
    }

    private void appendComparativeMetrics(
            StringBuilder markdown,
            List<BenchmarkRunResult> results) {
        Map<String, List<BenchmarkRunResult>> workloads = results.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        result -> result.operationCount() + ":" + result.workloadFingerprint()));
        for (List<BenchmarkRunResult> comparable : workloads.values()) {
            BenchmarkRunResult baseline = comparable.stream()
                    .filter(result -> result.workerCount() == 1)
                    .findFirst()
                    .orElse(null);
            markdown.append("\n## Scaling comparison\n\n")
                    .append("Comparison key: operation count and workload fingerprint. ")
                    .append("Speedup is successful TPS relative to the 1-worker run; ")
                    .append("efficiency is speedup divided by worker count. These values ")
                    .append("are omitted until a matching baseline exists.\n\n")
                    .append("| Run | Workers | Speedup | Parallel efficiency | Average latency change |\n")
                    .append("|---|---:|---:|---:|---:|\n");
            for (BenchmarkRunResult result : comparable) {
                if (baseline == null
                        || baseline.successfulTransactionsPerSecond() <= 0
                        || baseline.endToEndLatency().averageMilliseconds() <= 0) {
                    markdown.append('|').append(result.runId()).append('|')
                            .append(result.workerCount()).append("|n/a|n/a|n/a|\n");
                    continue;
                }
                double speedup = result.successfulTransactionsPerSecond()
                        / baseline.successfulTransactionsPerSecond();
                double efficiency = speedup / result.workerCount() * 100;
                double latencyChange = (result.endToEndLatency().averageMilliseconds()
                        / baseline.endToEndLatency().averageMilliseconds() - 1) * 100;
                markdown.append('|').append(result.runId()).append('|')
                        .append(result.workerCount()).append('|')
                        .append(decimal(speedup)).append('|')
                        .append(decimal(efficiency)).append("%|")
                        .append(decimal(latencyChange)).append("%|\n");
            }
        }
    }

    private String cell(String value) {
        if (value == null) {
            return "";
        }
        return "\"" + value.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\"";
    }

    private String number(long value) {
        return Long.toString(value);
    }

    private String decimal(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private String decimal(java.math.BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }
}
