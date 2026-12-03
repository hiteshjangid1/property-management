# 03 — End-to-End Architecture (v2)

## 1. Principles

1. **Modular monolith.** One Spring Boot application, strict module boundaries (Spring
   Modulith), one PostgreSQL database, internal domain events. Split out a service only when
   it has a different scaling, failure, or compliance profile — payments and PDF generation
   are the first candidates, not the first step.
2. **The ledger is the source of truth for money.** Balances are projections; every rupee is
   traceable to an immutable journal entry and a source document.
3. **Authorization is scoped, not just role-based.** A manager sees their properties; an
   owner sees their assets; a tenant sees their lease. Enforced in the service layer and
   tested negatively on every endpoint.
4. **Async for anything slow or third-party.** Rent runs, statement batches, exports,
   notifications, gateway callbacks and webhooks all run through a queue.
5. **Audit in the same transaction as the change.**
6. **Boring managed AWS primitives, in Mumbai.** Fargate, RDS Postgres, S3, SQS, SES. No
   Kubernetes, no self-managed Kafka, no self-managed database.
7. **Provider seams, not provider coupling.** Payments, SMS, e-sign, screening, and storage
   sit behind ports with a dummy or local adapter, so the product is fully testable without a
   production account.
8. **Everything reproducible from zero** with infrastructure-as-code.

## 2. System context

```mermaid
flowchart TB
    staff["Company staff<br/>admin · manager · accountant · leasing · technician"]
    owner["Owner (client)"]
    tenant["Tenant"]
    vendor["Vendor"]

    subgraph platform["Property Management System"]
        web["Web app<br/>staff console + owner/tenant/vendor portals"]
        api["API + workers"]
    end

    gate["Payment gateway<br/>(dummy now, Razorpay later)"]
    sms["SMS (DLT) / WhatsApp"]
    esign["E-sign & e-stamp<br/>(later)"]
    bureau["Credit bureau<br/>(later, consent-gated)"]
    maps["Geocoding"]
    cog["Cognito<br/>identity"]

    staff --> web
    owner --> web
    tenant --> web
    vendor --> web
    web --> api
    api --> cog
    api -.-> gate
    api --> sms
    api -.-> esign
    api -.-> bureau
    api --> maps
    gate -. webhooks .-> api
```

There is no public marketing or listing site at MVP. Tenants are onboarded by staff and
receive an invite; the tenant portal is authenticated. A public "pay rent" page can be added
later behind a signed link, but it is not a launch requirement.

## 3. Container view

```mermaid
flowchart LR
    subgraph edge["Edge"]
        cf["CloudFront + WAF + ACM"]
    end

    subgraph app["Application tier (ap-south-1)"]
        web["Next.js<br/>staff console + portals"]
        api["Spring Boot API<br/>modular monolith"]
        worker["Spring Boot worker<br/>same image, worker profile"]
        sched["EventBridge Scheduler"]
    end

    subgraph data["Data tier"]
        pg[("RDS PostgreSQL<br/>Multi-AZ")]
        redis[("ElastiCache Redis")]
        s3[("S3<br/>documents, exports")]
    end

    subgraph async["Async"]
        sqs["SQS + DLQ"]
        outbox["Transactional outbox"]
    end

    subgraph ext["Managed services"]
        cog["Cognito"]
        ses["SES"]
        sns["SNS / SMS provider"]
    end

    cf --> web
    cf --> api
    web --> api
    api --> pg
    api --> redis
    api --> s3
    api --> outbox
    outbox --> sqs
    sqs --> worker
    worker --> pg
    worker --> s3
    sched --> sqs
    api --> cog
    worker --> ses
    worker --> sns
```

Why a separate worker from the same image: rent runs, statement PDFs, bulk imports/exports,
image processing, notification fan-out, and gateway reconciliation must not compete with
interactive requests for CPU or DB connections. One codebase, two entrypoints.

## 4. Module map

