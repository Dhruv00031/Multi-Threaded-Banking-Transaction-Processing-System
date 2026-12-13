package com.banking.service;

import com.banking.dto.report.CustomerTransactionHistoryRow;
import com.banking.dto.report.DailyTransactionReportRow;
import com.banking.dto.report.FailureReasonReportRow;
import com.banking.dto.report.HighVolumeAccountReportRow;
import com.banking.dto.report.PageResponse;
import com.banking.dto.report.TopAccountReportRow;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.exception.CustomerNotFoundException;
import com.banking.exception.InvalidReportParameterException;
import com.banking.model.Customer;
import com.banking.repository.CustomerRepository;
import com.banking.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReportService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private final ReportRepository reportRepository;
    private final CustomerRepository customerRepository;

    public ReportService(
            ReportRepository reportRepository,
            CustomerRepository customerRepository) {
        this.reportRepository = reportRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<TopAccountReportRow> getTopAccounts() {
        return reportRepository.findTopAccounts();
    }

    @Transactional(readOnly = true)
    public List<FailureReasonReportRow> getFailureReasons() {
        return reportRepository.findFailureReasons();
    }

    @Transactional(readOnly = true)
    public List<DailyTransactionReportRow> getDailyTransactions(
            LocalDate fromDate,
            LocalDate toDate) {
        DateRange range = validateDateRange(fromDate, toDate);
        return reportRepository.findDailyTransactions(range.fromInclusive(), range.toExclusive());
    }

    @Transactional(readOnly = true)
    public PageResponse<HighVolumeAccountReportRow> getHighVolumeAccounts(
            long minTransactions,
            int page,
            int size) {
        if (minTransactions < 0) {
            throw new InvalidReportParameterException("minTransactions must be nonnegative");
        }
        validatePage(page, size);
        long offset = (long) page * size;
        long total = reportRepository.countHighVolumeAccounts(minTransactions);
        List<HighVolumeAccountReportRow> content =
                reportRepository.findHighVolumeAccounts(minTransactions, size, offset);
        return page(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerTransactionHistoryRow> getCustomerTransactions(
            String customerId,
            TransactionType transactionType,
            TransactionStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size) {
        validatePage(page, size);
        if (customerId == null || customerId.isBlank() || customerId.length() > 36) {
            throw new InvalidReportParameterException(
                    "customerId is required and must be 36 characters or fewer");
        }
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
        DateRange range = validateDateRange(fromDate, toDate);
        long total = reportRepository.countCustomerTransactions(
                customer.customerId(),
                transactionType,
                status,
                range.fromInclusive(),
                range.toExclusive());
        List<CustomerTransactionHistoryRow> content = reportRepository.findCustomerTransactions(
                customer.customerId(),
                transactionType,
                status,
                range.fromInclusive(),
                range.toExclusive(),
                size,
                (long) page * size);
        return page(content, page, size, total);
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new InvalidReportParameterException("page must be nonnegative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidReportParameterException(
                    "size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private DateRange validateDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new InvalidReportParameterException("fromDate must not be after toDate");
        }
        try {
            LocalDateTime fromInclusive = fromDate == null ? null : fromDate.atStartOfDay();
            LocalDateTime toExclusive = toDate == null ? null : toDate.plusDays(1).atStartOfDay();
            return new DateRange(fromInclusive, toExclusive);
        } catch (DateTimeException exception) {
            throw new InvalidReportParameterException("Date range is outside the supported range");
        }
    }

    private <T> PageResponse<T> page(List<T> content, int page, int size, long total) {
        int totalPages = total == 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, (total + size - 1) / size);
        return new PageResponse<>(content, page, size, total, totalPages);
    }

    private record DateRange(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
    }
}
