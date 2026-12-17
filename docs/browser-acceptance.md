# Browser Acceptance Checklist

Browser results below distinguish actual browser observation, project-owner
manual evidence and unavailable tests. Project-owner-reported MySQL/browser
outcomes are marked PASS in the table only where that explicit evidence exists;
they are not represented as independent AI execution.

## Public and infrastructure observations

| ID | Role | Feature | Test steps | Expected result | Actual result | Status |
|---|---|---|---|---|---|---|
| PUB-001 | Anonymous | Common login page | Open `/login.html` | Customer and Admin options visible; Customer selected | Login page rendered at 1280px with Customer Login selected | PASS |
| PUB-002 | Anonymous | Protected admin page | Open `/` without authentication | Redirect to login | Redirected to `/login.html` | PASS |
| PUB-003 | Anonymous | Protected customer page | Open `/customer.html` without authentication | Redirect to login | Redirected to `/login.html` | PASS |
| PUB-004 | Anonymous | CSRF/identity initialization | Load login page | CSRF identity requests complete without exposing credentials | Login page loaded; unauthenticated `/api/auth/me` was 401 | PASS |

## Customer acceptance

| ID | Role | Feature | Test steps | Expected result | Actual result | Status |
|---|---|---|---|---|---|---|
| CUST-001 | Customer | Default login option | Open login page | Customer selected | Verified by browser snapshot | PASS |
| CUST-002 | Customer | Valid login | Provisioned customer1/login workflow | Customer session and `/customer.html` | Project owner reported a successful customer1 login | PASS |
| CUST-003 | Customer | Invalid login | Enter unknown username or wrong password | Generic invalid-credentials message | UI code is generic, but live authentication was not verified | NOT RUN |
| CUST-004 | Customer | Profile | Sign in and open My Profile | Authenticated customer name, ID, email and phone | Live data unavailable | NOT RUN |
| CUST-005 | Customer | Owned accounts | Open My Accounts | Only server-owned accounts and balances | Live data unavailable | NOT RUN |
| CUST-006 | Customer | Unauthorized account | Call `/api/customer/accounts/{anotherId}` | 404 and no account data | Security implementation inspected; browser not run | NOT RUN |
| CUST-007 | Customer | Successful transfer | Customer1 submitted 500.00 from ACC-1001 to ACC-1002 | 201/SUCCESS and balance updates | Owner reported 8500.00/10000.00 and one successful attempt | PASS |
| CUST-008 | Customer | Insufficient balance | Attempt a transfer above available balance | 409 and no balance mutation | Owner reported one insufficient-balance rejection | PASS |
| CUST-009 | Customer | Invalid amount | Submit zero, negative or malformed amount | Inline validation and no request | Live browser unavailable | NOT RUN |
| CUST-010 | Customer | Same-account transfer | Use owned account as both source and destination | Inline same-account rejection | Live browser unavailable | NOT RUN |
| CUST-011 | Customer | Missing destination | Enter an unknown account ID | 404 and no balance change | Owner reported one nonexistent-account rejection | PASS |
| CUST-012 | Customer | History | Open transaction history | Newest-first customer-linked rows | Live data unavailable | NOT RUN |
| CUST-013 | Customer | Pagination | Navigate Next/Previous | Correct zero-based pages and disabled edge buttons | Live data unavailable | NOT RUN |
| CUST-014 | Customer | Incoming/outgoing transfer | View one send and one receive | Both appear in customer history with correct direction/context | Live data unavailable | NOT RUN |
| CUST-015 | Customer | Transfer receipt | Complete transfer | Reference, status, amount, time and confirmation | Live browser unavailable | NOT RUN |
| CUST-016 | Customer | Duplicate submission | Confirm twice or resend the same intended reference | One financial effect | Owner reported two duplicate attempts; backend idempotency and UI correction inspected | PASS |
| CUST-017 | Customer | Logout | Click Logout | Session invalidated and login page shown | Live browser unavailable | NOT RUN |
| CUST-018 | Customer | Session expiration | Wait beyond session timeout or restart session | Protected page/API redirects or returns 401 | Live session unavailable | NOT RUN |
| CUST-019 | Customer | Admin page denial | Open `/` or `/reports.html` as customer | 403 or route denial | Security config inspected; live browser unavailable | NOT RUN |
| CUST-020 | Customer | Admin API denial | Call `/api/reports/top-accounts` or `/api/admin/audit` | 403 | Security config inspected; live browser unavailable | NOT RUN |

