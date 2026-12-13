package com.banking.performance;

import java.util.List;

public record BenchmarkWorkload(
        long seed,
        List<BenchmarkOperation> operations,
        int depositCount,
        int withdrawalCount,
        int transferCount,
        String fingerprint) {

    public BenchmarkWorkload {
        operations = List.copyOf(operations);
    }
}
