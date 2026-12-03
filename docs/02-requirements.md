# 02 — Requirements (v2)

Every functional requirement: ID, priority (`M` must / `S` should / `C` could), phase.
Non-functional requirements are measurable — no adjectives without a number.

## 1. Functional requirements

### 1.1 Access & administration (`IAM`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-IAM-1 | Staff accounts are created by an Admin (no self-signup); invitation links expire in 72h, single-use. | M | 0 |
| FR-IAM-2 | Email + password login with TOTP MFA; MFA mandatory for Admin and Accountant. | M | 0 |
| FR-IAM-3 | Roles are assigned per user with an optional property scope; permissions are enforced server-side on every request. | M | 0 |
| FR-IAM-4 | Suspending a user revokes active sessions within 60 seconds and lists their open work for reassignment. | M | 1 |
| FR-IAM-5 | Every write emits an audit event: actor, action, entity, before/after, IP, request id. | M | 0 |
| FR-IAM-6 | Admin can export all data for a person (DPDP data-principal access request) as a machine-readable bundle. | M | 5 |
| FR-IAM-7 | Admin can anonymize a person on erasure request where no legal retention obligation applies. | S | 5 |
| FR-IAM-8 | Staff can be assigned to a subset of properties; all queries respect that scope. | M | 1 |

### 1.2 Portfolio (`PORT`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-PORT-1 | CRUD properties: type, address with PIN code and state, amenities, photos, owner(s), agreement defaults. | M | 1 |
| FR-PORT-2 | CRUD buildings and units: label, beds, baths, sqft, market rent, status. | M | 1 |
| FR-PORT-3 | Unit status: `VACANT`, `NOTICE`, `OCCUPIED`, `MAKE_READY`, `OFFLINE` (listing states added only if Phase 7 happens). | M | 1 |
| FR-PORT-4 | Ownership shares with effective dates; active shares must sum to 100%. | M | 1 |
| FR-PORT-5 | Per-property defaults: deposit months, due day, grace days, late-fee policy, approval threshold, notice period. | M | 1 |
| FR-PORT-6 | Bulk import units from CSV with validated preview and row-level errors. | S | 2 |
| FR-PORT-7 | Store property documents: ownership proof, tax receipts, insurance, society NOC. | M | 2 |

### 1.3 Leases & tenancy (`TEN`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-TEN-1 | Create a lease with type (`ELEVEN_MONTH`, `REGISTERED`, `LEAVE_LICENSE`), start/end, rent, due day, deposit, notice period. | M | 2 |
| FR-TEN-2 | Record lease parties and roles (primary tenant, co-tenant, occupant, guarantor); only tenants with portal access get logins. | M | 2 |
| FR-TEN-3 | Capture stamp duty amount, e-stamp certificate reference, registration number and date when applicable. | M | 2 |
| FR-TEN-4 | Capture tenant KYC: ID type/number (masked), PAN where TDS applies, police verification status + document. | M | 2 |
| FR-TEN-5 | Upload the executed agreement; version it; restrict access by role and party. | M | 2 |
| FR-TEN-6 | Amend a lease with effective-dated changes; history is never overwritten. | M | 3 |
| FR-TEN-7 | Renewal workflow: propose terms → tenant accepts/declines → new agreement or month-to-month. | M | 3 |
| FR-TEN-8 | Notice to vacate, move-out inspection with photos, and deposit disposition with itemized deductions and a deadline. | M | 3 |
| FR-TEN-9 | Pro-rate rent for mid-month move-in/out using a configurable day-count rule. | M | 3 |

