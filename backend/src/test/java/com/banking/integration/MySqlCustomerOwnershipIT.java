package com.banking.integration;

import com.banking.dto.TransferRequest;
import com.banking.service.TransactionExecutor;
import com.banking.service.TransactionExecutorStats;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "DB_INTEGRATION_TESTS", matches = "true")
class MySqlCustomerOwnershipIT {

    private static final BigDecimal OPENING_BALANCE = new BigDecimal("1000.00");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionExecutor transactionExecutor;

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    private final String token = UUID.randomUUID().toString().replace("-", "");
    private final String customerA = "A" + token;
    private final String customerB = "B" + token;
    private final String accountA = "A" + token;
    private final String accountB = "B" + token;
    private final String usernameA = "owner-a-" + token;
    private final String usernameB = "owner-b-" + token;
    private final String passwordA = "test-" + UUID.randomUUID();
    private final String passwordB = "test-" + UUID.randomUUID();
    private final String successfulTransactionId = "OWN-SUCCESS-" + token;
    private final String rejectedTransactionId = "OWN-REJECTED-" + token;
    private boolean databaseGuardPassed;

    @BeforeEach
    void createIsolatedCustomerAndAccountFixtures() {
        MySqlIntegrationDatabaseGuard.requireDedicatedTestDatabase(jdbcTemplate, datasourceUrl);
        databaseGuardPassed = true;
        insertCustomer(customerA, "Owner A", "owner-a-" + token + "@example.test");
        insertCustomer(customerB, "Owner B", "owner-b-" + token + "@example.test");
        insertAccount(accountA, customerA);
        insertAccount(accountB, customerB);
        insertCustomerUser("USER-A-" + token, customerA, usernameA, passwordA);
        insertCustomerUser("USER-B-" + token, customerB, usernameB, passwordB);
    }

    @AfterEach
    void removeOnlyIsolatedCustomerAndTransactionFixtures() {
        if (!databaseGuardPassed) {
            return;
        }
        assertTrue(awaitExecutorIdle(30), "Banking executor did not become idle; test rows retained");
        jdbcTemplate.update(
                "DELETE FROM transaction_attempts WHERE transaction_id IN (?, ?)",
                successfulTransactionId,
                rejectedTransactionId);
        jdbcTemplate.update(
                "DELETE FROM transaction_audit WHERE transaction_id IN (?, ?)",
                successfulTransactionId,
                rejectedTransactionId);
        jdbcTemplate.update(
                "DELETE FROM failed_transactions WHERE transaction_id IN (?, ?)",
                successfulTransactionId,
                rejectedTransactionId);
        jdbcTemplate.update(
                "DELETE FROM transactions WHERE transaction_id IN (?, ?)",
                successfulTransactionId,
                rejectedTransactionId);
        jdbcTemplate.update("DELETE FROM customer_users WHERE customer_id IN (?, ?)", customerA, customerB);
        jdbcTemplate.update("DELETE FROM accounts WHERE account_id IN (?, ?)", accountA, accountB);
        jdbcTemplate.update("DELETE FROM customers WHERE customer_id IN (?, ?)", customerA, customerB);
    }

