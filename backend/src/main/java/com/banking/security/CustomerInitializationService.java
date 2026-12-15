package com.banking.security;

import com.banking.model.Customer;
import com.banking.model.CustomerUser;
import com.banking.repository.AdminUserRepository;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class CustomerInitializationService implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(CustomerInitializationService.class);
    static final int USER_ID_COLUMN_LENGTH = 40;
    private static final int BCRYPT_MAX_BYTES = 72;

    private final boolean enabled;
    private final String customerId;
    private final String username;
    private final String password;
    private final CustomerUserRepository customerUserRepository;
    private final CustomerRepository customerRepository;
    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;

    public CustomerInitializationService(
            @Value("${banking.customer.bootstrap-enabled:false}") boolean enabled,
            @Value("${banking.customer.bootstrap-customer-id:}") String customerId,
            @Value("${banking.customer.bootstrap-username:}") String username,
            @Value("${banking.customer.bootstrap-password:}") String password,
            CustomerUserRepository customerUserRepository,
            CustomerRepository customerRepository,
            AdminUserRepository adminUserRepository,
            PasswordEncoder passwordEncoder) {
        this.enabled = enabled;
        this.customerId = customerId;
        this.username = username;
        this.password = password;
        this.customerUserRepository = customerUserRepository;
        this.customerRepository = customerRepository;
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            LOGGER.info("Customer provisioning is disabled");
            return;
        }
        String normalizedUsername = username == null ? "" : username.trim();
        if (customerId == null || customerId.isBlank() || customerId.length() > 36) {
            throw new IllegalStateException("Customer provisioning requires an existing CUSTOMER_BOOTSTRAP_CUSTOMER_ID");
        }
        if (!normalizedUsername.matches("[A-Za-z0-9._-]{3,100}")) {
            throw new IllegalStateException("Customer provisioning requires a valid CUSTOMER_BOOTSTRAP_USERNAME");
        }
        if (password == null
                || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new IllegalStateException(
                    "Customer provisioning password must be at least 12 characters and at most 72 UTF-8 bytes");
        }

        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalStateException(
                        "Customer provisioning requires a customer that already exists"));
        if (customerUserRepository.findByCustomerId(customerId).isPresent()) {
            LOGGER.info("Customer provisioning is idempotent; existing customer credentials were preserved");
            return;
        }
        if (customerUserRepository.findByUsername(normalizedUsername).isPresent()
                || adminUserRepository.findByUsername(normalizedUsername).isPresent()) {
            throw new IllegalStateException("Customer provisioning username is already in use");
        }

        customerUserRepository.insert(new CustomerUser(
                generateUserId(),
                customer.customerId(),
                normalizedUsername,
                passwordEncoder.encode(password),
                "ROLE_CUSTOMER",
                true));
        LOGGER.info("Customer login provisioned for customerId={}", customer.customerId());
    }

    static String generateUserId() {
        return "CUS-" + UUID.randomUUID();
    }
}
