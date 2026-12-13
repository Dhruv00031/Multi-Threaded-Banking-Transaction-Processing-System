package com.banking.performance;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record BalanceReconciliation(
        boolean passed,
        Map<String, BigDecimal> expectedBalances,
        Map<String, BigDecimal> actualBalances,
        BigDecimal expectedSystemBalance,
        BigDecimal actualSystemBalance,
        List<String> violations) {

    public BalanceReconciliation {
        expectedBalances = Map.copyOf(expectedBalances);
        actualBalances = Map.copyOf(actualBalances);
        violations = List.copyOf(violations);
    }
}
