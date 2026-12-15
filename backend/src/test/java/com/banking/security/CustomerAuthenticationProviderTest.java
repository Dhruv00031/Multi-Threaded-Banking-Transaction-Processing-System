package com.banking.security;

import com.banking.model.CustomerUser;
import com.banking.model.AdminUser;
import com.banking.repository.AdminUserRepository;
import com.banking.repository.CustomerUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

class CustomerAuthenticationProviderTest {

    private final CustomerUserRepository repository = mock(CustomerUserRepository.class);
    private final AdminUserRepository admins = mock(AdminUserRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final CustomerAuthenticationProvider provider = new CustomerAuthenticationProvider(
            new CustomerUserDetailsService(repository), encoder, admins);

    @Test
    void customerNamespaceAuthenticatesOnlyEnabledCustomerCredentials() {
        when(repository.findByUsername("customer.one")).thenReturn(Optional.of(new CustomerUser(
                "CUS-1", "CUST-1", "customer.one", encoder.encode("customer-password"),
                "ROLE_CUSTOMER", true)));
        when(admins.findByUsername("customer.one")).thenReturn(Optional.empty());

        Authentication result = provider.authenticate(
                new CustomerLoginAuthenticationToken("customer.one", "customer-password"));

        assertEquals("customer.one", result.getName());
        assertEquals("ROLE_CUSTOMER", result.getAuthorities().iterator().next().getAuthority());
        assertFalse(provider.supports(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void wrongPasswordUnknownAndDisabledCustomersCannotAuthenticate() {
        when(repository.findByUsername("customer.one")).thenReturn(Optional.of(new CustomerUser(
                "CUS-1", "CUST-1", "customer.one", encoder.encode("customer-password"),
                "ROLE_CUSTOMER", true)));
        when(repository.findByUsername("disabled")).thenReturn(Optional.of(new CustomerUser(
                "CUS-2", "CUST-2", "disabled", encoder.encode("customer-password"),
                "ROLE_CUSTOMER", false)));
        when(admins.findByUsername("customer.one")).thenReturn(Optional.empty());
        when(admins.findByUsername("disabled")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken("customer.one", "wrong-password")));
        assertThrows(DisabledException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken("disabled", "customer-password")));
        when(repository.findByUsername("missing")).thenReturn(Optional.empty());
        assertThrows(UsernameNotFoundException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken("missing", "customer-password")));
    }

    @Test
    void customerFlowRejectsAnAdministratorUsernameCollision() {
        when(repository.findByUsername("same-name")).thenReturn(Optional.of(new CustomerUser(
                "CUS-1", "CUST-1", "same-name", encoder.encode("customer-password"),
                "ROLE_CUSTOMER", true)));
        when(admins.findByUsername("same-name")).thenReturn(Optional.of(new AdminUser(
                "ADM-1", "same-name", "$2a$hash", "Admin", "ROLE_ADMIN", true)));

        assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken("same-name", "customer-password")));
    }
}
