package com.banking.dto;

import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerTransferResponse(
        String transactionId,
        TransactionType transactionType,
        TransactionStatus status,
        BigDecimal amount,
        LocalDateTime createdAt) {
}
