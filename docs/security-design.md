# Administrator Authentication and Session Security

## Authentication flow

Administrator credentials are stored in the `admin_users` table and loaded by
`CustomUserDetailsService` through `AdminUserRepository` using `JdbcTemplate`.
Spring Security's form-login filter performs username/password authentication
with a BCrypt `PasswordEncoder`. The frontend posts `application/x-www-form-urlencoded`
fields named `username` and `password` to `/api/auth/login`.

On success, Spring creates or fixes the server-side HTTP session and returns
the authenticated username, full name, and `ROLE_ADMIN`. Failed credentials
return the same generic 401 response for unknown users and invalid passwords.

## Authorization

The security filter chain is deny-by-default. Public paths are limited to
`/login.html`, static login/CSS/JavaScript assets, `/api/auth/csrf`, and
`/api/auth/login`. Dashboard HTML, banking pages, `/api/**`, and report APIs
require `ROLE_ADMIN`. Unauthenticated browser page requests redirect to the
login page; API requests receive JSON 401 responses.

## Password and administrator provisioning

Passwords are stored only as BCrypt hashes. Provisioning is disabled by
default and requires `ADMIN_BOOTSTRAP_ENABLED=true` plus valid `ADMIN_USERNAME`,
`ADMIN_PASSWORD`, and `ADMIN_FULL_NAME` values. Existing usernames are never
password-reset or overwritten during provisioning. Weak bootstrap passwords
and missing credentials cause startup failure only when explicit provisioning
is enabled.

## Session and CSRF

Sessions use the JSESSIONID cookie with HttpOnly enabled and a 30-minute
inactivity timeout. Spring Security performs session-fixation protection;
logout invalidates the session and clears authentication/cookies. The
SameSite=Lax cookie setting and local HTTP-compatible secure-cookie default
are configurable. `SESSION_COOKIE_SECURE=true` should be used behind HTTPS.

Spring Security CSRF protection remains enabled. `/api/auth/csrf` issues a
cookie-backed token that the frontend sends in `X-CSRF-TOKEN` for login,
logout, deposits, withdrawals, transfers, and other state-changing requests.
Missing or invalid tokens receive 403 responses. GET requests stay read-only.

## Logging and browser behavior

Security events use SLF4J and record event type, safe username, path, and
thread where appropriate. Passwords, password hashes, cookies, CSRF tokens,
and authentication bodies are not logged. Protected pages call `/api/auth/me`,
redirect expired sessions to login, and display the administrator name.
Logout is an explicit CSRF-protected request.

## Limitations

This phase provides server-side session authentication and authorization. It
does not add MFA, password rotation, account lockout, centralized identity,
certificate authentication, or distributed-session persistence. Production
deployment should terminate HTTPS, isolate MySQL credentials and sessions,
restrict network access, and provide operational log monitoring.
