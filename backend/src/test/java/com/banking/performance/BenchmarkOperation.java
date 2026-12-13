package com.banking.performance;

import com.banking.enums.TransactionType;

import java.math.BigDecimal;

public record BenchmarkOperation(
        int sequence,
        TransactionType type,
        BigDecimal amount,
        Integer sourceAccountIndex,
        Integer destinationAccountIndex) {

    public BenchmarkOperation {
        if (sequence < 0 || type == null || amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Benchmark operation fields are invalid");
        }
        if (type == TransactionType.DEPOSIT
                && (sourceAccountIndex != null || destinationAccountIndex == null)) {
            throw new IllegalArgumentException("Deposit requires only a destination account");
        }
        if (type == TransactionType.WITHDRAWAL
                && (sourceAccountIndex == null || destinationAccountIndex != null)) {
            throw new IllegalArgumentException("Withdrawal requires only a source account");
        }
        if (type == TransactionType.TRANSFER
                && (sourceAccountIndex == null
                || destinationAccountIndex == null
                || sourceAccountIndex.equals(destinationAccountIndex))) {
            throw new IllegalArgumentException("Transfer requires two different accounts");
        }
        if (sourceAccountIndex != null
                && (sourceAccountIndex < 0
                || sourceAccountIndex >= BenchmarkWorkloadGenerator.ACCOUNT_COUNT)) {
            throw new IllegalArgumentException("Source account index is outside the fixture");
        }
        if (destinationAccountIndex != null
                && (destinationAccountIndex < 0
                || destinationAccountIndex >= BenchmarkWorkloadGenerator.ACCOUNT_COUNT)) {
            throw new IllegalArgumentException("Destination account index is outside the fixture");
        }
    }
}
