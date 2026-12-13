package com.banking.dto.report;

import com.banking.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyTransactionReportRow(
        LocalDate transactionDate,
        TransactionType transactionType,
        long successfulTransactionCount,
        BigDecimal totalSuccessfulTransactionAmount) {
}