## Administrator acceptance

| ID | Role | Feature | Test steps | Expected result | Actual result | Status |
|---|---|---|---|---|---|---|
| ADM-001 | Admin | Login | Select Admin Login and enter the provisioned bank-admin identity | Administrator session and dashboard | Project owner reported a successful bank-admin login | PASS |
| ADM-002 | Admin | Identity display | Load dashboard | Administrator full name and role shown | Live browser unavailable | NOT RUN |
| ADM-003 | Admin | Navigation | Open all administrator pages | Consistent navigation and role | Live browser unavailable | NOT RUN |
| ADM-004 | Admin | Account enquiry | Search existing and nonexistent account IDs | Account details or sanitized 404 | Live database unavailable | NOT RUN |
| ADM-005 | Admin | Customer enquiry | Search existing and nonexistent customer IDs | Customer details or sanitized 404 | Live database unavailable | NOT RUN |
| ADM-006 | Admin | Deposit | Submit 1000.00 to ACC-1001 | 201/SUCCESS and updated balance | Project-owner manual evidence reported | PASS |
| ADM-007 | Admin | Withdrawal | Submit 500.00 from ACC-1001 | Success and updated balance | Project-owner manual evidence reported | PASS |
| ADM-008 | Admin | Transfer | Submit 500.00 from ACC-1002 to ACC-1001 | Atomic debit/credit and final balances | Project owner reported final balances of 9500.00 in both accounts | PASS |
| ADM-009 | Admin | Transaction enquiry | Enter valid and unknown transaction ID | Persisted transaction or 404 | Live database unavailable | NOT RUN |
| ADM-010 | Admin | Executor monitor | Open monitor and refresh | Live worker/queue/task values | Live application data unavailable | NOT RUN |
| ADM-011 | Admin | Top accounts report | Open Reports | Real top 10 data | Live database unavailable | NOT RUN |
| ADM-012 | Admin | Failure report | Open Reports | Real FAILED/REJECTED groupings | Live database unavailable | NOT RUN |
| ADM-013 | Admin | Daily report | Set date range | Actual successful daily totals | Live database unavailable | NOT RUN |
| ADM-014 | Admin | High-volume report | Set threshold and paginate | Accounts above threshold | Live database unavailable | NOT RUN |
| ADM-015 | Admin | Customer history report | Search customer ID | Filterable/paginated real history | Live database unavailable | NOT RUN |
| ADM-016 | Admin | Audit records | Open audit page | Real audit records and filters | Live database unavailable | NOT RUN |
| ADM-017 | Admin | Attempt records | Open attempts page | Real attempt outcomes and filters | Live database unavailable | NOT RUN |
| ADM-018 | Admin | Historical benchmarks | Open performance page | Preserved JSON comparison, charts and table | Live browser unavailable | NOT RUN |
| ADM-019 | Admin | Logout | Click Logout | Session invalidated and login page | Live browser unavailable | NOT RUN |

## Responsive and accessibility spot checks

| ID | Role | Feature | Test steps | Expected result | Actual result | Status |
|---|---|---|---|---|---|---|
| UX-001 | Anonymous | Login mobile layout | Resize login page to 375px width | No horizontal overflow; fields remain usable | Login CSS inspected and desktop browser rendered correctly; mobile browser not run | NOT RUN |
| UX-002 | Anonymous | Login keyboard | Tab through login controls and submit | Logical focus and visible focus indicators | Static review found labels, focus styles and button semantics; live keyboard pass not run | NOT RUN |
| UX-003 | Customer/Admin | Table overflow | View reports/audits with narrow viewport | Table/container overflow remains scrollable | CSS table-wrap and overflow rules inspected; live viewport not run | NOT RUN |
| UX-004 | Customer/Admin | Loading/empty/error | Trigger unavailable or empty backend states | Visible non-destructive loading/empty/error text | JS states inspected; live data unavailable | NOT RUN |
| UX-005 | Customer/Admin | Currency/date | View account and transaction values | INR formatting and readable date/time | Code inspection found INR and Intl formatting; live browser unavailable | NOT RUN |
