package com.banking.dto.report;

import java.math.BigDecimal;

public record TopAccountReportRow(
        String accountId,
        String customerId,
        String customerName,
        long successfulTransactionCount,
        BigDecimal totalSuccessfulTransactionAmount) {
}
