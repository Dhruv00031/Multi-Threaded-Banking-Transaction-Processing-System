package com.banking.controller;

import com.banking.dto.report.CustomerTransactionHistoryRow;
import com.banking.dto.report.DailyTransactionReportRow;
import com.banking.dto.report.FailureReasonReportRow;
import com.banking.dto.report.HighVolumeAccountReportRow;
import com.banking.dto.report.PageResponse;
import com.banking.dto.report.TopAccountReportRow;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/top-accounts")
    public List<TopAccountReportRow> topAccounts() {
        return reportService.getTopAccounts();
    }

    @GetMapping("/failure-reasons")
    public List<FailureReasonReportRow> failureReasons() {
        return reportService.getFailureReasons();
    }

    @GetMapping("/daily-transactions")
    public List<DailyTransactionReportRow> dailyTransactions(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return reportService.getDailyTransactions(fromDate, toDate);
    }

    @GetMapping("/high-volume-accounts")
    public PageResponse<HighVolumeAccountReportRow> highVolumeAccounts(
            @RequestParam(defaultValue = "100") long minTransactions,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reportService.getHighVolumeAccounts(minTransactions, page, size);
    }

    @GetMapping("/customers/{customerId}/transactions")
    public PageResponse<CustomerTransactionHistoryRow> customerTransactions(
            @PathVariable String customerId,
            @RequestParam(required = false) TransactionType transactionType,
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reportService.getCustomerTransactions(
                customerId, transactionType, status, fromDate, toDate, page, size);
    }
}
