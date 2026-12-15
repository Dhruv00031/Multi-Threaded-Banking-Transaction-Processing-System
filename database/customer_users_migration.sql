-- Safe, repeatable migration for customer portal credentials.
-- Select the intended database first. Existing customer and banking rows are untouched.
-- customers.customer_id is VARCHAR(36); the referenced column matches it exactly.

CREATE TABLE IF NOT EXISTS customer_users (
    user_id VARCHAR(40) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    username VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'ROLE_CUSTOMER',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_customer_users_username (username),
    UNIQUE KEY uk_customer_users_customer_id (customer_id),
    CONSTRAINT chk_customer_users_role CHECK (role = 'ROLE_CUSTOMER'),
    CONSTRAINT fk_customer_users_customer
        FOREIGN KEY (customer_id) REFERENCES customers (customer_id)
) ENGINE=InnoDB;
