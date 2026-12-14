-- Safe, repeatable migration for database-backed administrator accounts.
-- Run this script manually after selecting the intended database.
-- It does not insert credentials or modify existing banking tables.

CREATE TABLE IF NOT EXISTS admin_users (
    admin_id VARCHAR(40) NOT NULL,
    username VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'ROLE_ADMIN',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (admin_id),
    UNIQUE KEY uk_admin_users_username (username),
    CONSTRAINT chk_admin_users_role CHECK (role = 'ROLE_ADMIN')
) ENGINE=InnoDB;

-- Upgrade installations created by the original VARCHAR(36) definition.
-- Leave wider existing columns unchanged. This ALTER preserves all rows,
-- indexes, and constraints and is safe to repeat.
SET @admin_id_column_length = (
    SELECT CHARACTER_MAXIMUM_LENGTH
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'admin_users'
      AND column_name = 'admin_id'
);

SET @admin_id_upgrade_sql = IF(
    @admin_id_column_length IS NOT NULL AND @admin_id_column_length < 40,
    'ALTER TABLE admin_users MODIFY COLUMN admin_id VARCHAR(40) NOT NULL',
    'SELECT 1'
);

PREPARE admin_id_upgrade_statement FROM @admin_id_upgrade_sql;
EXECUTE admin_id_upgrade_statement;
DEALLOCATE PREPARE admin_id_upgrade_statement;
