# Demo Guide — End-to-End Flows

This guide is for demonstrating the property management platform to a manager. It covers how to
run the API locally, the demo identities, and the exact order of business flows to walk through.
Everything here has been executed against a running instance.

The backend is complete for Phases 0–8. There is no web UI yet; the demo is the REST API driven
from Postman (or Swagger UI), with the resulting ledger, statements and audit trail shown as
evidence.

---

## 1. What the demo proves

| Area | What the manager sees |
| --- | --- |
| Portfolio | Property, building, unit, owner, 100% ownership, fee agreement |
| Leasing | 11-month lease, tenant KYC, activation rules, deposit auto-posted, portal invitations |
| Billing | Rent run, invoice, UPI receipt, dues, management fee + GST, payment |
| Maintenance (Phase 6) | Tenant request → triage → technician + vendor → quote → approval → completion → vendor invoice → payment |
| Owner money | Statement, publish, payout, investor split and distribution |
| Compliance (Phase 7) | Privacy grievance with SLA, consent-gated screening, opening-balance import |
| Integrations (Phase 8) | E-sign, e-stamp, WhatsApp-ready notifications (logged), Razorpay webhook + reconciliation, Tally/Zoho export |
| Controls | Double-entry ledger, trial balance, audit hash chain verification |

Phase 6 exit criterion demonstrated: a request travels tenant → vendor → quote → approval →
completion → invoice → payment with a full audit trail. Phase 7/8 items that need a live vendor
(payment gateway, WhatsApp, e-sign, screening) run against config-gated dummy adapters.

---

## 2. Prerequisites

- JDK 21 (`java -version`).
- Port `8080` free.
- Postman (desktop) and, optionally, Node.js for the Newman command-line run.
- **No PostgreSQL required.** The `demo` profile uses a file-backed H2 database in PostgreSQL
  compatibility mode and runs all 12 Flyway migrations on first boot.

The Gradle wrapper downloads dependencies on first run, so the first start needs network access.

---

## 3. Start the application

From the repository root (PowerShell):

```powershell
.\gradlew bootRun --args="--spring.profiles.active=demo"
```

Wait for `Started PropertyManagementApplication` and `Bootstrap complete`. The first start takes
roughly 20–30 seconds.

| URL | Purpose |
| --- | --- |
| `http://localhost:8080/api/v1` | API base path |
| `http://localhost:8080/swagger-ui.html` | Interactive API docs |
| `http://localhost:8080/v3/api-docs` | OpenAPI JSON |
| `http://localhost:8080/actuator/health` | Liveness (`{"status":"UP"}`) |

Data is stored under `./demo-data` and uploaded files under `./demo-storage`. Both are created on
first boot.

### Reset to a clean demo

Stop the app (`Ctrl+C`), then:

```powershell
Remove-Item -Recurse -Force .\demo-data, .\demo-storage
```

Restart with the same command. Flyway re-creates the schema and the bootstrap administrator is
seeded again.

> The demo profile is for local demonstration only. It uses H2, dummy integrations and a fixed
> webhook secret. Do not deploy it.

---

## 4. Demo identities

| Role | Email | Password | How it is created |
| --- | --- | --- | --- |
| Admin / staff | `admin@example.com` | `ChangeMe123!` | Seeded on first boot |
| Tenant | `tenant@demo.local` | `Str0ngPassw0rd!` | Invitation accepted during the flow |
| Owner | `owner@demo.local` | `Str0ngPassw0rd!` | Invitation accepted during the flow |
| Technician | `tech@demo.local` | `Str0ngPassw0rd!` | Invitation accepted during the flow |
| Vendor | `vendor@demo.local` | `Str0ngPassw0rd!` | Invitation accepted during the flow |

Invitation passwords must be at least 12 characters. The invitation token is returned in the
invite response because `app.invitations.expose-token=true` in the demo profile.

---

## 5. Postman collection

Import `postman/Property-Management.postman_collection.json`. All variables live in the collection,
so no environment file is needed.

- `baseUrl` is `http://localhost:8080/api/v1`.
- `webhookSecret` is `demo-webhook-secret` (matches `application-demo.yml`).
- IDs are captured automatically by test scripts (`propertyId`, `leaseId`, `invoiceId`,
  `workOrderId`, `vendorInvoiceId`, `statementId`, `payoutId`, …), so run the folders **in order**.
- The collection-level auth is a bearer token set by the login request. Tenant, owner, vendor and
  technician requests override it with their own token.

