# Banking, Customer Login, and Administrator Entity Relationships

```text
customers
  1  --------  * accounts
                  |
                  +----< transactions.source_account_id
                  |
                  +----< transactions.destination_account_id

customers 1 ---- 0..1 customer_users
                  (unique customer_id; customer login credentials)

transactions 1 ---- * transaction_audit
transactions 1 ---- * failed_transactions

admin_users
  (independent administrator credential entity)
```

`admin_users` has no foreign key or artificial relationship to banking
transactions, accounts, customers, audit records, or attempt records. It
exists solely for administrator authentication and role authorization.
`customer_users.customer_id` has a foreign key to `customers.customer_id` and
is unique, allowing at most one customer login for each existing customer.
It stores authentication data only; it does not create or own financial
accounts independently.
