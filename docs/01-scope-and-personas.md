# 01 — Scope, Personas & Permissions (v2)

## 1. What this is

A single-company residential property management system for the Indian market. One property
management company runs its entire book — properties, owners, leases, rent, maintenance,
statements — on one platform, with separate experiences for its staff, its owners, its
tenants, and its vendors.

It is **not** a SaaS product. There is one `Company` record, one set of settings, one
brand. If that ever changes, the change is a schema migration plus an auth change — see
doc 00, D1.

### 1.1 Operating model

```
Company (the property management firm)
 ├── Staff (Admin, Manager, Accountant, Leasing, Technician) — role + property scope
 ├── Owners (clients) — own one or more properties, receive statements and payouts
 ├── Properties → Units — the rentable assets
 ├── Tenants — occupy units under a lease, pay rent, raise requests
 ├── Vendors — external service providers, scoped to assigned work
 └── Money — invoices, collections, deposits, expenses, owner statements
```

The company collects rent from tenants as an agent of the owner, deducts its management
fee and approved expenses, and remits the balance. Deposits are held on the owner's behalf.
*(Assumption A1/A2 — confirm; see doc 00.)*

### 1.2 India-specific rules the product must express

| Topic | Rule to model |
| --- | --- |
| Agreement types | 11-month leave & license (most common, avoids registration), registered lease (≥12 months), leave & license. Store type, stamp duty paid, registration number and date. |
| Stamp duty | State-specific; record amount, payment reference, and e-stamp certificate. Do not compute it — capture it. |
| Security deposit | Typically 1–10 months' rent depending on city; configurable per property. Refund window 30–60 days; track the deadline. |
| Rent cycle | Monthly, due on a configured day (usually 1st–5th), grace period 3–5 days, late fee with a cap. |
| TDS (194-I) | 10% where annual rent exceeds ₹2.4 lakh and the tenant is a business/company. Capture landlord PAN, TDS rate, monthly TDS deducted, and quarterly credit. Legal review required on whether the company or the tenant is the deductor in each arrangement. |
| GST | Residential rent is exempt. The company's **management fee** attracts 18% GST — fee invoices need GSTIN, HSN/SAC, and a tax breakdown. |
| Financial year | April–March. Owner statements, fee reporting, and TDS summaries follow FY, not calendar year. |
| Notice | 1–2 months typical; Model Tenancy Act 2021 as a default, state law overrides. |
| Verification | Police verification of tenants is the landlord's responsibility in many states; track status and document, do not automate the check. |
| Numbering | Indian digit grouping (₹1,00,000), lakh/crore in summaries; ISO amounts in the database. |
| Signature | Aadhaar eSign / DSC under the IT Act 2000 for digital execution; physical signed scan otherwise. |
| Communications | WhatsApp is the primary channel for most tenants; SMS requires DLT template registration; email secondary. |

## 2. Scope

### 2.1 MVP (Phases 0–6)

| Area | Included |
| --- | --- |
| Access | Staff accounts with roles and property scope; owner, tenant, vendor portal invitations; MFA for staff |
| Portfolio | Properties, buildings, units, ownership shares, amenities, unit status, documents |
| Tenancy | Lease creation (11-month or registered), parties, rent and deposit terms, amendments, renewals, notices, move-out |
| Rent | Rent run, invoices, manual collection (cash/cheque/UPI/bank transfer), partial payments, late fees, receipts, delinquency |
| Payments | Gateway abstraction with a dummy adapter; online UPI/card later |
| Maintenance | Tenant requests with photos, triage, technician/vendor assignment, timeline, cost capture |
| Owners | Monthly statement (FY-aware), management fee + GST, expense approvals, payout records |
| Reporting | Rent roll, delinquency, occupancy, maintenance KPIs, owner statement PDF, TDS summary |
| Admin | Company settings, users and roles, audit log, data export |

### 2.2 Later

- Real payment gateway (Razorpay/Cashfree) with UPI Autopay e-mandates and reconciliation.
- Aadhaar eSign / DSC integration with an e-stamp provider.
- WhatsApp Business API notifications.
- Tenant screening via credit bureau + employment verification.
- Accounting export (Tally, Zoho Books, QuickBooks India).
- Owner distributions for multi-investor LLC/HUF structures.
- Native mobile app; PWA covers residents and technicians first.

### 2.3 Out of scope

- Commercial property, CAM reconciliation, HOA/society management.
- Becoming a payment aggregator or holding funds in a licensed wallet.
- Filing GST/TDS returns on the owner's behalf (we produce data, not filings).
- Brokerage/listing marketplace; the company sources tenants through its own channels.

