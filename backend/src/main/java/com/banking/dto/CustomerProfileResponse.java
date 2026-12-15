package com.banking.dto;

public record CustomerProfileResponse(
        String customerId,
        String fullName,
        String email,
        String phone) {
}
