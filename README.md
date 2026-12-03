# Property Management Platform

Single-company residential property management for the Indian market: properties, owners,
leases, rent collection, maintenance, and owner statements in one system.

> **Status: Phases 0–8 complete (backend).** The suite runs **273 tests across 47 suites**
> with 0 failures. Phase 6 adds vendor management, quotes, invoices, payables and aging,
> a vendor portal, work-order photos, technician task lists, unit history and preventive
> maintenance schedules with asset history. Phase 7 adds DPDP grievance redressal, opening-balance
> import for the data-migration dry run, and the hardening runbooks, backup/restore scripts and
> load test. Phase 8 adds a Razorpay gateway adapter with signed webhook reconciliation, a WhatsApp
> Business sender, e-sign/e-stamp ports and records, Tally/Zoho accounting exports, consent-gated
> tenant screening, and owner distributions for multi-investor entities.
>
> **Phase 5 (owner portal & statements)** added an owner-scoped portfolio of occupancy, income,
> expenses and open items; FY-aware monthly statements with a fee/GST breakdown, TDS credit and a
> PDF; line-level drill-down to the source journal entry, invoice, fee, receipt or work order;
> published-statement immutability; owner expense approvals above the agreement threshold with
> audit and notification; payout records with UTR/reference and ledger posting; and a year-end
> pack covering statements, expense summary, TDS summary and documents.
>
> **Phase 4 (ledger & accounting)** added a double-entry ledger with a seeded chart of accounts,
> atomic journal postings for every money event, manual journals, trial balance, account
> statements and period locking. It also adds the rent roll, deposit register, delinquency aging,
> cash book, FY summary and TDS register; bank-statement import with auto/manual matching and a
> three-way deposit reconciliation; management-fee invoices with GST and TDS capture; and
> CSV/XLSX exports with a job console.
>
> **Phase 3 (rent & collections)** added the monthly rent run with proration, charge types,
> ad-hoc charges, late fees and audited waivers, manual receipts (cash/cheque/UPI/bank transfer)
> with partial payment, overpayment credit and advance rent, cheque bounce and receipt reversal,
> dummy-gateway tenant checkout, tenant dues/history/FY rent summary, and a delinquency worklist.
> It also completed the lease lifecycle (send for signature, amendments, renewals,
> month-to-month, move-out), security-deposit disposition, maintenance work orders with SLA
> escalation, a notification outbox with DLT-gated SMS/WhatsApp, rent reminders, unapplied-receipt
> matching suggestions and PDF rent receipts.
>
> **Phase 2:** Phase 0 identity, roles, property scoping,
> invitations, company settings, audit hash chain, RFC 7807 errors and a dummy payment gateway
> are built. Phase 1 adds buildings, units, owners, effective-dated ownership shares,
> per-property defaults, fee agreements with GST, CSV unit import, property documents, audit
> export and suspension with property handover. Phase 2 adds leases and parties, tenant KYC,
> deposits with refund deadlines, versioned executed agreements, notice state changes, tenant
> portal access and DPDP consent records. `./gradlew clean build` succeeds. Frontend, Docker Compose, Terraform and CI/CD are
> deferred to later phases.

## Locked decisions

| | |
| --- | --- |
| Tenancy | **One company** — no SaaS tenancy, no org switcher, no plans |
| Market | **India** — `ap-south-1`, INR, FY Apr–Mar, DPDP Act 2023, TDS/GST |
| Property | **Residential only** — SFR and small multi-family |
| Payments | **Gateway port + dummy adapter by default**; Razorpay adapter with signed webhook reconciliation; manual collection first-class |
| Owners | The company manages properties for third-party owners *(assumed)* |

Full rationale and what changed from v1: [`docs/00-decisions.md`](docs/00-decisions.md).

## Document map

| Doc | What it answers |
| --- | --- |
| [00 — Decisions](docs/00-decisions.md) | What is locked, what changed, what is assumed |
| [01 — Scope & Personas](docs/01-scope-and-personas.md) | Who uses it, what they can do, India-specific rules |
| [02 — Requirements](docs/02-requirements.md) | Functional requirements, NFRs, compliance, go-live checklist |
| [03 — Architecture](docs/03-architecture.md) | Context, containers, modules, AWS topology, security, ADRs |
| [04 — Domain Model](docs/04-domain-model.md) | Entities, invariants, money rules, TDS/GST, state machines |
| [05 — User Flows](docs/05-user-flows.md) | End-to-end flows and sequence diagrams per persona |
| [06 — Delivery Plan](docs/06-delivery-plan.md) | Eight phases, ~32 weeks, definition of done, risks |
| [07 — Open Questions](docs/07-open-questions.md) | What is still needed, and what I would challenge |
| [Demo — End-to-End Flows](docs/demo-end-to-end-flows.md) | How to run the app and demo every phase with Postman |
| [Runbooks](docs/runbooks/README.md) | Phase 7/8 operations: on-call, pen test, DPDP, DR, backup, load, accessibility, migration, training, pilot |