Run it from the Collection Runner (select all folders, one iteration), or headless:

```powershell
npx.cmd --yes newman run .\postman\Property-Management.postman_collection.json
```

Last verified run against the demo profile: **71 requests, 108 assertions, 0 failures** in about
12 seconds.

### File uploads

Two requests upload fixtures:

- `07 - Compliance and data migration` → opening balances CSV
- `08 - Phase 8 integrations` → executed lease agreement image

The collection refers to `postman/fixtures/...` relative to the repository root. If Postman cannot
resolve the path on your machine, open the request, choose the file from `postman/fixtures/`, and
re-save. The fixtures are:

- `postman/fixtures/opening-balances.csv` — balanced ₹12,000 debit/credit pair.
- `postman/fixtures/lease-agreement.png` — a tiny valid PNG used as a stand-in agreement.

### Webhook signing

The Razorpay webhook request computes the signature in a pre-request script:

```js
const raw = pm.request.body.raw;
const signature = CryptoJS.HmacSHA256(raw, pm.collectionVariables.get('webhookSecret'))
  .toString(CryptoJS.enc.Hex);
pm.request.headers.upsert({ key: 'X-Razorpay-Signature', value: signature });
```

This mirrors the server contract: hex HMAC-SHA256 of the **raw** body using
`app.gateway.webhook-secret`, sent in `X-Razorpay-Signature`.

---

## 6. Flow walkthrough

Each step lists the endpoint the collection calls. Expected values assume the clean demo data
created by the collection itself.

### Flow 1 — Portfolio and fee setup

| Step | Endpoint | Expected |
| --- | --- | --- |
| Create property | `POST /properties` | `201`, Palm Grove Residency |
| Create building | `POST /properties/{id}/buildings` | `201`, Block A |
| Create unit | `POST /properties/{id}/units` | `201`, A-101, vacant |
| Create owner | `POST /owners` | `201`, Ramesh Iyer |
| Assign ownership | `POST /properties/{id}/ownerships` | 100% from 2026-01-01 |
| Fee agreement | `POST /properties/{id}/fee-agreements` | 8% of collection + 18% GST |

Talking point: lease activation later enforces that ownership totals 100% on the start date.

### Flow 2 — Lease and portal access

| Step | Endpoint | Expected |
| --- | --- | --- |
| Create lease | `POST /properties/{id}/leases` | `201`, `DRAFT`, rent ₹25,000 + ₹2,000 maintenance |
| Add primary tenant | `POST .../leases/{id}/parties` | `201`, Ananya Sharma |
| Activate | `POST .../leases/{id}/activate` | `ACTIVE`; ₹75,000 deposit posted to the ledger |
| Invite tenant | `POST .../parties/{id}/invite` | invitation token |
| Accept invitation | `POST /invitations/accept` | tenant access token |
| Invite + accept owner | `POST /owners/{id}/invite`, `POST /invitations/accept` | owner access token |

Talking point: the tenant and owner are real logins scoped to their own data, not staff accounts.

### Flow 3 — Billing

| Step | Endpoint | Expected |
| --- | --- | --- |
| Run rent | `POST /properties/{id}/rent-runs` | 1 invoice, `INV/2026-27/000001`, total **₹27,000** |
| Record receipt | `POST .../leases/{id}/receipts` | `RCT/2026-27/000001`, unapplied ₹0 |
| Check dues | `GET .../leases/{id}/dues` | total due ₹0, overdue ₹0 |
| Raise management fee | `POST /properties/{id}/management-fees` | **₹2,548.80** (₹2,160 + 18% GST) |
| Pay fee | `POST .../management-fees/{id}/pay` | `PAID` |

Talking point: every step posts a balanced journal entry; the receipt is idempotent via
`idempotencyKey`.

### Flow 4 — Maintenance and vendor (Phase 6 exit criterion)

