# Banking and Administrator Entity Relationships

```text
customers
  1  --------  * accounts
                  |
                  +----< transactions.source_account_id
                  |
                  +----< transactions.destination_account_id

transactions 1 ---- * transaction_audit
transactions 1 ---- * failed_transactions

admin_users
  (independent administrator credential entity)
```

`admin_users` has no foreign key or artificial relationship to banking
transactions, accounts, customers, audit records, or attempt records. It
exists solely for administrator authentication and role authorization.
