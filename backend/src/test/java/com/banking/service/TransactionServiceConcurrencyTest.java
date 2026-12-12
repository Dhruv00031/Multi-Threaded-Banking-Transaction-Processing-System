package com.banking.service;

import com.banking.dto.DepositRequest;
import com.banking.dto.TransactionResponse;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.AccountNotFoundException;
import com.banking.exception.TransactionProcessingUnavailableException;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.repository.TransactionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionServiceConcurrencyTest {

    private TransactionExecutor executor;
    private TransactionProcessor transactionProcessor;
    private TransactionFailureRecorder failureRecorder;
    private TransactionAttemptRecorder attemptRecorder;
    private TransactionService transactionService;

    @BeforeEach
    void setUp() {
        executor = new TransactionExecutor(1, 2, 2);
        transactionProcessor = mock(TransactionProcessor.class);
        failureRecorder = mock(TransactionFailureRecorder.class);
        attemptRecorder = mock(TransactionAttemptRecorder.class);
        transactionService = new TransactionService(
                executor,
                transactionProcessor,
                failureRecorder,
                mock(TransactionRepository.class),
                attemptRecorder);
    }

    @AfterEach
    void shutDownExecutor() {
        executor.shutdown();
    }

    @Test
    void invokesProcessorOnWorkerAndReturnsItsResultSynchronously() {
        AtomicReference<String> processingThreadName = new AtomicReference<>();
        TransactionResponse response = new TransactionResponse(
                "TXN-1",
                TransactionType.DEPOSIT,
                TransactionStatus.SUCCESS,
                new BigDecimal("10.00"),
                null,
                "ACC-1",
                null,
                new BigDecimal("110.00"),
                LocalDateTime.now());
        when(transactionProcessor.process(any())).thenAnswer(invocation -> {
            processingThreadName.set(Thread.currentThread().getName());
            return new ProcessingResult(
                    response, null, Thread.currentThread().getName(), 1L);
        });

        TransactionResponse actual = transactionService.deposit(new DepositRequest(
                "TXN-1", "ACC-1", new BigDecimal("10.00"), null));

        assertSame(response, actual);
        assertTrue(processingThreadName.get().startsWith("banking-worker-"));
        verify(attemptRecorder).record(
                org.mockito.ArgumentMatchers.argThat(attemptId ->
                        attemptId != null && attemptId.startsWith("ATT-")),
                org.mockito.ArgumentMatchers.eq("TXN-1"),
                org.mockito.ArgumentMatchers.eq("DEPOSIT"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("ACC-1"),
                org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.SUCCESS),
                org.mockito.ArgumentMatchers.eq("NONE"),
                org.mockito.ArgumentMatchers.eq("Transaction completed"),
                org.mockito.ArgumentMatchers.startsWith("banking-worker-"),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void preservesBusinessRejectionReturnedByWorker() {
        InsufficientBalanceException failure = new InsufficientBalanceException("ACC-1");
        when(transactionProcessor.process(any())).thenReturn(
                new ProcessingResult(null, failure, "banking-worker-1", 3L));

        InsufficientBalanceException actual = org.junit.jupiter.api.Assertions.assertThrows(
                InsufficientBalanceException.class,
                () -> transactionService.deposit(new DepositRequest(
                        "TXN-2", "ACC-1", new BigDecimal("10.00"), null)));

        assertSame(failure, actual);
        verify(failureRecorder, never()).recordFailed(any(), any());
        verify(attemptRecorder).record(
                org.mockito.ArgumentMatchers.argThat(attemptId ->
                        attemptId != null && attemptId.startsWith("ATT-")),
                org.mockito.ArgumentMatchers.eq("TXN-2"),
                org.mockito.ArgumentMatchers.eq("DEPOSIT"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("ACC-1"),
                org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.REJECTED),
                org.mockito.ArgumentMatchers.eq("InsufficientBalanceException"),
                org.mockito.ArgumentMatchers.eq(failure.getMessage()),
                org.mockito.ArgumentMatchers.eq("banking-worker-1"),
                org.mockito.ArgumentMatchers.eq(3L));
    }

    @Test
    void unexpectedWorkerRuntimeFailureIsRecordedAndPreserved() {
        IllegalArgumentException failure = new IllegalArgumentException("unexpected processor failure");
        when(transactionProcessor.process(any())).thenThrow(failure);

        IllegalArgumentException actual = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.deposit(new DepositRequest(
                        "TXN-UNEXPECTED", "ACC-1", new BigDecimal("10.00"), null)));

        assertSame(failure, actual);
        verify(failureRecorder).recordFailed(any(), same(failure));
        verify(attemptRecorder).record(
                org.mockito.ArgumentMatchers.argThat(attemptId ->
                        attemptId != null && attemptId.startsWith("ATT-")),
                org.mockito.ArgumentMatchers.eq("TXN-UNEXPECTED"),
                org.mockito.ArgumentMatchers.eq("DEPOSIT"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("ACC-1"),
                org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.FAILED),
                org.mockito.ArgumentMatchers.eq("IllegalArgumentException"),
                org.mockito.ArgumentMatchers.eq("Unexpected processor failure"),
                org.mockito.ArgumentMatchers.startsWith("banking-worker-"),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void invalidAccountAttemptIsPreservedAndRecordedAsRequestRejected() {
        AccountNotFoundException failure =
                new AccountNotFoundException("ACC-MISSING");
        when(transactionProcessor.process(any())).thenThrow(failure);

        AccountNotFoundException actual =
                org.junit.jupiter.api.Assertions.assertThrows(
                        AccountNotFoundException.class,
                        () -> transactionService.deposit(new DepositRequest(
                                "TXN-MISSING",
                                "ACC-MISSING",
                                new BigDecimal("10.00"),
                                null)));

        assertSame(failure, actual);
        verify(attemptRecorder).record(
                org.mockito.ArgumentMatchers.argThat(attemptId ->
                        attemptId != null && attemptId.startsWith("ATT-")),
                org.mockito.ArgumentMatchers.eq("TXN-MISSING"),
                org.mockito.ArgumentMatchers.eq("DEPOSIT"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("ACC-MISSING"),
                org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.REQUEST_REJECTED),
                org.mockito.ArgumentMatchers.eq("AccountNotFoundException"),
                org.mockito.ArgumentMatchers.eq(failure.getMessage()),
                org.mockito.ArgumentMatchers.startsWith("banking-worker-"),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void interruptedWaitRestoresInterruptAndReportsUnknownOutcome() throws Exception {
        CountDownLatch processorStarted = new CountDownLatch(1);
        CountDownLatch releaseProcessor = new CountDownLatch(1);
        CountDownLatch callerFinished = new CountDownLatch(1);
        AtomicReference<Throwable> callerFailure = new AtomicReference<>();
        AtomicReference<Boolean> interruptRestored = new AtomicReference<>(false);
        when(transactionProcessor.process(any())).thenAnswer(invocation -> {
            processorStarted.countDown();
            releaseProcessor.await();
            return new ProcessingResult(null, null);
        });

        Thread caller = new Thread(() -> {
            Thread.currentThread().interrupt();
            try {
                transactionService.deposit(new DepositRequest(
                        "TXN-INTERRUPTED", "ACC-1", new BigDecimal("10.00"), null));
            } catch (TransactionProcessingUnavailableException failure) {
                callerFailure.set(failure);
                interruptRestored.set(Thread.currentThread().isInterrupted());
            } finally {
                Thread.interrupted();
                callerFinished.countDown();
            }
        });
        caller.start();

        try {
            assertTrue(callerFinished.await(2, TimeUnit.SECONDS));
            assertTrue(processorStarted.await(2, TimeUnit.SECONDS));
            assertTrue(callerFailure.get() instanceof TransactionProcessingUnavailableException);
            assertTrue(callerFailure.get().getMessage().contains("outcome may be unknown"));
            assertTrue(callerFailure.get().getMessage().contains("TXN-INTERRUPTED"));
            assertTrue(interruptRestored.get());
            verify(attemptRecorder).record(
                    org.mockito.ArgumentMatchers.argThat(attemptId ->
                            attemptId != null && attemptId.startsWith("ATT-")),
                    org.mockito.ArgumentMatchers.eq("TXN-INTERRUPTED"),
                    org.mockito.ArgumentMatchers.eq("DEPOSIT"),
                    org.mockito.ArgumentMatchers.isNull(),
                    org.mockito.ArgumentMatchers.eq("ACC-1"),
                    org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.UNCERTAIN),
                    org.mockito.ArgumentMatchers.eq("InterruptedException"),
                    org.mockito.ArgumentMatchers.anyString(),
                    org.mockito.ArgumentMatchers.anyString(),
                    org.mockito.ArgumentMatchers.any());
        } finally {
            releaseProcessor.countDown();
            caller.join(TimeUnit.SECONDS.toMillis(2));
        }
    }

    @Test
    void saturatedExecutorIsTranslatedToServiceUnavailable() throws Exception {
        CountDownLatch firstTaskStarted = new CountDownLatch(1);
        CountDownLatch releaseFirstTask = new CountDownLatch(1);
        Future<Void> running = executor.submit(() -> {
            firstTaskStarted.countDown();
            releaseFirstTask.await();
            return null;
        });
        assertTrue(firstTaskStarted.await(2, TimeUnit.SECONDS));
        Future<Void> queued = executor.submit(() -> null);
        Future<Void> secondQueued = executor.submit(() -> null);

        try {
            assertThrows(
                    TransactionProcessingUnavailableException.class,
                    () -> transactionService.deposit(new DepositRequest(
                            "TXN-REJECTED", "ACC-1", new BigDecimal("10.00"), null)));
            assertTrue(executor.getStats().rejectedTaskCount() == 1);
            verify(attemptRecorder).record(
                    org.mockito.ArgumentMatchers.argThat(attemptId ->
                            attemptId != null && attemptId.startsWith("ATT-")),
                    org.mockito.ArgumentMatchers.eq("TXN-REJECTED"),
                    org.mockito.ArgumentMatchers.eq("DEPOSIT"),
                    org.mockito.ArgumentMatchers.isNull(),
                    org.mockito.ArgumentMatchers.eq("ACC-1"),
                    org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.REQUEST_REJECTED),
                    org.mockito.ArgumentMatchers.eq("RejectedExecutionException"),
                    org.mockito.ArgumentMatchers.anyString(),
                    org.mockito.ArgumentMatchers.eq("main"),
                    org.mockito.ArgumentMatchers.anyLong());
        } finally {
            releaseFirstTask.countDown();
            running.get(2, TimeUnit.SECONDS);
            queued.get(2, TimeUnit.SECONDS);
            secondQueued.get(2, TimeUnit.SECONDS);
        }
    }
}
