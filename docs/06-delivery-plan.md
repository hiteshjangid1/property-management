# 06 — Delivery Plan (v2)

Persona-driven vertical slices. Every phase leaves the system deployable and usable by the
personas it unlocks. Assumed team: 1 lead, 2 backend, 1 frontend, 1 product/design, 0.5 QA.

## Phase 0 — Foundations (3 weeks, internal only)

- Monorepo, package rename, Kotlin DSL, profiles, Docker Compose, seeded demo company.
- Flyway baseline, `ddl-auto=validate`, Testcontainers harness.
- Auth: Cognito, invite-only accounts, MFA, JWT, roles, property scope, session revocation.
- Audit module (AOP + hash chain) wired to all writes.
- App shell, design system, error format, OpenAPI + diff gate, request ids.
- CI/CD to dev; Terraform for dev/staging/prod; observability baseline.
- `PaymentGateway` port + `DummyGatewayAdapter` skeleton (no finance logic yet).

**Exit:** an admin can create a user, assign a role and property scope, and every action is
audited; deploy to dev is one click.

## Phase 1 — Admin & portfolio (4 weeks)

**Personas:** Admin, Manager.

- Company profile, GSTIN/PAN, bank accounts, signatory, FY settings.
- Users, roles, property scope, invitation and suspension with handover.
- Properties, buildings, units, owners (individual/HUF/company/trust), ownership shares.
- Fee agreements with GST and approval thresholds.
- Property documents, unit status, CSV import.
- Audit explorer.

**Exit:** the company's real portfolio can be loaded and permission scoping is proven by
negative tests.

## Phase 2 — Leases & tenants (4 weeks)

**Personas:** Manager, Tenant (read-only portal).

- Lease creation (11-month / registered / leave & license), parties, KYC, PAN, police
  verification, stamp duty and registration fields.
- Executed document upload + versioning.
- Deposit recording and refund deadline.
- Tenant invite, DPDP consent, lease summary, document access.
- Renewal and notice flows (state machine only; no money yet).

**Exit:** a real lease can be onboarded end to end and the tenant can sign in and see it.

## Phase 3 — Rent & collections (5 weeks)

**Personas:** Tenant, Accountant.

- Rent run, charge types, proration, late fees, waivers.
- Manual collection: cash, cheque, UPI reference, bank transfer, proof upload.
- Unapplied receipts queue with suggested matching.
- Partial payment, overpayment credit, advance rent.
- Dummy gateway checkout (success/failure/refund) behind the port.
- Receipts (PDF), tenant payment history, SMS/WhatsApp/email reminders (DLT-approved).
- Delinquency worklist v1.

**Exit:** a full month of rent can be billed and collected for a seeded portfolio; a bounced
cheque reverses cleanly; no receipt is ever double-applied.

## Phase 4 — Ledger & accounting (5 weeks)

**Personas:** Accountant.

- Double-entry journal, chart of accounts, deposit (liability) accounts.
- Rent roll, deposit register, delinquency aging, cash book.
- Bank reconciliation and three-way deposit reconciliation.
- Management fee + 18% GST invoice, TDS capture and FY summary.
- Month/FY close and period locking.
- Async exports (CSV/XLSX) and job console.

**Exit:** every rupee traces to a source; journals always balance (property-based test);
month close completes in the NFR budget on seeded data.

## Phase 5 — Owner portal & statements (4 weeks)

**Personas:** Owner.

- Owner portfolio view: occupancy, income, expenses, open items.
- Statement generation (FY-aware, PDF + drill-down), fee and GST breakdown, TDS credit.
- Expense approval above threshold.
- Payout records with UTR.
- Year-end pack.

**Exit:** an owner can trace any statement line to its source in ≤ 3 clicks; a mid-year
ownership change splits correctly.

## Phase 6 — Maintenance & vendors (4 weeks)

**Personas:** Tenant, Technician, Vendor, Manager.

- Requests with photos, triage, SLA, escalation.
- Technician mobile task list, unit history, cost capture.
- Vendor portal: KYC, insurance, accept/decline, quote, completion, invoice.
- Vendor payables and aging.
- Cost billable to owner or tenant.

**Exit:** a request travels tenant → vendor → quote → approval → completion → invoice →
payment with a complete audit trail.

