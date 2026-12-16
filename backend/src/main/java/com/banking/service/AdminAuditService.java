package com.banking.service;

import com.banking.dto.admin.AdminAttemptResponse;
import com.banking.dto.admin.AdminAuditRecordResponse;
import com.banking.dto.report.PageResponse;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.exception.InvalidReportParameterException;
import com.banking.model.TransactionAttempt;
import com.banking.repository.AdminAuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class AdminAuditService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> OPERATIONS =
            Set.of("DEPOSIT", "WITHDRAWAL", "TRANSFER", "UNKNOWN");

    private final AdminAuditRepository repository;

    public AdminAuditService(AdminAuditRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAuditRecordResponse> getAuditRecords(
            String transactionId,
            String eventType,
            int page,
            int size) {
        validatePagingAndId(transactionId, page, size);
        String normalizedEvent = normalizeOptional(eventType, 40, "eventType");
        long total = repository.countAuditRecords(transactionId, normalizedEvent);
        List<AdminAuditRecordResponse> rows = repository.findAuditRecords(
                transactionId, normalizedEvent, size, (long) page * size);
        return page(rows, page, size, total);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAttemptResponse> getAttempts(
            String transactionId,
            String operation,
            TransactionAttemptOutcome outcome,
            int page,
            int size) {
        validatePagingAndId(transactionId, page, size);
        String normalizedOperation = normalizeOptional(operation, 20, "operation");
        if (normalizedOperation != null && !OPERATIONS.contains(normalizedOperation)) {
            throw new InvalidReportParameterException("operation is not supported");
        }
        long total = repository.countAttempts(transactionId, normalizedOperation, outcome);
        List<AdminAttemptResponse> rows = repository.findAttempts(
                        transactionId, normalizedOperation, outcome, size, (long) page * size)
                .stream()
                .map(this::safeAttempt)
                .toList();
        return page(rows, page, size, total);
    }

    private AdminAttemptResponse safeAttempt(TransactionAttempt attempt) {
        return new AdminAttemptResponse(
                attempt.attemptId(),
                attempt.transactionId(),
                attempt.operation(),
                attempt.sourceAccountId(),
                attempt.destinationAccountId(),
                attempt.outcome(),
                safeErrorCategory(attempt.errorCategory()),
                safeFailureReason(attempt.outcome()),
                attempt.threadName(),
                attempt.durationMs(),
                attempt.createdAt());
    }

    private String safeErrorCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        return switch (category) {
            case "AccountNotFoundException" -> "ACCOUNT_NOT_FOUND";
            case "DuplicateTransactionException" -> "DUPLICATE_TRANSACTION";
            case "InactiveAccountException" -> "INACTIVE_ACCOUNT";
            case "InsufficientBalanceException" -> "INSUFFICIENT_BALANCE";
            case "InvalidTransactionException" -> "INVALID_TRANSACTION";
            case "RejectedExecutionException" -> "EXECUTOR_REJECTION";
            case "TransactionProcessingUnavailableException" -> "PROCESSING_UNAVAILABLE";
            default -> "OTHER";
        };
    }

    private String safeFailureReason(TransactionAttemptOutcome outcome) {
        if (outcome == null) {
            return null;
        }
        return switch (outcome) {
            case SUCCESS -> null;
            case REJECTED -> "Business rules rejected this transaction.";
            case DUPLICATE -> "The transaction reference was already used.";
            case REQUEST_REJECTED -> "The request was rejected before processing.";
            case FAILED -> "Transaction processing failed. Refer to the transaction ID for support.";
            case UNCERTAIN -> "The outcome may be unknown; check the transaction reference before retrying.";
        };
    }

    private void validatePagingAndId(String transactionId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidReportParameterException(
                    "page must be nonnegative and size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (transactionId != null
                && (transactionId.isBlank() || transactionId.length() > 64)) {
            throw new InvalidReportParameterException(
                    "transactionId must contain between 1 and 64 characters");
        }
    }

    private String normalizeOptional(String value, int maxLength, String name) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new InvalidReportParameterException(name + " is invalid");
        }
        return normalized;
    }

    private <T> PageResponse<T> page(List<T> content, int page, int size, long total) {
        int totalPages = total == 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, (total + size - 1) / size);
        return new PageResponse<>(content, page, size, total, totalPages);
    }
}
