# 04 — Domain Model (v2)

Single company; no `organization_id`. The security boundary is the **property**, and the
money boundary is the **owner**. Diagrams are split for readability but share one schema.

## 1. Company, people, portfolio

```mermaid
erDiagram
    COMPANY ||--o{ USER : employs
    ROLE ||--o{ USER_ROLE : grants
    USER ||--o{ USER_ROLE : holds
    USER ||--o{ USER_PROPERTY : scoped_to
    PROPERTY ||--o{ USER_PROPERTY : visible_to
    USER ||--o| PERSON : identifies
    OWNER ||--o| PERSON : represents
    OWNER ||--o{ OWNERSHIP : holds
    PROPERTY ||--o{ OWNERSHIP : divided_into
    UNIT ||--o{ OWNERSHIP : may_be_divided
    OWNER ||--o{ FEE_AGREEMENT : signs
    PROPERTY ||--o{ FEE_AGREEMENT : governed_by
    PROPERTY ||--o{ BUILDING : contains
    PROPERTY ||--o{ UNIT : contains
    BUILDING ||--o{ UNIT : contains
    PROPERTY ||--o{ ASSET : has
    COMPANY ||--o{ AUDIT_EVENT : records
    PERSON ||--o{ CONSENT : gives

    COMPANY {
        uuid id PK
        varchar legal_name
        varchar gstin
        varchar pan_enc
        varchar address
        varchar state
        varchar phone
        varchar email
        varchar logo_key
        int fy_start_month
        varchar timezone
        char currency
        jsonb bank_accounts
    }
    USER {
        uuid id PK
        varchar email UK
        varchar phone
        varchar full_name
        varchar status
        boolean mfa_enabled
        timestamptz last_login_at
        timestamptz created_at
    }
    ROLE {
        uuid id PK
        varchar code UK
        varchar name
        jsonb permissions
        boolean is_system
    }
    USER_ROLE {
        uuid id PK
        uuid user_id FK
        uuid role_id FK
    }
    USER_PROPERTY {
        uuid id PK
        uuid user_id FK
        uuid property_id FK
    }
    PERSON {
        uuid id PK
        uuid user_id FK
        varchar full_name
        varchar email
        varchar phone
        varchar id_type
        varchar id_number_enc
        varchar pan_enc
        date date_of_birth
        varchar status
    }
    OWNER {
        uuid id PK
        uuid person_id FK
        varchar entity_type
        varchar legal_name
        varchar pan_enc
        varchar gstin
        jsonb payout_details
        varchar status
    }
    PROPERTY {
        uuid id PK
        varchar name
        varchar type
        varchar address_line1
        varchar locality
        varchar city
        varchar state
        varchar pin_code
        numeric lat
        numeric lng
        varchar status
        int default_deposit_months
        int default_due_day
        int grace_days
        numeric approval_threshold
        jsonb settings
    }
    BUILDING {
        uuid id PK
        uuid property_id FK
        varchar name
        int floors
        int year_built
    }
    UNIT {
        uuid id PK
        uuid property_id FK
        uuid building_id FK
        varchar label
        int beds
        numeric baths
        int sqft
        numeric market_rent
        varchar status
        varchar furnishing
    }
    OWNERSHIP {
        uuid id PK
        uuid owner_id FK
        uuid property_id FK
        uuid unit_id FK
        numeric share_pct
        date effective_from
        date effective_to
    }
    FEE_AGREEMENT {
        uuid id PK
        uuid property_id FK
        uuid owner_id FK
        varchar fee_type
        numeric rate
        numeric minimum_fee
        numeric gst_rate
        numeric approval_threshold
        date effective_from
        date effective_to
    }
    ASSET {
        uuid id PK
        uuid property_id FK
        uuid unit_id FK
        varchar kind
        varchar make
        varchar model
        date installed_on
        date warranty_until
    }
    VENDOR {
        uuid id PK
        varchar company_name
        varchar contact_name
        varchar phone
        varchar email
        varchar gstin
        varchar pan_enc
        text_array trades
        jsonb bank_details
        date insurance_expires_on
        numeric rating
        varchar status
    }
    CONSENT {
        uuid id PK
        uuid person_id FK
        varchar purpose
        varchar notice_version
        varchar channel
        timestamptz granted_at
        timestamptz withdrawn_at
        varchar evidence
    }
    AUDIT_EVENT {
        uuid id PK
        uuid actor_user_id
        varchar action
        varchar entity_type
        uuid entity_id
        jsonb before_state
        jsonb after_state
        varchar request_id
        varchar ip
        varchar prev_hash
        varchar hash
        timestamptz occurred_at
    }
```

Notes:

- **`OWNER` is a legal entity**, not a user. An owner may have a portal login (`PERSON.user_id`)
  or exist only as a record. This fits Indian ownership structures (individual, HUF, company,
  trust).