**Status: complete (backend).** Delivered as the `vendor` module with work-order photos, quotes,
invoices, payables/aging, assets, schedules and the vendor portal.

## Phase 7 — Hardening & go-live (3 weeks)

- Penetration test, DPDP review, consent and grievance flow verified.
- DR drill (restore + regional failover), load test at 3× expected volume.
- Accessibility audit on tenant/owner surfaces.
- Data migration dry run against the real book, reconciled opening balances.
- Runbooks, on-call, backup/restore evidence.
- Staff training and a pilot property.

**Exit:** pilot live for one month with daily reconciliation and no P1 incidents.

**Status: code deliverables complete; operational gates pending execution.** Grievance flow,
opening-balance import, runbooks, backup/restore scripts and the load test are in the repository;
the pen test, DR drill, accessibility audit, training and pilot month are executed against the
checklists in `docs/runbooks/`.

## Phase 8 — After go-live (priority order)

1. Real payment gateway (Razorpay/Cashfree) with UPI Autopay and reconciliation.
2. WhatsApp Business notifications.
3. E-sign + e-stamp integration.
4. Accounting export (Tally/Zoho Books).
5. Tenant screening (credit bureau + employment) with consent.
6. Preventive maintenance schedules and asset history.
7. Owner distributions for multi-investor entities.

**Status: complete (backend), provider cut-over config-gated.** Razorpay, WhatsApp, e-sign,
e-stamp and screening adapters are selectable by configuration; dummy/logging adapters remain the
safe default. Tally/Zoho exports, preventive maintenance, asset history and distributions are
implemented and tested.

---

## Summary

| Phase | Personas | Weeks | Main risk |
| --- | --- | --- | --- |
| 0 | — | 3 | Under-investing taxes every later phase |
| 1 | Admin, Manager | 4 | Ownership/fee modelling |
| 2 | Manager, Tenant | 4 | Lease legal fields and KYC |
| 3 | Tenant, Accountant | 5 | Receipt matching, partial payments |
| 4 | Accountant | 5 | Ledger correctness, TDS/GST |
| 5 | Owner | 4 | Statement accuracy, mid-year splits |
| 6 | Tenant, Tech, Vendor | 4 | Vendor compliance, SLA logic |
| 7 | all | 3 | Migration reconciliation, DPDP |

**≈ 32 weeks (8 months)** to pilot-ready with the assumed team. If the team is two people,
double it; if it is one, cut Phases 5–6 from v1 and run owner statements manually for the
first year.

## Definition of done (every story)

- [ ] Forward-only migration + index review.
- [ ] Logic in the owning module; no cross-module table access.
- [ ] Permission + property-scope check; negative scope test added.
- [ ] Audit event on every write; PII review of new fields.
- [ ] Unit test for rules, integration test for the endpoint, one e2e for the journey.
- [ ] OpenAPI updated; no breaking change without versioning.
- [ ] Empty/loading/error states.
- [ ] Money/legal changes feature-flagged.
- [ ] Runbook entry if a new failure mode exists.

## Risks

| Risk | Impact | Mitigation |
| --- | --- | --- |
| TDS deductor position is wrong (company vs tenant) | High — compliance | CA review before Phase 4; model both, configure per lease |
| Deposit refund deadlines missed | High — disputes | Deadline is a task with escalation, not a report |
| Receipt matching errors | High — trust | Suggestions only, never auto-apply; reversal not edit |
| Bank/UPI reconciliation is manual and messy | Medium | Design for unapplied receipts from day one; import bank CSV |
| Scope creep into commercial/HOA | Medium | Explicitly out of scope |
| Building a real gateway too early | Medium | Dummy adapter + port; integrate after pilot |
| Data migration of an existing book | High | Dry run in Phase 7, reconciled opening balances |
| Single-person knowledge | Medium | ADRs, runbooks, pair on finance |

## What I would not build

1. **A report builder.** Five reports that people use, plus exports.
2. **A native mobile app in year one.** PWA with camera upload is enough.
3. **A public listing site.** Tenants are sourced through brokers and portals.
4. **A tenant screening workflow** before the core money loop works.
5. **A custom e-sign stack.** Upload the signed scan until volume justifies an ASP.