### 1.4 Billing & collection (`PAY`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-PAY-1 | Generate a monthly rent run: one invoice per active lease, recurring charges, proration. | M | 3 |
| FR-PAY-2 | Charge types: rent, maintenance, electricity/water pass-through, late fee, NSF/return fee, miscellaneous with reason. | M | 3 |
| FR-PAY-3 | Record offline collections: cash, cheque, UPI reference, bank transfer, with date, reference, and proof upload. | M | 3 |
| FR-PAY-4 | Allocate one receipt across invoices; support partial payment, overpayment credit, and advance rent. | M | 3 |
| FR-PAY-5 | **Payment gateway abstraction**: `PaymentGateway` port with a `DummyGateway` adapter (simulate success/failure/refund) usable end to end without real money. | M | 3 |
| FR-PAY-6 | Real gateway adapter (Razorpay/Cashfree) can be added without changes to invoices, ledger, or UI contracts. | M | 3 |
| FR-PAY-7 | Late fees per policy with grace period, cap, and audited waiver with reason. | M | 3 |
| FR-PAY-8 | Receipt for every collection; tenant can download a payment history and annual rent summary. | M | 3 |
| FR-PAY-9 | Every money movement posts a balanced double-entry journal with property/unit/owner/lease dimensions. | M | 4 |
| FR-PAY-10 | Deposits are tracked per lease in a segregated liability account; movements are journaled. | M | 4 |
| FR-PAY-11 | Refunds, bounced cheques, and reversals create reversing entries, never edits. | M | 4 |
| FR-PAY-12 | Management fee calculation (flat, % collected, tiered) plus 18% GST on the fee, with a GST-compliant fee invoice. | M | 4 |
| FR-PAY-13 | TDS capture per lease (rate, PAN, monthly deduction) and an FY summary for the owner. | S | 4 |
| FR-PAY-14 | Three-way reconciliation: bank statement, book balance, deposit ledger. | S | 4 |
| FR-PAY-15 | UPI Autopay / e-mandate enrollment and pre-debit notification. | C | 7 |

### 1.5 Maintenance (`MNT`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-MNT-1 | Tenant raises a request with category, description, photos, access instructions, permission to enter. | M | 3 |
| FR-MNT-2 | Triage sets priority and SLA from category (habitability: no water, electrical hazard, lockout). | M | 3 |
| FR-MNT-3 | Assign to technician or vendor; notify with full context and unit history. | M | 3 |
| FR-MNT-4 | Status timeline: `NEW → TRIAGED → ASSIGNED → SCHEDULED → IN_PROGRESS → COMPLETED → CLOSED`, plus `ON_HOLD`/`CANCELLED`. | M | 3 |
| FR-MNT-5 | Capture labour, materials, and vendor cost; mark billable to owner or tenant. | M | 4 |
| FR-MNT-6 | Escalate on SLA breach (manager, then admin). | S | 4 |
| FR-MNT-7 | Preventive schedules per asset (AC service, water tank cleaning, pest control). | C | 7 |

### 1.6 Vendors & payables (`VEN`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-VEN-1 | Vendor records: trade, contact, GSTIN, PAN, bank details, insurance, rating, payment terms. | M | 4 |
| FR-VEN-2 | Track vendor invoices against work orders; aging report; mark paid with reference. | M | 4 |
| FR-VEN-3 | Vendor portal: assigned jobs, quote submission, completion photos, invoice upload, payment status. | S | 6 |
| FR-VEN-4 | Block assignment when insurance or KYC documents are expired (configurable). | S | 6 |

### 1.7 Owners (`OWN`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-OWN-1 | Owner portal: owned properties, occupancy, current-month income/expense, open items. | M | 5 |
| FR-OWN-2 | Monthly statement: income, expenses by category, management fee + GST, TDS, net remittance, PDF. | M | 5 |
| FR-OWN-3 | Statements follow the Indian financial year (Apr–Mar); period selection and FY summary. | M | 5 |
| FR-OWN-4 | Expense approval above the property threshold, with notification and audit. | S | 5 |
| FR-OWN-5 | Payout records: amount, method, UTR/reference, date, statement link. | M | 5 |
| FR-OWN-6 | Year-end pack: statements, expense summary, TDS summary, documents. | S | 5 |

