package com.banking.performance;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkRunIdentityTest {

    @Test
    void createsUniqueIdsWithinExistingColumnLengths() {
        BenchmarkRunIdentity identity = new BenchmarkRunIdentity("0123456789ab");
        Set<String> transactionIds = new HashSet<>();
        for (int index = 0; index < 50_000; index++) {
            transactionIds.add(identity.transactionId(index));
        }

        assertEquals(50_000, transactionIds.size());
        assertTrue(identity.customerId(0).length() <= 36);
        assertTrue(identity.accountId(999).length() <= 36);
        assertTrue(identity.transactionId(49_999).length() <= 64);
        assertTrue(identity.warmupTransactionId(19).length() <= 64);
    }
}
