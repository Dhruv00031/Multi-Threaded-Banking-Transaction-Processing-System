package com.banking.performance;

import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.model.Transaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkBalanceReconcilerTest {

    private static final BenchmarkRunIdentity IDENTITY =
            new BenchmarkRunIdentity("0123456789ab");
    private static final BigDecimal OPENING = new BigDecimal("100.00");

    @Test
    void reconcilesDepositsWithdrawalsTransfersAndSystemBalance() {
        BenchmarkWorkload workload = new BenchmarkWorkload(
                42,
                List.of(
                        new BenchmarkOperation(
                                0, TransactionType.DEPOSIT, new BigDecimal("10.00"),
                                null, 0),
                        new BenchmarkOperation(
                                1, TransactionType.WITHDRAWAL, new BigDecimal("5.00"),
                                1, null),
                        new BenchmarkOperation(
                                2, TransactionType.TRANSFER, new BigDecimal("3.00"),
                                0, 1)),
                1,
                1,
                1,
                "test");
        List<String> transactionIds = List.of(
                IDENTITY.transactionId(0),
                IDENTITY.transactionId(1),
                IDENTITY.transactionId(2));
        List<String> accounts = List.of(IDENTITY.accountId(0), IDENTITY.accountId(1));
        List<Transaction> transactions = List.of(
                transaction(0, TransactionType.DEPOSIT, "10.00", null, 0),
                transaction(1, TransactionType.WITHDRAWAL, "5.00", 1, null),
                transaction(2, TransactionType.TRANSFER, "3.00", 0, 1));
        Map<String, BigDecimal> actual = Map.of(
                accounts.get(0), new BigDecimal("107.00"),
                accounts.get(1), new BigDecimal("98.00"));
        Map<String, BenchmarkOutcome> outcomes = Map.of(
                transactionIds.get(0), BenchmarkOutcome.SUCCESS,
                transactionIds.get(1), BenchmarkOutcome.SUCCESS,
                transactionIds.get(2), BenchmarkOutcome.SUCCESS);

        BalanceReconciliation result = new BenchmarkBalanceReconciler().reconcile(
                workload, IDENTITY, transactionIds, accounts, OPENING,
                transactions, actual, outcomes);

        assertTrue(result.passed());
        assertEquals(new BigDecimal("205.00"), result.expectedSystemBalance());
        assertEquals(result.expectedSystemBalance(), result.actualSystemBalance());
        assertEquals(new BigDecimal("107.00"), result.expectedBalances().get(accounts.get(0)));
        assertEquals(new BigDecimal("98.00"), result.expectedBalances().get(accounts.get(1)));
    }

    @Test
    void allowsExplicitExecutorRejectionWithoutMonetaryImpact() {
        BenchmarkWorkload workload = new BenchmarkWorkload(
                42,
                List.of(new BenchmarkOperation(
                        0, TransactionType.DEPOSIT, new BigDecimal("10.00"), null, 0)),
                1,
                0,
                0,
                "test");
        String transactionId = IDENTITY.transactionId(0);
        Map<String, BigDecimal> actual =
                Map.of(IDENTITY.accountId(0), OPENING);
        Map<String, BenchmarkOutcome> outcomes =
                Map.of(transactionId, BenchmarkOutcome.EXECUTOR_REJECTED);

        BalanceReconciliation result = new BenchmarkBalanceReconciler().reconcile(
                workload,
                IDENTITY,
                List.of(transactionId),
                List.of(IDENTITY.accountId(0)),
                OPENING,
                List.of(),
                actual,
                outcomes);

        assertTrue(result.passed());
        assertEquals(OPENING, result.actualSystemBalance());
    }

    @Test
    void detectsBalanceMismatchAndSuccessfulResponseWithoutPersistedRow() {
        BenchmarkWorkload workload = new BenchmarkWorkload(
                42,
                List.of(new BenchmarkOperation(
                        0, TransactionType.DEPOSIT, new BigDecimal("10.00"), null, 0)),
                1,
                0,
                0,
                "test");
        String transactionId = IDENTITY.transactionId(0);
        String accountId = IDENTITY.accountId(0);

        BalanceReconciliation result = new BenchmarkBalanceReconciler().reconcile(
                workload,
                IDENTITY,
                List.of(transactionId),
                List.of(accountId),
                OPENING,
                List.of(),
                Map.of(accountId, OPENING),
                Map.of(transactionId, BenchmarkOutcome.SUCCESS));

        assertFalse(result.passed());
        assertTrue(result.violations().stream()
                .anyMatch(violation -> violation.contains("no persisted transaction")));
    }

    private Transaction transaction(
            int sequence,
            TransactionType type,
            String amount,
            Integer sourceIndex,
            Integer destinationIndex) {
        return new Transaction(
                IDENTITY.transactionId(sequence),
                type,
                new BigDecimal(amount),
                sourceIndex == null ? null : IDENTITY.accountId(sourceIndex),
                destinationIndex == null ? null : IDENTITY.accountId(destinationIndex),
                TransactionStatus.SUCCESS,
                "Benchmark",
                LocalDateTime.now());
    }
}
