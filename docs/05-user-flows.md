# 05 — User Flows (v2)

Annotated with the persona driving the flow and the module that owns the state change. The
three sequence diagrams at the end cover the paths most likely to break.

## 0. Entry and navigation

```mermaid
flowchart LR
    invite(["Invite email"]) --> accept["Set password + verify phone"]
    login(["Staff login"]) --> mfa{"MFA?"}
    mfa -->|yes| totp["TOTP"]
    mfa -->|no| home
    totp --> home["Home by role"]
    accept --> home
    home --> admin["Admin: users, settings, audit"]
    home --> mgr["Manager: portfolio, leases, work"]
    home --> acct["Accountant: rent run, ledger, statements"]
    home --> tech["Technician: my tasks (mobile)"]
    home --> own["Owner: my properties"]
    home --> ten["Tenant: dues, pay, repairs"]
    home --> ven["Vendor: my jobs"]
```

| Role | Landing screen |
| --- | --- |
| Admin | Users + system health |
| Manager | Portfolio board (unit status, expiring leases, open work) |
| Accountant | Rent run + unapplied receipts + delinquency |
| Leasing | Enquiries + visits (if enabled) |
| Technician | My tasks (mobile) |
| Vendor | Assigned jobs |
| Owner | My portfolio |
| Tenant | Balance + pay + open request |

## 1. Admin: company setup

```mermaid
flowchart TD
    A["Admin signs in"] --> B["Company profile<br/>legal name, GSTIN, PAN, address, logo"]
    B --> C["Bank accounts + signatory<br/>operating and deposit accounts"]
    C --> D["Create staff users + roles<br/>assign property scope"]
    D --> E["Notification templates<br/>email, SMS DLT, in-app"]
    E --> F["Fee defaults<br/>%, GST 18%, approval threshold"]
    F --> G["Late fee + grace defaults"]
    G --> H["Import or create first property"]
    H --> I["Go-live checklist green"]
```

No plan, billing, or provisioning workflow — this is a single company. The admin's job is
access and configuration, not selling.

## 2. Manager: onboarding a property and its first lease

```mermaid
flowchart TD
    A["Create property<br/>address, state, PIN, type"] --> B["Add owner(s) + ownership %<br/>PAN for TDS, payout account"]
    B --> C["Fee agreement<br/>%, GST, approval threshold"]
    C --> D["Add units<br/>manual or CSV"]
    D --> E["Upload property documents<br/>ownership proof, tax receipt, insurance"]
    E --> F{"Existing tenant?"}
    F -->|yes| G["Create lease from existing agreement<br/>dates, rent, deposit, stamp duty"]
    F -->|no| H["Unit VACANT<br/>source tenant offline"]
    H --> I["Create lease when finalised"]
    G --> J["Upload executed agreement<br/>+ e-stamp / registration details"]
    I --> J
    J --> K["Add tenants + KYC<br/>ID, PAN, police verification"]
    K --> L["Record deposit received"]
    L --> M["Activate lease → unit OCCUPIED"]
    M --> N["Invite tenant to portal"]
```

Validation gates before activation: ownership shares = 100%, fee agreement present, deposit
amount matches the agreed months, tenant KYC captured (or explicitly waived with reason),
agreement document attached.

## 3. Tenant: onboarding to first payment

```mermaid
flowchart TD
    A["Invite SMS/email"] --> B["Set password, verify phone"]
    B --> C["Consent notice<br/>DPDP purpose + version"]
    C --> D["See lease summary<br/>rent, due day, deposit, end date"]
    D --> E["Upload KYC if requested"]
    E --> F{"Deposit paid?"}
    F -->|no| G["Deposit instructions<br/>bank details / UPI ID"]
    F -->|yes| H["Home: current dues"]
    G --> H
    H --> I["Pay rent"]
    I --> J{"How?"}
    J -->|UPI / bank transfer| K["Transfer + upload proof / enter reference"]
    J -->|online later| L["Gateway checkout"]
    K --> M["Receipt recorded by staff<br/>or auto-matched"]
    L --> M
    M --> N["Receipt + ledger updated"]
    N --> O["Reminders before due date<br/>SMS/WhatsApp/email"]
```