## Implementation

```
build.gradle                  Spring Boot 4.2.0, Java 21, Security, Validation, JPA,
                              Flyway, Actuator, springdoc, JJWT, commons-csv, H2 (tests)
src/main/java/com/propertymanagement/
  security/                   JWT issue/parse, auth filter, revocation, property scope
  iam/                        users, roles, invitations, login, TOTP MFA, password policy,
                              suspension with property handover
  portfolio/                  properties, buildings, units, owners, ownership shares,
                              fee agreements, CSV unit import
  lease/                      leases, parties and KYC, deposits, notices, tenant portal,
                              signature, amendments, renewals, move-out
  billing/                    rent run, invoices, receipts, allocations, late fees, dues,
                              deposit disposition, reminders, PDF receipts
  maintenance/                work orders, triage/assign/schedule, SLA escalation, costs
  vendor/                     vendors, KYC/insurance, quotes, invoices, payables/aging,
                              assets, preventive schedules, vendor portal, work-order photos
  ledger/                     chart of accounts, journals, postings, periods, reports,
                              bank reconciliation, management fees, export jobs,
                              opening-balance import, Tally/Zoho accounting export
  owner/                      owner portfolio, statements and PDFs, expense approvals,
                              payouts with UTR, year-end pack, owner portal invitations,
                              multi-investor distributions
  grievance/                  DPDP grievance redressal with SLA and overdue reporting
  notification/               templated outbox, per-event settings, DLT-gated SMS/WhatsApp,
                              WhatsApp Business sender
  consent/                    DPDP consent records (grant, list, withdraw)
  document/                   document metadata, versioning, storage port, local adapter
  company/                    single-company profile (GSTIN/PAN, FY, currency, signatory)
  audit/                      append-only hash-chained audit log, filtered CSV export
  payments/gateway/           PaymentGateway port, dummy + Razorpay adapters, signed webhook
                              reconciliation
  esign/                      e-sign and e-stamp ports, dummy adapters, envelope records
  screening/                  consent-gated tenant screening port and reports
  bootstrap/                  idempotent role/company/admin seeding
  common/                     ProblemDetail errors, request ids, paging, hashing
src/main/resources/db/migration/
  V1__baseline.sql            company, users, roles, permissions, properties, audit
  V2__phase1_portfolio.sql    buildings, owners, units, ownership, property defaults
  V3__phase1_fee_agreements.sql
  V4__phase1_documents.sql
  V5__phase2_leases.sql       people, leases, parties, deposits, notices, consent
  V6__phase3_billing.sql      invoices, lines, receipts, allocations, number sequences
  V7__phase3_lifecycle_maintenance.sql
                              amendments, renewals, deposit deductions, work orders, notifications
  V8__phase4_ledger.sql       accounts, journals, lines, postings, periods, bank lines,
                              management-fee invoices, export jobs
  V9__phase5_owner_portal.sql owner login link, statements and lines, payouts, expense approvals
  V10__phase6_vendors_maintenance.sql
                              vendors, quotes, invoices, assets, schedules, work-order photos
  V11__phase7_hardening.sql   grievance, opening-balance import
  V12__phase8_integrations.sql
                              gateway webhooks, e-sign, e-stamp, screening, distributions
scripts/                      backup.sh, restore.sh
loadtest/                     k6.js
postman/                      end-to-end demo collection + upload fixtures
docs/runbooks/                pen test, DPDP, DR, load, accessibility, migration,
                              backup/restore, on-call, training, pilot
src/test/java/com/propertymanagement/   unit + MockMvc integration suite
```

Run the API (expects PostgreSQL on `localhost:5432` by default; override with `DB_URL` etc.):

```bash
./gradlew bootRun
```

Run the test suite (H2 in PostgreSQL mode, no Docker required):

```bash
./gradlew test
```

### Run the demo without PostgreSQL

The `demo` profile uses a file-backed H2 database in PostgreSQL compatibility mode, runs all
Flyway migrations on first boot, and wires the dummy gateway/e-sign/screening adapters:

```bash
./gradlew bootRun --args="--spring.profiles.active=demo"
```

API at `http://localhost:8080/api/v1`, Swagger at `http://localhost:8080/swagger-ui.html`. Data is
written to `./demo-data` and `./demo-storage`; delete both to reset. Import
`postman/Property-Management.postman_collection.json` and run the folders in order, or use
`npx newman run postman/Property-Management.postman_collection.json`. The full walkthrough,
credentials and expected numbers are in
[docs/demo-end-to-end-flows.md](docs/demo-end-to-end-flows.md).

The first boot seeds the five system roles, a default company profile, and a bootstrap
administrator (`admin@example.com` / `ChangeMe123!` unless `BOOTSTRAP_*` overrides them).
Disable `app.bootstrap` after the first production run, then rotate the password and enable MFA.

### API surface (v1)

