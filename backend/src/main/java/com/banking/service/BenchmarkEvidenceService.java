package com.banking.service;

import com.banking.dto.admin.BenchmarkDashboardResponse;
import com.banking.dto.admin.BenchmarkRunResponse;
import com.banking.exception.BenchmarkEvidenceUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class BenchmarkEvidenceService {

    private static final String EVIDENCE_LOCATION =
            "classpath:benchmark/benchmark-results.json";
    private static final String EVIDENCE_SOURCE =
            "docs/performance/benchmark-results.json";

    private final ObjectMapper objectMapper;
    private final ResourceLoader resourceLoader;

    public BenchmarkEvidenceService(ObjectMapper objectMapper, ResourceLoader resourceLoader) {
        this.objectMapper = objectMapper;
        this.resourceLoader = resourceLoader;
    }

    public BenchmarkDashboardResponse getDashboard() {
        Resource evidence = resourceLoader.getResource(EVIDENCE_LOCATION);
        try (var input = evidence.getInputStream()) {
            JsonNode root = objectMapper.readTree(input);
            if (root == null || !root.isArray()) {
                throw new BenchmarkEvidenceUnavailableException();
            }
            List<RunEvidence> parsedRuns = new ArrayList<>();
            for (JsonNode node : root) {
                parsedRuns.add(parseRun(node));
            }
            return createDashboard(parsedRuns);
        } catch (IOException | IllegalArgumentException | DateTimeException exception) {
            throw new BenchmarkEvidenceUnavailableException(exception);
        }
    }

    private RunEvidence parseRun(JsonNode node) {
        if (!node.isObject()) {
            throw new IllegalArgumentException("Benchmark run must be an object");
        }
        JsonNode latency = requiredObject(node, "endToEndLatency");
        JsonNode pool = node.path("poolObservations");
        JsonNode databaseDeltas = node.path("databaseCounterDeltas");
        JsonNode counters = databaseDeltas.path("counters");
        boolean countersAvailable = databaseDeltas.path("available").asBoolean(false);

        return new RunEvidence(
                requiredText(node, "runId"),
                requiredText(node, "status"),
                requiredInstant(node, "startedAt"),
                requiredInt(node, "workerCount"),
                requiredLong(node, "operationCount"),
                requiredText(node, "workloadFingerprint"),
                requiredLong(node, "measuredElapsedMilliseconds"),
                requiredLong(node, "committedSuccesses"),
                requiredDouble(node, "successfulTransactionsPerSecond"),
                requiredBoolean(node, "balanceReconciled"),
                requiredDecimal(node, "expectedSystemBalance"),
                requiredDecimal(node, "actualSystemBalance"),
                requiredInt(node, "accountBalanceMismatchCount"),
                requiredInt(node, "negativeBalanceCount"),
                requiredMetricDouble(latency, "averageMilliseconds"),
                requiredMetricDouble(latency, "p50Milliseconds"),
                requiredMetricDouble(latency, "p95Milliseconds"),
                requiredMetricDouble(latency, "p99Milliseconds"),
                optionalInt(pool, "maximumThreadsAwaitingConnection"),
                countersAvailable ? optionalLong(counters, "Innodb_row_lock_waits") : null,
                countersAvailable ? optionalLong(counters, "Innodb_row_lock_time") : null,
                requiredInt(node, "hikariMaximumPoolSize"));
    }

    private BenchmarkDashboardResponse createDashboard(List<RunEvidence> runs) {
        Map<ComparisonKey, List<RunEvidence>> comparableRuns = new HashMap<>();
        for (RunEvidence run : runs) {
            if (isComparable(run)) {
                ComparisonKey key = new ComparisonKey(run.operationCount(), run.workloadFingerprint());
                comparableRuns.computeIfAbsent(key, ignored -> new ArrayList<>()).add(run);
            }
        }
        List<RunEvidence> selected = comparableRuns.values().stream()
                .max(Comparator
                        .comparingLong((List<RunEvidence> group) -> group.get(0).operationCount())
                        .thenComparingInt(this::distinctWorkerCount)
                        .thenComparingInt(List::size)
                        .thenComparing(group -> group.get(0).workloadFingerprint()))
                .orElseThrow(BenchmarkEvidenceUnavailableException::new);

        selected.sort(Comparator.comparingInt(RunEvidence::workerCount)
                .thenComparing(RunEvidence::startedAt)
                .thenComparing(RunEvidence::runId));
        RunEvidence baseline = selected.stream()
                .filter(run -> run.workerCount() == 1)
                .min(Comparator.comparing(RunEvidence::startedAt))
                .orElse(null);
        double baselineTps = baseline == null ? 0 : baseline.successfulTransactionsPerSecond();

        List<BenchmarkRunResponse> responseRuns = selected.stream()
                .map(run -> toResponse(run, baselineTps))
                .toList();
        long measuredOperations = selected.stream().mapToLong(RunEvidence::operationCount).sum();
        long successfulTransactions = selected.stream().mapToLong(RunEvidence::committedSuccesses).sum();
        long mismatches = selected.stream().mapToLong(RunEvidence::accountBalanceMismatchCount).sum();
        int hikariMaximum = selected.stream()
                .mapToInt(RunEvidence::hikariMaximumPoolSize)
                .max()
                .orElse(0);

        return new BenchmarkDashboardResponse(
                EVIDENCE_SOURCE,
                "Only PASSED, balance-reconciled runs with matching operation counts "
                        + "and workload fingerprints are compared. Warm-up operations are excluded.",
                measuredOperations,
                successfulTransactions,
                measuredOperations == 0 ? 0 : successfulTransactions * 100.0 / measuredOperations,
                mismatches,
                hikariMaximum,
                responseRuns);
    }

    private boolean isComparable(RunEvidence run) {
        return "PASSED".equals(run.status())
                && run.operationCount() > 0
                && run.workerCount() > 0
                && run.measuredElapsedMilliseconds() > 0
                && run.successfulTransactionsPerSecond() > 0
                && !run.workloadFingerprint().isBlank()
                && run.balanceReconciled()
                && run.committedSuccesses() == run.operationCount()
                && run.accountBalanceMismatchCount() == 0
                && run.negativeBalanceCount() == 0
                && run.expectedSystemBalance().compareTo(run.actualSystemBalance()) == 0;
    }

    private int distinctWorkerCount(List<RunEvidence> runs) {
        return (int) runs.stream().map(RunEvidence::workerCount).distinct().count();
    }

    private BenchmarkRunResponse toResponse(RunEvidence run, double baselineTps) {
        Double speedup = baselineTps == 0
                ? null
                : run.successfulTransactionsPerSecond() / baselineTps;
        Double parallelEfficiency = speedup == null
                ? null
                : speedup / run.workerCount() * 100.0;
        return new BenchmarkRunResponse(
                run.runId(),
                run.startedAt(),
                run.workerCount(),
                run.operationCount(),
                run.committedSuccesses(),
                run.measuredElapsedMilliseconds(),
                run.successfulTransactionsPerSecond(),
                speedup,
                parallelEfficiency,
                run.averageLatencyMilliseconds(),
                run.p50LatencyMilliseconds(),
                run.p95LatencyMilliseconds(),
                run.p99LatencyMilliseconds(),
                run.peakThreadsAwaitingConnection(),
                run.additionalRowLockWaits(),
                run.additionalRowLockWaitTimeMilliseconds(),
                run.hikariMaximumPoolSize(),
                run.accountBalanceMismatchCount(),
                run.negativeBalanceCount());
    }

    private JsonNode requiredObject(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isObject()) {
            throw new IllegalArgumentException("Missing benchmark object field");
        }
        return value;
    }

    private String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual()) {
            throw new IllegalArgumentException("Missing benchmark text field");
        }
        return value.textValue();
    }

    private Instant requiredInstant(JsonNode node, String field) {
        try {
            return Instant.parse(requiredText(node, field));
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Invalid benchmark timestamp", exception);
        }
    }

    private int requiredInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.canConvertToInt()) {
            throw new IllegalArgumentException("Missing benchmark integer field");
        }
        return value.intValue();
    }

    private long requiredLong(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.canConvertToLong()) {
            throw new IllegalArgumentException("Missing benchmark long field");
        }
        return value.longValue();
    }

    private double requiredDouble(JsonNode node, String field) {
        JsonNode value = node.get(field);
        double number = value == null ? Double.NaN : value.doubleValue();
        if (value == null || !value.isNumber() || !Double.isFinite(number)) {
            throw new IllegalArgumentException("Missing benchmark numeric field");
        }
        return number;
    }

    private BigDecimal requiredDecimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isNumber()) {
            throw new IllegalArgumentException("Missing benchmark decimal field");
        }
        return value.decimalValue();
    }

    private boolean requiredBoolean(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isBoolean()) {
            throw new IllegalArgumentException("Missing benchmark boolean field");
        }
        return value.booleanValue();
    }

    private Double requiredMetricDouble(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isNumber() || !Double.isFinite(value.doubleValue())) {
            throw new IllegalArgumentException("Missing benchmark latency field");
        }
        return value.doubleValue();
    }

    private Integer optionalInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || !value.canConvertToInt() ? null : value.intValue();
    }

    private Long optionalLong(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || !value.canConvertToLong() ? null : value.longValue();
    }

    private record ComparisonKey(long operationCount, String workloadFingerprint) {
    }

    private record RunEvidence(
            String runId,
            String status,
            Instant startedAt,
            int workerCount,
            long operationCount,
            String workloadFingerprint,
            long measuredElapsedMilliseconds,
            long committedSuccesses,
            double successfulTransactionsPerSecond,
            boolean balanceReconciled,
            BigDecimal expectedSystemBalance,
            BigDecimal actualSystemBalance,
            int accountBalanceMismatchCount,
            int negativeBalanceCount,
            Double averageLatencyMilliseconds,
            Double p50LatencyMilliseconds,
            Double p95LatencyMilliseconds,
            Double p99LatencyMilliseconds,
            Integer peakThreadsAwaitingConnection,
            Long additionalRowLockWaits,
            Long additionalRowLockWaitTimeMilliseconds,
            int hikariMaximumPoolSize) {
    }
}
