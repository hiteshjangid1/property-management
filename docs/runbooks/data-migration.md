# Data migration dry run

Move the pilot property's units, owners, leases, tenant balances, deposits and open work orders
from the legacy spreadsheet or system into the platform.

## Pre-conditions

- A frozen source extract with a timestamp and row counts.
- An empty pilot property in a production-like environment.
- The chart of accounts seeded (it is created on first boot).
- A named migration lead and a rollback owner.

## Mapping

| Source | Target | Notes |
| --- | --- | --- |
| Building and unit list | `POST /properties/{id}/buildings`, `/units` or `/units/import` | Use the CSV importer for units; preview first. |
| Owners and shares | `POST /owners`, `POST /properties/{id}/ownerships` | Shares must total 100% on the lease start date. |
| Leases and parties | `POST /properties/{id}/leases`, `/parties` | Set `portalAccess` only where the tenant has agreed. |
| Opening tenant balances | `POST /properties/{id}/opening-balances` (CSV) | Debits must equal credits; unknown account codes are rejected. |
| Security deposits | `POST /properties/{id}/leases/{leaseId}/deposit` | Reconcile against the deposit bank account. |
| Open work orders | `POST /properties/{id}/work-orders` | Preserve priority, vendor and any photos. |
| Vendors | `POST /properties/{id}/vendors` | KYC and insurance documents uploaded before activation. |

## Rehearsal

1. Export and checksum the source extract; record row counts per entity.
2. Import units, then owners and ownerships, then leases and parties.
3. Post opening balances with the CSV importer; confirm `balanced = true` and the journal entry id.
4. Reconcile: units, active leases, owner shares, tenant receivable, deposits and vendor payables
   must match the source control totals.
5. Run the rent run for the current month in the drill property and compare invoices with the
   source expectation.
6. Roll back by deleting the drill property data (never touch production) and repeat from a clean
   state. Two clean rehearsals are required before cutover.

## Cutover day

1. Freeze source edits; take a final extract.
2. Import in the order above; stop on the first control-total mismatch.
3. Run the reconciliation report and get sign-off from the operations lead.
4. Enable the pilot users and begin daily reconciliation.
5. Keep the source read-only for one month as a fallback.

## Evidence

Attach source and target row counts, control-total reconciliation, the opening-balance journal id,
the rent-run comparison and the sign-off to the go-live tracker.