| Area | Endpoints |
| --- | --- |
| Auth | `POST /auth/login`, `POST /auth/logout`, `GET /auth/me` |
| MFA | `POST /auth/mfa/enroll`, `POST /auth/mfa/verify` |
| Invitations | `POST /invitations/accept` |
| Users | `GET/POST /users`, `GET /users/{id}`, `PUT /users/{id}/access`, `POST /users/{id}/suspend` (optional `handoverToUserId`), `POST /users/{id}/activate`, `POST /users/{id}/invitations`, `POST /users/{id}/mfa/reset` |
| Roles | `GET /roles` |
| Properties | `GET/POST /properties`, `GET/PUT /properties/{id}` |
| Buildings | `GET/POST /properties/{propertyId}/buildings`, `PUT/DELETE /properties/{propertyId}/buildings/{buildingId}` |
| Units | `GET/POST /properties/{propertyId}/units`, `GET/PUT/DELETE /properties/{propertyId}/units/{unitId}`, `PATCH /properties/{propertyId}/units/{unitId}/status`, `GET /properties/{propertyId}/units/summary`, `POST /properties/{propertyId}/units/import` and `/import/preview` (multipart `file`) |
| Owners | `GET/POST /owners`, `GET/PUT/DELETE /owners/{id}`, `POST /owners/{id}/invite` |
| Ownership | `GET/POST /properties/{propertyId}/ownerships`, `PUT/DELETE /properties/{propertyId}/ownerships/{ownershipId}`, `GET /properties/{propertyId}/ownerships/summary?on=` |
| Fee agreements | `GET/POST /properties/{propertyId}/fee-agreements`, `GET /properties/{propertyId}/fee-agreements/active?on=`, `PUT/DELETE /properties/{propertyId}/fee-agreements/{agreementId}` |
| Documents | `GET/POST /properties/{propertyId}/documents`, `GET /properties/{propertyId}/documents/{documentId}/download`, `DELETE /properties/{propertyId}/documents/{documentId}` |
| Leases | `GET/POST /properties/{propertyId}/leases`, `GET/PUT /properties/{propertyId}/leases/{leaseId}`, `POST .../activate`, `POST .../cancel`, `POST .../terminate` |
| Lease lifecycle | `POST .../send-for-signature`, `POST .../revert-to-draft`, `GET/POST .../amendments`, `GET .../terms?on=`, `GET/POST .../renewals`, `POST .../renewals/{offerId}/respond`, `POST .../renewals/{offerId}/withdraw`, `POST .../month-to-month`, `POST .../move-out` |
| Lease parties | `GET/POST /properties/{propertyId}/leases/{leaseId}/parties`, `PUT/DELETE .../parties/{partyId}`, `POST .../parties/{partyId}/invite` |
| Lease documents | `GET/POST /properties/{propertyId}/leases/{leaseId}/documents`, `GET .../{documentId}/download`, `DELETE .../{documentId}` |
| Deposits | `GET/POST /properties/{propertyId}/leases/{leaseId}/deposit`, `POST .../deposit/refund`, `GET/POST .../deposit/disposition` |
| Notices | `GET/POST /properties/{propertyId}/leases/{leaseId}/notices`, `POST .../notices/{noticeId}/withdraw` |
| Tenant portal | `GET /portal/leases`, `GET /portal/leases/{leaseId}`, `GET /portal/leases/{leaseId}/documents`, `GET .../documents/{documentId}/download`, `GET/POST /portal/leases/{leaseId}/notices`, `POST .../notices/{noticeId}/withdraw`, `GET .../renewals`, `POST .../renewals/{offerId}/respond`, `GET/POST .../work-orders`, `GET .../deposit` |
| DPDP consent | `GET/POST /portal/consents`, `POST /portal/consents/{id}/withdraw` |
| Rent run & late fees | `POST /properties/{propertyId}/rent-runs` (`{"period":"YYYY-MM"}`), `POST /properties/{propertyId}/late-fees/apply?asOf=` |
| Invoices | `GET /properties/{propertyId}/invoices?leaseId=&status=`, `GET .../invoices/{invoiceId}`, `POST .../invoices/{invoiceId}/lines/{lineId}/waive`, `POST .../invoices/{invoiceId}/void`, `POST /properties/{propertyId}/leases/{leaseId}/invoices` (ad-hoc charges) |
| Receipts | `POST /properties/{propertyId}/leases/{leaseId}/receipts`, `GET /properties/{propertyId}/receipts?leaseId=&unapplied=`, `GET .../receipts/{receiptId}`, `POST .../receipts/{receiptId}/apply`, `/bounce`, `/reverse`, `/proof` (multipart), `GET .../receipts/{receiptId}/suggestions`, `GET .../receipts/{receiptId}/pdf` |
| Maintenance | `GET/POST /properties/{propertyId}/work-orders`, `GET .../work-orders/{id}`, `POST .../{id}/triage`, `/assign`, `/schedule`, `/start`, `/hold`, `/resume`, `/complete`, `/close`, `/cancel`, `/cost`, `POST .../work-orders/escalations/run` |
| Work-order photos | `GET/POST /properties/{propertyId}/work-orders/{workOrderId}/attachments` |
| Unit history | `GET /properties/{propertyId}/units/{unitId}/history` |
| Technician tasks | `GET /me/work-orders` |
| Vendors | `GET/POST /properties/{propertyId}/vendors`, `GET/PUT .../{vendorId}`, `POST .../{vendorId}/kyc`, `/invite` |
| Vendor quotes | `GET/POST /properties/{propertyId}/work-orders/{workOrderId}/quotes`, `POST .../quotes/{quoteId}/accept`, `/decline` |
| Vendor invoices | `GET/POST /properties/{propertyId}/vendors/{vendorId}/invoices`, `GET .../vendor-invoices/{id}`, `POST .../{id}/approve`, `/pay`, `/cancel`, `GET /properties/{propertyId}/vendor-payables/aging` |
| Vendor portal | `GET /portal/vendor/portfolio`, `GET /portal/vendor/work-orders`, `POST .../work-orders/{id}/accept`, `/decline`, `/quote`, `/complete`, `POST /portal/vendor/invoices` |
| Assets & schedules | `GET/POST /properties/{propertyId}/assets`, `GET/PUT .../{assetId}`, `GET/POST /properties/{propertyId}/maintenance-schedules`, `POST .../maintenance-schedules/generate-due` |
| Grievances | `GET/POST /grievances`, `GET /grievances/{id}`, `GET /properties/{propertyId}/grievances`, `GET .../grievances/overdue`, `GET/PUT .../grievances/{id}` |
| Opening balances | `POST /properties/{propertyId}/opening-balances/preview`, `POST /properties/{propertyId}/opening-balances`, `GET /opening-balances?propertyId=` |
| Gateway webhooks | `POST /webhooks/gateway/{provider}`, `GET /gateway-events?status=`, `POST /gateway-events/{id}/reconcile` |
| E-sign & e-stamp | `GET/POST /properties/{propertyId}/leases/{leaseId}/esign`, `POST .../esign/{requestId}/complete`, `GET/POST .../estamp` |
| Tenant screening | `GET/POST /properties/{propertyId}/leases/{leaseId}/screening` |
| Distributions | `GET/POST /owners/{ownerId}/investors`, `PUT/DELETE /owners/{ownerId}/investors/{investorId}`, `POST /properties/{propertyId}/owners/{ownerId}/distributions/payouts/{payoutId}/generate`, `GET /properties/{propertyId}/owners/{ownerId}/distributions`, `POST .../distributions/{distributionId}/pay` |
| Accounting export | `GET /properties/{propertyId}/accounting-export/tally?from=&to=`, `GET /properties/{propertyId}/accounting-export/zoho?from=&to=` |
| Notifications | `GET /me/notifications`, `POST /me/notifications/{id}/read`, `GET /notifications?event=`, `GET /notification-settings`, `PUT /notification-settings/{event}` |
| Reminders | `POST /properties/{propertyId}/reminders/rent?asOf=` |
| Dues & delinquency | `GET /properties/{propertyId}/leases/{leaseId}/dues`, `GET /properties/{propertyId}/delinquency?asOf=` |
| Tenant billing | `GET /portal/leases/{leaseId}/dues`, `/invoices`, `/invoices/{invoiceId}`, `/receipts`, `/rent-summary?fy=`, `POST /portal/leases/{leaseId}/payments` |
| Company | `GET/PUT /company` |
| Ledger | `GET/POST /ledger/accounts`, `GET /ledger/accounts/{code}/statement`, `GET/POST /ledger/journal`, `GET /ledger/journal/{id}`, `GET /ledger/trial-balance`, `GET/POST /ledger/periods`, `POST /ledger/periods/{id}/close`, `/reopen` |
| Reports | `GET /properties/{propertyId}/reports/rent-roll`, `/deposit-register`, `/aging`, `/cash-book`, `/fy-summary`, `/tds-register` |
| Management fees | `GET/POST /properties/{propertyId}/management-fees`, `GET .../{id}`, `POST .../{id}/pay` |
| Bank reconciliation | `GET/POST /properties/{propertyId}/bank-transactions`, `POST .../import`, `/auto-match`, `POST .../{id}/match`, `/unmatch`, `GET /properties/{propertyId}/reconciliation/bank`, `/deposit` |
| Exports | `POST /exports`, `GET /exports`, `GET /exports/{id}`, `GET /exports/{id}/download` |
| Owner statements | `GET/POST /properties/{propertyId}/owners/{ownerId}/statements`, `GET .../{id}`, `POST .../{id}/publish`, `GET .../{id}/pdf`, `GET .../{id}/lines/{lineId}` |
| Owner payouts | `GET/POST /properties/{propertyId}/owners/{ownerId}/payouts`, `POST .../{id}/pay`, `POST .../{id}/cancel` |
| Expense approvals | `GET /properties/{propertyId}/expense-approvals?status=`, `POST .../{id}/approve`, `POST .../{id}/reject` |
| Owner portal | `GET /portal/owner/portfolio`, `GET /portal/owner/statements?fy=`, `GET .../{id}`, `GET .../{id}/pdf`, `GET .../{id}/lines/{lineId}`, `GET /portal/owner/payouts`, `GET/POST /portal/owner/expense-approvals`, `GET /portal/owner/year-end?fy=`, `GET /portal/owner/year-end/pdf` |
| Audit | `GET /audit-events`, `GET /audit-events/export`, `GET /audit-events/verify` |

