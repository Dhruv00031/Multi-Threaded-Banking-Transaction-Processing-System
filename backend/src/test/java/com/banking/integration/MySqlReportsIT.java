package com.banking.integration;

import com.banking.dto.report.CustomerTransactionHistoryRow;
import com.banking.dto.report.DailyTransactionReportRow;
import com.banking.dto.report.FailureReasonReportRow;
import com.banking.dto.report.HighVolumeAccountReportRow;
import com.banking.dto.report.TopAccountReportRow;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.exception.CustomerNotFoundException;
import com.banking.service.ReportService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "DB_INTEGRATION_TESTS", matches = "true")
class MySqlReportsIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReportService reportService;

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    private boolean databaseGuardPassed;

    private static final String token = UUID.randomUUID().toString().replace("-", "");
    private static final String customerId = "R" + token;
    private static final String emptyCustomerId = "E" + token;
    private static final String accountOne = "A1" + token;
    private static final String accountTwo = "A2" + token;
    private static final String accountThree = "B1" + token;
    private static final LocalDate reportDate = LocalDate.of(2037, 12, 30);
    private static final String failureCategory = "IT-InsufficientBalance-" + token;
    private static final List<String> accountIds =
            List.of(accountOne, accountTwo, accountThree);
    private static final List<String> transactionIds = List.of(
            "RPT-" + token + "-DEP",
            "RPT-" + token + "-WDR",
            "RPT-" + token + "-OUT",
            "RPT-" + token + "-IN",
            "RPT-" + token + "-INTERNAL",
            "RPT-" + token + "-REJECTED");

    @BeforeAll
    void insertIsolatedReportingFixture() {
        MySqlIntegrationDatabaseGuard.requireDedicatedTestDatabase(jdbcTemplate, datasourceUrl);
        databaseGuardPassed = true;
        jdbcTemplate.update(
                "INSERT INTO customers (customer_id, full_name, email) VALUES (?, ?, ?)",
                customerId,
                "Reporting Test Customer",
                "reports-" + token + "@example.test");
        jdbcTemplate.update(
                "INSERT INTO customers (customer_id, full_name, email) VALUES (?, ?, ?)",
                emptyCustomerId,
                "Empty Reporting Customer",
                "reports-empty-" + token + "@example.test");
        insertAccount(accountOne, customerId);
        insertAccount(accountTwo, customerId);
        insertAccount(accountThree, customerId);

        insertTransaction(0, TransactionType.DEPOSIT, "10.00", null, accountOne, "SUCCESS");
        insertTransaction(1, TransactionType.WITHDRAWAL, "2.00", accountOne, null, "SUCCESS");
        insertTransaction(2, TransactionType.TRANSFER, "5.00", accountOne, accountThree, "SUCCESS");
        insertTransaction(3, TransactionType.TRANSFER, "7.00", accountThree, accountTwo, "SUCCESS");
        insertTransaction(4, TransactionType.TRANSFER, "3.00", accountOne, accountTwo, "SUCCESS");
        insertTransaction(5, TransactionType.WITHDRAWAL, "100.00", accountOne, null, "REJECTED");
        jdbcTemplate.update(
                "INSERT INTO failed_transactions (transaction_id, error_category, failure_reason) "
                        + "VALUES (?, ?, ?)",
                transactionIds.get(5),
                failureCategory,
                "Account has insufficient funds");
    }

    @AfterAll
    void removeOnlyReportingFixture() {
        if (!databaseGuardPassed) {
            return;
        }
        jdbcTemplate.update(
                "DELETE FROM transaction_attempts WHERE transaction_id IN (?, ?, ?, ?, ?, ?)",
                transactionIds.toArray());
        jdbcTemplate.update(
                "DELETE FROM transaction_audit WHERE transaction_id IN (?, ?, ?, ?, ?, ?)",
                transactionIds.toArray());
        jdbcTemplate.update(
                "DELETE FROM failed_transactions WHERE transaction_id IN (?, ?, ?, ?, ?, ?)",
                transactionIds.toArray());
        jdbcTemplate.update(
                "DELETE FROM transactions WHERE transaction_id IN (?, ?, ?, ?, ?, ?)",
                transactionIds.toArray());
        jdbcTemplate.update(
                "DELETE FROM accounts WHERE account_id IN (?, ?, ?)",
                accountIds.toArray());
        jdbcTemplate.update(
                "DELETE FROM customers WHERE customer_id IN (?, ?)",
                customerId,
                emptyCustomerId);
    }

    @Test
    void topAccountsCountsEachSuccessfulTransactionOncePerAccount() {
        List<TopAccountReportRow> rows = reportService.getTopAccounts().stream()
                .filter(row -> accountIds.contains(row.accountId()))
                .toList();

        assertEquals(3, rows.size());
        TopAccountReportRow first = rows.stream()
                .filter(row -> accountOne.equals(row.accountId()))
                .findFirst()
                .orElseThrow();
        assertEquals(4, first.successfulTransactionCount());
        assertEquals(new BigDecimal("20.00"), first.totalSuccessfulTransactionAmount());
        assertEquals(2, rows.stream().filter(row -> accountTwo.equals(row.accountId()))
                .findFirst().orElseThrow().successfulTransactionCount());
        assertEquals(2, rows.stream().filter(row -> accountThree.equals(row.accountId()))
                .findFirst().orElseThrow().successfulTransactionCount());
    }

    @Test
    void failureReportCountsFinancialFailuresNotRequestAttempts() {
        List<FailureReasonReportRow> rows = reportService.getFailureReasons().stream()
                .filter(row -> failureCategory.equals(row.errorCategory()))
                .toList();

        assertEquals(1, rows.size());
        assertEquals("REJECTED", rows.get(0).transactionStatus());
        assertEquals(1, rows.get(0).failedTransactionCount());
        assertEquals("Account has insufficient funds", rows.get(0).failureReason());
    }

    @Test
    void dailyReportCountsOnlySuccessfulTransactionsAndCountsTransferOnce() {
        List<DailyTransactionReportRow> rows =
                reportService.getDailyTransactions(reportDate, reportDate).stream()
                        .filter(row -> reportDate.equals(row.transactionDate()))
                        .toList();

        assertEquals(3, rows.size());
        assertDaily(rows, TransactionType.DEPOSIT, 1, "10.00");
        assertDaily(rows, TransactionType.WITHDRAWAL, 1, "2.00");
        assertDaily(rows, TransactionType.TRANSFER, 3, "15.00");
        assertTrue(reportService.getDailyTransactions(reportDate.plusDays(1), null).isEmpty());
    }

    @Test
    void highVolumeThresholdAndPaginationAreStable() {
        var firstPage = reportService.getHighVolumeAccounts(1, 0, 100);
        List<HighVolumeAccountReportRow> fixtureRows = firstPage.content().stream()
                .filter(row -> accountIds.contains(row.accountId()))
                .toList();

        assertTrue(firstPage.totalElements() >= 3);
        assertEquals(3, fixtureRows.size());
        assertEquals(4, fixtureRows.stream()
                .filter(row -> accountOne.equals(row.accountId()))
                .findFirst().orElseThrow().successfulTransactionCount());
    }

    @Test
    void customerHistoryIncludesBothTransferDirectionsAndDeduplicatesOwnTransfer() {
        var page = reportService.getCustomerTransactions(
                customerId, null, null, null, null, 0, 20);
        List<CustomerTransactionHistoryRow> fixtureRows = page.content().stream()
                .filter(row -> transactionIds.contains(row.transactionId()))
                .toList();

        assertEquals(6, fixtureRows.size());
        assertEquals(6, page.totalElements());
        assertEquals(1, fixtureRows.stream()
                .filter(row -> transactionIds.get(4).equals(row.transactionId()))
                .count());
        assertTrue(fixtureRows.stream().anyMatch(row ->
                transactionIds.get(2).equals(row.transactionId())
                        && accountOne.equals(row.sourceAccountId())
                        && accountThree.equals(row.destinationAccountId())));
        assertTrue(fixtureRows.stream().anyMatch(row ->
                transactionIds.get(3).equals(row.transactionId())
                        && accountThree.equals(row.sourceAccountId())
                        && accountTwo.equals(row.destinationAccountId())));
        assertTrue(fixtureRows.stream().anyMatch(row -> row.status() == TransactionStatus.REJECTED));
    }

    @Test
    void customerHistoryFiltersTypeStatusDatesAndProvidesEmptyPages() {
        var transferPage = reportService.getCustomerTransactions(
                customerId,
                TransactionType.TRANSFER,
                TransactionStatus.SUCCESS,
                reportDate,
                reportDate,
                0,
                2);
        assertEquals(3, transferPage.totalElements());
        assertEquals(2, transferPage.content().size());
        assertEquals(2, transferPage.totalPages());

        var emptyPage = reportService.getCustomerTransactions(
                emptyCustomerId, null, null, null, null, 0, 20);
        assertTrue(emptyPage.content().isEmpty());
        assertEquals(0, emptyPage.totalElements());
        assertEquals(0, emptyPage.totalPages());
        assertThrows(CustomerNotFoundException.class, () -> reportService.getCustomerTransactions(
                "REPORT-CUSTOMER-DOES-NOT-EXIST", null, null, null, null, 0, 20));
    }

    private void assertDaily(
            List<DailyTransactionReportRow> rows,
            TransactionType type,
            long expectedCount,
            String expectedAmount) {
        DailyTransactionReportRow row = rows.stream()
                .filter(candidate -> candidate.transactionType() == type)
                .findFirst()
                .orElseThrow();
        assertEquals(expectedCount, row.successfulTransactionCount());
        assertEquals(new BigDecimal(expectedAmount), row.totalSuccessfulTransactionAmount());
    }

    private void insertAccount(String accountId, String ownerCustomerId) {
        jdbcTemplate.update(
                "INSERT INTO accounts (account_id, customer_id, account_type, balance, status) "
                        + "VALUES (?, ?, 'SAVINGS', 1000.00, 'ACTIVE')",
                accountId,
                ownerCustomerId);
    }

    private void insertTransaction(
            int index,
            TransactionType type,
            String amount,
            String sourceAccountId,
            String destinationAccountId,
            String status) {
        jdbcTemplate.update(
                "INSERT INTO transactions "
                        + "(transaction_id, transaction_type, amount, source_account_id, "
                        + "destination_account_id, status, description, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                transactionIds.get(index),
                type.name(),
                new BigDecimal(amount),
                sourceAccountId,
                destinationAccountId,
                status,
                "Reporting fixture",
                java.sql.Timestamp.valueOf(reportDate.atTime(12, 0)));
    }
}
