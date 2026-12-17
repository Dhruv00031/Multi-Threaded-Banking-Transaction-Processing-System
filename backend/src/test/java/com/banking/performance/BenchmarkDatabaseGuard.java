package com.banking.performance;

public final class BenchmarkDatabaseGuard {

    private BenchmarkDatabaseGuard() {
    }

    public static void requireDedicatedTestDatabase(
            String configuredUrl,
            String selectedDatabase) {
        requireDedicatedTestDatabaseUrl(configuredUrl);
        if (!"banking_test_db".equals(selectedDatabase)) {
            throw new IllegalStateException(
                    "Benchmark aborted because SELECT DATABASE() did not return banking_test_db");
        }
    }

    public static void requireDedicatedTestDatabaseUrl(String configuredUrl) {
        if (configuredUrl == null
                || !configuredUrl.matches("jdbc:mysql://[^/]+/banking_test_db(?:\\?.*)?")) {
            throw new IllegalStateException(
                    "Database URL must select the dedicated banking_test_db database");
        }
    }
}
