package com.banking.performance;

public final class BenchmarkDatabaseGuard {

    private BenchmarkDatabaseGuard() {
    }

    public static void requireDedicatedTestDatabase(
            String configuredUrl,
            String selectedDatabase) {
        if (configuredUrl == null
                || !configuredUrl.matches(
                "jdbc:mysql://[^/]+/banking_test_db(?:\\?.*)?")) {
            throw new IllegalStateException(
                    "Benchmark DB_URL must select the dedicated banking_test_db database");
        }
        if (!"banking_test_db".equals(selectedDatabase)) {
            throw new IllegalStateException(
                    "Benchmark aborted because SELECT DATABASE() did not return banking_test_db");
        }
    }
}
