package com.banking.performance;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

public final class BenchmarkOutcomeAccumulator {

    private final Map<BenchmarkOutcome, LongAdder> counts =
            new EnumMap<>(BenchmarkOutcome.class);

    public BenchmarkOutcomeAccumulator() {
        for (BenchmarkOutcome outcome : BenchmarkOutcome.values()) {
            counts.put(outcome, new LongAdder());
        }
    }

    public void record(BenchmarkOutcome outcome) {
        counts.get(outcome).increment();
    }

    public BenchmarkOutcomeCounts snapshot() {
        return new BenchmarkOutcomeCounts(
                count(BenchmarkOutcome.SUCCESS),
                count(BenchmarkOutcome.BUSINESS_REJECTED),
                count(BenchmarkOutcome.DUPLICATE),
                count(BenchmarkOutcome.EXECUTOR_REJECTED),
                count(BenchmarkOutcome.UNEXPECTED_FAILURE),
                count(BenchmarkOutcome.UNCERTAIN));
    }

    private long count(BenchmarkOutcome outcome) {
        return counts.get(outcome).sum();
    }
}
