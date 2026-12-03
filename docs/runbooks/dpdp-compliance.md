# DPDP compliance review

The Digital Personal Data Protection Act 2023 applies to every tenant, owner, vendor contact and
staff member in the system. This review is required before pilot and whenever a new purpose,
vendor or data field is added.

## Data inventory

| Data principal | Personal data held | Purpose | Retention |
| --- | --- | --- | --- |
| Tenant / co-tenant / occupant | Name, phone, email, PAN, ID type and number, police-verification status, lease and payment history, documents | Lease administration, billing, statutory records, screening (with consent) | Lease term + 8 years for financial records |
| Owner / investor | Name, PAN, email, phone, bank reference, statements, payouts | Property management, tax reporting, distributions | Engagement + 8 years |
| Vendor contact | Name, phone, email, PAN, GSTIN, KYC and insurance documents | Work allocation, payables, statutory records | Engagement + 8 years |
| Staff | Name, email, phone, role, audit trail | Employment and access control | Employment + 8 years |

## Consent and notice

- A privacy notice with a version id is presented before consent is captured.
- Consent is recorded per user and purpose (`DATA_PROCESSING`, `MARKETING`, `CREDIT_CHECK`,
  `POLICE_VERIFICATION`, `COMMUNICATION`) with channel and timestamp.
- Screening refuses to run without an active `CREDIT_CHECK` consent; the consent record id is
  stored on the report.
- Withdrawal is immediate for future processing and is timestamped, not deleted.
- Marketing consent is separate from service communication and is never bundled.

## Data-principal rights

- **Access and correction:** staff can export a data principal's records; corrections are audited.
- **Erasure:** financial records required by law are retained; other fields are erased or
  pseudonymised. Record the legal basis for each retained field.
- **Grievance:** any signed-in user can raise a grievance (`POST /api/v1/grievances`). Privacy
  grievances carry a 30-day SLA; all others 7 days. Overdue items are listed at
  `GET /api/v1/properties/{propertyId}/grievances/overdue`.
- **Nomination:** captured on the paper onboarding form until a dedicated field is added.

## Security and breach

- Personal data is encrypted in transit; KYC columns are named `_enc` ready for envelope
  encryption and are masked in every API response.
- Access is role- and property-scoped and audited in the hash-chained audit log.
- A suspected breach is escalated to the DPO immediately. The DPO notifies the Data Protection
  Board and affected principals within the statutory timeline (72 hours where applicable),
  recording what happened, the data and principals affected, and the mitigation.

## Vendor and processor review

- Every processor (gateway, WhatsApp, e-sign, e-stamp, screening bureau, cloud) has a data
  processing agreement, a defined purpose, data-location confirmation and a deletion path.
- Cross-border transfers are documented and limited to what the notice discloses.
- Integrations are disabled by default and enabled only after this review signs off.
