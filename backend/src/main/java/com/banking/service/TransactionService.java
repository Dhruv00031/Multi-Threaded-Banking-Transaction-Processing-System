package com.banking.service;

import com.banking.dto.DepositRequest;
import com.banking.dto.TransactionResponse;
import com.banking.dto.TransferRequest;
import com.banking.dto.WithdrawalRequest;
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
    private final TransactionRepository transactionRepository;

    public TransactionService(
            TransactionExecutor transactionExecutor,
            TransactionProcessor transactionProcessor,
            TransactionFailureRecorder failureRecorder,
            TransactionRepository transactionRepository) {
        this.transactionExecutor = transactionExecutor;
        this.transactionProcessor = transactionProcessor;
        this.failureRecorder = failureRecorder;
        this.transactionRepository = transactionRepository;
    }

    public TransactionResponse deposit(DepositRequest request) {
        return process(new TransactionCommand(
                request.transactionId(),
                TransactionType.DEPOSIT,
                request.amount(),
                null,
                request.accountId(),
                request.description()));
    }

    public TransactionResponse withdraw(WithdrawalRequest request) {
        return process(new TransactionCommand(
                request.transactionId(),
                TransactionType.WITHDRAWAL,
                request.amount(),
                request.accountId(),
                null,
                request.description()));
    }

    public TransactionResponse transfer(TransferRequest request) {
        return process(new TransactionCommand(
                request.transactionId(),
                TransactionType.TRANSFER,
                request.amount(),
                request.sourceAccountId(),
                request.destinationAccountId(),
                request.description()));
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
                throw result.rejection();
            }
            return result.response();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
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
                throw error;
            }
            throw new IllegalStateException("Transaction processing failed", cause);
        } catch (CancellationException exception) {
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
                "transactionId={} sourceAccountId={} destinationAccountId={} threadName={} "
                        + "operation={} result=STARTED durationMs=0 errorCategory=NONE",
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
            logTransaction(
                    "WARN",
                    command,
                    "DUPLICATE",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    null);
            throw exception;
        } catch (AccountNotFoundException | InvalidTransactionException exception) {
            failureRecorder.record(command, exception);
            logTransaction(
                    "WARN",
                    command,
                    "REJECTED",
                    elapsedMilliseconds(startTime),
                    exception.getClass().getSimpleName(),
                    null);
            throw exception;
        } catch (RuntimeException exception) {
            failureRecorder.recordFailed(command, exception);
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
        String message = "transactionId={} sourceAccountId={} destinationAccountId={} "
                + "threadName={} operation={} result={} durationMs={} errorCategory={}";
        Object[] fields = {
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
}
