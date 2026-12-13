package com.banking.dto.report;

public record FailureReasonReportRow(
        String errorCategory,
        String failureReason,
        String transactionStatus,
        long failedTransactionCount) {
}
