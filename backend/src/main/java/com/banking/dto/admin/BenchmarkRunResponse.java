package com.banking.dto.admin;

import java.time.Instant;

public record BenchmarkRunResponse(
        String runId,
        Instant startedAt,
        int workerCount,
        long operationCount,
        long successfulTransactions,
        long measuredElapsedMilliseconds,
        double successfulTransactionsPerSecond,
        Double speedup,
        Double parallelEfficiencyPercent,
        double averageLatencyMilliseconds,
        double p50LatencyMilliseconds,
        double p95LatencyMilliseconds,
        double p99LatencyMilliseconds,
        Integer peakThreadsAwaitingConnection,
        Long additionalRowLockWaits,
        Long additionalRowLockWaitTimeMilliseconds,
        int hikariMaximumPoolSize,
        int accountBalanceMismatchCount,
        int negativeBalanceCount) {
}