```mermaid
flowchart TB
    subgraph core["Core"]
        iam["iam<br/>users, roles, company, audit hooks"]
        port["portfolio<br/>properties, units, owners"]
        ten["tenancy<br/>leases, parties, renewals, deposits"]
        fin["finance<br/>invoices, receipts, ledger, statements"]
        mnt["maintenance<br/>work orders, vendors, SLAs"]
    end

    subgraph supporting["Supporting"]
        doc["documents"]
        notif["notifications"]
        rpt["reporting"]
        audit["audit"]
    end

    subgraph integration["Integration adapters"]
        pay["payments<br/>gateway port + dummy adapter"]
        msg["messaging<br/>SMS / WhatsApp / email"]
        sign["esign"]
        screen["screening"]
    end

    iam --> audit
    port --> iam
    ten --> port
    ten --> doc
    mnt --> port
    mnt --> doc
    fin --> ten
    fin --> port
    fin --> pay
    mnt --> notif
    fin --> notif
    rpt --> fin
    rpt --> mnt
    doc --> audit
    ten --> sign
    ten --> screen
```

**Dependency rules, enforced by `ApplicationModules.verify()` in CI:**

- `finance` may depend on `tenancy`; `tenancy` must never depend on `finance`.
- No module reads another module's tables or repositories. Use a published interface or a
  domain event.
- Money side effects are event-driven (`LeaseActivated`, `WorkOrderCompleted`).
- `integration/*` modules translate provider payloads into internal events. The finance
  module never imports a gateway SDK.

### 4.1 Module responsibilities

| Module | Owns | Publishes | Consumes |
| --- | --- | --- | --- |
| `iam` | User, Role, Permission, CompanySettings, Session | `UserSuspended`, `ScopeChanged` | — |
| `portfolio` | Property, Building, Unit, Owner, Ownership, FeeAgreement | `UnitStatusChanged`, `PropertyArchived` | — |
| `tenancy` | Lease, LeaseParty, Amendment, Notice, Deposit | `LeaseActivated`, `LeaseEnded`, `RentDue` | `UnitStatusChanged` |
| `finance` | Invoice, Charge, Receipt, Allocation, Journal, LedgerEntry, Statement, Payout | `PaymentRecorded`, `InvoiceOverdue`, `StatementPublished` | `LeaseActivated`, `LeaseEnded`, `WorkOrderCompleted` |
| `maintenance` | WorkOrder, WorkOrderEvent, Vendor, Quote, VendorInvoice | `WorkOrderCompleted`, `SLA breached` | `LeaseActivated` |
| `documents` | Document, DocumentVersion, UploadSession | `DocumentStored` | — |
| `notifications` | Template, Notification, Preference, DeliveryAttempt | — | most events |
| `reporting` | Read models / materialized views | — | events |
| `audit` | AuditEvent (append-only, hash-chained) | — | every write |
| `payments` | PaymentIntent, GatewayTransaction, GatewayEvent | `GatewaySucceeded`, `GatewayFailed` | `InvoiceIssued` |

### 4.2 Request lifecycle and authorization

```
HTTP → WAF → ALB → security filter chain
  1. JWT validation (Cognito JWKS cached)
  2. Load user + roles + property scope (cached 60s, invalidated on change)
  3. Bind RequestContext (user, roles, scope, request id) — propagated to async
  4. Coarse check at controller (@PreAuthorize), fine check in service
  5. Ownership/scope check:
       staff → property in assigned set
       owner → ownership record for this property
       tenant → active lease party on this unit
       vendor → work order assigned to this vendor
  6. Transaction + domain events (outbox) + audit event
  7. Response; errors are RFC 7807 problem+json with request id
```

There is no tenant header and no RLS: a single company means the boundary is the **property**,
not the organization. The scope check is the security boundary and gets the same generated
negative tests a multi-tenant system would. Webhooks authenticate by provider signature.

## 5. AWS deployment topology