- **`PERSON` unifies staff, tenants, owners, and guarantors.** One person, one KYC record, one
  consent history.
- **`OWNERSHIP` is effective-dated** so a sale mid-year produces a correct statement split.
- **`FEE_AGREEMENT` carries the GST rate** because the fee is taxable at 18% even though
  residential rent is exempt.

## 2. Leases and parties

```mermaid
erDiagram
    UNIT ||--o{ LEASE : rented_under
    LEASE ||--o{ LEASE_PARTY : involves
    PERSON ||--o{ LEASE_PARTY : plays
    LEASE ||--o{ LEASE_AMENDMENT : amended_by
    LEASE ||--o{ NOTICE : terminated_by
    LEASE ||--o{ DEPOSIT : secured_by
    LEASE ||--o{ INVOICE : billed_by
    LEASE ||--o{ DOCUMENT : evidenced_by

    LEASE {
        uuid id PK
        uuid unit_id FK
        varchar agreement_type
        varchar status
        date start_on
        date end_on
        int lock_in_months
        int notice_days
        numeric rent_amount
        int due_day
        numeric escalation_pct
        numeric deposit_amount
        int deposit_months
        numeric stamp_duty
        varchar estamp_ref
        varchar registration_no
        date registered_on
        boolean tds_applicable
        numeric tds_rate
        varchar tds_deductor
        numeric maintenance_charge
        boolean maintenance_included
        varchar proration_rule
        numeric late_fee_flat
        numeric late_fee_pct
        int grace_days
        timestamptz signed_at
        timestamptz terminated_at
    }
    LEASE_PARTY {
        uuid id PK
        uuid lease_id FK
        uuid person_id FK
        varchar party_role
        boolean portal_access
        date occupies_from
        date occupies_to
    }
    LEASE_AMENDMENT {
        uuid id PK
        uuid lease_id FK
        date effective_on
        varchar kind
        jsonb changes
        uuid approved_by
    }
    NOTICE {
        uuid id PK
        uuid lease_id FK
        uuid raised_by_person_id
        varchar kind
        date effective_on
        varchar status
        text reason
    }
    DEPOSIT {
        uuid id PK
        uuid lease_id FK
        numeric amount_held
        uuid bank_account_id
        varchar status
        date received_on
        date refund_due_on
        date refunded_on
    }
    DOCUMENT {
        uuid id PK
        varchar owner_type
        uuid owner_id
        varchar classification
        varchar s3_key
        varchar mime_type
        bigint size_bytes
        varchar checksum
        timestamptz retain_until
        uuid uploaded_by
    }
```

## 3. Money and maintenance

