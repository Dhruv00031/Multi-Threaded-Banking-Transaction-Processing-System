package com.banking.performance;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BenchmarkMetricsTest {

    @Test
    void aggregatesEachClientOutcomeOnce() {
        BenchmarkOutcomeAccumulator accumulator = new BenchmarkOutcomeAccumulator();
        accumulator.record(BenchmarkOutcome.SUCCESS);
        accumulator.record(BenchmarkOutcome.SUCCESS);
        accumulator.record(BenchmarkOutcome.BUSINESS_REJECTED);
        accumulator.record(BenchmarkOutcome.DUPLICATE);
        accumulator.record(BenchmarkOutcome.EXECUTOR_REJECTED);
        accumulator.record(BenchmarkOutcome.UNEXPECTED_FAILURE);
        accumulator.record(BenchmarkOutcome.UNCERTAIN);

        BenchmarkOutcomeCounts counts = accumulator.snapshot();
        assertEquals(7, counts.total());
        assertEquals(2, counts.successful());
        assertEquals(1, counts.businessRejected());
        assertEquals(1, counts.duplicate());
        assertEquals(1, counts.executorRejected());
        assertEquals(1, counts.unexpectedFailures());
        assertEquals(1, counts.uncertain());
    }

    @Test
    void calculatesNearestRankLatencyPercentilesAndRates() {
        LatencyStatistics summary = LatencyStatistics.fromNanoseconds(
                List.of(1_000_000L, 2_000_000L, 3_000_000L, 4_000_000L));

        assertEquals(4, summary.sampleCount());
        assertEquals(2.5, summary.averageMilliseconds());
        assertEquals(1.0, summary.minimumMilliseconds());
        assertEquals(4.0, summary.maximumMilliseconds());
        assertEquals(2.0, summary.p50Milliseconds());
        assertEquals(4.0, summary.p95Milliseconds());
        assertEquals(4.0, summary.p99Milliseconds());
        assertEquals(20.0, LatencyStatistics.operationsPerSecond(100, 5_000_000_000L));
    }

    @Test
    void rejectsInvalidLatencyAndRateInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> LatencyStatistics.fromNanoseconds(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> LatencyStatistics.fromNanoseconds(List.of(-1L)));
        assertThrows(IllegalArgumentException.class,
                () -> LatencyStatistics.operationsPerSecond(1, 0));
    }

    @Test
    void guardsAgainstAnyDatabaseOtherThanTheDedicatedTestDatabase() {
        BenchmarkDatabaseGuard.requireDedicatedTestDatabaseUrl(
                "jdbc:mysql://localhost:3306/banking_test_db?useSSL=false");
        BenchmarkDatabaseGuard.requireDedicatedTestDatabase(
                "jdbc:mysql://localhost:3306/banking_test_db?useSSL=false",
                "banking_test_db");

        assertThrows(IllegalStateException.class, () ->
                BenchmarkDatabaseGuard.requireDedicatedTestDatabaseUrl(
                        "jdbc:mysql://localhost:3306/banking_db"));
        assertThrows(IllegalStateException.class, () ->
                BenchmarkDatabaseGuard.requireDedicatedTestDatabase(
                        "jdbc:mysql://localhost:3306/banking_db",
                        "banking_db"));
        assertThrows(IllegalStateException.class, () ->
                BenchmarkDatabaseGuard.requireDedicatedTestDatabase(
                        "jdbc:mysql://localhost:3306/banking_test_db",
                        "banking_db"));
    }
}