```mermaid
flowchart TB
    users(["Staff · owners · tenants · vendors"])

    subgraph aws["AWS account (prod, ap-south-1 Mumbai)"]
        r53["Route 53"]
        waf["CloudFront + WAF + ACM"]

        subgraph vpc["VPC 10.0.0.0/16"]
            subgraph pub["Public subnets (2 AZ)"]
                alb["ALB"]
                nat["NAT Gateway"]
            end
            subgraph priv["Private subnets (2 AZ)"]
                ecs["ECS Fargate<br/>api 2-6 tasks"]
                wk["ECS Fargate<br/>worker"]
                pg[("RDS PostgreSQL<br/>Multi-AZ + read replica")]
                cache[("ElastiCache Redis")]
                vpce["VPC endpoints<br/>S3, SQS, Secrets, ECR"]
            end
        end

        s3[("S3<br/>documents, exports, backups")]
        sqs["SQS + DLQ"]
        eb["EventBridge Scheduler"]
        cog["Cognito"]
        ses["SES"]
        kms["KMS"]
        sm["Secrets Manager"]
        cw["CloudWatch + X-Ray"]
        ecr["ECR"]
    end

    users --> r53 --> waf
    waf --> alb
    waf --> s3
    alb --> ecs
    ecs --> pg
    ecs --> cache
    ecs --> sqs
    ecs --> s3
    ecs --> cog
    ecs --> sm
    wk --> sqs
    wk --> pg
    wk --> s3
    wk --> ses
    ecs --> nat
    nat --> ses
    ecs --> vpce
    ecs --> cw
    wk --> cw
    eb --> sqs
    ecr --> ecs
    kms -.-> pg
    kms -.-> s3
```

| Layer | Choice | Why |
| --- | --- | --- |
| Region | `ap-south-1` (Mumbai), DR in `ap-south-2` | Latency for Indian users; DPDP data-localization posture |
| CDN/WAF | CloudFront + WAF | Caching, DDoS, bot control on login and payment endpoints |
| Frontend | Next.js on Amplify Hosting | SSR for authenticated portals; no Node fleet to run |
| API | ECS Fargate behind ALB | Predictable JVM behaviour, blue/green deploys |
| DB | RDS PostgreSQL 16 Multi-AZ, `db.r7g.large` | Relational integrity for money; RDS Proxy for connection pooling |
| Cache | ElastiCache Redis (node + replica) | Session denylist, permission cache, rate limits, idempotency keys |
| Queue | SQS + DLQ per consumer | Cheap, at-least-once, idempotent handlers |
| Scheduler | EventBridge Scheduler | Rent runs, statement batches, SLA scans, dunning |
| Files | S3 + SSE-KMS, versioning, Object Lock for executed agreements | Presigned URLs, lifecycle to cheaper tiers |
| Identity | Cognito (Mumbai) | MFA, password policy, JWT; SMS OTP subject to DLT templates |
| Email/SMS | SES + an India SMS provider (DLT-registered) | Deliverability and regulatory compliance |
| IaC | Terraform | Reproducible accounts; no console changes |

**Alternatives rejected:** Lambda + Spring (cold starts, JPA connection behaviour, long
reports); EKS (operational overhead with no scale need); microservices (the lease → invoice →
receipt → ledger path is one transaction).

## 6. Data architecture

- **PostgreSQL, schema-per-module** (`iam`, `portfolio`, `tenancy`, `finance`, `maintenance`,
  …) to make table ownership visible and migrations per module.
- **Money:** immutable `journal` + `ledger_entry` (debit/credit, account, dimensions:
  property, unit, lease, owner, vendor). Invoices, receipts, and payouts are documents that
  produce entries. Balances are recomputable.
- **Idempotency:** `outbox` for events; unique `idempotency_key` for receipts and gateway
  intents; `processed_message` for consumers.
- **Audit:** append-only, hash-chained `audit_event`; nightly export to S3 with Object Lock.
- **Documents:** metadata in Postgres, bytes in S3 at
  `property/{propertyId}/{entity}/{id}/{uuid}`. Never public; access only through 5-minute
  presigned URLs, and every access is authorized then logged.
- **Search:** Postgres full-text + trigram for tenants, owners, units. No search cluster.
- **Analytics:** materialized views refreshed after the nightly job; no warehouse until
  reporting demands it.

### 6.1 Scope enforcement (the security boundary)