OpenAPI is served at `/v3/api-docs` and Swagger UI at `/swagger-ui.html`. Errors use RFC 7807
`ProblemDetail` with a stable `code` and the `X-Request-Id` echoed on every response.

### Phase 1 behaviour worth knowing

- **Ownership is effective-dated.** Shares are stored per owner (optionally per unit) with
  `effectiveFrom`/`effectiveTo`. Overlapping shares for the same owner are rejected, and the
  total for any date cannot exceed 100%. Partial totals are allowed on write; the summary
  endpoint reports `totalSharePct` and `balanced`, and 100% is a gate before a lease can be
  activated.
- **Fee agreements** support `PERCENT_OF_COLLECTION`, `FLAT_PER_UNIT` and `FLAT_MONTHLY`, with a
  minimum fee, GST rate (default 18%, capped at 28%) and approval threshold. Agreements of the
  same type for the same owner cannot overlap.
- **CSV unit import** accepts `label,building,beds,baths,sqft,marketRent,furnishing,status`
  headers (case-insensitive, `_` ignored). `label` and `marketRent` are required; `building`
  must match an existing building name in the property. Preview reports row-level errors without
  writing; commit is all-or-nothing and returns `400 UNIT_IMPORT_INVALID` with the offending
  rows when the file is not clean.