## 4. Rent cycle

```mermaid
flowchart TD
    A["Scheduler: due day - 3"] --> B["Reminder to tenant"]
    B --> C["Scheduler: due day"]
    C --> D["Rent run<br/>invoice per active lease"]
    D --> E["Invoice issued<br/>portal + SMS/WhatsApp"]
    E --> F{"Received?"}
    F -->|yes| G{"Matched to invoice?"}
    G -->|yes| H["Allocate oldest first"]
    G -->|no| I["Unapplied receipts queue<br/>accountant matches by UTR/reference"]
    I --> H
    H --> J["Receipt + journal<br/>bank ↑ / receivable ↓"]
    J --> K["Tenant sees PAID"]
    F -->|no| L["Grace period"]
    L --> M{"Paid in grace?"}
    M -->|yes| G
    M -->|no| N["Late fee per policy<br/>cap + audited waiver"]
    N --> O["Dunning: reminder → call task → notice"]
    O --> P["Payment plan / escalation"]
    P --> H
    J --> Q["Month end: statement + payout"]
```

Because most Indian collections are bank transfers or UPI, **unapplied receipts is a
first-class screen**, not an edge case. Matching by amount + date + narration is the
accountant's daily job; the system should suggest matches, never auto-apply blindly.

## 5. Maintenance

```mermaid
flowchart TD
    A["Tenant raises request<br/>category, photos, access"] --> B["Auto-triage<br/>habitability sets priority + SLA"]
    B --> C{"Emergency?<br/>no water, electrical, lockout"}
    C -->|yes| D["Alert on-call + call tenant<br/>target 1 hour"]
    C -->|no| E["Manager queue by SLA"]
    D --> F["Manager reviews"]
    E --> F
    F --> G{"In-house or vendor?"}
    G -->|tech| H["Assign technician<br/>mobile task + unit history"]
    G -->|vendor| I["Assign vendor<br/>trade + insurance check"]
    I --> J["Vendor accepts / quotes"]
    J --> K{"Above owner threshold?"}
    K -->|yes| L["Owner approval"]
    K -->|no| M["Schedule"]
    L --> M
    H --> M
    M --> N["Work done<br/>photos, notes, cost"]
    N --> O["Tenant confirms"]
    O --> P["Billable to owner or tenant"]
    P --> Q["Close + rate vendor"]
```

## 6. Renewal, move-out, deposit refund

```mermaid
flowchart TD
    A["60 days before end<br/>renewal task"] --> B["Market rent review"]
    B --> C["Offer sent to tenant"]
    C --> D{"Response"}
    D -->|accept| E["New 11-month agreement<br/>or registered lease"]
    D -->|decline| F["Notice to vacate"]
    D -->|silent| G["Follow-up, then month-to-month<br/>or notice per agreement"]
    F --> H["Move-out date + checklist"]
    H --> I["Inspection with photos"]
    I --> J["Deductions: damage vs wear"]
    J --> K["Deposit statement<br/>refund due date set"]
    K --> L{"Dispute?"}
    L -->|yes| M["Evidence pack + review"]
    L -->|no| N["Refund via bank transfer<br/>journal posted"]
    M --> N
    N --> O["Unit MAKE_READY → VACANT"]
```

The refund deadline is computed from the lease's agreed window (default 30 days) and appears
as a countdown with escalation. Missing it is the most common complaint in Indian rentals.

## 7. Owner: monthly statement and payout

```mermaid
flowchart TD
    A["Period closes"] --> B["Income + expenses posted"]
    B --> C["Management fee + 18% GST"]
    C --> D["TDS credit applied<br/>if applicable"]
    D --> E["Statement generated<br/>PDF + drill-down"]
    E --> F["Accountant reviews + publishes"]
    F --> G["Owner notified"]
    G --> H{"Line item question?"}
    H -->|yes| I["Thread on the line<br/>audited"]
    H -->|no| J["Payout scheduled"]
    I --> J
    J --> K["Bank transfer<br/>UTR recorded"]
    K --> L["Owner sees paid + statement"]
```

## 8. Vendor

