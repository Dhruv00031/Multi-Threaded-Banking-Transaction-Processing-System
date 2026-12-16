package com.banking.repository;

import com.banking.dto.admin.AdminAuditRecordResponse;
import com.banking.enums.TransactionAttemptOutcome;
import com.banking.model.TransactionAttempt;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

@Repository
public class AdminAuditRepository {

    private static final RowMapper<AdminAuditRecordResponse> AUDIT_MAPPER = (rs, row) ->
            new AdminAuditRecordResponse(
                    rs.getLong("audit_id"),
                    rs.getString("transaction_id"),
                    rs.getString("event_type"),
                    rs.getString("thread_name"),
                    rs.getObject("duration_ms", Long.class),
                    rs.getTimestamp("event_timestamp").toLocalDateTime());

    private static final RowMapper<TransactionAttempt> ATTEMPT_MAPPER = (rs, row) ->
            new TransactionAttempt(
                    rs.getString("attempt_id"),
                    rs.getString("transaction_id"),
                    rs.getString("operation"),
                    rs.getString("source_account_id"),
                    rs.getString("destination_account_id"),
                    TransactionAttemptOutcome.valueOf(rs.getString("outcome")),
                    rs.getString("error_category"),
                    null,
                    rs.getString("thread_name"),
                    rs.getObject("duration_ms", Long.class),
                    rs.getTimestamp("created_at").toLocalDateTime());

    private final JdbcTemplate jdbcTemplate;

    public AdminAuditRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long countAuditRecords(String transactionId, String eventType) {
        Query query = auditFilter("SELECT COUNT(*) FROM transaction_audit WHERE 1 = 1",
                transactionId, eventType);
        Long count = jdbcTemplate.queryForObject(query.sql(), Long.class, query.parameters().toArray());
        return count == null ? 0 : count;
    }

    public List<AdminAuditRecordResponse> findAuditRecords(
            String transactionId,
            String eventType,
            int limit,
            long offset) {
        Query query = auditFilter(
                "SELECT audit_id, transaction_id, event_type, thread_name, duration_ms, "
                        + "event_timestamp FROM transaction_audit WHERE 1 = 1",
                transactionId,
                eventType);
        String sql = query.sql() + " ORDER BY event_timestamp DESC, audit_id DESC LIMIT ? OFFSET ?";
        List<Object> parameters = new ArrayList<>(query.parameters());
        parameters.add(limit);
        parameters.add(offset);
        return jdbcTemplate.query(sql, AUDIT_MAPPER, parameters.toArray());
    }

    public long countAttempts(
            String transactionId,
            String operation,
            TransactionAttemptOutcome outcome) {
        Query query = attemptFilter(
                "SELECT COUNT(*) FROM transaction_attempts WHERE 1 = 1",
                transactionId,
                operation,
                outcome);
        Long count = jdbcTemplate.queryForObject(query.sql(), Long.class, query.parameters().toArray());
        return count == null ? 0 : count;
    }

    public List<TransactionAttempt> findAttempts(
            String transactionId,
            String operation,
            TransactionAttemptOutcome outcome,
            int limit,
            long offset) {
        Query query = attemptFilter(
                "SELECT attempt_id, transaction_id, operation, source_account_id, "
                        + "destination_account_id, outcome, error_category, "
                        + "thread_name, duration_ms, created_at FROM transaction_attempts "
                        + "WHERE 1 = 1",
                transactionId,
                operation,
                outcome);
        String sql = query.sql() + " ORDER BY created_at DESC, attempt_id DESC LIMIT ? OFFSET ?";
        List<Object> parameters = new ArrayList<>(query.parameters());
        parameters.add(limit);
        parameters.add(offset);
        return jdbcTemplate.query(sql, ATTEMPT_MAPPER, parameters.toArray());
    }

    private Query auditFilter(String base, String transactionId, String eventType) {
        StringBuilder sql = new StringBuilder(base);
        List<Object> parameters = new ArrayList<>();
        if (transactionId != null) {
            sql.append(" AND transaction_id = ?");
            parameters.add(transactionId);
        }
        if (eventType != null) {
            sql.append(" AND event_type = ?");
            parameters.add(eventType);
        }
        return new Query(sql.toString(), parameters);
    }

    private Query attemptFilter(
            String base,
            String transactionId,
            String operation,
            TransactionAttemptOutcome outcome) {
        StringBuilder sql = new StringBuilder(base);
        List<Object> parameters = new ArrayList<>();
        if (transactionId != null) {
            sql.append(" AND transaction_id = ?");
            parameters.add(transactionId);
        }
        if (operation != null) {
            sql.append(" AND operation = ?");
            parameters.add(operation);
        }
        if (outcome != null) {
            sql.append(" AND outcome = ?");
            parameters.add(outcome.name());
        }
        return new Query(sql.toString(), parameters);
    }

    private record Query(String sql, List<Object> parameters) {
    }
}
