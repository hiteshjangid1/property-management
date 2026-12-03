# Load test

## Target

100 units at go-live, with headroom for 3x growth.

| Flow | Mix | Target p95 | Error rate |
| --- | --- | --- | --- |
| Login and dashboard | 20% | < 500 ms | < 0.1% |
| Lease and unit reads | 30% | < 400 ms | < 0.1% |
| Rent run and invoice reads | 15% | < 800 ms | < 0.1% |
| Receipts and allocation | 15% | < 800 ms | < 0.1% |
| Work orders and vendor portal | 15% | < 600 ms | < 0.1% |
| Owner statements and PDFs | 5% | < 1500 ms | < 0.5% |

Sustained load: 50 virtual users for 20 minutes, ramping over 2 minutes. Peak test: 150 virtual
users for 5 minutes.

## Running

```bash
k6 run -e BASE_URL=https://staging.example.com \
       -e ADMIN_EMAIL=admin@example.com \
       -e ADMIN_PASSWORD='ChangeMe123!' \
       loadtest/k6.js
```

The script logs in once per virtual user, exercises read-heavy flows and records custom trends
for each flow. It does not run the rent run or create money movements against shared data; use a
dedicated load-test property with disposable units.

## Pass criteria

- Every flow meets its p95 target at sustained load.
- Error rate stays below the per-flow threshold and no 5xx responses appear.
- Database CPU stays below 70%, connection pool saturation below 80%, and no connection leaks.
- No period-lock, idempotency or ledger imbalance errors in the logs.

## After the test

1. Capture the k6 summary, database metrics and application logs.
2. Compare against the previous run; investigate any flow that regressed by more than 20%.
3. File capacity actions (indexes, pooling, caching) with owners and dates.
4. Re-run the affected flow after each fix.