- **Documents** are stored through the `DocumentStorage` port. The local adapter writes under
  `app.storage.root` (default `./storage`), enforces a size limit (default 10 MB) and allowlists
  PDF, image and office MIME types. Every access is authorized by property scope and audited.
- **Suspension hands over scope.** Suspending a user who manages properties requires
  `handoverToUserId`; the properties move to that active user, the suspended user's scope is
  cleared, and both sides of the transfer are audited.

### Phase 2 behaviour worth knowing

- **Leases move through an explicit lifecycle.** A lease starts as `DRAFT`, can be edited until
  `PENDING_SIGNATURE`, and only activates when it has a primary tenant, no overlapping active
  lease on the unit, and property ownership totaling 100% on the start date. Activation stamps
  `signedAt`, marks the unit `OCCUPIED`, and auto-records the deposit when one is agreed.
  Termination marks the lease `TERMINATED`; the unit returns to `MAKE_READY` when no other active
  lease remains.
- **Parties carry KYC without exposing it.** One `PRIMARY_TENANT` per lease, plus co-tenants,
  occupants and guarantors. PAN is mandatory for tenants when TDS applies. ID numbers and PANs
  are masked in every response; police verification status and an optional document link are
  stored. Only tenant roles can receive portal access.
- **The tenant portal is party-scoped, not role-scoped.** Inviting a party creates an account
  with no staff role, linked to the person record. A tenant sees a lease only while their party
  record has `portalAccess = true` and the lease is active; the same check protects lease
  documents. Disabling portal access hides the lease immediately without deleting the account.
- **Deposits have one record per lease.** The refund due date defaults to the lease end plus the
  lease's refund window. Refunding stamps the date and keeps the record for audit.
- **Lease documents are versioned.** Each upload of the same classification on the same lease
  gets the next version number. Executed agreements, police verification and deposit receipts use
  the same storage port and MIME/size checks as property documents.
- **Notices are state changes now, money later.** A tenant or manager can raise a notice with an
  effective date. The lease shows `NOTICE_GIVEN`, and withdrawing the last open notice returns it
  to `ACTIVE`. Deposit disposition and move-out deductions arrive with Phase 3.
- **DPDP consent is per user.** Every grant records purpose, notice version and channel; duplicate
  active consent is rejected, and withdrawal is a timestamp rather than a delete. Both actions are
  audited.

### Phase 3 behaviour worth knowing

- **The rent run is idempotent.** One invoice per billable lease per month, keyed by
  `leaseId:YYYY-MM`; re-running a period skips leases already billed. Voiding an invoice frees the
  key so the month can be re-billed. Rent and maintenance (unless included in rent) are prorated
  for partial months using the lease's `ACTUAL_DAYS` or `THIRTY_DAY_MONTH` rule; the due date is
  the lease due day, clamped to the month, or the move-in date if that is later.
- **Numbers are sequential per financial year:** `INV/2026-27/000001`, `RCT/2026-27/000001`.
- **Allocation is the only path that moves money.** Each allocation is bounded by the receipt's
  unapplied amount and the invoice balance, so a receipt cannot be double-applied and an invoice
  cannot be overpaid. Without explicit allocations a receipt pays the oldest due invoice first;
  any remainder stays as lease credit (overpayment or advance rent) and is applied automatically
  when the next invoice is issued.
