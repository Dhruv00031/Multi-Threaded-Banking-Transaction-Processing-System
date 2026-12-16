package com.banking.dto.admin;

import com.banking.enums.TransactionAttemptOutcome;

import java.time.LocalDateTime;

public record AdminAttemptResponse(
        String attemptId,
        String transactionId,
        String operation,
        String sourceAccountId,
        String destinationAccountId,
        TransactionAttemptOutcome outcome,
        String errorCategory,
        String safeFailureReason,
        String threadName,
        Long durationMs,
        LocalDateTime createdAt) {
}
