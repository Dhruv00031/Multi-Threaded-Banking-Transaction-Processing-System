package com.banking.security;

import com.banking.controller.AuthController;
import com.banking.controller.CustomerLoginController;
import com.banking.model.Customer;
import com.banking.model.CustomerUser;
import com.banking.repository.AdminUserRepository;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import com.banking.service.TransactionAttemptRecorder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {CustomerLoginController.class, AuthController.class})
@Import(SecurityConfig.class)
class CustomerLoginControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthenticationManager authenticationManager;

    @MockBean
    private CustomUserDetailsService adminUserDetailsService;

    @MockBean
    private CustomerAuthenticationProvider customerAuthenticationProvider;

    @MockBean
    private CustomerUserRepository customerUserRepository;

    @MockBean
    private CustomerRepository customerRepository;

    @MockBean
    private AdminUserRepository adminUserRepository;

    @MockBean
    private TransactionAttemptRecorder transactionAttemptRecorder;

    @Test
    void customerLoginCreatesCustomerSessionAndSafeIdentity() throws Exception {
        String username = "test-user-" + UUID.randomUUID();
        String dummyPassword = "test-" + UUID.randomUUID();
        String dummyHash = "ARTIFICIAL-" + UUID.randomUUID();
        when(authenticationManager.authenticate(any()))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        username, null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
        when(customerUserRepository.findByUsername(username)).thenReturn(Optional.of(
                new CustomerUser("CUS-1", "CUST-1", username, dummyHash, "ROLE_CUSTOMER", true)));
        when(customerRepository.findById("CUST-1")).thenReturn(Optional.of(
                new Customer("CUST-1", "Test Customer", "test.customer@example.test", null, LocalDateTime.now())));

        var result = mockMvc.perform(post("/api/customer/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", username)
                        .param("password", dummyPassword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ROLE_CUSTOMER"))
                .andExpect(jsonPath("$.customerId").value("CUST-1"))
                .andExpect(jsonPath("$.fullName").value("Test Customer"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(header().exists("Cache-Control"))
                .andReturn();

        mockMvc.perform(get("/api/auth/me").session(
                        (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ROLE_CUSTOMER"))
                .andExpect(jsonPath("$.customerId").value("CUST-1"));

        var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
        mockMvc.perform(post("/api/auth/logout").with(csrf()).session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerLoginRequiresCsrfAndReturnsGenericCredentialErrors() throws Exception {
        String username = "test-user-" + UUID.randomUUID();
        String dummyPassword = "test-" + UUID.randomUUID();
        mockMvc.perform(post("/api/customer/auth/login")
                        .param("username", username)
                        .param("password", dummyPassword))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/customer/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));

        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("internal detail"));
        mockMvc.perform(post("/api/customer/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", username)
                        .param("password", dummyPassword))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
        verify(authenticationManager).authenticate(any());
    }
}