- **Cheque, UPI and bank transfer receipts need a reference.** An optional `idempotencyKey` makes
  retries return the original receipt.
- **Bounces and reversals never edit history.** A bounce (cheques only) or reversal marks the
  allocations reversed, reopens the invoices, stamps the receipt with a reason, and optionally
  raises an NSF return fee. Reversing a gateway receipt refunds through the gateway port first.
- **Late fees:** one fee per rent invoice once `asOf` is past due date plus grace days, computed as
  the lease's flat fee plus its percentage of the outstanding balance. Waivers need a reason,
  cannot exceed the unpaid balance, and are audited as `invoice.line_waived`.
- **Tenant checkout uses the dummy gateway.** `simulateFailure: true` makes it decline with
  `402 PAYMENT_FAILED`; nothing is recorded except an audit event.
- **Permissions:** `billing:read`/`billing:write` for Admin, Manager and Accountant; Leasing can
  read. Tenants use the portal endpoints, which re-check party portal access on every call.
- **Lease lifecycle is explicit and history-preserving.** A draft can be sent for signature and
  reverted. Signed leases accept amendments; money changes take effect from the first of a month
  and are resolved per date from the amendment history, while non-money terms update the lease and
  keep the previous values on the amendment row. Renewals create a successor lease with the parties
  copied and the deposit carried when the successor activates; month-to-month and move-out close
  the tenancy and release the unit.
- **Deposit disposition pays the tenant's dues from the deposit.** Unpaid rent settles against
  existing invoices; damage, cleaning and utility deductions become an invoice paid by a
  `DEPOSIT_ADJUSTMENT` receipt. The remainder is the refund and records a payout reference.
- **Maintenance is a tracked work order, not a free-text ticket.** Requests move
  `NEW → TRIAGED → ASSIGNED → SCHEDULED → IN_PROGRESS → COMPLETED → CLOSED` with `ON_HOLD` and
  `CANCELLED` branches. Priority sets an SLA; a breach run raises the escalation level and notifies
  management. Costs and the billable party (owner, tenant, company) are captured at completion.
- **Notifications use an outbox with per-event settings.** Templates render `{placeholders}`;
  SMS/WhatsApp are skipped unless a DLT template id is configured for the event. Rent reminders
  send one due message per invoice and at most one overdue message per day.
- **Unapplied receipts suggest matches.** Suggestions rank open invoices by a quoted invoice
  number, exact balance, full coverage, then partial coverage, so a reconciliation clerk can accept
  the match instead of searching. Receipts render as PDF with Indian digit grouping and amount in
  words.

### Phase 4 behaviour worth knowing

- **Every money event posts to the ledger in the same transaction.** Invoices, waivers, voids,
  receipts, allocations, bounces, reversals, deposits, refunds and carry-overs publish
  `MoneyEvents`; `LedgerPostingListener` turns each into a balanced journal entry. If posting
  fails, the business action rolls back with it.
- **Posting is idempotent by key.** Each entry stores a `postingKey` such as
  `INVOICE_ISSUED:<id>` or `RECEIPT_ALLOCATED:<allocationId>`; replaying the same event returns the
  original entry instead of double-posting.
- **The chart of accounts is seeded on boot.** Codes are stable: `1000` cash, `1010` bank,
  `1020` deposit bank, `1100` tenant receivable, `1200` TDS receivable, `1300` owner receivable,
  `1400` GST input credit, `2000` deposit liability, `2100` owner payable, `2200` GST payable,
  `2300` TDS payable, `2400` tenant credit, `2500` vendor payable, `3000` opening equity,
  `4000` rent income, `4010` maintenance income and `4100` management-fee income, plus expense
  accounts.
- **Receipts debit the method account, not always bank.** Cash hits `1000`, cheque/UPI/bank
  transfer hit `1010`, a TDS certificate hits `1200`, and a deposit adjustment hits the deposit
  liability. The credit side is always tenant credit until an allocation moves it to receivable.
- **Deposits are liabilities.** Receiving a deposit debits deposit bank and credits deposit
  liability; refunding reverses it. The deposit reconciliation compares the ledger liability with
  the deposit register and the deposit bank balance.
- **Periods lock the books.** A closed period rejects any new entry with `409 PERIOD_CLOSED`;
  reopening restores posting. Manual journals must balance and use existing accounts.
- **Management fees are owner invoices with GST.** The fee comes from the active fee agreement
  (percent of collection, flat per unit or flat monthly, with a minimum), GST is added at the
  agreement rate, and the entry is `Dr owner receivable / Cr fee income + Cr GST payable`.
  Payment can withhold TDS: `Dr bank + Dr TDS receivable / Cr owner receivable`.
- **Reports read the ledger, not a cached total.** Rent roll, deposit register, aging, cash book,
  FY summary and TDS register are computed on demand for a property and date/FY.
