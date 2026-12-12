package com.banking.model;

import com.banking.enums.TransactionAttemptOutcome;

import java.time.LocalDateTime;

public record TransactionAttempt(
        String attemptId,
        String transactionId,
        String operation,
        String sourceAccountId,
        String destinationAccountId,
        TransactionAttemptOutcome outcome,
        String errorCategory,
        String failureReason,
        String threadName,
        Long durationMs,
        LocalDateTime createdAt) {
}
