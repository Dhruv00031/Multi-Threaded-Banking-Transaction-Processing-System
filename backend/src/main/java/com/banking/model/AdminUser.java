package com.banking.model;

public record AdminUser(
        String adminId,
        String username,
        String passwordHash,
        String fullName,
        String role,
        boolean enabled) {
}
