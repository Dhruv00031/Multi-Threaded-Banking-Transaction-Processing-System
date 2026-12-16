package com.banking.dto.admin;

import java.util.List;

public record BenchmarkDashboardResponse(
        String evidenceSource,
        String comparisonBasis,
        long totalMeasuredOperations,
        long successfulTransactions,
        double successRatePercent,
        long accountBalanceMismatchCount,
        int hikariMaximumPoolSize,
        List<BenchmarkRunResponse> runs) {
}
