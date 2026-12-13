package com.banking.performance;

import com.banking.enums.TransactionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkWorkloadGeneratorTest {

    private final BenchmarkWorkloadGenerator generator = new BenchmarkWorkloadGenerator();

    @Test
    void generatesExactMixedWorkloadWithinValidAmountsAndAccountBounds() {
        BenchmarkWorkload workload = generator.generate(1_000);
        Map<TransactionType, Long> counts = new EnumMap<>(TransactionType.class);
        workload.operations().forEach(operation ->
                counts.merge(operation.type(), 1L, Long::sum));

        assertEquals(400, counts.get(TransactionType.DEPOSIT));
        assertEquals(300, counts.get(TransactionType.WITHDRAWAL));
        assertEquals(300, counts.get(TransactionType.TRANSFER));
        assertEquals(400, workload.depositCount());
        assertEquals(300, workload.withdrawalCount());
        assertEquals(300, workload.transferCount());
        for (BenchmarkOperation operation : workload.operations()) {
            assertTrue(operation.amount().compareTo(new BigDecimal("100.00")) >= 0);
            assertTrue(operation.amount().compareTo(new BigDecimal("1000.00")) <= 0);
            assertTrue(operation.amount().scale() <= 2);
            assertAccountIndex(operation.sourceAccountIndex());
            assertAccountIndex(operation.destinationAccountIndex());
            if (operation.type() == TransactionType.TRANSFER) {
                assertNotEquals(operation.sourceAccountIndex(), operation.destinationAccountIndex());
            }
        }
    }

    @Test
    void workloadSequenceAndFingerprintAreReproducibleAndIndependentOfRunIds() {
        BenchmarkWorkload first = generator.generate(100);
        BenchmarkWorkload second = generator.generate(100);

        assertEquals(first.operations(), second.operations());
        assertEquals(first.fingerprint(), second.fingerprint());
        assertEquals(64, first.fingerprint().length());
        assertFalse(first.fingerprint().isBlank());
        assertNotEquals(
                new BenchmarkRunIdentity("0123456789ab").prefix(),
                new BenchmarkRunIdentity("abcdef012345").prefix());
    }

    @Test
    void allocatesTotalPossibleDebitsBelowEveryOpeningBalance() {
        BenchmarkWorkload workload = generator.generate(50_000);
        long[] debitCents = new long[BenchmarkWorkloadGenerator.ACCOUNT_COUNT];

        for (BenchmarkOperation operation : workload.operations()) {
            if (operation.sourceAccountIndex() != null) {
                debitCents[operation.sourceAccountIndex()] +=
                        operation.amount().movePointRight(2).longValueExact();
            }
        }
        long openingCents = BenchmarkWorkloadGenerator.OPENING_BALANCE
                .movePointRight(2).longValueExact();

        for (long debit : debitCents) {
            assertTrue(debit <= openingCents);
        }
    }

    @Test
    void restrictsWorkloadsToDocumentedSmokeAndBenchmarkRange() {
        assertThrows(IllegalArgumentException.class, () -> generator.generate(99));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(101));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(50_010));
    }

    private void assertAccountIndex(Integer index) {
        if (index != null) {
            assertTrue(index >= 0 && index < BenchmarkWorkloadGenerator.ACCOUNT_COUNT);
        }
    }
}
