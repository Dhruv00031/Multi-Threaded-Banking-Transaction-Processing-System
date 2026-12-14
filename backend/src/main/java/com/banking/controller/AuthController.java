package com.banking.controller;

import com.banking.dto.AuthenticatedUserResponse;
import com.banking.dto.CsrfTokenResponse;
import com.banking.repository.AdminUserRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AdminUserRepository adminUserRepository;

    public AuthController(AdminUserRepository adminUserRepository) {
        this.adminUserRepository = adminUserRepository;
    }

    @GetMapping("/csrf")
    public ResponseEntity<CsrfTokenResponse> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new CsrfTokenResponse(
                        csrfToken.getHeaderName(),
                        csrfToken.getToken()));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthenticatedUserResponse> me(Authentication authentication) {
        AuthenticatedUserResponse response = adminUserRepository
                .findByUsername(authentication.getName())
                .map(admin -> new AuthenticatedUserResponse(
                        admin.username(),
                        admin.fullName(),
                        "ROLE_ADMIN"))
                .orElse(new AuthenticatedUserResponse(
                        authentication.getName(),
                        authentication.getName(),
                        "ROLE_ADMIN"));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }
}
