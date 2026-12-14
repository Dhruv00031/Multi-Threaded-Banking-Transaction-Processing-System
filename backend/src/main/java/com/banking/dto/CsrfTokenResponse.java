package com.banking.dto;

public record CsrfTokenResponse(
        String headerName,
        String token) {
}