### 1.8 Reporting (`RPT`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-RPT-1 | Rent roll as of a date: unit, tenant, lease end, rent, deposit, balance. | M | 4 |
| FR-RPT-2 | Delinquency aging (0–30/31–60/61–90/90+) with drill-down. | M | 4 |
| FR-RPT-3 | Occupancy and vacancy trend by property. | M | 4 |
| FR-RPT-4 | Maintenance KPIs: volume, SLA compliance, mean resolution time, cost per unit. | S | 5 |
| FR-RPT-5 | Deposit register: held, due for refund, overdue refunds. | M | 4 |
| FR-RPT-6 | Export any report to CSV/XLSX; large exports async with a download link. | M | 4 |
| FR-RPT-7 | Period close locks a month; reopening is explicit and audited. | S | 5 |

### 1.9 Platform operations (`OPS`)

| ID | Requirement | Pri | Phase |
| --- | --- | --- | --- |
| FR-OPS-1 | Company profile: legal name, GSTIN, PAN, address, logo, bank accounts, signatory. | M | 0 |
| FR-OPS-2 | Notification templates for email, SMS (DLT-registered), and in-app; per-event toggles. | M | 3 |
| FR-OPS-3 | Job console: view running/failed jobs, retry, inspect DLQ. | S | 4 |
| FR-OPS-4 | Audit explorer with filters by actor, entity, date; export. | M | 1 |
| FR-OPS-5 | Backup/restore runbook exercised before go-live. | M | 6 |

## 2. Non-functional requirements

### 2.1 Performance & capacity

| ID | Target |
| --- | --- |
| NFR-PERF-1 | API p95 ≤ 300 ms, p99 ≤ 800 ms at 100 rps sustained (single company scale). |
| NFR-PERF-2 | Listing/detail pages LCP ≤ 2.5 s on 4G; works on a ₹10k Android device. |
| NFR-PERF-3 | Rent run for 2,000 leases < 3 min, async, with progress. |
| NFR-PERF-4 | Owner statement batch for 200 owners < 5 min, async. |
| NFR-PERF-5 | Design for 5,000 units and 8,000 leases without schema change; load tested at 3×. |
| NFR-PERF-6 | Every list endpoint paginated; no unbounded query. |

### 2.2 Availability

| ID | Target |
| --- | --- |
| NFR-AVL-1 | 99.9% monthly availability; maintenance windows announced. |
| NFR-AVL-2 | RPO ≤ 5 min (PITR), RTO ≤ 2 h; cross-region backup copy. |
| NFR-AVL-3 | No single-AZ dependency; DB Multi-AZ, ≥2 API tasks. |
| NFR-AVL-4 | Gateway/provider outage never loses a user's input; queue and retry. |
| NFR-AVL-5 | Async handlers idempotent, retried with backoff, DLQ with alert. |
| NFR-AVL-6 | Zero-downtime deploys; rollback ≤ 10 min. |

### 2.3 Security

| ID | Target |
| --- | --- |
| NFR-SEC-1 | OWASP ASVS L2; threat model per phase; annual penetration test. |
| NFR-SEC-2 | TLS 1.2+, HSTS, secure cookies, strict CSP. |
| NFR-SEC-3 | Encryption at rest with KMS (RDS, S3, EBS, backups). |
| NFR-SEC-4 | Property-scope enforcement tested negatively on every endpoint (manager A cannot read property B). |
| NFR-SEC-5 | No card data ever touches our systems; the dummy adapter stores no instrument data; the real adapter must use hosted/tokenized flows. |
| NFR-SEC-6 | Aadhaar/PAN/ID numbers masked in UI and logs; PAN and bank details encrypted at column level. |
| NFR-SEC-7 | Secrets in Secrets Manager; 90-day rotation; no secrets in env files or CI logs. |
| NFR-SEC-8 | Passwords ≥ 12 chars checked against breach lists; MFA mandatory for Admin/Accountant. |
| NFR-SEC-9 | Rate limits on login, OTP, public forms, payment endpoints. |
| NFR-SEC-10 | Uploads: type/size validation, malware scan, served only via short-lived signed URLs. |
| NFR-SEC-11 | Audit log append-only and tamper-evident; retained 8 years (financial records). |

