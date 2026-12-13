package com.banking.performance;

public record BenchmarkOutcomeCounts(
        long successful,
        long businessRejected,
        long duplicate,
        long executorRejected,
        long unexpectedFailures,
        long uncertain) {

    public long total() {
        return successful + businessRejected + duplicate + executorRejected
                + unexpectedFailures + uncertain;
    }
}
