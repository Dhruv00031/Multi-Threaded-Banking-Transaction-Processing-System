package com.banking.controller;

import com.banking.dto.AuthenticatedUserResponse;
import com.banking.model.Customer;
import com.banking.model.CustomerUser;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import com.banking.security.CustomerLoginAuthenticationToken;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/customer/auth")
public class CustomerLoginController {

    private final AuthenticationManager authenticationManager;
    private final CustomerUserRepository customerUserRepository;
    private final CustomerRepository customerRepository;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;

    public CustomerLoginController(
            AuthenticationManager authenticationManager,
            CustomerUserRepository customerUserRepository,
            CustomerRepository customerRepository,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy) {
        this.authenticationManager = authenticationManager;
        this.customerUserRepository = customerUserRepository;
        this.customerRepository = customerRepository;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<?> login(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String password,
            HttpServletRequest request,
            HttpServletResponse response) throws Exception {
        if (username == null || username.isBlank() || username.length() > 100
                || password == null || password.isEmpty()) {
            return invalidCredentials();
        }
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new CustomerLoginAuthenticationToken(username, password));
        } catch (AuthenticationException exception) {
            return invalidCredentials();
        }

        CustomerUser user = customerUserRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Authenticated customer is unavailable"));
        Customer customer = customerRepository.findById(user.customerId())
                .orElseThrow(() -> new IllegalStateException("Authenticated customer is unavailable"));
        Authentication existing = SecurityContextHolder.getContext().getAuthentication();
        if (existing != null && existing.isAuthenticated()
                && !"anonymousUser".equals(existing.getPrincipal())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "error", "Conflict",
                            "message", "Sign out before switching accounts"));
        }
        request.getSession(true);
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        CsrfToken token = csrfTokenRepository.generateToken(request);
        csrfTokenRepository.saveToken(token, request, response);
        response.setHeader(token.getHeaderName(), token.getToken());
        response.setHeader("Cache-Control", "no-store");
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new AuthenticatedUserResponse(
                        user.username(), customer.fullName(), "ROLE_CUSTOMER", customer.customerId()));
    }

    private ResponseEntity<Map<String, String>> invalidCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "error", "Unauthorized",
                        "message", "Invalid username or password"));
    }
}