| Step | Endpoint | Expected |
| --- | --- | --- |
| Create technician | `POST /users` | `TECHNICIAN` scoped to the property |
| Accept invitation | `POST /invitations/accept` | technician token |
| Create vendor | `POST /properties/{id}/vendors` | `ACTIVE`, KYC `PENDING` |
| Verify KYC | `POST .../vendors/{id}/kyc` | `VERIFIED` |
| Invite + accept vendor | `POST .../vendors/{id}/invite`, `POST /invitations/accept` | vendor token |
| Tenant raises request | `POST /properties/{id}/work-orders` | `WO/2026-27/000001`, `NEW` |
| Triage | `POST .../work-orders/{id}/triage` | priority set, SLA due |
| Assign | `POST .../work-orders/{id}/assign` | technician + vendor, `ASSIGNED` |
| Technician task list | `GET /me/work-orders` | the assigned job is visible |
| Request quote | `POST .../work-orders/{id}/quotes` | `REQUESTED` |
| Vendor submits quote | `POST /portal/vendor/work-orders/{id}/quote` | `SUBMITTED`, ₹2,000 |
| Approve quote | `POST .../quotes/{quoteId}/accept` | `ACCEPTED` |
| Schedule / start | `POST .../schedule`, `POST .../start` | `SCHEDULED` → `IN_PROGRESS` |
| Complete with cost | `POST .../complete` | `COMPLETED`, labour ₹1,500 + materials ₹500, billable `OWNER` |
| Close | `POST .../close` | `CLOSED` |
| Unit history | `GET .../units/{id}/history` | 1 work order, total cost **₹2,000** |
| Record vendor invoice | `POST .../vendors/{id}/invoices` | payable **₹2,360** (₹2,000 + ₹360 GST) |
| Approve invoice | `POST .../vendor-invoices/{id}/approve` | `APPROVED`, journal entry created |
| Pay invoice | `POST .../vendor-invoices/{id}/pay` | `PAID`, bank/UPI credited |
| Payables aging | `GET .../vendor-payables/aging` | total ₹0 after payment |

Talking point: the work order is expensed **once**, from the vendor invoice. Completing a
vendor-fulfilled job does not post a second owner charge; the invoice approval debits maintenance
expense and GST input credit, and credits vendor payable.

### Flow 5 — Owner statement, payout and investor distribution

| Step | Endpoint | Expected |
| --- | --- | --- |
| Generate statement | `POST /properties/{id}/owners/{id}/statements` | gross ₹27,000, expenses ₹2,000, fee ₹2,160, GST ₹388.80, net **₹22,451.20** |
| Publish | `POST .../statements/{id}/publish` | `PUBLISHED`, distribution posted |
| Create payout | `POST .../owners/{id}/payouts` | amount = net to owner |
| Pay payout | `POST .../payouts/{id}/pay` | `PAID` |
| Add investors | `POST /owners/{id}/investors` | 60% / 40% |
| Generate distribution | `POST .../distributions/payouts/{payoutId}/generate` | 2 rows totalling ₹22,451.20 |
| Pay one row | `POST .../distributions/{rowId}/pay` | `PAID` |

Talking point: investor shares must total exactly 100% before a payout can be split.

### Flow 6 — Compliance and data migration

| Step | Endpoint | Expected |
| --- | --- | --- |
| Tenant raises grievance | `POST /grievances` (tenant token) | `GRV/2026-27/000001`, SLA due date |
| Move to in progress | `PUT /properties/{id}/grievances/{id}` | `IN_PROGRESS` |
| Resolve | `PUT /properties/{id}/grievances/{id}` | `RESOLVED` |
| Preview opening balances | `POST .../opening-balances/preview?asOn=2026-04-01` | balanced: debit = credit = ₹12,000 |
| Post opening balances | `POST .../opening-balances?asOn=2026-04-01` | 2 rows, journal entry created |

Talking point: the grievance is raised by the tenant's own login and follows the DPDP grievance
workflow; the CSV import validates single-sided rows and rejects an unbalanced file.

### Flow 7 — Phase 8 integrations

| Step | Endpoint | Expected |
| --- | --- | --- |
| Upload executed agreement | `POST .../leases/{id}/documents` | version 1, checksum stored |
| Initiate e-sign | `POST .../leases/{id}/esign` | dummy envelope id, `REQUESTED` |
| Complete e-sign | `POST .../esign/{id}/complete` | `COMPLETED` |
| Buy e-stamp | `POST .../leases/{id}/estamp` | `DUMMY-ESTAMP-...`, `ISSUED` |
| Tenant grants consent | `POST /portal/consents` (tenant token) | `CREDIT_CHECK`, active |
| Run screening | `POST .../leases/{id}/screening` | `COMPLETED`, score 742, `PROCEED` |
| Razorpay webhook | `POST /webhooks/gateway/razorpay` (HMAC signed) | `RECEIVED` |
| List gateway events | `GET /gateway-events?status=RECEIVED` | event visible |
| Reconcile | `POST /gateway-events/{id}/reconcile` | `RECONCILED` |