| Layer | Control |
| --- | --- |
| Data | `property_id` on every tenant-scoped table; indexes lead with it |
| Service | `AuthorizationService.requirePropertyAccess(user, propertyId)` on every read/write |
| Query | Repository methods take a resolved scope, never a raw "find all" |
| External users | Owner/tenant/vendor scopes derived from `ownership`, `lease_party`, `work_order` |
| Tests | Generated negative tests per endpoint: user without scope requests the id, expects 404 |
| Jobs | Every message carries `property_id`; consumer re-verifies the entity belongs to it |

Return **404, not 403**, for out-of-scope resources so the API does not confirm existence.

## 7. Security architecture

**Authentication.** Cognito user pool in `ap-south-1`; access tokens 15 min, refresh 30 days
rotating. MFA (TOTP) mandatory for Admin and Accountant, optional for others. Staff accounts
are invite-only. Tenant/owner/vendor accounts are invite-only and bound to a lease, ownership
record, or vendor record. Session revocation via `jti` denylist in Redis.

**Authorization.** RBAC (role → permission strings such as `payment:record`) plus scope
(property set, ownership, lease, assignment). Deny by default; a new endpoint without an
explicit policy fails the security test suite.

**Money.** No card data. The `PaymentGateway` port defines `createIntent`, `confirm`,
`refund`, `parseWebhook`; the dummy adapter simulates outcomes, stores no instrument data,
and is disabled in production by configuration. When a real gateway is added it must use
hosted/tokenized flows; amounts are always server-computed from the invoice.

**PII.** Aadhaar and PAN encrypted at the column level with a KMS data key and masked in the
UI (`XXXX XXXX 1234`). KYC documents in a restricted S3 prefix with access logged. No PII in
logs — a scrubbing filter enforces it. Retention jobs delete expired KYC and screening data.

**DPDP.** Consent records are first-class rows: purpose, notice version, timestamp, channel,
withdrawal. Data-principal export and erasure are product features, not manual SQL. Breach
notification path to the Data Protection Board is documented with a 72-hour target.

**Regulatory integrations.** SMS only via DLT-approved headers and templates; WhatsApp opt-in
recorded; e-sign only through a licensed ASP; credit checks only with recorded consent.

**Supply chain.** Dependabot, Trivy image scan, CodeQL, Checkov on Terraform, signed images,
least-privilege task roles, GuardDuty + Security Hub.

## 8. Environments, CI/CD, operations

| Environment | Purpose | Data |
| --- | --- | --- |
| `local` | Docker Compose: Postgres, Redis, LocalStack (S3/SQS/SES), MailHog | seeded demo company |
| `dev` | Auto-deploy on merge | synthetic |
| `staging` | Prod-like, release candidate, manual approval | anonymized subset |
| `prod` | Live, blue/green | real |

```
PR:      compile → unit → Testcontainers integration → Modulith verify
         → OpenAPI diff (breaking-change gate) → SAST/deps/secret scan
main:    build image → sign → push ECR → Flyway migrate (expand) → deploy dev
release: tag → staging → smoke + Playwright e2e → manual approval
         → blue/green prod → contract migration → SLO check → keep old tasks 1h
```

Migrations: expand → deploy → contract. No destructive migration in the same release as the
code that stops using the column. Large backfills run as batched jobs.

**Backups/DR:** RDS PITR 35 days + cross-region snapshot copy to `ap-south-2`; S3 CRR for
documents; quarterly restore drill; annual failover game day.

**Runbooks before launch:** gateway callback backlog, DLQ, DB failover, stuck rent run,
statement mis-generation, suspected data exposure, SMS DLT rejection.

## 9. Cost model (INR, prod at MVP scale)

| Item | Monthly (₹) |
| --- | --- |
| ECS Fargate (2×1 vCPU/2 GB api + 1 worker) | 6,000–10,000 |
| RDS `db.r7g.large` Multi-AZ + 100 GB | 24,000–32,000 |
| ElastiCache `cache.t4g.small` + replica | 5,000–8,000 |
| ALB, NAT, data transfer | 7,000–11,000 |
| S3, CloudFront, SES, SQS, Cognito, KMS, WAF | 4,000–10,000 |
| Observability (CloudWatch, X-Ray, Sentry) | 4,000–12,000 |
| **Total** | **≈ ₹50,000–85,000** |

