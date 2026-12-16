package com.banking.service;

import com.banking.enums.TransactionAttemptOutcome;
import com.banking.exception.InvalidReportParameterException;
import com.banking.model.TransactionAttempt;
import com.banking.repository.AdminAuditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdminAuditServiceTest {

    private AdminAuditRepository repository;
    private AdminAuditService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminAuditRepository.class);
        service = new AdminAuditService(repository);
    }

    @Test
    void pagesAttemptsAndOnlyReturnsGeneralizedSafeFailureInformation() {
        TransactionAttempt attempt = new TransactionAttempt(
                "ATT-1",
                "TXN-1",
                "TRANSFER",
                "ACC-1",
                "ACC-2",
                TransactionAttemptOutcome.REQUEST_REJECTED,
                "InvalidRequestException",
                "Sensitive database diagnostic",
                "banking-worker-1",
                14L,
                LocalDateTime.of(2026, 12, 14, 12, 0));
        when(repository.countAttempts("TXN-1", "TRANSFER", TransactionAttemptOutcome.REQUEST_REJECTED))
                .thenReturn(1L);
        when(repository.findAttempts(
                "TXN-1", "TRANSFER", TransactionAttemptOutcome.REQUEST_REJECTED, 10, 10))
                .thenReturn(List.of(attempt));

        var page = service.getAttempts(
                "TXN-1", "transfer", TransactionAttemptOutcome.REQUEST_REJECTED, 1, 10);

        assertEquals(1, page.totalElements());
        assertEquals(1, page.content().size());
        assertEquals("The request was rejected before processing.",
                page.content().get(0).safeFailureReason());
        assertEquals("OTHER", page.content().get(0).errorCategory());
        verify(repository).findAttempts(
                "TXN-1", "TRANSFER", TransactionAttemptOutcome.REQUEST_REJECTED, 10, 10);
    }

    @Test
    void rejectsUnboundedPageSizesAndUnsupportedOperationsBeforeQuerying() {
        assertThrows(InvalidReportParameterException.class,
                () -> service.getAuditRecords(null, null, 0, 101));
        assertThrows(InvalidReportParameterException.class,
                () -> service.getAttempts(null, "ALL", null, 0, 20));
        assertThrows(InvalidReportParameterException.class,
                () -> service.getAttempts(" ", null, null, 0, 20));
        verifyNoInteractions(repository);
    }
}
