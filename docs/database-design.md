# Database Design

The database uses MySQL 8.4 with InnoDB and Spring JDBC. Monetary values use
fixed-point `DECIMAL(19,2)` columns rather than binary floating point.

## Entity relationships

```mermaid
erDiagram
    CUSTOMERS ||--o{ ACCOUNTS : owns
    ACCOUNTS o{--o{ TRANSACTIONS : participates
    TRANSACTIONS ||--o{ TRANSACTION_AUDIT : audited_by
    TRANSACTIONS ||--o{ FAILED_TRANSACTIONS : failed_or_rejected_by
    CUSTOMERS ||--o| CUSTOMER_USERS : authenticates

    CUSTOMERS {
        varchar customer_id PK
        varchar full_name
        varchar email UK
        varchar phone
    }
    ACCOUNTS {
        varchar account_id PK
        varchar customer_id FK
        varchar account_type
        decimal balance
        varchar status
    }
    TRANSACTIONS {
        varchar transaction_id PK
        varchar transaction_type
        decimal amount
        varchar source_account_id FK
        varchar destination_account_id FK
        varchar status
    }
    TRANSACTION_AUDIT {
        bigint audit_id PK
        varchar transaction_id FK
        varchar event_type
        varchar thread_name
        bigint duration_ms
    }
    FAILED_TRANSACTIONS {
        bigint failure_id PK
        varchar transaction_id FK
        varchar error_category
        varchar failure_reason
    }
    TRANSACTION_ATTEMPTS {
        varchar attempt_id PK
        varchar transaction_id
        varchar operation
        varchar outcome
        varchar thread_name
        bigint duration_ms
    }
    ADMIN_USERS {
        varchar admin_id PK
        varchar username UK
        varchar password_hash
        varchar role
        boolean enabled
    }
    CUSTOMER_USERS {
        varchar user_id PK
        varchar customer_id FK_UK
        varchar username UK
        varchar password_hash
        varchar role
        boolean enabled
    }
```

`transaction_attempts` has no relationship to `transactions` in the schema.
This is intentional: duplicate, rejected and uncertain attempts may not have
a committed financial row.

## Tables

### customers

- `customer_id VARCHAR(36)` primary key.
- `full_name VARCHAR(120)` required.
- `email VARCHAR(254)` required and unique.
- `phone VARCHAR(30)` optional.
- `created_at TIMESTAMP`.

### accounts

- `account_id VARCHAR(36)` primary key.
- `customer_id VARCHAR(36)` foreign key to `customers`.
- `account_type VARCHAR(30)`.
- `balance DECIMAL(19,2)` with `CHECK (balance >= 0)`.
- `status` constrained to `ACTIVE`, `INACTIVE` or `FROZEN`.

### transactions

- `transaction_id VARCHAR(64)` primary key and idempotency key.
- Type constrained to `DEPOSIT`, `WITHDRAWAL` or `TRANSFER`.
- Amount is positive with `DECIMAL(19,2)`.
- Source and destination are optional account foreign keys.
- Status is `PENDING`, `SUCCESS`, `FAILED` or `REJECTED`.
- Source/destination different check prevents self-transfers.

### transaction_audit

- Auto-increment audit ID.
- Foreign key to `transactions.transaction_id`.
- Records event type, timestamp, worker thread name, duration and details.

### failed_transactions

- Auto-increment failure ID.
- Foreign key to `transactions.transaction_id`.
- Records error category and failure reason.

### transaction_attempts

- `attempt_id VARCHAR(64)` primary key.
- Optional `transaction_id`, account IDs and outcome fields.
- Operation values: `DEPOSIT`, `WITHDRAWAL`, `TRANSFER`, `UNKNOWN`.
- Outcomes: `SUCCESS`, `REJECTED`, `DUPLICATE`, `REQUEST_REJECTED`,
  `FAILED`, `UNCERTAIN`.

### admin_users

- `admin_id VARCHAR(40)` primary key. Generated IDs are `ADM-` plus UUID.
- Unique username and BCrypt `password_hash`.
- Role is constrained to `ROLE_ADMIN`.

### customer_users

- `user_id VARCHAR(40)` primary key. Generated IDs are `CUS-` plus UUID.
- `customer_id VARCHAR(36)` foreign key and unique.
- Unique username and BCrypt `password_hash`.
- Role is constrained to `ROLE_CUSTOMER`.

## Referential integrity

Accounts reference customers. Transactions reference account rows through
optional source/destination foreign keys. Audit and failure records reference
the transaction ID. Customer credentials reference an existing customer.

## Indexing

`database/indexes.sql` defines:

- `idx_accounts_customer(customer_id)`.
- Transaction creation-time and type/status indexes.
- Source/destination account plus created-time indexes.
- Audit and failure transaction indexes.
- Transaction-attempt created, transaction and outcome indexes.

The reporting migration adds
`idx_transactions_status_created_type(status, created_at, transaction_type)`
conditionally. Existing indexes were not benchmarked as before/after speedups.

## Locking and constraints

Money movement uses `SELECT ... FOR UPDATE` and deterministic transfer lock
ordering. `balance >= 0` is an additional database guard. Unique transaction
IDs and account/check constraints prevent duplicate impact and invalid states.
