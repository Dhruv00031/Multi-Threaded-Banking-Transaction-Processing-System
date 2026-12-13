package com.banking.service;

import com.banking.dto.report.CustomerTransactionHistoryRow;
import com.banking.dto.report.HighVolumeAccountReportRow;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.exception.CustomerNotFoundException;
import com.banking.exception.InvalidReportParameterException;
import com.banking.model.Customer;
import com.banking.repository.CustomerRepository;
import com.banking.repository.ReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportServiceTest {

    private ReportRepository reportRepository;
    private CustomerRepository customerRepository;
    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportRepository = mock(ReportRepository.class);
        customerRepository = mock(CustomerRepository.class);
        reportService = new ReportService(reportRepository, customerRepository);
    }

    @Test
    void highVolumeAccountsUsesValidatedPagingAndReturnsPageMetadata() {
        HighVolumeAccountReportRow row = new HighVolumeAccountReportRow(
                "ACC-1", "CUST-1", "Customer", 4, new BigDecimal("25.00"));
        when(reportRepository.countHighVolumeAccounts(2)).thenReturn(1L);
        when(reportRepository.findHighVolumeAccounts(2, 1, 1)).thenReturn(List.of(row));

        var result = reportService.getHighVolumeAccounts(2, 1, 1);

        assertEquals(List.of(row), result.content());
        assertEquals(1, result.page());
        assertEquals(1, result.size());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());
        verify(reportRepository).findHighVolumeAccounts(2, 1, 1);
    }

    @Test
    void rejectsNegativeThresholdAndOutOfRangePageSize() {
        assertThrows(InvalidReportParameterException.class,
                () -> reportService.getHighVolumeAccounts(-1, 0, 20));
        assertThrows(InvalidReportParameterException.class,
                () -> reportService.getHighVolumeAccounts(0, 0, 101));
        verify(reportRepository, never()).countHighVolumeAccounts(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void dailyDateRangeIsInclusiveAtBothRequestedCalendarDates() {
        LocalDate fromDate = LocalDate.of(2026, 4, 1);
        LocalDate toDate = LocalDate.of(2026, 4, 3);

        reportService.getDailyTransactions(fromDate, toDate);

        verify(reportRepository).findDailyTransactions(
                LocalDateTime.of(2026, 4, 1, 0, 0),
                LocalDateTime.of(2026, 4, 4, 0, 0));
    }

    @Test
    void rejectsReversedDateRange() {
        assertThrows(
                InvalidReportParameterException.class,
                () -> reportService.getDailyTransactions(
                        LocalDate.of(2026, 4, 4),
                        LocalDate.of(2026, 4, 1)));
        verify(reportRepository, never()).findDailyTransactions(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void nonexistentCustomerRaisesNotFoundAndValidCustomerUsesHistoryFilters() {
        when(customerRepository.findById("CUST-MISSING")).thenReturn(Optional.empty());
        assertThrows(
                CustomerNotFoundException.class,
                () -> reportService.getCustomerTransactions(
                        "CUST-MISSING", null, null, null, null, 0, 20));

        Customer customer = new Customer(
                "CUST-1", "Customer", "customer@example.test", null, LocalDateTime.now());
        when(customerRepository.findById("CUST-1")).thenReturn(Optional.of(customer));
        CustomerTransactionHistoryRow transaction = new CustomerTransactionHistoryRow(
                "TXN-1",
                TransactionType.TRANSFER,
                new BigDecimal("25.00"),
                "ACC-1",
                "ACC-2",
                TransactionStatus.SUCCESS,
                "transfer",
                LocalDateTime.of(2026, 4, 2, 12, 0));
        when(reportRepository.countCustomerTransactions(
                "CUST-1",
                TransactionType.TRANSFER,
                TransactionStatus.SUCCESS,
                LocalDateTime.of(2026, 4, 1, 0, 0),
                LocalDateTime.of(2026, 4, 4, 0, 0))).thenReturn(1L);
        when(reportRepository.findCustomerTransactions(
                "CUST-1",
                TransactionType.TRANSFER,
                TransactionStatus.SUCCESS,
                LocalDateTime.of(2026, 4, 1, 0, 0),
                LocalDateTime.of(2026, 4, 4, 0, 0),
                20,
                0)).thenReturn(List.of(transaction));

        var result = reportService.getCustomerTransactions(
                "CUST-1",
                TransactionType.TRANSFER,
                TransactionStatus.SUCCESS,
                LocalDate.of(2026, 4, 1),
                LocalDate.of(2026, 4, 3),
                0,
                20);

        assertEquals(List.of(transaction), result.content());
        assertEquals(1, result.totalElements());
    }
}