- **Bank reconciliation imports statement lines and matches by account, side and amount** within
  a ±3-day window. Manual matching enforces the same account and amount; a journal line can be
  matched only once.
- **Exports run through a job record.** `POST /exports` renders rent roll, deposit register,
  aging, cash book, journal, trial balance or TDS register to CSV or XLSX. Tests run the writer
  inline (`app.exports.async=false`) so the job is immediately downloadable; production defaults
  to running it after commit.

### Phase 5 behaviour worth knowing

- **Owner portal access is owner-scoped, not role-scoped.** `POST /owners/{id}/invite` links the
  owner record to an invited login (`owner.user_id`). The portal resolves the owner from the
  signed-in user, so a user with no owner link sees `404 OWNER_NOT_FOUND`; there is no staff role
  or property scope to grant. Owners without a login still receive statements.
- **Statements are generated per ownership segment.** A month is clipped to each continuous
  ownership share, so a mid-month change produces two statements with non-overlapping period
  dates. Income and maintenance expense are allocated by the share percentage; owner-specific
  management-fee invoices are not scaled, while property-level fee invoices are.
- **Published statements are immutable.** Generation is idempotent for an existing
  owner/property/period. Publishing moves `DRAFT` to `PUBLISHED` and posts the distribution and
  fee settlement to the ledger; publishing again is a no-op. Owners only see published
  statements, and every owner-facing lookup is filtered by the linked owner id.
- **Every line is traceable.** Statement lines store `sourceType`, `sourceId` and `entryId`.
  `GET .../lines/{lineId}` returns the journal entry plus the management-fee invoice, receipt or
  work order behind it, so an owner can go from statement to source in one click.
- **Fee, GST and TDS are shown separately.** Management fee and GST come from the fee invoice;
  TDS credit comes from cleared `TDS_CERTIFICATE` receipts. TDS is shown for information and is
  not included in `netToOwner`, because it was already remitted on the owner's behalf.
- **Expense approvals use the active fee-agreement threshold.** Completing an owner-billable
  work order above the threshold creates a `PENDING` approval, notifies the owner and audits the
  request; at or below the threshold it auto-approves and posts
  `Dr maintenance expense / Cr bank`. Approval posts the expense; rejection does not.
- **Payouts carry a UTR.** A paid bank/UPI/cheque payout requires a reference, posts
  `Dr owner payable / Cr bank`, and stores the statement link. Cash payouts hit the cash account.
  Scheduled payouts can be paid later or cancelled; a paid payout cannot be cancelled.
- **The year-end pack is FY-aware.** It rolls up statements, income and expense categories, TDS
  credit, payouts and property documents for the April–March financial year, and renders as PDF.
- **Owner distributions use `3100 Owner Distributions`.** Publishing a statement posts
  `Dr owner distributions / Cr owner payable` for gross income less expenses; the fee settlement
  then reduces owner payable by fee plus GST, leaving the statement's `netToOwner` as the payout
  balance.

### Phase 6 behaviour worth knowing

- **Vendors are property-scoped records with KYC and insurance.** A vendor is created with
  category, PAN and GSTIN, moves through `PENDING`/`VERIFIED` KYC, and must be `ACTIVE` before a
  work order can be assigned. KYC and insurance files use the document module with the vendor as
  owner type.
- **Quotes are requested, submitted and accepted.** Staff request a quote for a triaged work
  order; the vendor submits an amount and scope through the portal; accepting a quote assigns the
  vendor and records the decision. A vendor can accept or decline an offered work order, which
  returns it to `TRIAGED` on decline.
- **Vendor invoices post to payables.** Approving an invoice posts
  `Dr maintenance expense + Dr GST input credit / Cr vendor payable`; paying it posts
  `Dr vendor payable / Cr bank`, requires a reference for bank/UPI/cheque, and is idempotent.
  Aging buckets by due date (current, 1–30, 31–60, 61–90, 90+).
- **Photos and unit history are first-class.** Work-order attachments reuse the document module
  and unit history rolls up every work order, cost and billable party for a unit.
- **Preventive maintenance is scheduled, not cron-only.** A schedule has a cadence, next due
  date, optional asset and unit; `generate-due` creates work orders once per schedule per due
  date, so repeated runs are safe. Assets keep their own service history.

### Phase 7 behaviour worth knowing

- **Grievances are the DPDP redressal channel.** Any signed-in user can raise one; privacy
  categories get a 30-day SLA, everything else 7 days. Staff move `OPEN → IN_PROGRESS →
  RESOLVED → CLOSED`; invalid transitions are `409`. The overdue endpoint drives the daily
  operations review, and every update notifies the raiser and is audited.
- **Opening balances are reconciled before posting.** The CSV importer previews account code,
  debit, credit and description, rejects unknown accounts, negative or double-sided rows, and
  refuses to post unless every row is valid and debits equal credits. A successful post creates
  one balanced `OPENING_BALANCE` journal entry and an import record for the migration trail.
