# Authentication and Authorization

## Credential namespaces

The system has separate credential entities:

- `admin_users` for `ROLE_ADMIN`.
- `customer_users` for `ROLE_CUSTOMER`.

Both use BCrypt password hashes. Administrator login uses
`/api/auth/login`. Customer login uses `/api/customer/auth/login`. A shared
`/login.html` presents the customer tab by default and sends credentials to
the role-specific endpoint.

No role is accepted from a login request body or frontend state. The role
comes from the credential provider and server-side repository.

## Authentication sequence

```mermaid
sequenceDiagram
    actor User
    participant Page as Login page
    participant API as Login controller
    participant Provider as Authentication provider
    participant Repo as Credential repository
    participant Session as HTTP session
    participant CSRF as CSRF repository

    User->>Page: select customer or administrator
    Page->>API: GET /api/auth/csrf
    API->>CSRF: generate cookie-backed token
    CSRF-->>Page: header name and synthetic token
    Page->>API: POST credentials and CSRF token
    API->>Provider: authenticate namespace-specific token
    Provider->>Repo: load username and BCrypt hash
    Repo-->>Provider: enabled identity or no identity
    Provider-->>API: ROLE_CUSTOMER or ROLE_ADMIN
    API->>Session: rotate/fixate session and save context
    API->>CSRF: renew CSRF token
    API-->>User: safe identity response
```

Administrator authentication uses the Spring DAO provider.
Customer authentication uses a custom provider that also rejects usernames
present in `admin_users`, enforcing a cross-namespace identity check.

## Session and CSRF

- Session timeout is 30 minutes.
- JSESSIONID is HttpOnly.
- SameSite is `Lax`.
- HTTPS-only cookie mode is available through `SESSION_COOKIE_SECURE=true`.
- Customer login changes the session ID using
  `ChangeSessionIdAuthenticationStrategy`.
- Administrator form login has session-fixation protection.
- Maximum concurrent sessions is one.
- Logout invalidates the session, clears authentication and deletes session
  cookies.
- `/api/auth/csrf` provides the CSRF header name and token.
- State-changing financial and logout requests require CSRF.

## Authorization matrix

| Resource | Anonymous | Customer | Administrator |
|---|---:|---:|---:|
| Login page and static assets | Allowed | Allowed | Allowed |
| CSRF endpoint | Allowed | Allowed | Allowed |
| `/api/auth/me`, logout | Deny | Allowed | Allowed |
| `/customer.html`, `/api/customer/**` | Deny | Allowed | Deny |
| Reports pages/APIs | Deny | Deny | Allowed |
| Audit/attempt/benchmark APIs | Deny | Deny | Allowed |
| Account/customer admin pages/APIs | Deny | Deny | Allowed |
| Deposit/withdraw/transfer admin APIs | Deny | Deny | Allowed |
| All unmatched routes | Deny | Deny | Deny |

Unauthenticated page requests redirect to `/login.html`. Unauthenticated APIs
normally receive JSON 401. Authenticated wrong-role requests receive 403.

## Customer ownership

`CustomerPortalService` derives a customer ID from the authenticated username.
Its account and history queries use that server-side ID.

For customer transfers, `TransactionProcessor.lockAccounts` acquires account
row locks, sorted by account ID, and verifies that the locked source account
belongs to the owner customer ID before a debit or transaction success.

This ownership decision occurs inside the same worker/database transaction as
the transfer. Frontend account dropdowns or hidden fields are not authoritative.

The real-MySQL `MySqlCustomerOwnershipIT` passed and verified:

- a legitimate customer transfer succeeds;
- a customer attempting to use another customer's source account receives
  404-style account-not-found behavior;
- no unauthorized debit is applied;
- rejected audit/failure/attempt records are persisted; and
- the valid incoming transfer remains visible in the recipient's history.

## Provisioning

Provisioning is disabled by default:

- `ADMIN_BOOTSTRAP_ENABLED=false`
- `CUSTOMER_BOOTSTRAP_ENABLED=false`

Administrator provisioning requires an explicit username, password of at least
12 characters, and full name. Customer provisioning requires an existing
customer ID, valid username and password, and is limited to 72 BCrypt bytes.
Existing credential mappings are not overwritten.

Use `database/admin_users_migration.sql` and
`database/customer_users_migration.sql` manually before using bootstrap.
Passwords are never stored in migration SQL or source files.

## Limitations

The current implementation does not provide:

- public customer registration;
- MFA or device trust;
- password recovery or reset;
- account lockout/rate-limited identity controls;
- distributed session storage;
- certificate-backed authentication; or
- password policy administration.

These should be addressed in a production design rather than added ad hoc.
