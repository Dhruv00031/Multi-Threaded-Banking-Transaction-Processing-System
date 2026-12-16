package com.banking.exception;

import com.banking.controller.AccountController;
import com.banking.controller.AdminAnalyticsController;
import com.banking.controller.TransactionController;
import com.banking.service.AdminAuditService;
import com.banking.service.BenchmarkEvidenceService;
import com.banking.service.AccountService;
import com.banking.service.CustomerService;
import com.banking.service.ReportService;
import com.banking.service.TransactionService;
import com.banking.service.TransactionAttemptRecorder;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.repository.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@WebMvcTest(controllers = {
        AccountController.class,
        TransactionController.class,
        AdminAnalyticsController.class
})
@WithMockUser(username = "test-admin", roles = "ADMIN")
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountService accountService;

    @MockBean
    private CustomerService customerService;

    @MockBean
    private TransactionService transactionService;

    @MockBean
    private ReportService reportService;

    @MockBean
    private TransactionAttemptRecorder transactionAttemptRecorder;

    @MockBean
    private AdminUserRepository adminUserRepository;

    @MockBean
    private AdminAuditService adminAuditService;

    @MockBean
    private BenchmarkEvidenceService benchmarkEvidenceService;

    @Test
    void nonexistentEndpointReturnsConsistentNotFoundResponse() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("The requested resource was not found"))
                .andExpect(jsonPath("$.path").value("/api/does-not-exist"));
    }

    @Test
    void missingRequiredTransactionFieldsReturnBadRequest() throws Exception {
        mockMvc.perform(post("/api/transactions/deposit")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/transactions/deposit"));

        verify(transactionAttemptRecorder).record(
                org.mockito.ArgumentMatchers.argThat(attemptId ->
                        attemptId != null && attemptId.startsWith("ATT-")),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("DEPOSIT"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.REQUEST_REJECTED),
                org.mockito.ArgumentMatchers.eq("ValidationFailure"),
                org.mockito.ArgumentMatchers.eq("Request validation failed"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(0L));
    }

    @Test
    void unexpectedFailureReturnsGenericMessageWithoutInternalDetails() throws Exception {
        when(accountService.getAccount("ACC-ERROR"))
                .thenThrow(new IllegalStateException("sensitive database detail"));

        mockMvc.perform(get("/api/accounts/ACC-ERROR"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }

    @Test
    void unavailableTransactionExecutorReturnsServiceUnavailable() throws Exception {
        when(transactionService.deposit(org.mockito.ArgumentMatchers.any()))
                .thenThrow(TransactionProcessingUnavailableException.executorUnavailable());

        mockMvc.perform(post("/api/transactions/deposit")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionId\":\"TXN-503\","
                                + "\"accountId\":\"ACC-1\",\"amount\":10.00}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.message").value(
                        "Transaction processing is temporarily unavailable; please try again later"));
    }

    @Test
    void unavailableBenchmarkEvidenceReturnsGenericServiceUnavailable() throws Exception {
        when(benchmarkEvidenceService.getDashboard())
                .thenThrow(new BenchmarkEvidenceUnavailableException(
                        new IllegalStateException("internal evidence parsing detail")));

        mockMvc.perform(get("/api/admin/performance/benchmarks"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.message").value(
                        "Verified benchmark evidence is currently unavailable"));
    }

    @Test
    void malformedTransactionRequestRecordsRequestRejectedAttempt() throws Exception {
        mockMvc.perform(post("/api/transactions/withdraw")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(transactionAttemptRecorder).record(
                org.mockito.ArgumentMatchers.argThat(attemptId ->
                        attemptId != null && attemptId.startsWith("ATT-")),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("WITHDRAWAL"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(TransactionAttemptOutcome.REQUEST_REJECTED),
                org.mockito.ArgumentMatchers.eq("MalformedRequest"),
                org.mockito.ArgumentMatchers.eq("Request body is missing or malformed"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(0L));
    }
}
