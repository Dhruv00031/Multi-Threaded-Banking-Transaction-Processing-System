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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomerAuthenticationProviderTest {

    private final CustomerUserRepository repository = mock(CustomerUserRepository.class);
    private final AdminUserRepository admins = mock(AdminUserRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final CustomerAuthenticationProvider provider = new CustomerAuthenticationProvider(
            new CustomerUserDetailsService(repository), encoder, admins);

    @Test
    void customerNamespaceAuthenticatesOnlyEnabledCustomerCredentials() {
        String username = "test-user-" + UUID.randomUUID();
        String validPassword = "test-" + UUID.randomUUID();
        when(repository.findByUsername(username)).thenReturn(Optional.of(new CustomerUser(
                "CUS-1", "CUST-1", username, encoder.encode(validPassword),
                "ROLE_CUSTOMER", true)));
        when(admins.findByUsername(username)).thenReturn(Optional.empty());

        Authentication result = provider.authenticate(
                new CustomerLoginAuthenticationToken(username, validPassword));

        assertEquals(username, result.getName());
        assertEquals("ROLE_CUSTOMER", result.getAuthorities().iterator().next().getAuthority());
        assertFalse(provider.supports(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void wrongPasswordUnknownAndDisabledCustomersCannotAuthenticate() {
        String username = "test-user-" + UUID.randomUUID();
        String disabledUsername = "test-disabled-" + UUID.randomUUID();
        String validPassword = "test-" + UUID.randomUUID();
        String wrongPassword = "test-wrong-" + UUID.randomUUID();
        when(repository.findByUsername(username)).thenReturn(Optional.of(new CustomerUser(
                "CUS-1", "CUST-1", username, encoder.encode(validPassword),
                "ROLE_CUSTOMER", true)));
        when(repository.findByUsername(disabledUsername)).thenReturn(Optional.of(new CustomerUser(
                "CUS-2", "CUST-2", disabledUsername, encoder.encode(validPassword),
                "ROLE_CUSTOMER", false)));
        when(admins.findByUsername(username)).thenReturn(Optional.empty());
        when(admins.findByUsername(disabledUsername)).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken(username, wrongPassword)));
        assertThrows(DisabledException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken(disabledUsername, validPassword)));
        when(repository.findByUsername("missing")).thenReturn(Optional.empty());
        String missingPassword = "test-" + UUID.randomUUID();
        assertThrows(UsernameNotFoundException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken("missing", missingPassword)));
    }

    @Test
    void customerFlowRejectsAnAdministratorUsernameCollision() {
        String username = "test-collision-" + UUID.randomUUID();
        String dummyPassword = "test-" + UUID.randomUUID();
        String dummyHash = "ARTIFICIAL-" + UUID.randomUUID();
        when(repository.findByUsername(username)).thenReturn(Optional.of(new CustomerUser(
                "CUS-1", "CUST-1", username, encoder.encode(dummyPassword),
                "ROLE_CUSTOMER", true)));
        when(admins.findByUsername(username)).thenReturn(Optional.of(new AdminUser(
                "ADM-1", username, dummyHash, "Test Admin", "ROLE_ADMIN", true)));

        assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                new CustomerLoginAuthenticationToken(username, dummyPassword)));
    }
}