### 2.4 India compliance

| ID | Requirement |
| --- | --- |
| NFR-CMP-1 | **DPDP Act 2023**: purpose-specific consent at collection (KYC, screening, communications), plain-language notice, consent withdrawal, data-principal access/correction/erasure, breach notification to the Data Protection Board, grievance officer contact. |
| NFR-CMP-2 | Data localization: primary storage in India (`ap-south-1`); no cross-border transfer without a documented basis. |
| NFR-CMP-3 | SMS only through DLT-registered headers/templates (TRAI); WhatsApp opt-in recorded. |
| NFR-CMP-4 | TDS 194-I fields and FY summaries; GST-compliant fee invoices with GSTIN and SAC. |
| NFR-CMP-5 | E-signature records: consent, signer attribution, audit certificate, retention; Aadhaar eSign only via a licensed ASP. |
| NFR-CMP-6 | Financial records retained 8 years; lease records per the agreement plus 8 years; DPDP erasure does not override statutory retention. |
| NFR-CMP-7 | Accessibility WCAG 2.1 AA for tenant and owner surfaces. |

### 2.5 Operability

| ID | Target |
| --- | --- |
| NFR-OPS-1 | JSON logs with `request_id`, `user_id`, `property_id`; no PII. |
| NFR-OPS-2 | RED metrics, traces (OTel), dashboards for payments, jobs, DB. |
| NFR-OPS-3 | Alerts: payment webhook backlog, DLQ growth, job failure, DB failover, disk/connections. |
| NFR-OPS-4 | One-command local env (Docker Compose) with seeded demo data. |
| NFR-OPS-5 | Forward-only reviewed migrations; expand/contract. |
| NFR-OPS-6 | Every deploy traceable to commit, migration set, and flag state. |

### 2.6 Usability

| ID | Target |
| --- | --- |
| NFR-UX-1 | Tenant flows work on a 360 px viewport with camera upload and low bandwidth. |
| NFR-UX-2 | Money actions always show a summary before commit. |
| NFR-UX-3 | INR with Indian digit grouping; `Asia/Kolkata`; FY-aware periods. |
| NFR-UX-4 | Empty, loading, and error states designed; no dead ends. |

## 3. Integrations

| Integration | Purpose | Now | Failure behaviour |
| --- | --- | --- | --- |
| Payment gateway | UPI/card/netbanking | Dummy adapter | Intent queued, retried, never marked paid optimistically |
| SMS (DLT) | OTP, reminders | SES/SNS India or a local provider | Fallback to email; DLT template errors surfaced |
| WhatsApp Business | Rent reminders, updates | Later | Fallback to SMS/email |
| E-sign / e-stamp | Agreement execution | Later (upload signed scan now) | Lease stays `PENDING_SIGNATURE` |
| Credit bureau | Tenant screening | Later, consent-gated | Application stays pending; manual override audited |
| Tally / Zoho Books | Accounting export | Later | Batch export with reconciliation report |
| Maps/geocoding | Address validation, dispatch | Later | Manual entry allowed |

## 4. Data classification

| Class | Examples | Handling |
| --- | --- | --- |
| Internal | Property details, unit specs | Authenticated, scope-checked |
| Confidential | Leases, invoices, statements, photos | Encrypted, signed URLs, access logged |
| Restricted | Aadhaar/PAN, bank accounts, credit reports, KYC docs | Column encryption, masked UI, no logs, shortest retention |

## 5. Go-live checklist (business, not just technical)

- [ ] Company GSTIN, PAN, bank accounts, and signatory configured.
- [ ] Fee agreement and GST treatment confirmed by a CA.
- [ ] TDS deductor position confirmed by a CA (company vs tenant).
- [ ] Deposit handling policy and refund window documented per state.
- [ ] DPDP notice, consent copy, and grievance officer published.
- [ ] DLT headers/templates approved for SMS.
- [ ] Sample lease template reviewed by a lawyer.
- [ ] Opening balances and migrated leases reconciled to the old system.
