package com.banking.controller;

import com.banking.dto.AuthenticatedUserResponse;
import com.banking.dto.CsrfTokenResponse;
import com.banking.repository.AdminUserRepository;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import com.banking.model.Customer;
import com.banking.model.CustomerUser;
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
    private final CustomerUserRepository customerUserRepository;
    private final CustomerRepository customerRepository;

    public AuthController(
            AdminUserRepository adminUserRepository,
            CustomerUserRepository customerUserRepository,
            CustomerRepository customerRepository) {
        this.adminUserRepository = adminUserRepository;
        this.customerUserRepository = customerUserRepository;
        this.customerRepository = customerRepository;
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
        if (authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_CUSTOMER"))) {
            CustomerUser user = customerUserRepository.findByUsername(authentication.getName())
                    .orElseThrow(() -> new IllegalStateException("Authenticated customer is unavailable"));
            Customer customer = customerRepository.findById(user.customerId())
                    .orElseThrow(() -> new IllegalStateException("Authenticated customer is unavailable"));
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(new AuthenticatedUserResponse(
                            user.username(),
                            customer.fullName(),
                            "ROLE_CUSTOMER",
                            customer.customerId()));
        }
        AuthenticatedUserResponse response = adminUserRepository
                .findByUsername(authentication.getName())
                .map(admin -> new AuthenticatedUserResponse(
                        admin.username(),
                        admin.fullName(),
                        "ROLE_ADMIN",
                        null))
                .orElse(new AuthenticatedUserResponse(
                        authentication.getName(),
                        authentication.getName(),
                        "ROLE_ADMIN",
                        null));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }
}
