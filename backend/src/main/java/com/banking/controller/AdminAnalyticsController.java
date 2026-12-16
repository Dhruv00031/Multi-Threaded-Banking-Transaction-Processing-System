package com.banking.controller;

import com.banking.dto.admin.AdminAttemptResponse;
import com.banking.dto.admin.AdminAuditRecordResponse;
import com.banking.dto.admin.BenchmarkDashboardResponse;
import com.banking.dto.report.PageResponse;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.service.AdminAuditService;
import com.banking.service.BenchmarkEvidenceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminAnalyticsController {

    private final AdminAuditService auditService;
    private final BenchmarkEvidenceService benchmarkEvidenceService;

    public AdminAnalyticsController(
            AdminAuditService auditService,
            BenchmarkEvidenceService benchmarkEvidenceService) {
        this.auditService = auditService;
        this.benchmarkEvidenceService = benchmarkEvidenceService;
    }

    @GetMapping("/audit")
    public PageResponse<AdminAuditRecordResponse> audit(
            @RequestParam(required = false) String transactionId,
            @RequestParam(required = false) String eventType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditService.getAuditRecords(transactionId, eventType, page, size);
    }

    @GetMapping("/attempts")
    public PageResponse<AdminAttemptResponse> attempts(
            @RequestParam(required = false) String transactionId,
            @RequestParam(required = false) String operation,
            @RequestParam(required = false) TransactionAttemptOutcome outcome,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditService.getAttempts(transactionId, operation, outcome, page, size);
    }

    @GetMapping("/performance/benchmarks")
    public BenchmarkDashboardResponse benchmarks() {
        return benchmarkEvidenceService.getDashboard();
    }
}
