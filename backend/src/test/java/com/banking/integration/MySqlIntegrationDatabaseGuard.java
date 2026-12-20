package com.banking.integration;

import com.banking.performance.BenchmarkDatabaseGuard;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.ResultSet;
import java.sql.Statement;

final class MySqlIntegrationDatabaseGuard {

    private MySqlIntegrationDatabaseGuard() {
    }

    static String requireDedicatedTestDatabase(JdbcTemplate jdbcTemplate, String configuredUrl) {
        BenchmarkDatabaseGuard.requireDedicatedTestDatabaseUrl(configuredUrl);

        DatabaseIdentity identity = jdbcTemplate.execute((ConnectionCallback<DatabaseIdentity>) connection -> {
            String actualUrl = connection.getMetaData().getURL();

            try (Statement statement = connection.createStatement();
                    ResultSet resultSet = statement.executeQuery("SELECT DATABASE()")) {

                if (!resultSet.next()) {
                    throw new IllegalStateException("SELECT DATABASE() returned no result");
                }

                return new DatabaseIdentity(actualUrl, resultSet.getString(1));
            }
        });

        if (identity == null) {
            throw new IllegalStateException("Could not verify the active MySQL database");
        }

        BenchmarkDatabaseGuard.requireDedicatedTestDatabase(identity.jdbcUrl(), identity.databaseName());
        BenchmarkDatabaseGuard.requireDedicatedTestDatabase(configuredUrl, identity.databaseName());

        return identity.databaseName();
    }

    private record DatabaseIdentity(String jdbcUrl, String databaseName) {
    }
}