- **Operational evidence lives in `docs/runbooks`.** Pen test, DPDP review, DR drill, load test,
  accessibility, migration, backup/restore, on-call, training and pilot runbooks are ready to
  execute; `scripts/backup.sh`, `scripts/restore.sh` and `loadtest/k6.js` provide the tooling.

### Phase 8 behaviour worth knowing

- **The gateway is config-gated.** `app.gateway.provider=dummy` (default) keeps local flows
  working; `razorpay` activates the Razorpay adapter. Webhooks are accepted only with a valid
  HMAC-SHA256 signature, fail closed when no secret is configured, and are idempotent by event id.
  Received events are reconciled through the admin console.
- **WhatsApp is an ordered sender.** When `app.whatsapp.enabled=true`, the WhatsApp Business
  sender runs ahead of the logging adapter and sends the event's DLT/template id. With WhatsApp
  disabled, the logging sender remains the fallback.
- **E-sign and e-stamp are ports with dummy adapters.** Lease documents can be sent for e-sign,
  tracked by envelope, completed manually or by callback, and listed per lease. E-stamp issues a
  certificate with duty, state and article. Real providers replace the adapters without touching
  the lease flow.
- **Screening is consent-gated.** A report is refused unless the tenant has an active
  `CREDIT_CHECK` consent; the consent record id is stored on the report. The dummy bureau returns
  a clearly-labelled mock score so the gate and persistence can be tested without PII leaving the
  system.
- **Accounting exports read the immutable journal.** Tally receives native XML vouchers; Zoho
  Books receives a journal-line CSV. Neither export can disagree with the ledger.
- **Distributions split an owner payout by investor share.** Investors are recorded per owner;
  shares must total 100% before a payout is split. Rounding is absorbed by the last investor, so
  the rows always sum to the payout, and each row is paid independently with a reference.

### Implementation deviations from the design doc

1. **Self-hosted JWT instead of Cognito.** Runs anywhere with no AWS dependency; the token
   boundary stays the same, so swapping the issuer later is contained.
2. **H2 in PostgreSQL mode instead of Testcontainers.** Docker is not available in this
   environment; the schema is still Flyway-managed and production uses PostgreSQL.
3. **Frontend, Docker Compose, Terraform and CI/CD are deferred.** The backend stays at the
   repository root as agreed; `/web` and `/infra` arrive with the first deployable slice.
4. **MFA is available and honoured at login but not forced.** `app.security.mfa-required-roles`
   is empty; add `ADMIN` there to enforce enrollment.
5. **Documents use a local filesystem adapter instead of S3.** The storage port keeps callers
   independent of the backend; an S3 adapter can replace it without API changes. Metadata is
   already recorded in Postgres with a SHA-256 checksum.
6. **CSV import commits only clean files.** The design allows async imports with partial
   reporting; Phase 1 keeps the operation synchronous and atomic so the portfolio cannot be
   half-loaded. Phase 4 adds the export job console separately.
7. **KYC fields are masked, not encrypted at rest yet.** The columns are named `_enc` so a KMS
   envelope-encryption adapter can be added without an API change; Phase 2 only guarantees that
   raw identifiers never leave the service and that access is audited.
8. **Renewal pricing, amendments and move-out landed with Phase 3.** The lease lifecycle now
   generates renewal offers and successor agreements, resolves money terms per date from the
   amendment history, and settles the deposit at move-out.
9. **Notifications use a logging sender in development.** The outbox, templates, per-event
   settings and DLT gating are real; only the email/SMS/WhatsApp adapters are stubs that log. A
   provider adapter implements the same `NotificationSender` port. Receipt PDFs are generated by a
   small dependency-free writer rather than a PDF library.
10. **Rent run and late fees are triggered by API, not a scheduler.** Both are idempotent, so an
    EventBridge or `@Scheduled` trigger can call them later without changes.
11. **XLSX export uses a dependency-free writer.** `SimpleXlsx` emits a minimal single-sheet
    workbook (inline strings, no styles) so the build stays small. Swap in Apache POI if styled
    workbooks become a requirement. Export files live under `app.storage.root/exports`; a shared
    object store can replace the local writer behind the same service.

## Recommended next step

Phases 0–8 are complete on the backend. The next milestone is the deployable slice: a web
frontend for staff, tenant, owner, vendor and technician journeys, Docker Compose and Terraform
for the `ap-south-1` environment, and CI/CD with the Phase 7 gates (tests, load test, backup
restore, pen-test retest) wired in. Run the pilot using the
[pilot launch runbook](docs/runbooks/pilot-launch.md) and track the Phase 8 provider cut-over
(Razorpay, WhatsApp, e-sign/e-stamp, screening) behind the existing feature flags.

## Reading order for review

1. `00` (2 min) — confirm the locked decisions.
2. `01` + `04` (15 min) — confirm the business model and the money rules.
3. `05` (10 min) — correct the flows where your real process differs.
4. `02` + `03` (15 min) — requirements and AWS shape.
5. `06` + `07` (5 min) — sequence and open items.