    @Test
    void authenticatedCustomerCannotDebitAnotherCustomersAccountAndIncomingTransferRemainsVisible()
            throws Exception {
        MockHttpSession ownerSession = authenticate(usernameA, passwordA);

        mockMvc.perform(post("/api/customer/transfers")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TransferRequest(
                                successfulTransactionId,
                                accountA,
                                accountB,
                                new BigDecimal("40.00"),
                                "Permitted customer transfer"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionId").value(successfulTransactionId))
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        mockMvc.perform(post("/api/customer/transfers")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TransferRequest(
                                rejectedTransactionId,
                                accountB,
                                accountA,
                                new BigDecimal("10.00"),
                                "Unauthorized source account"))))
                .andExpect(status().isNotFound());

        assertEquals(new BigDecimal("960.00"), accountBalance(accountA));
        assertEquals(new BigDecimal("1040.00"), accountBalance(accountB));
        assertEquals(new BigDecimal("2000.00"), accountBalance(accountA).add(accountBalance(accountB)));
        assertEquals("SUCCESS", transactionStatus(successfulTransactionId));
        assertEquals("REJECTED", transactionStatus(rejectedTransactionId));
        assertEquals(0, countRows(
                "SELECT COUNT(*) FROM transaction_audit WHERE transaction_id = ? AND event_type = 'SUCCESS'",
                rejectedTransactionId));
        assertEquals(1, countRows(
                "SELECT COUNT(*) FROM transaction_audit WHERE transaction_id = ? AND event_type = 'REJECTED'",
                rejectedTransactionId));
        assertEquals(1, countRows(
                "SELECT COUNT(*) FROM failed_transactions WHERE transaction_id = ? "
                        + "AND error_category = 'AccountNotFoundException'",
                rejectedTransactionId));
        assertEquals(1, countRows(
                "SELECT COUNT(*) FROM transaction_attempts WHERE transaction_id = ? "
                        + "AND outcome = 'REQUEST_REJECTED' "
                        + "AND error_category = 'AccountNotFoundException'",
                rejectedTransactionId));

        MockHttpSession recipientSession = authenticate(usernameB, passwordB);
        MvcResult historyResult = mockMvc.perform(get("/api/customer/transactions")
                        .session(recipientSession))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode transactions = objectMapper.readTree(historyResult.getResponse().getContentAsString())
                .path("content");
        assertTrue(hasTransaction(transactions, successfulTransactionId),
                "Recipient should see the legitimate incoming transfer in transaction history");
    }

    private MockHttpSession authenticate(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/customer/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", username)
                        .param("password", password))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session, "Successful customer authentication should create a session");
        return session;
    }

    private void insertCustomer(String customerId, String name, String email) {
        jdbcTemplate.update(
                "INSERT INTO customers (customer_id, full_name, email) VALUES (?, ?, ?)",
                customerId,
                name,
                email);
    }

    private void insertAccount(String accountId, String customerId) {
        jdbcTemplate.update(
                "INSERT INTO accounts (account_id, customer_id, account_type, balance, status) "
                        + "VALUES (?, ?, 'SAVINGS', ?, 'ACTIVE')",
                accountId,
                customerId,
                OPENING_BALANCE);
    }

    private void insertCustomerUser(String userId, String customerId, String username, String password) {
        jdbcTemplate.update(
                "INSERT INTO customer_users (user_id, customer_id, username, password_hash, role, enabled) "
                        + "VALUES (?, ?, ?, ?, 'ROLE_CUSTOMER', TRUE)",
                userId,
                customerId,
                username,
                passwordEncoder.encode(password));
    }

    private BigDecimal accountBalance(String accountId) {
        return jdbcTemplate.queryForObject(
                "SELECT balance FROM accounts WHERE account_id = ?",
                BigDecimal.class,
                accountId);
    }

    private String transactionStatus(String transactionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM transactions WHERE transaction_id = ?",
                String.class,
                transactionId);
    }

    private int countRows(String sql, String transactionId) {
        return jdbcTemplate.queryForObject(sql, Integer.class, transactionId);
    }

    private boolean hasTransaction(JsonNode transactions, String transactionId) {
        for (JsonNode transaction : transactions) {
            if (transactionId.equals(transaction.path("transactionId").asText())) {
                return true;
            }
        }
        return false;
    }

    private boolean awaitExecutorIdle(long timeoutSeconds) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        while (System.nanoTime() < deadline) {
            TransactionExecutorStats stats = transactionExecutor.getStats();
            if (stats.activeWorkerCount() == 0
                    && stats.queueSize() == 0
                    && stats.submittedTaskCount() == stats.completedTaskCount()) {
                return true;
            }
            Thread.yield();
        }
        return false;
    }
}
