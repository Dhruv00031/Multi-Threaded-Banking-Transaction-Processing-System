package com.banking.service;

import com.banking.enums.TransactionAttemptOutcome;
import com.banking.model.TransactionAttempt;
import com.banking.repository.TransactionAttemptRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TransactionAttemptRecorderTest {

    @Test
    void recordsSanitizedSuccessfulAttempt() {
        TransactionAttemptRepository repository = mock(TransactionAttemptRepository.class);
        TransactionAttemptRecorder recorder = new TransactionAttemptRecorder(repository);

        recorder.record(
                "ATT-1",
                "TXN-1",
                "DEPOSIT",
                null,
                "ACC-1",
                TransactionAttemptOutcome.SUCCESS,
                "NONE",
                "Transaction completed",
                "banking-worker-1",
                12L);

        verify(repository).save(any(TransactionAttempt.class));
    }

    @Test
    void persistenceFailureIsLoggedAndDoesNotEscapeToCaller() {
        TransactionAttemptRepository repository = mock(TransactionAttemptRepository.class);
        doThrow(new IllegalStateException("database unavailable"))
                .when(repository).save(any(TransactionAttempt.class));
        TransactionAttemptRecorder recorder = new TransactionAttemptRecorder(repository);

        assertDoesNotThrow(() -> recorder.record(
                "ATT-2",
                "TXN-2",
                "WITHDRAWAL",
                "ACC-1",
                null,
                TransactionAttemptOutcome.REJECTED,
                "InsufficientBalanceException",
                "Account has insufficient funds",
                "banking-worker-2",
                5L));
    }
}
