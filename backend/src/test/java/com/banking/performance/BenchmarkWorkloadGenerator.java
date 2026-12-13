package com.banking.performance;

import com.banking.enums.TransactionType;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;

public final class BenchmarkWorkloadGenerator {

    public static final long DEFAULT_SEED = 42L;
    public static final int ACCOUNT_COUNT = 1_000;
    public static final int CUSTOMER_COUNT = 500;
    public static final BigDecimal OPENING_BALANCE = new BigDecimal("100000.00");
    public static final int MINIMUM_OPERATION_COUNT = 100;
    public static final int MAXIMUM_OPERATION_COUNT = 50_000;

    private static final long MAX_AMOUNT_CENTS = 100_000L;
    private final long seed;

    public BenchmarkWorkloadGenerator() {
        this(DEFAULT_SEED);
    }

    public BenchmarkWorkloadGenerator(long seed) {
        this.seed = seed;
    }

    public BenchmarkWorkload generate(int operationCount) {
        if (operationCount < MINIMUM_OPERATION_COUNT
                || operationCount > MAXIMUM_OPERATION_COUNT
                || operationCount % 10 != 0) {
            throw new IllegalArgumentException(
                    "Operation count must be a multiple of 10 between 100 and 50000");
        }

        int deposits = operationCount * 40 / 100;
        int withdrawals = operationCount * 30 / 100;
        int transfers = operationCount - deposits - withdrawals;
        List<TransactionType> types = new ArrayList<>(operationCount);
        addTypes(types, TransactionType.DEPOSIT, deposits);
        addTypes(types, TransactionType.WITHDRAWAL, withdrawals);
        addTypes(types, TransactionType.TRANSFER, transfers);
        Collections.shuffle(types, new Random(seed));

        Random values = new Random(seed ^ 0x5DEECE66DL);
        List<BenchmarkOperation> operations = new ArrayList<>(operationCount);
        long[] sourceDebitsCents = new long[ACCOUNT_COUNT];
        int nextDebitAccount = 0;
        for (int sequence = 0; sequence < types.size(); sequence++) {
            TransactionType type = types.get(sequence);
            long amountCents = 10_000L + values.nextInt(90_001);
            BigDecimal amount = BigDecimal.valueOf(amountCents, 2);
            Integer source = null;
            Integer destination = null;

            if (type == TransactionType.DEPOSIT) {
                destination = values.nextInt(ACCOUNT_COUNT);
            } else {
                source = nextDebitAccount++ % ACCOUNT_COUNT;
                sourceDebitsCents[source] += amountCents;
                if (type == TransactionType.TRANSFER) {
                    destination = (source + 1 + values.nextInt(ACCOUNT_COUNT - 1))
                            % ACCOUNT_COUNT;
                }
            }
            operations.add(new BenchmarkOperation(sequence, type, amount, source, destination));
        }

        long openingBalanceCents = OPENING_BALANCE.movePointRight(2).longValueExact();
        for (long debitCents : sourceDebitsCents) {
            if (debitCents > openingBalanceCents) {
                throw new IllegalStateException(
                        "Generated account debit exposure exceeds its opening balance");
            }
        }

        return new BenchmarkWorkload(
                seed,
                operations,
                deposits,
                withdrawals,
                transfers,
                fingerprint(operations));
    }

    private void addTypes(
            List<TransactionType> types,
            TransactionType type,
            int count) {
        for (int index = 0; index < count; index++) {
            types.add(type);
        }
    }

    private String fingerprint(List<BenchmarkOperation> operations) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (BenchmarkOperation operation : operations) {
                String row = operation.sequence() + "|"
                        + operation.type().name() + "|"
                        + operation.amount().toPlainString() + "|"
                        + accountIndex(operation.sourceAccountIndex()) + "|"
                        + accountIndex(operation.destinationAccountIndex()) + "\n";
                digest.update(row.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String accountIndex(Integer accountIndex) {
        return accountIndex == null ? "-" : accountIndex.toString();
    }
}
