package com.banking.dto;

import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerTransactionResponse(
        String transactionId,
        TransactionType transactionType,
        BigDecimal amount,
        TransactionStatus status,
        String description,
        LocalDateTime createdAt) {
}
