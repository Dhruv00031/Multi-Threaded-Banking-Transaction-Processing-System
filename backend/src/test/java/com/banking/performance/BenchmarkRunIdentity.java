package com.banking.performance;

import java.util.UUID;

public record BenchmarkRunIdentity(String token) {

    public BenchmarkRunIdentity {
        if (token == null || !token.matches("[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Run token must be 12 lowercase hexadecimal characters");
        }
    }

    public static BenchmarkRunIdentity create() {
        return new BenchmarkRunIdentity(
                UUID.randomUUID().toString().replace("-", "").substring(0, 12));
    }

    public String prefix() {
        return "BENCH-" + token + "-";
    }

    public String customerId(int index) {
        return prefix() + "C" + String.format("%04d", index);
    }

    public String accountId(int index) {
        return prefix() + "A" + String.format("%04d", index);
    }

    public String warmupAccountId() {
        return prefix() + "W";
    }

    public String transactionId(int sequence) {
        return prefix() + "T" + String.format("%05d", sequence);
    }

    public String warmupTransactionId(int sequence) {
        return prefix() + "W" + String.format("%03d", sequence);
    }
}
