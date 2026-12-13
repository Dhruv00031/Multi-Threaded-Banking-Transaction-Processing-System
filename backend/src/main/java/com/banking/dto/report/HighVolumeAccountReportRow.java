package com.banking.dto.report;

import java.math.BigDecimal;

public record HighVolumeAccountReportRow(
        String accountId,
        String customerId,
        String customerName,
        long successfulTransactionCount,
        BigDecimal totalSuccessfulTransactionAmount) {
}