```mermaid
erDiagram
    INVOICE ||--o{ INVOICE_LINE : itemizes
    LEASE ||--o{ INVOICE : billed
    RECEIPT ||--o{ RECEIPT_ALLOCATION : applied
    INVOICE ||--o{ RECEIPT_ALLOCATION : settled_by
    PERSON ||--o{ RECEIPT : pays
    JOURNAL ||--o{ LEDGER_ENTRY : posts
    LEDGER_ACCOUNT ||--o{ LEDGER_ENTRY : classifies
    OWNER ||--o{ OWNER_STATEMENT : receives
    PROPERTY ||--o{ OWNER_STATEMENT : reported_in
    OWNER_STATEMENT ||--o{ STATEMENT_LINE : itemizes
    OWNER_STATEMENT ||--o{ PAYOUT : funds
    UNIT ||--o{ WORK_ORDER : raised_for
    WORK_ORDER ||--o{ WORK_ORDER_EVENT : timeline
    WORK_ORDER }o--o| VENDOR : assigned_to
    WORK_ORDER ||--o{ VENDOR_QUOTE : quoted_by
    VENDOR ||--o{ VENDOR_INVOICE : bills
    WORK_ORDER ||--o| VENDOR_INVOICE : settled_by

    INVOICE {
        uuid id PK
        uuid lease_id FK
        uuid unit_id FK
        uuid owner_id
        varchar kind
        varchar invoice_no UK
        date period_start
        date period_end
        date due_on
        numeric total
        numeric amount_paid
        varchar status
        timestamptz issued_at
    }
    INVOICE_LINE {
        uuid id PK
        uuid invoice_id FK
        varchar charge_type
        varchar description
        numeric quantity
        numeric unit_price
        numeric amount
        uuid gl_account_id
    }
    RECEIPT {
        uuid id PK
        uuid person_id FK
        uuid lease_id
        varchar receipt_no UK
        varchar method
        numeric amount
        varchar reference
        varchar gateway_ref
        varchar idempotency_key UK
        uuid proof_document_id
        varchar status
        timestamptz received_at
        numeric refunded_amount
    }
    RECEIPT_ALLOCATION {
        uuid id PK
        uuid receipt_id FK
        uuid invoice_id FK
        numeric amount
    }
    LEDGER_ACCOUNT {
        uuid id PK
        varchar code UK
        varchar name
        varchar type
        boolean is_deposit_account
    }
    JOURNAL {
        uuid id PK
        varchar source_type
        uuid source_id
        varchar memo
        timestamptz posted_at
        uuid posted_by
        boolean is_closing_entry
    }
    LEDGER_ENTRY {
        uuid id PK
        uuid journal_id FK
        uuid account_id FK
        uuid property_id
        uuid unit_id
        uuid lease_id
        uuid owner_id
        uuid vendor_id
        numeric debit
        numeric credit
    }
    OWNER_STATEMENT {
        uuid id PK
        uuid owner_id FK
        uuid property_id FK
        date period_start
        date period_end
        numeric gross_income
        numeric expenses
        numeric management_fee
        numeric gst_on_fee
        numeric tds_credit
        numeric net_to_owner
        varchar status
        uuid document_id
        timestamptz published_at
    }
    STATEMENT_LINE {
        uuid id PK
        uuid statement_id FK
        varchar line_type
        varchar category
        varchar description
        numeric amount
        uuid source_entity_id
    }
    PAYOUT {
        uuid id PK
        uuid statement_id FK
        uuid owner_id FK
        numeric amount
        varchar method
        varchar reference
        varchar status
        date scheduled_for
        date paid_on
    }
    WORK_ORDER {
        uuid id PK
        uuid property_id FK
        uuid unit_id FK
        uuid lease_id
        uuid reported_by_person_id
        uuid assigned_vendor_id
        uuid assigned_user_id
        varchar category
        varchar priority
        varchar status
        varchar permission_to_enter
        text description
        timestamptz sla_due_at
        numeric estimated_cost
        numeric actual_cost
        varchar billable_to
        timestamptz completed_at
        timestamptz closed_at
    }
    WORK_ORDER_EVENT {
        uuid id PK
        uuid work_order_id FK
        varchar kind
        uuid actor_user_id
        text note
        jsonb payload
        timestamptz occurred_at
    }
    VENDOR_QUOTE {
        uuid id PK
        uuid work_order_id FK
        uuid vendor_id FK
        numeric amount
        text scope
        varchar status
        date valid_until
    }
    VENDOR_INVOICE {
        uuid id PK
        uuid vendor_id FK
        uuid work_order_id FK
        varchar invoice_number
        varchar gstin
        numeric amount
        numeric gst_amount
        date invoice_date
        date due_on
        varchar status
        uuid document_id
    }
```

## 4. Key invariants

| Entity | Invariant |
| --- | --- |
| Company | Exactly one row; `fy_start_month` defaults to 4 (April) |
| User | Email unique; at least one Admin at all times; Admin/Accountant must have MFA |
| Ownership | Active shares per property sum to 100% ± 0.01; effective ranges do not overlap per owner |
| Property | `state` from the Indian state list; PIN code 6 digits |
| Unit | One active lease at a time; `market_rent > 0` |
| Lease | One `PRIMARY` tenant; `end_on > start_on`; rent > 0; deposit months matches amount within tolerance |
| Lease | TDS requires a PAN on the owner and a rate; GST applies to fees, not rent |
| Invoice | Total = Σ lines; immutable after `ISSUED` (correction = credit note) |
| Receipt | Allocations ≤ amount; Σ allocations = applied amount; refund ≤ amount − refunded |
| Journal | Σ debits = Σ credits; entries immutable; corrections are reversals |
| Deposit | Held ≥ 0; `refund_due_on` set from the lease's agreed window; disposition ≤ held |
| Work order | Transitions only along allowed edges; `completed_at` set once |
| Statement | One per (owner, property, period); immutable once `PUBLISHED` |
| Document | Bytes in S3 only; checksum verified; access always authorized and audited |

### 4.1 Money rules (non-negotiable)

1. **No floating point.** `numeric(19,4)` in Postgres, `BigDecimal` in Java, paise integers
   only at a gateway boundary.
2. **Every money mutation creates a journal**, including late-fee waivers, refunds, bounced
   cheques, and deposit adjustments.
3. **Corrections are reversals**, never edits. A wrong invoice is voided and reissued.
4. **Deposits are a liability, not income.** They post to a `is_deposit_account` ledger and
   never to revenue.
5. **Fee income is separate from rent.** Rent is collected as an agent; the fee is the
   company's revenue, with GST.
6. **Period close locks the date.** Reopening requires a reason and is audited.
7. **A receipt is never deleted.** Bounced cheques reverse it; the original remains.

