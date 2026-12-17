# Entity-Relationship Diagram

```mermaid
erDiagram
    CUSTOMERS ||--o{ ACCOUNTS : owns
    ACCOUNTS o{--o{ TRANSACTIONS : participates
    TRANSACTIONS ||--o{ TRANSACTION_AUDIT : has
    TRANSACTIONS ||--o{ FAILED_TRANSACTIONS : has
    CUSTOMERS ||--o| CUSTOMER_USERS : authenticates

    CUSTOMERS {
        varchar customer_id PK
        varchar full_name
        varchar email UK
    }
    ACCOUNTS {
        varchar account_id PK
        varchar customer_id FK
        decimal balance
        varchar status
    }
    TRANSACTIONS {
        varchar transaction_id PK
        varchar transaction_type
        decimal amount
        varchar status
        varchar source_account_id FK
        varchar destination_account_id FK
    }
    TRANSACTION_AUDIT {
        bigint audit_id PK
        varchar transaction_id FK
        varchar event_type
    }
    FAILED_TRANSACTIONS {
        bigint failure_id PK
        varchar transaction_id FK
        varchar error_category
    }
    TRANSACTION_ATTEMPTS {
        varchar attempt_id PK
        varchar transaction_id
        varchar outcome
    }
    CUSTOMER_USERS {
        varchar user_id PK
        varchar customer_id FK_UK
        varchar username UK
    }
    ADMIN_USERS {
        varchar admin_id PK
        varchar username UK
    }
```

See [database-design.md](database-design.md) for complete column, constraint
and index documentation.
