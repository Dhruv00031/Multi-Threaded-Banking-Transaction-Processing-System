package com.banking.performance;

import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.model.Transaction;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BenchmarkBalanceReconciler {

    public BalanceReconciliation reconcile(
            BenchmarkWorkload workload,
            BenchmarkRunIdentity identity,
            List<String> transactionIds,
            List<String> accountIds,
            BigDecimal openingBalance,
            List<Transaction> persistedTransactions,
            Map<String, BigDecimal> actualBalances,
            Map<String, BenchmarkOutcome> clientOutcomes) {
        List<String> violations = new ArrayList<>();
        Map<String, BigDecimal> expectedBalances = new HashMap<>();
        for (String accountId : accountIds) {
            expectedBalances.put(accountId, openingBalance);
        }

        if (transactionIds.size() != workload.operations().size()) {
            violations.add("Expected transaction ID count does not match workload size");
        }
        Set<String> uniqueTransactionIds = new HashSet<>(transactionIds);
        if (uniqueTransactionIds.size() != transactionIds.size()) {
            violations.add("Generated financial transaction IDs are not unique");
        }

        Map<String, BenchmarkOperation> operationsById = new HashMap<>();
        for (int index = 0; index < Math.min(transactionIds.size(), workload.operations().size()); index++) {
            operationsById.put(transactionIds.get(index), workload.operations().get(index));
        }

        Set<String> seenTransactionIds = new HashSet<>();
        BigDecimal successfulDeposits = BigDecimal.ZERO;
        BigDecimal successfulWithdrawals = BigDecimal.ZERO;
        for (Transaction transaction : persistedTransactions) {
            String transactionId = transaction.transactionId();
            BenchmarkOperation operation = operationsById.get(transactionId);
            if (operation == null) {
                violations.add("Unexpected persisted transaction: " + transactionId);
                continue;
            }
            if (!seenTransactionIds.add(transactionId)) {
                violations.add("Duplicate persisted transaction ID: " + transactionId);
                continue;
            }
            validateTransaction(transaction, operation, identity, violations);
            validateClientOutcome(
                    transaction,
                    clientOutcomes.get(transactionId),
                    violations);

            if (transaction.status() == TransactionStatus.PENDING) {
                violations.add("Transaction remains PENDING: " + transactionId);
                continue;
            }
            if (transaction.status() != TransactionStatus.SUCCESS) {
                continue;
            }
            if (operation.type() == TransactionType.DEPOSIT) {
                addBalance(expectedBalances, identity.accountId(operation.destinationAccountIndex()),
                        operation.amount());
                successfulDeposits = successfulDeposits.add(operation.amount());
            } else if (operation.type() == TransactionType.WITHDRAWAL) {
                addBalance(expectedBalances, identity.accountId(operation.sourceAccountIndex()),
                        operation.amount().negate());
                successfulWithdrawals = successfulWithdrawals.add(operation.amount());
            } else {
                addBalance(expectedBalances, identity.accountId(operation.sourceAccountIndex()),
                        operation.amount().negate());
                addBalance(expectedBalances, identity.accountId(operation.destinationAccountIndex()),
                        operation.amount());
            }
        }

        for (String transactionId : transactionIds) {
            if (!seenTransactionIds.contains(transactionId)) {
                BenchmarkOutcome outcome = clientOutcomes.get(transactionId);
                if (outcome == null) {
                    violations.add("Request has no client outcome: " + transactionId);
                } else if (outcome == BenchmarkOutcome.SUCCESS) {
                    violations.add("Successful client response has no persisted transaction: "
                            + transactionId);
                }
            }
        }

        if (!expectedBalances.keySet().equals(actualBalances.keySet())) {
            violations.add("Actual benchmark account set does not match fixture account set");
        }
        for (Map.Entry<String, BigDecimal> expected : expectedBalances.entrySet()) {
            BigDecimal actual = actualBalances.get(expected.getKey());
            if (actual == null) {
                violations.add("Missing actual balance for account: " + expected.getKey());
            } else if (actual.signum() < 0) {
                violations.add("Negative actual balance for account: " + expected.getKey());
            } else if (actual.compareTo(expected.getValue()) != 0) {
                violations.add("Balance mismatch for account: " + expected.getKey());
            }
        }

        BigDecimal initialSystemBalance = openingBalance.multiply(
                BigDecimal.valueOf(accountIds.size()));
        BigDecimal expectedSystemBalance = initialSystemBalance
                .add(successfulDeposits)
                .subtract(successfulWithdrawals);
        BigDecimal actualSystemBalance = actualBalances.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (actualSystemBalance.compareTo(expectedSystemBalance) != 0) {
            violations.add("System-wide balance invariant does not reconcile");
        }

        return new BalanceReconciliation(
                violations.isEmpty(),
                expectedBalances,
                actualBalances,
                expectedSystemBalance,
                actualSystemBalance,
                violations);
    }

    private void validateClientOutcome(
            Transaction transaction,
            BenchmarkOutcome outcome,
            List<String> violations) {
        if (outcome == null) {
            violations.add("Persisted transaction has no client outcome: "
                    + transaction.transactionId());
        } else if (outcome == BenchmarkOutcome.SUCCESS
                && transaction.status() != TransactionStatus.SUCCESS) {
            violations.add("Successful client response does not match persisted status: "
                    + transaction.transactionId());
        } else if (outcome == BenchmarkOutcome.BUSINESS_REJECTED
                && transaction.status() == TransactionStatus.SUCCESS) {
            violations.add("Business rejection has a successful persisted transaction: "
                    + transaction.transactionId());
        } else if ((outcome == BenchmarkOutcome.DUPLICATE
                || outcome == BenchmarkOutcome.EXECUTOR_REJECTED)
                && transaction.status() == TransactionStatus.SUCCESS) {
            violations.add("Unaccepted request has a successful persisted transaction: "
                    + transaction.transactionId());
        }
    }

    private void validateTransaction(
            Transaction transaction,
            BenchmarkOperation operation,
            BenchmarkRunIdentity identity,
            List<String> violations) {
        if (transaction.transactionType() != operation.type()) {
            violations.add("Transaction type mismatch: " + transaction.transactionId());
        }
        if (transaction.amount().compareTo(operation.amount()) != 0) {
            violations.add("Transaction amount mismatch: " + transaction.transactionId());
        }
        String expectedSource = accountId(identity, operation.sourceAccountIndex());
        String expectedDestination = accountId(identity, operation.destinationAccountIndex());
        if (!java.util.Objects.equals(expectedSource, transaction.sourceAccountId())
                || !java.util.Objects.equals(expectedDestination, transaction.destinationAccountId())) {
            violations.add("Transaction account mapping mismatch: " + transaction.transactionId());
        }
    }

    private String accountId(BenchmarkRunIdentity identity, Integer index) {
        return index == null ? null : identity.accountId(index);
    }

    private void addBalance(
            Map<String, BigDecimal> balances,
            String accountId,
            BigDecimal change) {
        BigDecimal current = balances.get(accountId);
        if (current == null) {
            throw new IllegalStateException("Workload references an account outside its fixture");
        }
        balances.put(accountId, current.add(change));
    }
}