```mermaid
flowchart TD
    A["Invited by manager"] --> B["Accept + upload KYC<br/>PAN, GSTIN, bank, insurance"]
    B --> C["Job appears<br/>photos, address, access policy"]
    C --> D["Accept or decline"]
    D --> E{"Quote needed?"}
    E -->|yes| F["Submit quote"]
    F --> G["Manager approves"]
    E -->|no| H["Schedule"]
    G --> H
    H --> I["On site → complete<br/>photos + notes"]
    I --> J["Upload invoice with GST"]
    J --> K["Accountant matches + pays"]
    K --> L["Vendor sees status + UTR"]
```

## 9. Staff offboarding

```mermaid
flowchart TD
    A["Admin suspends user"] --> B["Sessions revoked ≤60s"]
    B --> C["Open work listed<br/>leads, work orders, approvals, drafts"]
    C --> D["Choose handover target per item"]
    D --> E["Reassign + notify new owner"]
    E --> F["Audit event + access review note"]
```

## 10. Sequence diagrams

### 10.1 Recording a bank/UPI collection (primary path today)

```mermaid
sequenceDiagram
    autonumber
    actor T as Tenant
    actor A as Accountant
    participant API as API
    participant DB as Postgres
    participant Q as SQS
    participant W as Worker

    T->>T: Pays via UPI / NEFT to company account
    T->>API: Uploads proof / enters UTR reference
    A->>API: Opens unapplied receipts queue
    API-->>A: Suggested match (amount, date, tenant)
    A->>API: Confirm receipt + allocate to invoice
    API->>DB: RECEIPT RECORDED + allocation
    API->>DB: Journal (bank ↑, receivable ↓)
    API->>DB: outbox ReceiptRecorded
    API-->>A: Receipt number
    Q->>W: ReceiptRecorded
    W->>T: Receipt + updated balance (SMS/WhatsApp)
    W->>W: Recompute delinquency read model
```

Matching is a suggestion, never an automatic write. A wrong auto-allocation creates a
customer dispute and a ledger reversal.

### 10.2 Dummy gateway checkout (demo and test path)

```mermaid
sequenceDiagram
    autonumber
    actor T as Tenant
    participant W as Web
    participant A as API
    participant G as DummyGateway
    participant DB as Postgres

    T->>W: Pay ₹25,000
    W->>A: POST /payments/intents {invoiceId}
    A->>A: authorize tenant + server-compute amount
    A->>G: createIntent(amount, reference)
    G-->>A: intent {id, checkoutUrl}
    A->>DB: intent INITIATED (idempotency key)
    A-->>W: checkoutUrl
    W->>G: simulate success / failure
    G->>A: webhook (HMAC signed)
    A->>A: verify signature + replay window
    A->>DB: intent SUCCEEDED, receipt, journal
    A-->>W: paid + receipt
```

The dummy adapter must exercise the same contract a real gateway will: signed webhook,
idempotency, async confirmation, refund, and failure. That is what makes the later swap a
configuration change rather than a rewrite.

### 10.3 Maintenance dispatch

```mermaid
sequenceDiagram
    autonumber
    actor T as Tenant
    participant A as API
    participant DB as Postgres
    participant M as Manager
    participant V as Vendor

    T->>A: POST /work-orders (photos via presigned URL)
    A->>DB: NEW + sla_due_at
    A->>M: notify + SLA timer
    M->>A: triage, assign vendor
    A->>A: check trade + insurance validity
    A->>DB: ASSIGNED + event
    A->>V: SMS/email + portal task
    V->>A: accept + quote
    A->>M: approval if above threshold
    M->>A: approve
    V->>A: complete + photos + cost
    A->>DB: COMPLETED
    A->>A: journal expense (owner-billable)
    A->>T: "Repair complete — rate it"
```

## 11. UX rules

1. Every money screen shows a summary before commit: amount, invoice, date, method, next step.
2. Long actions are visible jobs with progress — rent run, statement batch, import, export.
3. Status changes are visible to the person affected: tenant sees work order timeline, owner
   sees statement status, vendor sees payment status.
4. No dead ends: every empty state has an action, every error has a next step and a request id.
5. Mobile-first for tenants and technicians; desktop density for accounting.
6. Indian conventions by default: ₹ with lakh grouping, DD-MM-YYYY display, FY Apr–Mar.
