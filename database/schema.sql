CREATE TABLE IF NOT EXISTS customers (
    customer_id VARCHAR(36) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(30),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (customer_id),
    UNIQUE KEY uk_customers_email (email)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS accounts (
    account_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    account_type VARCHAR(30) NOT NULL DEFAULT 'SAVINGS',
    balance DECIMAL(19, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (account_id),
    CONSTRAINT chk_accounts_balance_nonnegative CHECK (balance >= 0),
    CONSTRAINT chk_accounts_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'FROZEN')),
    CONSTRAINT fk_accounts_customer
        FOREIGN KEY (customer_id) REFERENCES customers (customer_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS transactions (
    transaction_id VARCHAR(64) NOT NULL,
    transaction_type VARCHAR(20) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    source_account_id VARCHAR(36),
    destination_account_id VARCHAR(36),
    status VARCHAR(20) NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (transaction_id),
    CONSTRAINT chk_transactions_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_transactions_type
        CHECK (transaction_type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
    CONSTRAINT chk_transactions_status
        CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'REJECTED')),
    CONSTRAINT chk_transactions_different_accounts
        CHECK (
            source_account_id IS NULL
            OR destination_account_id IS NULL
            OR source_account_id <> destination_account_id
        ),
    CONSTRAINT fk_transactions_source_account
        FOREIGN KEY (source_account_id) REFERENCES accounts (account_id),
    CONSTRAINT fk_transactions_destination_account
        FOREIGN KEY (destination_account_id) REFERENCES accounts (account_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS transaction_audit (
    audit_id BIGINT NOT NULL AUTO_INCREMENT,
    transaction_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(40) NOT NULL,
    event_timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    thread_name VARCHAR(100),
    duration_ms BIGINT,
    details VARCHAR(500),
    PRIMARY KEY (audit_id),
    CONSTRAINT fk_audit_transaction
        FOREIGN KEY (transaction_id) REFERENCES transactions (transaction_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS failed_transactions (
    failure_id BIGINT NOT NULL AUTO_INCREMENT,
    transaction_id VARCHAR(64) NOT NULL,
    error_category VARCHAR(100) NOT NULL,
    failure_reason VARCHAR(1000) NOT NULL,
    failed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (failure_id),
    CONSTRAINT fk_failed_transaction
        FOREIGN KEY (transaction_id) REFERENCES transactions (transaction_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS transaction_attempts (
    attempt_id VARCHAR(64) NOT NULL,
    transaction_id VARCHAR(64),
    operation VARCHAR(20) NOT NULL,
    source_account_id VARCHAR(36),
    destination_account_id VARCHAR(36),
    outcome VARCHAR(30) NOT NULL,
    error_category VARCHAR(100),
    failure_reason VARCHAR(1000),
    thread_name VARCHAR(100),
    duration_ms BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (attempt_id),
    CONSTRAINT chk_transaction_attempt_operation
        CHECK (operation IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'UNKNOWN')),
    CONSTRAINT chk_transaction_attempt_outcome
        CHECK (outcome IN (
            'SUCCESS',
            'REJECTED',
            'DUPLICATE',
            'REQUEST_REJECTED',
            'FAILED',
            'UNCERTAIN'
        )),
    CONSTRAINT chk_transaction_attempt_duration
        CHECK (duration_ms IS NULL OR duration_ms >= 0)
) ENGINE=InnoDB;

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
