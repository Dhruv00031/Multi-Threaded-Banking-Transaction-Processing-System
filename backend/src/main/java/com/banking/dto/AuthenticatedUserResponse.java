package com.banking.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthenticatedUserResponse(
        String username,
        String fullName,
        String role,
        String customerId) {

    public AuthenticatedUserResponse(String username, String fullName, String role) {
        this(username, fullName, role, null);
    }
}
