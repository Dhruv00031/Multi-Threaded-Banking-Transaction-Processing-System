package com.banking.service;

import com.banking.enums.TransactionType;

import java.math.BigDecimal;

record TransactionCommand(
        String transactionId,
        TransactionType transactionType,
        BigDecimal amount,
        String sourceAccountId,
        String destinationAccountId,
        String description,
        String attemptId) {

    TransactionCommand(
            String transactionId,
            TransactionType transactionType,
            BigDecimal amount,
            String sourceAccountId,
            String destinationAccountId,
            String description) {
        this(transactionId, transactionType, amount, sourceAccountId,
                destinationAccountId, description, null);
    }
}
