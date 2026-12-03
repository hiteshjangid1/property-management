# 07 — Open Questions (v2)

The five blocking questions from v1 are answered; the design has been revised accordingly
(doc 00). What remains is mostly business detail that sharpens the model without changing the
architecture.

## A. Answered

| Question | Answer | Effect |
| --- | --- | --- |
| Who is the tenant of the platform? | One company | Dropped multi-tenancy, org switcher, plans, platform billing |
| Which market? | India | `ap-south-1`, INR, FY Apr–Mar, DPDP, DLT, TDS/GST |
| Property types? | Residential only | No CAM, HOA, commercial GST on rent |
| How does money move? | Dummy for now | Gateway port + dummy adapter; manual collection first-class |
| Payment provider? | Undecided | Deliberately deferred; the port makes it a configuration change |

## B. Needed before Phase 2 (leases)

### Q1. Does the company manage third-party owners, or only its own buildings?

- **Assumed:** third-party owners (doc 00, A1).
- **If own-only:** drop the owner portal, owner statements, payouts, and fee agreements;
  Phase 5 becomes internal reporting. Saves ~4 weeks.

### Q2. Who is the TDS deductor — the tenant or the company?

In an agency collection, the tenant pays rent to the company which remits to the owner. The
Income Tax Act position on who deducts 194-I in that chain needs a CA's opinion.

- **Model supports both** (`lease.tds_deductor = TENANT | COMPANY`).
- **Needed:** a written position, plus the owner's PAN capture rule.

### Q3. Are corporate leases in scope?

A company as tenant changes GST (18% on commercial use, but residential lease to a company is
still exempt), TDS (company tenant must deduct), invoicing, and notice terms.

- **Recommended:** support the data fields now, enable the workflow in Phase 8.

### Q4. What is the deposit policy?

Months of rent by city, refund window, whether deposits sit in a separate bank account,
whether interest is paid.

- **Recommended defaults:** 2–3 months (Mumbai/Delhi), 6–10 (Bengaluru), refund in 30 days,
  segregated bank account, no interest.
- **Needed:** the actual house rule per city, because it drives refund tasks and statements.

### Q5. How many properties, units, and active leases at go-live?

Sizes the migration and the performance test.

- **Assumed:** 200–1,000 units, < 1,500 leases. If it is 10×, revisit read replicas and
  reporting strategy before Phase 4.

## C. Needed before Phase 3 (collections)

### Q6. How do tenants actually pay today?

Bank transfer, UPI to a personal/business handle, cash to a staff member, cheque, or a
gateway? What proof is collected?

- This determines whether "unapplied receipts" is the primary screen (likely) or a fallback.
- **Also:** does the company want a virtual account per property/tenant (Razorpay/Cashfree
  offer this)? It removes most manual matching and is worth evaluating before building
  elaborate matching UI.

### Q7. Is the company GST-registered, and is the management fee billed with GST?

- **Assumed:** yes, 18% on the fee, rent exempt.
- **Needed:** GSTIN, SAC code, invoice numbering series, and whether fees are billed monthly
  or deducted from remittance.

### Q8. What late-fee policy is actually enforced?

Most Indian PM firms waive late fees in practice. If the real policy is "call them", build the
call task, not the fee engine.

## D. Needed before Phase 5 (owners)

### Q9. What does the owner statement look like today?

Ask for a redacted sample. It pins down categories, fee treatment, TDS presentation, and
whether owners see gross or net.

### Q10. How are payouts made and how often?

Monthly on a fixed date? On demand? Bank transfer with UTR? Does the company hold a float or
a reserve?

### Q11. What is the approval threshold and who approves?

Per property or per owner? What happens when the owner does not respond — proceed or block?

## E. Needed before Phase 6 (maintenance)

### Q12. In-house technicians or external vendors, or both?

Determines whether the technician app or the vendor portal comes first.

### Q13. Is there a preferred vendor list per property/trade?

Affects assignment UX and vendor compliance gating.

## F. Technical confirmations

| ID | Assumption | Alternative |
| --- | --- | --- |
| T1 | AWS `ap-south-1`, DR `ap-south-2` | Another Indian region/on-prem if data policy requires |
| T2 | Cognito for identity | Self-managed Spring Security if Cognito's DLT/SMS limits hurt |
| T3 | ECS Fargate (api + worker) | App Runner for a smaller ops footprint |
| T4 | Next.js on Amplify | SPA on S3+CloudFront if SEO is irrelevant (likely) |
| T5 | Postgres 16 RDS | Aurora Serverless v2 if usage is spiky |
| T6 | Terraform | CDK if the team is TypeScript-heavy |
| T7 | Monorepo | Separate repos if the team is distributed |
| T8 | No public site at MVP | Add later if the company wants direct enquiries |

## G. What I would still challenge

1. **Eight phases is a lot for a single company.** If the team is small, run Phases 0–4 and
   keep owner statements and maintenance in spreadsheets for two quarters. The ledger and
   receipts are the parts you cannot fake later.
2. **Building a portal for owners before maintenance may be the wrong order** if tenant
   complaints are the daily fire. Swap Phases 5 and 6 if so.
3. **Do not build receipt auto-matching with fuzzy logic initially.** Suggest, confirm, learn.
   Wrong auto-allocations cost more trust than manual work.
4. **Deposit handling is the reputational risk**, not rent. A late refund generates more
   complaints than a late reminder.
5. **A real gateway is not the bottleneck.** UPI-to-bank-transfer with a reference and proof
   upload works at this scale; the gateway becomes valuable when you want autopay.

## H. What I need from you next

1. Answers to Q1–Q5 (leases) — these change the schema.
2. A redacted sample lease, owner statement, and rent receipt.
3. The actual deposit and late-fee policy per city.
4. Confirmation of the account structure (operating + deposit bank accounts).
5. A decision on whether the pilot is one property or the whole book.
