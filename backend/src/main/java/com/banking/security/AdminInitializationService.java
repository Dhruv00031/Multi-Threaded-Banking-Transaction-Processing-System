package com.banking.security;

import com.banking.model.AdminUser;
import com.banking.repository.AdminUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AdminInitializationService implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminInitializationService.class);
    static final int ADMIN_ID_COLUMN_LENGTH = 40;

    private final AdminUserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;
    private final String username;
    private final String password;
    private final String fullName;

    public AdminInitializationService(
            AdminUserRepository repository,
            PasswordEncoder passwordEncoder,
            @Value("${banking.admin.bootstrap-enabled:false}") boolean enabled,
            @Value("${banking.admin.bootstrap-username:}") String username,
            @Value("${banking.admin.bootstrap-password:}") String password,
            @Value("${banking.admin.bootstrap-full-name:Administrator}") String fullName) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
        this.username = username;
        this.password = password;
        this.fullName = fullName;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            LOGGER.info("Administrator provisioning is disabled");
            return;
        }

        String normalizedUsername = username == null ? "" : username.trim();
        if (!normalizedUsername.matches("[A-Za-z0-9._-]{3,100}")) {
            throw new IllegalStateException(
                    "Explicit administrator provisioning requires a valid ADMIN_USERNAME");
        }
        if (password == null || password.length() < 12) {
            throw new IllegalStateException(
                    "Explicit administrator provisioning requires an ADMIN_PASSWORD of at least 12 characters");
        }
        if (fullName == null || fullName.trim().isEmpty() || fullName.length() > 120) {
            throw new IllegalStateException(
                    "Explicit administrator provisioning requires a valid ADMIN_FULL_NAME");
        }

        if (repository.findByUsername(normalizedUsername).isPresent()) {
            LOGGER.info("Administrator provisioning is idempotent; existing username was preserved");
            return;
        }

        AdminUser admin = new AdminUser(
                generateAdminId(),
                normalizedUsername,
                passwordEncoder.encode(password),
                fullName.trim(),
                "ROLE_ADMIN",
                true);
        repository.insert(admin);
        LOGGER.info("Initial administrator provisioned for username={}", normalizedUsername);
    }

    static String generateAdminId() {
        return "ADM-" + UUID.randomUUID();
    }
}
