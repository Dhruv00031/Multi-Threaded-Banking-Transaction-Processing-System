package com.banking.repository;

import com.banking.dto.report.CustomerTransactionHistoryRow;
import com.banking.dto.report.DailyTransactionReportRow;
import com.banking.dto.report.FailureReasonReportRow;
import com.banking.dto.report.HighVolumeAccountReportRow;
import com.banking.dto.report.TopAccountReportRow;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Repository
public class ReportRepository {

    private static final String ACCOUNT_ACTIVITY_CTE = """
            WITH account_activity AS (
                SELECT transaction_id, source_account_id AS account_id, amount
                FROM transactions
                WHERE status = 'SUCCESS'
                  AND transaction_type IN ('WITHDRAWAL', 'TRANSFER')
                  AND source_account_id IS NOT NULL
                UNION
                SELECT transaction_id, destination_account_id AS account_id, amount
                FROM transactions
                WHERE status = 'SUCCESS'
                  AND transaction_type IN ('DEPOSIT', 'TRANSFER')
                  AND destination_account_id IS NOT NULL
            )
            """;

    private static final RowMapper<TopAccountReportRow> TOP_ACCOUNT_MAPPER = (rs, row) ->
            new TopAccountReportRow(
                    rs.getString("account_id"),
                    rs.getString("customer_id"),
                    rs.getString("customer_name"),
                    rs.getLong("successful_transaction_count"),
                    rs.getBigDecimal("total_successful_transaction_amount"));

    private static final RowMapper<FailureReasonReportRow> FAILURE_REASON_MAPPER = (rs, row) ->
            new FailureReasonReportRow(
                    rs.getString("error_category"),
                    rs.getString("failure_reason"),
                    rs.getString("transaction_status"),
                    rs.getLong("failed_transaction_count"));

    private static final RowMapper<DailyTransactionReportRow> DAILY_REPORT_MAPPER = (rs, row) ->
            new DailyTransactionReportRow(
                    rs.getDate("transaction_date").toLocalDate(),
                    TransactionType.valueOf(rs.getString("transaction_type")),
                    rs.getLong("successful_transaction_count"),
                    rs.getBigDecimal("total_successful_transaction_amount"));

    private static final RowMapper<HighVolumeAccountReportRow> HIGH_VOLUME_MAPPER = (rs, row) ->
            new HighVolumeAccountReportRow(
                    rs.getString("account_id"),
                    rs.getString("customer_id"),
                    rs.getString("customer_name"),
                    rs.getLong("successful_transaction_count"),
                    rs.getBigDecimal("total_successful_transaction_amount"));

    private static final RowMapper<CustomerTransactionHistoryRow> CUSTOMER_HISTORY_MAPPER =
            (rs, row) -> new CustomerTransactionHistoryRow(
                    rs.getString("transaction_id"),
                    TransactionType.valueOf(rs.getString("transaction_type")),
                    rs.getBigDecimal("amount"),
                    rs.getString("source_account_id"),
                    rs.getString("destination_account_id"),
                    TransactionStatus.valueOf(rs.getString("status")),
                    rs.getString("description"),
                    rs.getTimestamp("created_at").toLocalDateTime());

    private final JdbcTemplate jdbcTemplate;

    public ReportRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<TopAccountReportRow> findTopAccounts() {
        String sql = ACCOUNT_ACTIVITY_CTE + """
                SELECT a.account_id,
                       a.customer_id,
                       c.full_name AS customer_name,
                       COUNT(*) AS successful_transaction_count,
                       SUM(aa.amount) AS total_successful_transaction_amount
                FROM account_activity aa
                JOIN accounts a ON a.account_id = aa.account_id
                JOIN customers c ON c.customer_id = a.customer_id
                GROUP BY a.account_id, a.customer_id, c.full_name
                ORDER BY successful_transaction_count DESC, a.account_id ASC
                LIMIT 10
                """;
        return jdbcTemplate.query(sql, TOP_ACCOUNT_MAPPER);
    }

    public List<FailureReasonReportRow> findFailureReasons() {
        String sql = """
                SELECT ft.error_category,
                       ft.failure_reason,
                       t.status AS transaction_status,
                       COUNT(DISTINCT ft.transaction_id) AS failed_transaction_count
                FROM failed_transactions ft
                JOIN transactions t ON t.transaction_id = ft.transaction_id
                WHERE t.status IN ('FAILED', 'REJECTED')
                GROUP BY ft.error_category, ft.failure_reason, t.status
                ORDER BY failed_transaction_count DESC,
                         ft.error_category ASC,
                         ft.failure_reason ASC,
                         t.status ASC
                """;
        return jdbcTemplate.query(sql, FAILURE_REASON_MAPPER);
    }

