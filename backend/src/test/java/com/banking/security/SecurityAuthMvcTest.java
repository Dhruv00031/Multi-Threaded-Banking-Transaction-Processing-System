package com.banking.security;

import com.banking.controller.AccountController;
import com.banking.controller.AdminAnalyticsController;
import com.banking.controller.AuthController;
import com.banking.controller.ReportController;
import com.banking.controller.TransactionController;
import com.banking.dto.admin.BenchmarkDashboardResponse;
import com.banking.model.AdminUser;
import com.banking.repository.AdminUserRepository;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import com.banking.service.AdminAuditService;
import com.banking.service.BenchmarkEvidenceService;
import com.banking.service.CustomerPortalService;
import com.banking.service.AccountService;
import com.banking.service.ReportService;
import com.banking.service.TransactionService;
import com.banking.service.TransactionAttemptRecorder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AuthController.class,
        AccountController.class,
        TransactionController.class,
        ReportController.class,
        AdminAnalyticsController.class
})
@Import(SecurityConfig.class)
class SecurityAuthMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CustomUserDetailsService userDetailsService;

    @MockBean
    private AdminUserRepository adminUserRepository;

    @MockBean
    private CustomerRepository customerRepository;

    @MockBean
    private CustomerUserRepository customerUserRepository;

    @MockBean
    private CustomerAuthenticationProvider customerAuthenticationProvider;

    @MockBean
    private CustomerPortalService customerPortalService;

    @MockBean
    private AccountService accountService;

    @MockBean
    private TransactionService transactionService;

    @MockBean
    private TransactionAttemptRecorder transactionAttemptRecorder;

    @MockBean
    private ReportService reportService;

    @MockBean
    private AdminAuditService adminAuditService;

    @MockBean
    private BenchmarkEvidenceService benchmarkEvidenceService;

    @Test
    void loginPageAndCsrfEndpointArePublic() throws Exception {
        mockMvc.perform(get("/login.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void unauthenticatedProtectedPageRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login.html"));
        mockMvc.perform(get("/accounts.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login.html"));
    }

    @Test
    void unauthenticatedBankingApiReturnsJson401() throws Exception {
        mockMvc.perform(get("/api/accounts/ACC-1")
                        .header("Accept", "application/json"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void successfulAdministratorLoginReturnsSafeResponse() throws Exception {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String dummyPassword = "test-" + UUID.randomUUID();
        String dummyHash = "ARTIFICIAL-" + UUID.randomUUID();
        when(userDetailsService.loadUserByUsername("admin"))
                .thenReturn(User.withUsername("admin")
                        .password(encoder.encode(dummyPassword))
                        .roles("ADMIN")
                        .build());
        when(adminUserRepository.findByUsername("admin"))
                .thenReturn(Optional.of(new AdminUser(
                        "ADM-1", "admin", dummyHash,
                        "System Administrator", "ROLE_ADMIN", true)));

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .param("username", "admin")
                        .param("password", dummyPassword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.fullName").value("System Administrator"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(header().exists("X-XSRF-TOKEN"));
    }

    @Test
    void incorrectPasswordReturnsGeneric401() throws Exception {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String validPassword = "test-" + UUID.randomUUID();
        String wrongPassword = "test-wrong-" + UUID.randomUUID();
        when(userDetailsService.loadUserByUsername("admin"))
                .thenReturn(User.withUsername("admin")
                        .password(encoder.encode(validPassword))
                        .roles("ADMIN")
                        .build());

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .param("username", "admin")
                        .param("password", wrongPassword))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    @Test
    void unknownUsernameReturnsGeneric401() throws Exception {
        String wrongPassword = "test-wrong-" + UUID.randomUUID();
        when(userDetailsService.loadUserByUsername(anyString()))
                .thenThrow(new UsernameNotFoundException("Invalid credentials"));

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .param("username", "missing")
                        .param("password", wrongPassword))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    @Test
    void disabledAdministratorReturnsGeneric401() throws Exception {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String dummyPassword = "test-" + UUID.randomUUID();
        when(userDetailsService.loadUserByUsername("disabled"))
                .thenReturn(User.withUsername("disabled")
                        .password(encoder.encode(dummyPassword))
                        .roles("ADMIN")
                        .disabled(true)
                        .build());

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .param("username", "disabled")
                        .param("password", dummyPassword))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void authenticatedAdministratorCanReadMeSafely() throws Exception {
        String dummyHash = "ARTIFICIAL-" + UUID.randomUUID();
        when(adminUserRepository.findByUsername("admin"))
                .thenReturn(Optional.of(new AdminUser(
                        "ADM-1", "admin", dummyHash,
                        "System Administrator", "ROLE_ADMIN", true)));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.fullName").value("System Administrator"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    @WithMockUser(username = "user", roles = "USER")
    void insufficientRoleReturns403() throws Exception {
        mockMvc.perform(get("/api/accounts/ACC-1")
                        .header("Accept", "application/json"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotAccessAdministrativeApis() throws Exception {
        mockMvc.perform(get("/api/reports/daily-transactions")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("customer").roles("CUSTOMER"))
                        .header("Accept", "application/json"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/transactions/deposit")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("customer").roles("CUSTOMER"))
                        .with(csrf())
                        .header("Accept", "application/json")
                        .contentType("application/json")
                        .content("{\"transactionId\":\"TXN-1\",\"accountId\":\"ACC-1\",\"amount\":10.00}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/performance/benchmarks")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("customer").roles("CUSTOMER"))
                        .header("Accept", "application/json"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reports.html")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("customer").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedReportingAndAnalyticsRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/reports/top-accounts")
                        .header("Accept", "application/json"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/attempts")
                        .header("Accept", "application/json"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/performance.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login.html"));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void administratorCanAccessReportsAuditAndHistoricalBenchmarks() throws Exception {
        when(benchmarkEvidenceService.getDashboard())
                .thenReturn(new BenchmarkDashboardResponse(
                        "docs/performance/benchmark-results.json",
                        "Comparable workload",
                        0,
                        0,
                        0,
                        0,
                        10,
                        java.util.List.of()));

        mockMvc.perform(get("/api/reports/top-accounts"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/attempts"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/audit"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/performance/benchmarks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidenceSource")
                        .value("docs/performance/benchmark-results.json"));
        mockMvc.perform(get("/audit.html"))
                .andExpect(status().isOk());
    }

    @Test
    void unauthenticatedCustomerApiReturns401() throws Exception {
        mockMvc.perform(get("/api/customer/profile")
                        .header("Accept", "application/json"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void missingCsrfIsRejectedForFinancialPost() throws Exception {
        mockMvc.perform(post("/api/transactions/deposit")
                        .header("Accept", "application/json")
                        .contentType("application/json")
                        .content("{\"transactionId\":\"TXN-1\",\"accountId\":\"ACC-1\",\"amount\":10.00}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void invalidCsrfIsRejectedForFinancialPost() throws Exception {
        mockMvc.perform(post("/api/transactions/deposit")
                        .with(csrf().useInvalidToken())
                        .header("Accept", "application/json")
                        .contentType("application/json")
                        .content("{\"transactionId\":\"TXN-1\",\"accountId\":\"ACC-1\",\"amount\":10.00}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void authenticatedLogoutReturnsOk() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedOut").value(true));
    }

}
