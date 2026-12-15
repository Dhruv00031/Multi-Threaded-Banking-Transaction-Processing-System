package com.banking.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerAccountResponse(
        String accountId,
        String accountType,
        BigDecimal balance,
        String status,
        LocalDateTime createdAt) {
}
