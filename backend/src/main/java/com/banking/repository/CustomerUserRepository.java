package com.banking.repository;

import com.banking.model.CustomerUser;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class CustomerUserRepository {

    private final JdbcTemplate jdbcTemplate;

    public CustomerUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<CustomerUser> findByUsername(String username) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(
                    """
                            SELECT user_id, customer_id, username, password_hash, role, enabled
                            FROM customer_users
                            WHERE username = ?
                            """,
                    (rs, row) -> new CustomerUser(
                            rs.getString("user_id"),
                            rs.getString("customer_id"),
                            rs.getString("username"),
                            rs.getString("password_hash"),
                            rs.getString("role"),
                            rs.getBoolean("enabled")),
                    username));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public Optional<CustomerUser> findByCustomerId(String customerId) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(
                    """
                            SELECT user_id, customer_id, username, password_hash, role, enabled
                            FROM customer_users
                            WHERE customer_id = ?
                            """,
                    (rs, row) -> new CustomerUser(
                            rs.getString("user_id"),
                            rs.getString("customer_id"),
                            rs.getString("username"),
                            rs.getString("password_hash"),
                            rs.getString("role"),
                            rs.getBoolean("enabled")),
                    customerId));
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public void insert(CustomerUser user) {
        jdbcTemplate.update(
                """
                        INSERT INTO customer_users
                            (user_id, customer_id, username, password_hash, role, enabled)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """,
                user.userId(),
                user.customerId(),
                user.username(),
                user.passwordHash(),
                user.role(),
                user.enabled());
    }
}
