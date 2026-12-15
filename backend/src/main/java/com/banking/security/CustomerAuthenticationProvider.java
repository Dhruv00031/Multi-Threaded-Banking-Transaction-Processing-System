package com.banking.security;

import com.banking.repository.AdminUserRepository;
import java.nio.charset.StandardCharsets;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class CustomerAuthenticationProvider implements AuthenticationProvider {

    private static final int BCRYPT_MAX_BYTES = 72;
    private final CustomerUserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final AdminUserRepository adminUserRepository;

    public CustomerAuthenticationProvider(
            CustomerUserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder,
            AdminUserRepository adminUserRepository) {
        this.userDetailsService = userDetailsService;
        this.passwordEncoder = passwordEncoder;
        this.adminUserRepository = adminUserRepository;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = (String) authentication.getPrincipal();
        UserDetails user = userDetailsService.loadUserByUsername(username);
        if (adminUserRepository.findByUsername(username).isPresent()) {
            throw new BadCredentialsException("Invalid credentials");
        }
        String password = (String) authentication.getCredentials();
        if (password == null
                || password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES
                || !passwordEncoder.matches(password, user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        if (!user.isEnabled()) {
            throw new DisabledException("Invalid credentials");
        }
        return UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(),
                null,
                user.getAuthorities());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return CustomerLoginAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
