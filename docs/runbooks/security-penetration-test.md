# Security penetration test

## Scope

- Public API (`/api/v1/**`), authentication, MFA, invitation acceptance and password reset paths.
- Tenant, owner and vendor portals, including object-level authorization between properties,
  leases, owners and vendors.
- File upload and download (documents, work-order photos, receipt proofs, imports).
- Payment webhooks, e-sign/e-stamp callbacks and notification templates.
- Admin surfaces: users, roles, property scope, audit export, ledger and statements.
- Infrastructure in scope for the pilot environment: TLS, database exposure, object storage,
  secrets, backups and logging.

Out of scope for the first test: social engineering, physical access and third-party providers.

## Pre-conditions

- A staging environment with production-like data shapes, no real personal data.
- Test accounts for every role plus two properties with different owners and tenants.
- The API base URL, OpenAPI document (`/v3/api-docs`) and a list of known integrations.

## Required test cases

1. Broken object-level authorization: swap property, lease, owner, vendor, work-order, invoice,
   receipt, statement and document ids across tenants and staff scopes. Expect `404`, never data.
2. Broken function-level authorization: call write endpoints with read-only roles and portal
   users; confirm `403`.
3. Authentication: JWT tampering, expiry, revocation after logout/suspension, MFA bypass,
   invitation token reuse and brute-force lockout.
4. Injection: SQL/JPQL, CSV formula injection in exports, XML injection in Tally export,
   template injection in notification placeholders.
5. File handling: MIME spoofing, oversized uploads, path traversal in file names, stored XSS in
   previewable types, unauthenticated download.
6. Webhooks: signature bypass, replay, tampered payload, missing secret (must fail closed).
7. Business-logic abuse: negative amounts, over-allocation, duplicate idempotency keys,
   back-dated postings into closed periods, cross-property ledger postings.
8. Transport and configuration: security headers, CORS, error leakage, default credentials,
   verbose stack traces, exposed actuator endpoints.

## Exit criteria

- No open critical or high findings.
- Medium findings have an owner and a dated remediation plan.
- A retest confirms every critical/high fix.
- Evidence (report, retest letter, ticket links) is attached to the go-live tracker.