### 4.2 TDS and GST treatment

| Flow | Treatment |
| --- | --- |
| Residential rent | Exempt from GST. TDS 194-I at 10% if annual rent > ₹2.4 lakh and the payer is a business; PAN of the payee required |
| Company's management fee | 18% GST; the company issues a fee invoice to the owner with GSTIN and SAC |
| Deposit | Not income; no GST; refundable liability |
| Late fee | Part of rent; same treatment as rent |
| Vendor services | Vendor charges GST; input credit may be available to the company — record it, do not compute eligibility |

> The deductor in an agency arrangement (company collects from tenant, remits to owner) is a
> legal question. Model both `tds_deductor` values (`TENANT`, `COMPANY`) and get a CA to
> confirm before Phase 4. This is the single highest-value review in the domain model.

## 5. State machines

### 5.1 Lease

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> PENDING_SIGNATURE: sent for signature
    PENDING_SIGNATURE --> ACTIVE: executed copy uploaded
    PENDING_SIGNATURE --> DRAFT: voided
    DRAFT --> CANCELLED
    ACTIVE --> RENEWAL_OFFERED: within renewal window
    RENEWAL_OFFERED --> ACTIVE: new term
    RENEWAL_OFFERED --> MONTH_TO_MONTH: no response
    ACTIVE --> NOTICE_GIVEN: notice received
    MONTH_TO_MONTH --> NOTICE_GIVEN
    NOTICE_GIVEN --> ENDED: move-out completed
    ACTIVE --> TERMINATED: early exit / eviction
    ENDED --> [*]
    TERMINATED --> [*]
    CANCELLED --> [*]
```

### 5.2 Work order

```mermaid
stateDiagram-v2
    [*] --> NEW
    NEW --> TRIAGED: priority + SLA
    NEW --> CANCELLED: duplicate / invalid
    TRIAGED --> ASSIGNED: tech or vendor
    ASSIGNED --> SCHEDULED: slot agreed
    SCHEDULED --> IN_PROGRESS
    IN_PROGRESS --> ON_HOLD: parts / access
    ON_HOLD --> IN_PROGRESS
    IN_PROGRESS --> COMPLETED: cost captured
    COMPLETED --> CLOSED: invoice settled / no charge
    CLOSED --> [*]
    CANCELLED --> [*]
```

### 5.3 Invoice and receipt

```mermaid
stateDiagram-v2
    state Invoice {
        [*] --> DRAFT
        DRAFT --> ISSUED
        ISSUED --> PARTIALLY_PAID
        PARTIALLY_PAID --> PAID
        ISSUED --> PAID
        ISSUED --> VOID
        PARTIALLY_PAID --> VOID: write-off
    }
    state Receipt {
        [*] --> RECORDED
        RECORDED --> CLEARED: bank confirmed
        RECORDED --> BOUNCED: cheque/UPI failed
        CLEARED --> REFUNDED
        BOUNCED --> [*]
        REFUNDED --> [*]
    }
```

`OVERDUE` is derived from `due_on`, `amount_paid`, and grace — never stored, so it
self-corrects.

### 5.4 Deposit

```mermaid
stateDiagram-v2
    [*] --> HELD
    HELD --> PARTIALLY_DISPOSED: deductions itemized
    HELD --> RETURNED: full refund
    PARTIALLY_DISPOSED --> RETURNED
    HELD --> DISPUTED
    DISPUTED --> PARTIALLY_DISPOSED
    DISPUTED --> RETURNED
    RETURNED --> [*]
```

## 6. Event catalogue

| Event | Emitted by | Consumed by | Effect |
| --- | --- | --- | --- |
| `UserSuspended` | iam | maintenance, notifications | reassign work, revoke sessions |
| `UnitStatusChanged` | portfolio | tenancy, reporting | occupancy update |
| `LeaseActivated` | tenancy | finance, maintenance, portfolio | first invoice schedule; unit occupied |
| `RentDue` | tenancy (scheduler) | finance | generate invoices |
| `ReceiptRecorded` | finance | tenancy, notifications, reporting | credit balance, receipt, stop dunning |
| `ReceiptBounced` | finance | notifications, reporting | reinstate dues, reverse ledger |
| `InvoiceOverdue` | finance | notifications, reporting | late fee, owner alert |
| `WorkOrderCompleted` | maintenance | finance, notifications | owner-billable expense |
| `LeaseEnded` | tenancy | portfolio, finance, documents | unit make-ready, final statement, deposit refund task |
| `StatementPublished` | finance | notifications, documents | owner notified, PDF stored |
| `ConsentWithdrawn` | iam | notifications, screening | stop non-essential processing |

Events carry `event_id`, `occurred_at`, `correlation_id`, `property_id`; stored in the outbox
in the same transaction as the state change.
