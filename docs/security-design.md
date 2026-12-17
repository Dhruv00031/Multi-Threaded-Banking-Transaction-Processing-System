# Administrator and Customer Authentication and Session Security

The maintained detailed security and authorization documentation is
[security.md](security.md).

## Authentication

Administrator credentials remain in `admin_users` and are loaded by
`CustomUserDetailsService`. Customer credentials are stored separately in
`customer_users`, linked one-to-one to an existing `customers` row, and loaded
by `CustomerUserDetailsService`. Both paths use BCrypt and server-side HTTP
sessions. `/api/auth/login` remains the administrator form-login endpoint;
`/api/customer/auth/login` is the customer-only endpoint. Both accept
`application/x-www-form-urlencoded` fields `username` and `password`. The
common login page selects the namespace-specific endpoint; role assignment
comes only from server-side credential records.

## Authorization and customer ownership

The security filter chain is deny-by-default. Public paths include the common
`/login.html`, static assets, `/api/auth/csrf`, and the two login endpoints.
Administrator banking pages and APIs require `ROLE_ADMIN`; only
`/customer.html` and `/api/customer/**` are available to `ROLE_CUSTOMER`.
`/api/auth/me` and logout are shared authenticated endpoints. All other API
routes remain administrator-only. Unauthenticated page requests redirect to
the login page; unauthenticated APIs receive JSON 401 and role failures return
403.

Customer APIs derive identity by resolving the authenticated username to its
customer mapping. Account queries include that customer ID in parameterized
SQL. Customer transaction history reuses the existing `UNION`-deduplicated
report query and omits the other participant's account IDs from its response.
For transfers, the existing worker-thread processor locks accounts in its
normal sorted `SELECT ... FOR UPDATE` order and verifies source ownership
against the locked account before recording or changing balances. This keeps
the ownership decision within the same transaction as the transfer. There is
no account ownership update endpoint. Existing atomic processing, duplicate
checks, audit, failure, attempt recording, and transfer lock ordering remain
in force.

## Provisioning and schema

Passwords are stored only as BCrypt hashes. Administrator provisioning
remains disabled by default and uses `ADMIN_BOOTSTRAP_ENABLED`,
`ADMIN_USERNAME`, `ADMIN_PASSWORD`, and `ADMIN_FULL_NAME`. Customer
provisioning is separately disabled by default and uses
`CUSTOMER_BOOTSTRAP_ENABLED`, `CUSTOMER_BOOTSTRAP_CUSTOMER_ID`,
`CUSTOMER_BOOTSTRAP_USERNAME`, and `CUSTOMER_BOOTSTRAP_PASSWORD`. It requires
an existing customer and a password of at least 12 characters and no more
than 72 UTF-8 bytes. Existing customer mappings are never overwritten.
Customer user IDs use `CUS-` plus a 36-character UUID (40 characters), matching
the `VARCHAR(40)` schema and migration. `customer_users.customer_id` is
`VARCHAR(36)`, matching the existing `customers.customer_id`.

Apply `database/customer_users_migration.sql` manually after selecting the
target database. It is repeatable and does not create customers or accounts.
To provision more than one customer, run the application once in non-web mode
per distinct existing customer ID and username; the README gives the commands.
Customer provisioning rejects usernames already present in either credential
table. No public registration, hardcoded password, or client-provided role
exists.

## Session, CSRF, and logging

Sessions use the JSESSIONID cookie with HttpOnly enabled and a 30-minute
inactivity timeout. Spring Security protects the administrator login with
session-fixation protection. Customer login rotates the session ID and saves
the authenticated security context in the same HTTP session. A currently
authenticated customer must sign out before switching accounts. Logout
invalidates the session and clears cookies. SameSite=Lax is configured;
`SESSION_COOKIE_SECURE=true` should be used behind HTTPS.

CSRF protection remains enabled. `/api/auth/csrf` issues a cookie-backed token
sent in the configured CSRF header for both login flows, logout, and financial
requests. Missing or invalid tokens receive 403 responses. `/api/auth/me`
returns only username, display name, role and, for customers, their own
customer ID. Passwords, hashes, cookies, tokens, and authentication bodies
are not logged. Login errors are generic.

## Limitations

This phase does not add MFA, password rotation, account lockout, centralized
identity, certificate authentication, distributed-session persistence,
public registration, or password reset. The customer portal provides basic
account and history views, not advanced statements. Production deployment
should terminate HTTPS, isolate MySQL credentials and sessions, restrict
network access, and provide operational log monitoring.