## 3. Personas

### P1 — System Admin (company principal / IT)

Runs the platform: user accounts, roles, property assignments, company settings, integrations,
audit review, data exports. Cares about control and traceability, not daily operations.
**Success:** access changes take minutes and every change is attributable.

### P2 — Property Manager

The core operator. Owns a set of properties: occupancy, leases, renewals, maintenance,
tenant issues, owner communication. Lives in a queue, not a dashboard.
**Pain:** rent status, lease dates, and repair history scattered across WhatsApp, Excel, and
paper files. **Success:** every unit has a visible next action; nothing depends on memory.

### P3 — Accountant

Runs the money: rent run, collections matching, deposit ledger, vendor payables, owner
statements, GST on fees, TDS summaries, month/FY close.
**Pain:** matching bank credits to tenants by narration; owner statements rebuilt in Excel
every month. **Success:** every rupee traceable; close in days, not weeks.

### P4 — Leasing Executive *(optional at launch)*

Handles enquiries, site visits, applications, agreement drafting and execution. In many
Indian PM firms this is the manager's job; the role exists so it can be separated later.
**Success:** time-to-lease and response time measured.

### P5 — Technician (in-house)

Mobile-first. Receives assigned work, sees unit history, records photos/notes/parts, marks
complete. **Success:** first-time fix rate and resolution time improve.

### P6 — Vendor (external)

Receives jobs, quotes, completes work, uploads invoice, tracks payment. **Success:** no
phone tag; predictable payment.

### P7 — Owner (client)

Owns one or more properties; wants occupancy, income, expenses, and statements without
asking. Approves spends above a threshold.
**Pain:** statements arrive late; unexpected deductions; no visibility between statements.
**Success:** fewer "where is my money" calls.

### P8 — Tenant

Pays rent, raises repairs, stores agreement and receipts, gives notice, gets deposit back.
**Pain:** uncertain about dues, no proof of payment, repairs via phone calls.
**Success:** on-time payment rate up; "did you receive my payment" calls down.

### P9 — Applicant / Prospect — **deferred**

Most Indian rentals are sourced through brokers and portals. A lightweight enquiry form is
enough at MVP; a full application/screening pipeline is Phase 7+.

## 4. Permission matrix

**F** full · **W** write within assigned scope · **R** read · **A** approve · **—** none.
Scope = properties assigned to the user, or ownership/lease relationship for external users.

| Capability | Admin | Manager | Accountant | Leasing | Technician | Vendor | Owner | Tenant |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Company settings, users, roles | F | — | — | — | — | — | — | — |
| Audit log | F | — | R | — | — | — | — | — |
| Properties & units | F | W | R | R | R | — | R (own) | R (own unit) |
| Ownership & fee agreements | F | R | R | — | — | — | R (own) | — |
| Lease creation & amendments | F | W | R | W (draft) | — | — | R (own) | R (own) |
| Renewals & notices | F | W | R | W | — | — | R (own) | W (own notice) |
| Rent invoices & adjustments | F | W | F | — | — | — | R (own) | R (own) |
| Record payments & refunds | F | R | F | — | — | — | — | — |
| Deposit ledger & disposition | F | W | F | — | — | — | A | R (own) |
| Work orders | F | F | R | R | W (assigned) | W (assigned) | R (own) | W (own unit) |
| Vendors & payables | F | W | F | — | — | R (own) | R (own property) | — |
| Owner statements & payouts | F | R | F | — | — | — | R (own) | — |
| Reports & exports | F | W (scoped) | F | R (scoped) | — | — | R (own) | — |
| Tenant/owner portal invites | F | W | — | W | — | — | — | — |

Notes:

- **Approval thresholds are data**, per property: an owner approves spend above
  `approval_threshold` (default ₹10,000).
- **Property scope** is an attribute of the staff user (`user_property_assignment`), applied
  after the role check. Not a separate role.
- **Vendors** are external identities scoped to assigned work orders, not staff memberships.
- **Tenant** access is derived from an active lease party record with `portal_access = true`.

## 5. Success metrics

| Metric | Definition | MVP target |
| --- | --- | --- |
| Rent collection rate | Collected by 10th / billed | ≥ 92% |
| Days to close month | Month end → owner statements published | ≤ 5 working days |
| Unapplied receipts | Payments not allocated 24h after receipt | 0 |
| Maintenance first response | Request → first human action | < 4 working hours |
| Deposit refunds on time | Refunded within the lease's stated window | 100% |
| Owner statement views | Owners who opened the statement | > 60% |
| Ledger integrity | Journals where debits ≠ credits | 0 |
