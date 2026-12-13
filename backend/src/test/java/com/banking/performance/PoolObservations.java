package com.banking.performance;

public record PoolObservations(
        int maximumActiveConnections,
        int maximumTotalConnections,
        int maximumThreadsAwaitingConnection,
        long samples) {
}
