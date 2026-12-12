package com.banking.repository;

import com.banking.model.TransactionAttempt;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TransactionAttemptRepository {

    private final JdbcTemplate jdbcTemplate;

    public TransactionAttemptRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(TransactionAttempt attempt) {
        jdbcTemplate.update(
                "INSERT INTO transaction_attempts "
                        + "(attempt_id, transaction_id, operation, source_account_id, "
                        + "destination_account_id, outcome, error_category, failure_reason, "
                        + "thread_name, duration_ms) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                attempt.attemptId(),
                attempt.transactionId(),
                attempt.operation(),
                attempt.sourceAccountId(),
                attempt.destinationAccountId(),
                attempt.outcome().name(),
                attempt.errorCategory(),
                attempt.failureReason(),
                attempt.threadName(),
                attempt.durationMs());
    }
}
