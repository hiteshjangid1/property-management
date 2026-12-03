# 00 — Decision Log

**Date:** 2026-12-01
**Status:** decisions locked; docs 01–07 revised to v2 against them.

## Locked decisions

| ID | Decision | Consequence |
| --- | --- | --- |
| D1 | **Single company.** One property management company operates the system. No SaaS tenancy, no org switcher, no plans/entitlements. | Drop `organization_id` from business tables; scope by property and role assignment. `Company` becomes a single settings row. |
| D2 | **India.** Launch market is India. | `ap-south-1` (Mumbai) primary, `ap-south-2` (Hyderabad) for DR; INR; `Asia/Kolkata`; financial year Apr–Mar; DPDP Act 2023, not GDPR/FCRA. |
| D3 | **Residential only.** SFR and small multi-family. | No CAM pools, no HOA, no commercial GST on rent, no common-area reconciliation. |
| D4 | **Payments are abstracted; a dummy adapter ships first.** | `PaymentGateway` port + `DummyGateway` adapter. Real money is recorded manually (cash, cheque, UPI reference, bank transfer). Razorpay/Cashfree plugs in later without touching the finance module. |
| D5 | **The company manages properties for multiple owners.** *(assumption — confirm)* | Owner portal, owner statements, and owner approval thresholds stay in scope. If the company only manages its own buildings, Phase 5 shrinks to an internal report. |
| D6 | **No platform billing.** | No subscription, plans, usage metering, or tenant-provisioning workflows. |

## What changed from v1

| v1 assumption | v2 reality |
| --- | --- |
| Multi-tenant SaaS, `Organization` boundary, RLS | Single company, no `org_id`, authorization by property assignment |
| Platform Admin persona, provisioning, entitlements | System Admin (internal IT): users, roles, settings, audit — no commercial ops |
| Stripe Connect, cards/ACH, PCI SAQ A | Payment gateway port + dummy adapter; manual collection is first-class; UPI/Razorpay later |
| FCRA screening, adverse action, fair housing | DPDP consent, credit-bureau check with consent, police verification; no FCRA workflow |
| USD, 50 states, trust accounting per state | INR, Indian states, 11-month agreements, stamp duty/registration, TDS 194-I, GST on fees |
| GDPR/CCPA | DPDP Act 2023 (consent, purpose limitation, data principal rights, breach reporting) |
| `us-east-1` | `ap-south-1`, DR in `ap-south-2` |
| 11 personas | 8 active + applicant deferred (brokers/portals source most Indian rentals) |
| Stripe onboarding in setup | Bank account + UPI ID on the property, no processor onboarding |

## Assumptions that still need confirmation

| # | Assumption | If wrong |
| --- | --- | --- |
| A1 | The company manages third-party owner properties (not only its own). | Remove owner portal/statements; simplify ledger dimensions. |
| A2 | The company is the collection agent: tenants pay the company, the company pays owners. | If tenants pay owners directly, the ledger becomes a tracking record, not a custody record. |
| A3 | Tenants are individuals; some leases are corporate leases (company as tenant). | Corporate leases add GST, TDS, and invoicing requirements. |
| A4 | Most agreements are 11-month, unregistered; some are registered. | If most are registered, e-stamp/registration workflow moves earlier. |
| A5 | Staff are few (< 20) and mostly office-based; technicians are mobile. | Changes mobile-first priority only. |
| A6 | There is an existing book of leases to import. | If not, Phase 2 import tooling can be deferred. |

## Still open (non-blocking)

See `07-open-questions.md` §B. The two that affect the money model most: whether the company
holds deposits in a segregated bank account (A2), and whether corporate tenants are in scope
(A3).
