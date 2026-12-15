package com.banking.service;

import com.banking.dto.DepositRequest;
import com.banking.dto.TransactionResponse;
import com.banking.dto.TransferRequest;
import com.banking.dto.WithdrawalRequest;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.enums.TransactionType;
import com.banking.exception.AccountNotFoundException;
import com.banking.exception.DuplicateTransactionException;
import com.banking.exception.InvalidTransactionException;
import com.banking.exception.TransactionNotFoundException;
import com.banking.exception.TransactionProcessingUnavailableException;
import com.banking.model.Transaction;
import com.banking.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;

@Service
public class TransactionService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TransactionService.class);

    private final TransactionExecutor transactionExecutor;
    private final TransactionProcessor transactionProcessor;
    private final TransactionFailureRecorder failureRecorder;
    private final TransactionAttemptRecorder attemptRecorder;
    private final TransactionRepository transactionRepository;

    public TransactionService(
            TransactionExecutor transactionExecutor,
            TransactionProcessor transactionProcessor,
            TransactionFailureRecorder failureRecorder,
            TransactionRepository transactionRepository,
            TransactionAttemptRecorder attemptRecorder) {
        this.transactionExecutor = transactionExecutor;
        this.transactionProcessor = transactionProcessor;
        this.failureRecorder = failureRecorder;
        this.transactionRepository = transactionRepository;
        this.attemptRecorder = attemptRecorder;
    }

    public TransactionResponse deposit(DepositRequest request) {
        return process(new TransactionCommand(
                request.transactionId(),
                TransactionType.DEPOSIT,
                request.amount(),
                null,
                request.accountId(),
                request.description(),
                newAttemptId()));
    }

    public TransactionResponse withdraw(WithdrawalRequest request) {
        return process(new TransactionCommand(
                request.transactionId(),
                TransactionType.WITHDRAWAL,
                request.amount(),
                request.accountId(),
                null,
                request.description(),
                newAttemptId()));
    }

    public TransactionResponse transfer(TransferRequest request) {
        return process(new TransactionCommand(
                request.transactionId(),
                TransactionType.TRANSFER,
                request.amount(),
                request.sourceAccountId(),
                request.destinationAccountId(),
                request.description(),
                newAttemptId()));
    }

    public TransactionResponse transferForCustomer(TransferRequest request, String ownerCustomerId) {
        return process(new TransactionCommand(
                request.transactionId(),
                TransactionType.TRANSFER,
                request.amount(),
                request.sourceAccountId(),
                request.destinationAccountId(),
                request.description(),
                newAttemptId(),
                ownerCustomerId));
    }

    public Transaction getTransaction(String transactionId) {
        return transactionRepository.findById(transactionId)
                .orElseThrow(() -> new TransactionNotFoundException(transactionId));
    }

    public TransactionExecutorStats getExecutorStats() {
        return transactionExecutor.getStats();
    }

    private TransactionResponse process(TransactionCommand command) {
        long startTime = System.nanoTime();
        Future<ProcessingResult> future;
        try {
            future = transactionExecutor.submit(() -> processOnWorker(command));
        } catch (RejectedExecutionException exception) {
            recordAttempt(
                    command,
                    TransactionAttemptOutcome.REQUEST_REJECTED,
                    exception.getClass().getSimpleName(),
                    "Transaction executor rejected the request",
                    Thread.currentThread().getName(),
                    elapsedMilliseconds(startTime));
            logTransaction(
                    "WARN",
                    command,
                    "NOT_ACCEPTED",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    null);
            throw TransactionProcessingUnavailableException.executorUnavailable();
        }

        try {
            ProcessingResult result = future.get();
            if (result.rejection() != null) {
                recordAttempt(
                        command,
                        TransactionAttemptOutcome.REJECTED,
                        result.rejection().getClass().getSimpleName(),
                        result.rejection().getMessage(),
                        result.workerThreadName(),
                        result.durationMs());
                throw result.rejection();
            }
            recordAttempt(
                    command,
                    TransactionAttemptOutcome.SUCCESS,
                    "NONE",
                    "Transaction completed",
                    result.workerThreadName(),
                    result.durationMs());
            return result.response();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            recordAttempt(
                    command,
                    TransactionAttemptOutcome.UNCERTAIN,
                    exception.getClass().getSimpleName(),
                    "The transaction outcome is unknown; check the transaction ID",
                    Thread.currentThread().getName(),
                    elapsedMilliseconds(startTime));
            logTransaction(
                    "WARN",
                    command,
                    "OUTCOME_UNKNOWN",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    null);
            throw TransactionProcessingUnavailableException.outcomeUnknown(command.transactionId());
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                recordAttempt(
                        command,
                        TransactionAttemptOutcome.FAILED,
                        error.getClass().getSimpleName(),
                        "Unexpected processor error",
                        Thread.currentThread().getName(),
                        elapsedMilliseconds(startTime));
                throw error;
            }
            throw new IllegalStateException("Transaction processing failed", cause);
        } catch (CancellationException exception) {
            recordAttempt(
                    command,
                    TransactionAttemptOutcome.UNCERTAIN,
                    exception.getClass().getSimpleName(),
                    "The transaction outcome is unknown",
                    Thread.currentThread().getName(),
                    elapsedMilliseconds(startTime));
            logTransaction(
                    "WARN",
                    command,
                    "NOT_COMPLETED",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    null);
            throw TransactionProcessingUnavailableException.executorUnavailable();
        }
    }

    private ProcessingResult processOnWorker(TransactionCommand command) {
        long startTime = System.nanoTime();
        LOGGER.debug(
                "attemptId={} transactionId={} sourceAccountId={} destinationAccountId={} threadName={} "
                        + "operation={} result=STARTED durationMs=0 errorCategory=NONE",
                logValue(command.attemptId()),
                logValue(command.transactionId()),
                logValue(command.sourceAccountId()),
                logValue(command.destinationAccountId()),
                logValue(Thread.currentThread().getName()),
                command.transactionType());
        try {
            ProcessingResult result = transactionProcessor.process(command);
            if (result.rejection() != null) {
                logTransaction(
                        "WARN",
                        command,
                        "REJECTED",
                        elapsedMilliseconds(startTime),
                        result.rejection().getClass().getSimpleName(),
                        null);
            } else {
                logTransaction(
                        "INFO",
                        command,
                        "SUCCESS",
                        elapsedMilliseconds(startTime),
                        "NONE",
                        null);
            }
            return result;
        } catch (DuplicateTransactionException exception) {
            recordAttempt(
                    command,
                    TransactionAttemptOutcome.DUPLICATE,
                    exception.getClass().getSimpleName(),
                    exception.getMessage(),
                    Thread.currentThread().getName(),
                    elapsedMilliseconds(startTime));
            logTransaction(
                    "WARN",
                    command,
                    "DUPLICATE",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    null);
            throw exception;
        } catch (AccountNotFoundException | InvalidTransactionException exception) {
            try {
                failureRecorder.record(command, exception);
            } catch (RuntimeException recordFailure) {
                LOGGER.error(
                        "attemptId={} transactionId={} operation={} result=TRACEABILITY_LIMITATION "
                                + "threadName={} errorCategory=FAILURE_RECORD_PERSISTENCE_FAILURE",
                        logValue(command.attemptId()),
                        logValue(command.transactionId()),
                        command.transactionType(),
                        logValue(Thread.currentThread().getName()),
                        recordFailure);
            }
            recordAttempt(
                    command,
                    TransactionAttemptOutcome.REQUEST_REJECTED,
                    exception.getClass().getSimpleName(),
                    exception.getMessage(),
                    Thread.currentThread().getName(),
                    elapsedMilliseconds(startTime));
            logTransaction(
                    "WARN",
                    command,
                    "REJECTED",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    null);
            throw exception;
        } catch (RuntimeException exception) {
            try {
                failureRecorder.recordFailed(command, exception);
            } catch (RuntimeException recordFailure) {
                LOGGER.error(
                        "attemptId={} transactionId={} operation={} result=TRACEABILITY_LIMITATION "
                                + "threadName={} errorCategory=FAILURE_RECORD_PERSISTENCE_FAILURE",
                        logValue(command.attemptId()),
                        logValue(command.transactionId()),
                        command.transactionType(),
                        logValue(Thread.currentThread().getName()),
                        recordFailure);
            }
            recordAttempt(
                    command,
                    TransactionAttemptOutcome.FAILED,
                    exception.getClass().getSimpleName(),
                    "Unexpected processor failure",
                    Thread.currentThread().getName(),
                    elapsedMilliseconds(startTime));
            logTransaction(
                    "ERROR",
                    command,
                    "FAILED",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    exception);
            throw exception;
        }
    }

    private void logTransaction(
            String level,
            TransactionCommand command,
            String result,
            long durationMs,
            String errorCategory,
            Throwable failure) {
        String message = "attemptId={} transactionId={} sourceAccountId={} destinationAccountId={} "
                + "threadName={} operation={} result={} durationMs={} errorCategory={}";
        Object[] fields = {
                logValue(command.attemptId()),
                logValue(command.transactionId()),
                logValue(command.sourceAccountId()),
                logValue(command.destinationAccountId()),
                logValue(Thread.currentThread().getName()),
                command.transactionType(),
                result,
                durationMs,
                errorCategory
        };
        switch (level) {
            case "DEBUG" -> LOGGER.debug(message, fields);
            case "INFO" -> LOGGER.info(message, fields);
            case "WARN" -> LOGGER.warn(message, fields);
            case "ERROR" -> {
                if (failure == null) {
                    LOGGER.error(message, fields);
                } else {
                    Object[] errorFields = Arrays.copyOf(fields, fields.length + 1);
                    errorFields[fields.length] = failure;
                    LOGGER.error(message, errorFields);
                }
            }
            default -> throw new IllegalArgumentException("Unsupported transaction log level");
        }
    }

    private String logValue(String value) {
        if (value == null) {
            return "null";
        }
        return value.replace("\\", "\\\\")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }

    private long elapsedMilliseconds(long startTime) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime);
    }

    private String newAttemptId() {
        return "ATT-" + java.util.UUID.randomUUID();
    }

    private void recordAttempt(
            TransactionCommand command,
            TransactionAttemptOutcome outcome,
            String errorCategory,
            String failureReason,
            String threadName,
            Long durationMs) {
        attemptRecorder.record(
                command.attemptId(),
                command.transactionId(),
                command.transactionType().name(),
                command.sourceAccountId(),
                command.destinationAccountId(),
                outcome,
                errorCategory,
                failureReason,
                threadName,
                durationMs);
    }
}
