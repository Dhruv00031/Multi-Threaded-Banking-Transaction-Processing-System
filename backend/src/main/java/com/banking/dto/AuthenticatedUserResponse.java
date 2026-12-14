package com.banking.dto;

public record AuthenticatedUserResponse(
        String username,
        String fullName,
        String role) {
}