Talking point: screening is refused without an active `CREDIT_CHECK` consent; the webhook is
rejected if the HMAC does not match the raw body. Replacing the dummy adapters with Razorpay,
WhatsApp Business, an e-sign provider and a bureau is configuration, not a rewrite.

### Flow 8 — Reporting, exports and audit

| Step | Endpoint | Expected |
| --- | --- | --- |
| Trial balance | `GET /ledger/trial-balance?propertyId=...` | debits = credits |
| Rent roll | `GET /properties/{id}/reports/rent-roll` | 1 occupied unit |
| Cash book | `GET /properties/{id}/reports/cash-book?from=...&to=...` | receipt, fee, vendor payment, payout rows |
| FY summary | `GET /properties/{id}/reports/fy-summary?fy=2026-27` | `financialYear` = `2026-27` |
| TDS register | `GET /properties/{id}/reports/tds-register?fy=2026-27` | rows + total |
| Audit verification | `GET /audit-events/verify` | `valid: true` |
| Tally export | `GET .../accounting-export/tally?from=...&to=...` | CSV |
| Zoho export | `GET .../accounting-export/zoho?from=...&to=...` | CSV |

Talking point: the audit chain is hash-linked; `valid: true` means no event was altered or removed.
Exports are generated synchronously in the demo profile (`app.exports.async=false`).

---

## 7. Numbers to quote

| Item | Value |
| --- | --- |
| Monthly rent | ₹25,000 |
| Maintenance charge | ₹2,000 |
| Invoice total | ₹27,000 |
| Management fee (8% + 18% GST) | ₹2,548.80 |
| Vendor invoice (₹2,000 + ₹360 GST) | payable ₹2,360 |
| Owner statement expenses | ₹2,000 (vendor invoice, expensed once) |
| Net to owner | ₹22,451.20 |
| Deposit | ₹75,000 |
| Opening balances | ₹12,000 debit / ₹12,000 credit |
| Audit events after full run | 60+ and `valid: true` |

---

## 8. What is simulated in this demo

| Capability | Demo behaviour | Production switch |
| --- | --- | --- |
| Payment gateway | Dummy provider; signed webhook still verified | `app.gateway.provider=razorpay` + keys |
| Notifications | Email/WhatsApp messages logged to the console | WhatsApp Business sender config |
| E-sign | Dummy envelope created and completed via API | E-sign provider adapter |
| E-stamp | Dummy certificate number | E-stamp provider adapter |
| Tenant screening | Deterministic dummy score, consent-gated | Bureau adapter |
| Accounting export | CSV generated on request | Tally/Zoho push adapter |

No real money moves and no real personal data leaves the machine.

---

## 9. Troubleshooting

| Symptom | Cause / fix |
| --- | --- |
| `Port 8080 already in use` | Stop the other process or run with `--server.port=8081` and update `baseUrl` |
| `401 Unauthorized` | Run `00 - Authentication` first; the token variable is empty |
| `403 Forbidden` on a tenant/owner/vendor request | The request must use that portal's token, not the admin token |
| `404` on a property-scoped request | The user is not scoped to that property; property scope violations intentionally return 404 |
| `409` on a receipt | Reused `idempotencyKey`; change it or reset the demo data |
| Webhook `401/400` | The HMAC must be over the exact raw body; do not reformat the JSON after signing |
| Opening balance `400` | CSV must be single-sided per row, use known account codes, and balance |
| Postman cannot find a fixture file | Select `postman/fixtures/...` manually in the request |
| App fails at startup after changing schema | Delete `demo-data` and restart; Flyway will rebuild |

---

## 10. Pre-demo checklist (10 minutes)

1. `.\gradlew clean build` → `BUILD SUCCESSFUL`.
2. Delete `demo-data` and `demo-storage`, then start the demo profile.
3. Confirm `http://localhost:8080/actuator/health` returns `UP`.
4. Import the Postman collection and run it once end to end; expect 71 requests / 108 assertions
   and 0 failures.
5. Confirm the final requests show trial balance debits = credits and audit `valid: true`.
6. Keep `docs/06-delivery-plan.md` and `docs/runbooks/` open for Phase 7/8 evidence questions.

---

## 11. Related documents

- `README.md` — architecture, package map, full endpoint table, migrations, test counts.
- `docs/06-delivery-plan.md` — phase scope and delivery status.
- `docs/runbooks/` — on-call, security, DPDP, DR drill, backup/restore, load test,
  accessibility, data migration, staff training, pilot launch.
