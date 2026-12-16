package com.banking.dto.admin;

import java.time.LocalDateTime;

public record AdminAuditRecordResponse(
        long auditId,
        String transactionId,
        String eventType,
        String threadName,
        Long durationMs,
        LocalDateTime eventTimestamp) {
}
