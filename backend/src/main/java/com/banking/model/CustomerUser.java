package com.banking.model;

public record CustomerUser(
        String userId,
        String customerId,
        String username,
        String passwordHash,
        String role,
        boolean enabled) {
}
