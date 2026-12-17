# Final Consolidated Verification

## Verified automated evidence

| Suite | Result |
|---|---|
| Regular Maven suite | 89 tests passed |
| Real-MySQL integration suite | 14 tests passed |
| Combined | 103 tests passed |

All results had zero failures, errors and skipped tests.

Verified MySQL scenarios include the mandatory 7,000.00/5,000.00 withdrawal
race across 10 rounds, concurrent deposits and withdrawals, opposing
transfers, rollback, duplicate protection, executor saturation, ownership,
unauthorized-debit prevention and all five SQL report tests.

Detailed reports remain in
[`docs/testing/final-verification.md`](testing/final-verification.md) and
[`docs/testing/evidence/mysql-integration/summary.md`](testing/evidence/mysql-integration/summary.md).

## Project-owner manual evidence

The owner reported `bank-admin`, `customer1` with CUST-1001/ACC-1001 and
`customer2` with CUST-1002/ACC-1002 in `banking_db`. Credentials and hashes
are intentionally omitted.

Reported results:

- initial ACC-1001 9000.00 and ACC-1002 9500.00;
- 500.00 customer transfer: ACC-1001 8500.00 and ACC-1002 10000.00;
- one success, one insufficient-balance rejection, two duplicate attempts and
  one nonexistent-account rejection;
- invalid attempts did not alter balances;
- administrator deposit 1000.00, withdrawal 500.00 and transfer 500.00;
- final balances 9500.00 in ACC-1001 and ACC-1002.

These are owner-reported results, not independent AI execution.

## Transaction lifecycle correction

Source inspection identified that a definitive rejection or cancellation could
leave the same frontend transaction reference and form state available for a
subsequent review. The customer and administrator deposit, withdrawal and
transfer modules now:

- keep an existing reference for status 0 or explicitly ambiguous 503 outcomes;
- rotate to a fresh reference after definitive success or rejection;
- reset form state after success or definitive rejection;
- disable confirmation controls while submission is in progress.

A focused Node test passed 4 lifecycle cases.

## Browser status

Public login and unauthorized-page redirects passed static browser observation.
Owner-reported authenticated operations are documented separately. Remaining
authenticated browser cases are NOT RUN or UNCONFIRMED.

See [`docs/browser-acceptance.md`](browser-acceptance.md).

## Benchmark status

Four official 50,000-operation configurations produced 200,000 successful
transactions. Ten workers was the best observed local configuration, not a
universally optimal setting.

The historical benchmark is preserved separately from subsequent application
changes. It is not claimed to have been rerun after authentication and
ownership implementation.

The supplementary smoke benchmark remains NOT RUN.
