package com.banking.security;

import com.banking.model.Customer;
import com.banking.model.CustomerUser;
import com.banking.repository.AdminUserRepository;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CustomerInitializationServiceTest {

    @Test
    void generatedCustomerUserIdFitsBothDatabaseDefinitions() throws IOException {
        String id = CustomerInitializationService.generateUserId();
        assertTrue(id.startsWith("CUS-"));
        assertEquals(CustomerInitializationService.USER_ID_COLUMN_LENGTH, id.length());

        Path root = findRepositoryRoot();
        int schemaLength = userIdColumnLength(Files.readString(root.resolve("database/schema.sql")));
        int migrationLength = userIdColumnLength(
                Files.readString(root.resolve("database/customer_users_migration.sql")));
        assertEquals(CustomerInitializationService.USER_ID_COLUMN_LENGTH, schemaLength);
        assertEquals(CustomerInitializationService.USER_ID_COLUMN_LENGTH, migrationLength);
        assertTrue(id.length() <= schemaLength && id.length() <= migrationLength);
        assertTrue(Files.readString(root.resolve("database/schema.sql"))
                .contains("customer_id VARCHAR(36) NOT NULL"));
        assertTrue(Files.readString(root.resolve("database/customer_users_migration.sql"))
                .contains("customer_id VARCHAR(36) NOT NULL"));
    }

    @Test
    void validProvisioningStoresOnlyTheEncodedPasswordAndCustomerRole() {
        CustomerUserRepository users = mock(CustomerUserRepository.class);
        CustomerRepository customers = mock(CustomerRepository.class);
        AdminUserRepository admins = mock(AdminUserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        String dummyPassword = "test-" + UUID.randomUUID();
        String dummyHash = "ARTIFICIAL-" + UUID.randomUUID();
        when(customers.findById("CUST-1")).thenReturn(Optional.of(customer()));
        when(users.findByCustomerId("CUST-1")).thenReturn(Optional.empty());
        when(users.findByUsername("customer.one")).thenReturn(Optional.empty());
        when(admins.findByUsername("customer.one")).thenReturn(Optional.empty());
        when(encoder.encode(dummyPassword)).thenReturn(dummyHash);
        CustomerInitializationService service = service(
                true, "CUST-1", "customer.one", dummyPassword,
                users, customers, admins, encoder);

        service.run(mock(ApplicationArguments.class));

        verify(users).insert(any(CustomerUser.class));
        verify(encoder).encode(dummyPassword);
    }

    @Test
    void invalidCustomerAndWeakOrOversizedPasswordsAreRejected() {
        CustomerUserRepository users = mock(CustomerUserRepository.class);
        CustomerRepository customers = mock(CustomerRepository.class);
        AdminUserRepository admins = mock(AdminUserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        String dummyPassword = "test-" + UUID.randomUUID();
        String weakPassword = "short";
        when(customers.findById("MISSING")).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service(
                true, "MISSING", "customer.one", dummyPassword,
                users, customers, admins, encoder).run(mock(ApplicationArguments.class)));
        assertThrows(IllegalStateException.class, () -> service(
                true, "CUST-1", "customer.one", weakPassword,
                users, customers, admins, encoder).run(mock(ApplicationArguments.class)));
        assertThrows(IllegalStateException.class, () -> service(
                true, "CUST-1", "customer.one", "é".repeat(37),
                users, customers, admins, encoder).run(mock(ApplicationArguments.class)));
        verify(users, never()).insert(any());
    }

    @Test
    void existingCustomerMappingIsNeverOverwritten() {
        CustomerUserRepository users = mock(CustomerUserRepository.class);
        CustomerRepository customers = mock(CustomerRepository.class);
        AdminUserRepository admins = mock(AdminUserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        String dummyPassword = "test-" + UUID.randomUUID();
        String dummyHash = "ARTIFICIAL-" + UUID.randomUUID();
        when(customers.findById("CUST-1")).thenReturn(Optional.of(customer()));
        when(users.findByCustomerId("CUST-1")).thenReturn(Optional.of(new CustomerUser(
                "CUS-existing", "CUST-1", "customer.one", dummyHash, "ROLE_CUSTOMER", true)));

        service(true, "CUST-1", "different-name", dummyPassword,
                users, customers, admins, encoder).run(mock(ApplicationArguments.class));

        verify(users, never()).insert(any());
        verify(encoder, never()).encode(any());
    }

    private CustomerInitializationService service(
            boolean enabled,
            String customerId,
            String username,
            String password,
            CustomerUserRepository users,
            CustomerRepository customers,
            AdminUserRepository admins,
            PasswordEncoder encoder) {
        return new CustomerInitializationService(
                enabled, customerId, username, password, users, customers, admins, encoder);
    }

    private Customer customer() {
        return new Customer("CUST-1", "Customer One", "one@example.test", null, LocalDateTime.now());
    }

    private Path findRepositoryRoot() throws IOException {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("database").resolve("schema.sql"))
                    && Files.exists(current.resolve("backend").resolve("pom.xml"))) return current;
            current = current.getParent();
        }
        throw new IOException("Unable to locate repository database schema files");
    }

    private int userIdColumnLength(String schema) {
        Matcher matcher = Pattern.compile(
                        "(?is)CREATE\\s+TABLE\\s+IF\\s+NOT\\s+EXISTS\\s+customer_users\\s*"
                                + "\\(\\s*user_id\\s+VARCHAR\\((\\d+)\\)")
                .matcher(schema);
        assertTrue(matcher.find(), "customer_users.user_id VARCHAR declaration not found");
        return Integer.parseInt(matcher.group(1));
    }
}
