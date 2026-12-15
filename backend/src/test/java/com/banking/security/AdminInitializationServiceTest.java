package com.banking.security;

import com.banking.model.AdminUser;
import com.banking.repository.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminInitializationServiceTest {

    private final ApplicationArguments arguments = mock(ApplicationArguments.class);

    @Test
    void disabledProvisioningDoesNotWriteAnAdministrator() {
        AdminUserRepository repository = mock(AdminUserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        AdminInitializationService service = new AdminInitializationService(
                repository, encoder, false, "", "", "Administrator");

        service.run(arguments);

        verify(repository, never()).insert(any());
    }

    @Test
    void existingUsernameIsPreservedWithoutPasswordRewrite() {
        AdminUserRepository repository = mock(AdminUserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        String dummyPassword = "test-" + UUID.randomUUID();
        String dummyHash = "ARTIFICIAL-" + UUID.randomUUID();
        when(repository.findByUsername("admin"))
                .thenReturn(Optional.of(new AdminUser(
                        "ADM-1", "admin", dummyHash, "Existing", "ROLE_ADMIN", true)));
        AdminInitializationService service = new AdminInitializationService(
                repository, encoder, true, "admin",
                dummyPassword, "Test Administrator");

        service.run(arguments);

        verify(repository, never()).insert(any());
        verify(encoder, never()).encode(any());
    }

    @Test
    void explicitProvisioningRejectsWeakPasswordAndMissingUsername() {
        AdminUserRepository repository = mock(AdminUserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        String dummyPassword = "test-" + UUID.randomUUID();

        AdminInitializationService weak = new AdminInitializationService(
                repository, encoder, true, "admin", "short", "Administrator");
        assertThrows(IllegalStateException.class, () -> weak.run(arguments));

        AdminInitializationService missing = new AdminInitializationService(
                repository, encoder, true, "", dummyPassword, "Administrator");
        assertThrows(IllegalStateException.class, () -> missing.run(arguments));
    }

    @Test
    void generatedAdministratorIdFitsBothDatabaseSchemaDefinitions() throws IOException {
        String generatedId = AdminInitializationService.generateAdminId();

        assertTrue(generatedId.startsWith("ADM-"));
        assertEquals(AdminInitializationService.ADMIN_ID_COLUMN_LENGTH, generatedId.length());

        Path repositoryRoot = findRepositoryRoot();
        int schemaLength = adminIdColumnLength(
                Files.readString(repositoryRoot.resolve("database/schema.sql")));
        int migrationLength = adminIdColumnLength(
                Files.readString(repositoryRoot.resolve("database/admin_users_migration.sql")));

        assertEquals(AdminInitializationService.ADMIN_ID_COLUMN_LENGTH, schemaLength);
        assertEquals(AdminInitializationService.ADMIN_ID_COLUMN_LENGTH, migrationLength);
        assertTrue(generatedId.length() <= schemaLength);
        assertTrue(generatedId.length() <= migrationLength);
    }

    private Path findRepositoryRoot() throws IOException {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("database").resolve("schema.sql"))
                    && Files.exists(current.resolve("backend").resolve("pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IOException("Unable to locate repository database schema files");
    }

    private int adminIdColumnLength(String schema) {
        Matcher matcher = Pattern.compile(
                        "(?is)CREATE\\s+TABLE\\s+IF\\s+NOT\\s+EXISTS\\s+admin_users\\s*"
                                + "\\(\\s*admin_id\\s+VARCHAR\\((\\d+)\\)")
                .matcher(schema);
        assertTrue(matcher.find(), "admin_users.admin_id VARCHAR declaration not found");
        return Integer.parseInt(matcher.group(1));
    }
}
