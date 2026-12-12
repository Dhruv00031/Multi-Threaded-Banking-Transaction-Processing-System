package com.banking.service;

import com.banking.enums.TransactionAttemptOutcome;
import com.banking.model.TransactionAttempt;
import com.banking.repository.TransactionAttemptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class TransactionAttemptRecorder {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(TransactionAttemptRecorder.class);

    private final TransactionAttemptRepository repository;

    public TransactionAttemptRecorder(TransactionAttemptRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            String attemptId,
            String transactionId,
            String operation,
            String sourceAccountId,
            String destinationAccountId,
            TransactionAttemptOutcome outcome,
            String errorCategory,
            String failureReason,
            String threadName,
            Long durationMs) {
        try {
            repository.save(new TransactionAttempt(
                    requireAttemptId(attemptId),
                    sanitizeIdentifier(transactionId, 64),
                    sanitizeOperation(operation),
                    sanitizeIdentifier(sourceAccountId, 36),
                    sanitizeIdentifier(destinationAccountId, 36),
                    outcome,
                    sanitizeText(errorCategory, 100),
                    sanitizeText(failureReason, 1000),
                    sanitizeText(threadName, 100),
                    durationMs == null || durationMs < 0 ? null : durationMs,
                    LocalDateTime.now()));
        } catch (RuntimeException exception) {
            LOGGER.error(
                    "attemptId={} transactionId={} operation={} outcome={} "
                            + "threadName={} errorCategory=ATTEMPT_PERSISTENCE_FAILURE "
                            + "result=TRACEABILITY_LIMITATION",
                    sanitizeIdentifier(attemptId, 64),
                    sanitizeIdentifier(transactionId, 64),
                    sanitizeOperation(operation),
                    outcome,
                    sanitizeText(threadName, 100),
                    exception);
        }
    }

    private String requireAttemptId(String value) {
        String attemptId = sanitizeIdentifier(value, 64);
        return attemptId == null ? "ATT-" + java.util.UUID.randomUUID() : attemptId;
    }

    private String sanitizeOperation(String operation) {
        if ("DEPOSIT".equals(operation)
                || "WITHDRAWAL".equals(operation)
                || "TRANSFER".equals(operation)) {
            return operation;
        }
        return "UNKNOWN";
    }

    private String sanitizeIdentifier(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String sanitized = sanitizeText(value, maxLength);
        return sanitized == null || sanitized.isBlank() ? null : sanitized;
    }

    private String sanitizeText(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String sanitized = value
                .replace("\r", " ")
                .replace("\n", " ")
                .replace("\t", " ")
                .trim();
        if (sanitized.length() > maxLength) {
            sanitized = sanitized.substring(0, maxLength);
        }
        return sanitized;
    }
}
