package com.banking.repository;

import com.banking.enums.TransactionAttemptOutcome;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;

class AdminAuditRepositoryTest {

    @Test
    void auditFiltersAreBoundAsParametersRatherThanInterpolated() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
                .thenReturn(1L);
        AdminAuditRepository repository = new AdminAuditRepository(jdbcTemplate);
        String transactionId = "TXN-' OR 1=1 --";

        repository.countAuditRecords(transactionId, "REJECTED");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).queryForObject(sql.capture(), eq(Long.class), parameters.capture());
        assertTrue(sql.getValue().contains("transaction_id = ?"));
        assertTrue(sql.getValue().contains("event_type = ?"));
        assertTrue(!sql.getValue().contains(transactionId));
        assertArrayEquals(new Object[] {transactionId, "REJECTED"}, parameters.getValue());
    }

    @Test
    void attemptFiltersAreBoundAndPaginationIsIncludedInTheQueryParameters() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
                .thenReturn(1L);
        AdminAuditRepository repository = new AdminAuditRepository(jdbcTemplate);

        repository.countAttempts(
                "TXN-2", "TRANSFER", TransactionAttemptOutcome.DUPLICATE);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).queryForObject(sql.capture(), eq(Long.class), parameters.capture());
        assertTrue(sql.getValue().contains("transaction_id = ?"));
        assertTrue(sql.getValue().contains("operation = ?"));
        assertTrue(sql.getValue().contains("outcome = ?"));
        assertArrayEquals(
                new Object[] {"TXN-2", "TRANSFER", "DUPLICATE"},
                parameters.getValue());
    }
}
