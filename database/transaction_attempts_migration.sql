-- Phase 7B: append-only transaction-attempt traceability.
-- Safe for repeated application to an initialized MySQL database.
-- Apply explicitly to banking_db or banking_test_db; this script does not
-- create a database, reset balances, or modify existing financial tables.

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
        CHECK (duration_ms IS NULL OR duration_ms >= 0),
    INDEX idx_transaction_attempts_created (created_at),
    INDEX idx_transaction_attempts_transaction_created (transaction_id, created_at),
    INDEX idx_transaction_attempts_outcome_created (outcome, created_at)
) ENGINE=InnoDB;