Staging ≈ 40% of that. The curve is driven by RDS class and task count, both linear and
tunable after real usage data. A single-company system at 2,000 units sits at the low end.

## 10. Architecture decisions

| ID | Decision | Alternative | Consequence |
| --- | --- | --- | --- |
| ADR-001 | Single company, no `org_id` | Multi-tenant schema | Simpler queries and auth; productizing later needs a migration |
| ADR-002 | Monorepo (`/backend`, `/web`, `/infra`, `/docs`) | Separate repos | Atomic changes; path-filtered CI |
| ADR-003 | Modular monolith + Spring Modulith | Microservices | Fast delivery; CI-enforced boundaries |
| ADR-004 | Single Postgres, schema per module | DB per service | Real transactions; must enforce module boundaries in code |
| ADR-005 | ECS Fargate (api + worker) | Lambda, EKS | Predictable JVM; higher fixed cost |
| ADR-006 | Cognito, `ap-south-1` | Keycloak, Auth0 | Low ops, MFA; SMS OTP limited by DLT |
| ADR-007 | Property-scope authorization, no RLS | RLS policies | One boundary to test; must not add raw "find all" queries |
| ADR-008 | Transactional outbox + SQS | Direct publish | No lost events; small added latency |
| ADR-009 | Payment gateway port + dummy adapter now | Integrate Razorpay immediately | Build and test money flows without a merchant account; real adapter later |
| ADR-010 | Double-entry ledger from day one | Balance columns | Auditable and correct; more upfront modelling |
| ADR-011 | Next.js on Amplify | SPA on S3 | SSR for portals; Amplify coupling |
| ADR-012 | 11-month agreement as a first-class type | Single generic lease | Matches Indian practice; registration and stamp duty are optional fields |
| ADR-013 | No public listing site at MVP | Marketplace-style frontend | Staff-led onboarding matches how the business actually acquires tenants |

## 11. Technology stack

| Concern | Choice | Note on the current scaffold |
| --- | --- | --- |
| Language | Java 21 | Toolchain already set |
| Framework | Spring Boot 4.2.x | Align Modulith/Security versions with the BOM |
| Build | Gradle Kotlin DSL | Currently Groovy; migrate in Phase 0 |
| Persistence | Spring Data JPA + Flyway | JPA present; **add Flyway**, `ddl-auto=validate` |
| DB | PostgreSQL 16 | Add driver + Testcontainers |
| Cache | Redis (Lettuce) | Phase 3 |
| Messaging | SQS via Spring Cloud AWS | Phase 3 |
| API docs | springdoc-openapi + diff gate | Phase 0 |
| Validation | Jakarta Validation | Phase 0 |
| Mapping | Explicit mappers (MapStruct optional) | Phase 0 |
| Tests | JUnit 5, AssertJ, Testcontainers, WireMock, Playwright | Phase 0 |
| Frontend | Next.js App Router + TS + Tailwind + shadcn/ui | New `/web` |
| Forms | React Hook Form + Zod | — |
| Charts | Recharts | Reporting |
| PDF | OpenPDF (statements, receipts, notices) | Phase 4 |
| IaC | Terraform | New `/infra` |
| Observability | Micrometer + OTel → CloudWatch/X-Ray; Sentry | Phase 0 |

### Scaffold gaps for Phase 0

1. Add `spring-boot-starter-security`, `validation`, `actuator`, `flyway-core`,
   `postgresql`, `springdoc-openapi`, `spring-modulith`, Testcontainers BOM.
2. Rename the package (`com.property_management` → `in.<company>.pm`), rename
   `DemoApplication`, set the real `spring.application.name`.
3. `application.yml` with profiles `local|dev|staging|prod`; secrets only from env/Secrets
   Manager.
4. Docker Compose (Postgres, Redis, LocalStack, MailHog) and seeded demo company.
5. CI workflow with the gates above.
6. A `PaymentGateway` interface + `DummyGatewayAdapter` skeleton, so no money code is ever
   written directly against a vendor SDK.
