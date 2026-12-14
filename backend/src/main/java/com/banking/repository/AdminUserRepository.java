package com.banking.repository;

import com.banking.model.AdminUser;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class AdminUserRepository {

    private final JdbcTemplate jdbcTemplate;

    public AdminUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<AdminUser> findByUsername(String username) {
        try {
            AdminUser user = jdbcTemplate.queryForObject(
                    """
                            SELECT admin_id, username, password_hash, full_name, role, enabled
                            FROM admin_users
                            WHERE username = ?
                            """,
                    (resultSet, rowNumber) -> new AdminUser(
                            resultSet.getString("admin_id"),
                            resultSet.getString("username"),
                            resultSet.getString("password_hash"),
                            resultSet.getString("full_name"),
                            resultSet.getString("role"),
                            resultSet.getBoolean("enabled")),
                    username);
            return Optional.ofNullable(user);
        } catch (EmptyResultDataAccessException exception) {
            return Optional.empty();
        }
    }

    public void insert(AdminUser user) {
        jdbcTemplate.update(
                """
                        INSERT INTO admin_users
                            (admin_id, username, password_hash, full_name, role, enabled)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """,
                user.adminId(),
                user.username(),
                user.passwordHash(),
                user.fullName(),
                user.role(),
                user.enabled());
    }
}
