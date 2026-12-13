package com.banking.performance;

import java.util.Map;

public record DatabaseCounterSnapshot(
        boolean available,
        String unavailableReason,
        Map<String, Long> counters) {

    public DatabaseCounterSnapshot {
        counters = Map.copyOf(counters);
    }
}
