package com.banking.performance;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record LatencyStatistics(
        long sampleCount,
        double averageMilliseconds,
        double minimumMilliseconds,
        double maximumMilliseconds,
        double p50Milliseconds,
        double p95Milliseconds,
        double p99Milliseconds) {

    public static LatencyStatistics fromNanoseconds(List<Long> samples) {
        if (samples == null || samples.isEmpty()) {
            throw new IllegalArgumentException("At least one latency sample is required");
        }
        List<Long> sorted = new ArrayList<>(samples);
        if (sorted.stream().anyMatch(sample -> sample == null || sample < 0)) {
            throw new IllegalArgumentException("Latency samples must be nonnegative");
        }
        Collections.sort(sorted);
        double averageNanos = sorted.stream().mapToLong(Long::longValue)
                .average().orElseThrow();
        return new LatencyStatistics(
                sorted.size(),
                toMilliseconds(averageNanos),
                toMilliseconds(sorted.get(0)),
                toMilliseconds(sorted.get(sorted.size() - 1)),
                toMilliseconds(percentile(sorted, 0.50)),
                toMilliseconds(percentile(sorted, 0.95)),
                toMilliseconds(percentile(sorted, 0.99)));
    }

    public static double operationsPerSecond(long operationCount, long elapsedNanos) {
        if (operationCount < 0 || elapsedNanos <= 0) {
            throw new IllegalArgumentException("Operation count and elapsed time are invalid");
        }
        return operationCount / (elapsedNanos / 1_000_000_000.0);
    }

    private static long percentile(List<Long> sorted, double percentile) {
        int rank = (int) Math.ceil(percentile * sorted.size());
        return sorted.get(Math.max(0, rank - 1));
    }

    private static double toMilliseconds(double nanoseconds) {
        return nanoseconds / 1_000_000.0;
    }
}