    public List<DailyTransactionReportRow> findDailyTransactions(
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive) {
        StringBuilder sql = new StringBuilder("""
                SELECT DATE(t.created_at) AS transaction_date,
                       t.transaction_type,
                       COUNT(*) AS successful_transaction_count,
                       SUM(t.amount) AS total_successful_transaction_amount
                FROM transactions t
                WHERE t.status = 'SUCCESS'
                """);
        List<Object> parameters = new ArrayList<>();
        appendDateFilters(sql, parameters, fromInclusive, toExclusive);
        sql.append("""
                 GROUP BY DATE(t.created_at), t.transaction_type
                 ORDER BY transaction_date DESC, t.transaction_type ASC
                """);
        return jdbcTemplate.query(sql.toString(), DAILY_REPORT_MAPPER, parameters.toArray());
    }

    public long countHighVolumeAccounts(long minTransactions) {
        String sql = ACCOUNT_ACTIVITY_CTE + """
                SELECT COUNT(*)
                FROM (
                    SELECT a.account_id
                    FROM account_activity aa
                    JOIN accounts a ON a.account_id = aa.account_id
                    GROUP BY a.account_id
                    HAVING COUNT(*) > ?
                ) account_totals
                """;
        Long count = jdbcTemplate.queryForObject(sql, Long.class, minTransactions);
        return count == null ? 0 : count;
    }

    public List<HighVolumeAccountReportRow> findHighVolumeAccounts(
            long minTransactions,
            int limit,
            long offset) {
        String sql = ACCOUNT_ACTIVITY_CTE + """
                SELECT a.account_id,
                       a.customer_id,
                       c.full_name AS customer_name,
                       COUNT(*) AS successful_transaction_count,
                       SUM(aa.amount) AS total_successful_transaction_amount
                FROM account_activity aa
                JOIN accounts a ON a.account_id = aa.account_id
                JOIN customers c ON c.customer_id = a.customer_id
                GROUP BY a.account_id, a.customer_id, c.full_name
                HAVING COUNT(*) > ?
                ORDER BY successful_transaction_count DESC, a.account_id ASC
                LIMIT ? OFFSET ?
                """;
        return jdbcTemplate.query(
                sql,
                HIGH_VOLUME_MAPPER,
                minTransactions,
                limit,
                offset);
    }

    public long countCustomerTransactions(
            String customerId,
            TransactionType transactionType,
            TransactionStatus status,
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive) {
        StringBuilder sql = new StringBuilder(customerHistoryCte()).append("""
                SELECT COUNT(*)
                FROM customer_transactions ct
                JOIN transactions t ON t.transaction_id = ct.transaction_id
                WHERE 1 = 1
                """);
        List<Object> parameters = customerIdParameters(customerId);
        appendCustomerFilters(sql, parameters, transactionType, status, fromInclusive, toExclusive);
        Long count = jdbcTemplate.queryForObject(
                sql.toString(),
                Long.class,
                parameters.toArray());
        return count == null ? 0 : count;
    }

    public List<CustomerTransactionHistoryRow> findCustomerTransactions(
            String customerId,
            TransactionType transactionType,
            TransactionStatus status,
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive,
            int limit,
            long offset) {
        StringBuilder sql = new StringBuilder(customerHistoryCte())
                .append("""
                        SELECT t.transaction_id,
                               t.transaction_type,
                               t.amount,
                               t.source_account_id,
                               t.destination_account_id,
                               t.status,
                               t.description,
                               t.created_at
                        FROM customer_transactions ct
                        JOIN transactions t ON t.transaction_id = ct.transaction_id
                        WHERE 1 = 1
                        """);
        List<Object> parameters = customerIdParameters(customerId);
        appendCustomerFilters(sql, parameters, transactionType, status, fromInclusive, toExclusive);
        sql.append("""
                 ORDER BY t.created_at DESC, t.transaction_id DESC
                 LIMIT ? OFFSET ?
                """);
        parameters.add(limit);
        parameters.add(offset);
        return jdbcTemplate.query(sql.toString(), CUSTOMER_HISTORY_MAPPER, parameters.toArray());
    }

    private String customerHistoryCte() {
        return """
                WITH customer_transactions AS (
                    SELECT t.transaction_id
                    FROM accounts a
                    JOIN transactions t ON t.source_account_id = a.account_id
                    WHERE a.customer_id = ?
                    UNION
                    SELECT t.transaction_id
                    FROM accounts a
                    JOIN transactions t ON t.destination_account_id = a.account_id
                    WHERE a.customer_id = ?
                )
                """;
    }

    private List<Object> customerIdParameters(String customerId) {
        return new ArrayList<>(List.of(customerId, customerId));
    }

    private void appendCustomerFilters(
            StringBuilder sql,
            List<Object> parameters,
            TransactionType transactionType,
            TransactionStatus status,
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive) {
        if (transactionType != null) {
            sql.append(" AND t.transaction_type = ?");
            parameters.add(transactionType.name());
        }
        if (status != null) {
            sql.append(" AND t.status = ?");
            parameters.add(status.name());
        }
        appendDateFilters(sql, parameters, fromInclusive, toExclusive);
    }

    private void appendDateFilters(
            StringBuilder sql,
            List<Object> parameters,
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive) {
        if (fromInclusive != null) {
            sql.append(" AND t.created_at >= ?");
            parameters.add(fromInclusive);
        }
        if (toExclusive != null) {
            sql.append(" AND t.created_at < ?");
            parameters.add(toExclusive);
        }
    }
}
