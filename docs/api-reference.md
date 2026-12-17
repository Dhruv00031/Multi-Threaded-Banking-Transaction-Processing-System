# REST API Reference

Examples are synthetic and illustrative. CSRF header values and session
cookies are intentionally omitted.

## Authentication

### Get CSRF token

`GET /api/auth/csrf`

- Roles: public.
- Response: CSRF header name and token.

```json
{
  "headerName": "X-CSRF-TOKEN",
  "token": "<server-generated-synthetic-token>"
}
```

### Administrator login

`POST /api/auth/login`

- Content type: `application/x-www-form-urlencoded`.
- Fields: `username`, `password`.
- CSRF: required.
- Success: 200; sets an HTTP session.
- Failure: 401.

### Customer login

`POST /api/customer/auth/login`

- Content type: `application/x-www-form-urlencoded`.
- Fields: `username`, `password`.
- CSRF: required.
- Success: 200.
- Missing/invalid credentials: 401.
- Already authenticated with a different session role/account: 409.

Successful identity response:

```json
{
  "username": "customer-demo",
  "fullName": "Example Customer",
  "role": "ROLE_CUSTOMER",
  "customerId": "CUST-1001"
}
```

The `passwordHash` field is never returned.

### Current identity

`GET /api/auth/me`

- Role: authenticated.
- Success: 200 with the safe identity response above.

### Logout

`POST /api/auth/logout`

- Role: authenticated.
- CSRF: required.
- Success: 200.

## Administrator account/customer enquiry

### Account

`GET /api/accounts/{accountId}`

- Role: `ROLE_ADMIN`.
- Example: `/api/accounts/ACC-1001`.
- Success: account model fields.

```json
{
  "accountId": "ACC-1001",
  "customerId": "CUST-1001",
  "accountType": "SAVINGS",
  "balance": 10000.00,
  "status": "ACTIVE",
  "createdAt": "2026-01-01T12:00:00"
}
```

### Customer

`GET /api/customers/{customerId}`

- Role: `ROLE_ADMIN`.
- Success: customer model fields.

```json
{
  "customerId": "CUST-1001",
  "fullName": "Example Customer",
  "email": "customer@example.test",
  "phone": "9000001001",
  "createdAt": "2026-01-01T12:00:00"
}
```

## Administrator financial operations

All POST routes require `ROLE_ADMIN` and CSRF.

### Deposit

`POST /api/transactions/deposit`

```json
{
  "transactionId": "TXN-DEMO-001",
  "accountId": "ACC-1001",
  "amount": 125.50,
  "description": "Synthetic deposit"
}
```

Success: 201.

### Withdrawal

`POST /api/transactions/withdraw`

```json
{
  "transactionId": "TXN-DEMO-002",
  "accountId": "ACC-1001",
  "amount": 50.00,
  "description": "Synthetic withdrawal"
}
```

Success: 201.

### Transfer

`POST /api/transactions/transfer`

```json
{
  "transactionId": "TXN-DEMO-003",
  "sourceAccountId": "ACC-1001",
  "destinationAccountId": "ACC-1002",
  "amount": 75.25,
  "description": "Synthetic transfer"
}
```

Success: 201.

### Transaction response

Successful deposit, withdrawal and transfer responses use the
`TransactionResponse` structure:

```json
{
  "transactionId": "TXN-DEMO-003",
  "transactionType": "TRANSFER",
  "status": "SUCCESS",
  "amount": 75.25,
  "sourceAccountId": "ACC-1001",
  "destinationAccountId": "ACC-1002",
  "sourceBalance": 9924.75,
  "destinationBalance": 7575.25,
  "createdAt": "2026-01-01T12:00:00"
}
```

### Transaction enquiry

`GET /api/transactions/{transactionId}`

- Role: `ROLE_ADMIN`.
- Success: 200 with the persisted transaction model.
- Unknown ID: 404.

### Executor monitoring

`GET /api/transactions/executor/stats`

- Role: `ROLE_ADMIN`.
- No sensitive account data.

Representative fields:

```json
{
  "configuredWorkerCount": 5,
  "currentPoolSize": 5,
  "activeWorkerCount": 2,
  "queueSize": 3,
  "queueCapacity": 100,
  "submittedTaskCount": 100,
  "completedTaskCount": 97,
  "rejectedTaskCount": 0
}
```

## Customer APIs

All routes require `ROLE_CUSTOMER`.

### Profile

`GET /api/customer/profile`

### Owned accounts

`GET /api/customer/accounts`

`GET /api/customer/accounts/{accountId}`

The account-detail route rejects an account not owned by the authenticated
customer with 404.

### Transfer

`POST /api/customer/transfers`

Uses the same `TransferRequest` fields and requires CSRF.

### Paginated history

`GET /api/customer/transactions?page=0&size=20`

Returns a `PageResponse` with customer transaction response entries:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

## Financial reports

All report routes require `ROLE_ADMIN`.

| Method and route | Parameters |
|---|---|
| `GET /api/reports/top-accounts` | No parameters |
| `GET /api/reports/failure-reasons` | No parameters |
| `GET /api/reports/daily-transactions` | `fromDate`, `toDate` |
| `GET /api/reports/high-volume-accounts` | `minTransactions`, `page`, `size` |
| `GET /api/reports/customers/{customerId}/transactions` | `transactionType`, `status`, `fromDate`, `toDate`, `page`, `size` |

High-volume and customer history use zero-based pagination. Customer history
supports `DEPOSIT`, `WITHDRAWAL` or `TRANSFER` and `PENDING`, `SUCCESS`,
`FAILED` or `REJECTED`.

Representative page structure:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

## Administrator audit and analytics

### Audit records

`GET /api/admin/audit?transactionId=&eventType=&page=0&size=20`

All parameters are optional except pagination defaults.

### Transaction attempts

`GET /api/admin/attempts?transactionId=&operation=&outcome=&page=0&size=20`

Operation values and outcomes use the implementation enums:

- Operations: `DEPOSIT`, `WITHDRAWAL`, `TRANSFER`, `UNKNOWN`.
- Outcomes: `SUCCESS`, `REJECTED`, `DUPLICATE`, `REQUEST_REJECTED`,
  `FAILED`, `UNCERTAIN`.

### Benchmark analytics

`GET /api/admin/performance/benchmarks`

Returns a dashboard prepared from verified historical JSON evidence.
If evidence is unavailable, the API returns HTTP 503.

## Common status codes

| Status | Meaning |
|---|---|
| 200 | Read or authentication success |
| 201 | Financial operation accepted and result returned |
| 400 | Invalid body, parameter or validation constraint |
| 401 | Missing or invalid authentication |
| 403 | Missing role or invalid CSRF |
| 404 | Account, customer or transaction not found |
| 409 | Duplicate ID or insufficient-funds/insufficient-state conflict |
| 503 | Executor unavailable or uncertain interrupted outcome |
| 500 | Unhandled server error without internal details |
