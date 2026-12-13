package com.banking.performance;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

public final class BenchmarkDatabaseMonitor {

    private static final String STATUS_QUERY = """
            SHOW GLOBAL STATUS
            WHERE Variable_name IN (
                'Innodb_row_lock_waits',
                'Innodb_row_lock_time',
                'Innodb_deadlocks'
            )
            """;

    private final JdbcTemplate jdbcTemplate;

    public BenchmarkDatabaseMonitor(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public DatabaseCounterSnapshot snapshot() {
        try {
            Map<String, Long> counters = new LinkedHashMap<>();
            jdbcTemplate.query(STATUS_QUERY, resultSet -> {
                counters.put(
                        resultSet.getString("Variable_name"),
                        Long.parseLong(resultSet.getString("Value")));
            });
            return new DatabaseCounterSnapshot(true, null, counters);
        } catch (DataAccessException | NumberFormatException exception) {
            return new DatabaseCounterSnapshot(
                    false,
                    exception.getClass().getSimpleName(),
                    Map.of());
        }
    }

    public DatabaseCounterSnapshot delta(
            DatabaseCounterSnapshot before,
            DatabaseCounterSnapshot after) {
        if (!before.available() || !after.available()) {
            return new DatabaseCounterSnapshot(
                    false,
                    "One or both global status snapshots were unavailable",
                    Map.of());
        }
        Map<String, Long> deltas = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : before.counters().entrySet()) {
            Long afterValue = after.counters().get(entry.getKey());
            if (afterValue == null || afterValue < entry.getValue()) {
                return new DatabaseCounterSnapshot(
                        false,
                        "A global status counter was missing or reset",
                        Map.of());
            }
            deltas.put(entry.getKey(), afterValue - entry.getValue());
        }
        return new DatabaseCounterSnapshot(true, null, deltas);
    }
}
