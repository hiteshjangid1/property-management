# On-call and incident response

## Severity

| Severity | Definition | Response | Communication |
| --- | --- | --- | --- |
| P1 | Money movement, login or the API is unavailable; data loss or a suspected breach | Page immediately, all hands | Status update every 30 minutes; notify the DPO for any personal-data event |
| P2 | A major flow is broken for some users (rent run, receipts, statements) with a workaround | Acknowledge in 30 minutes | Update every 2 hours |
| P3 | Cosmetic or single-user issue with a workaround | Next business day | Ticket only |

## First 15 minutes

1. Acknowledge the page and open an incident channel.
2. Confirm scope: which properties, roles and endpoints are affected.
3. Check `GET /actuator/health`, the database, disk space and the most recent deploy.
4. Freeze deploys and schema changes until the incident is understood.
5. If money or personal data may be affected, preserve evidence (logs, request ids, audit rows)
   before changing anything.

## Triage commands

```bash
curl -s https://api.example.com/actuator/health | jq
curl -s -H "Authorization: Bearer $ADMIN" https://api.example.com/audit-events/verify | jq
psql "$DATABASE_URL" -c "select status, count(*) from notification group by status;"
psql "$DATABASE_URL" -c "select status, count(*) from export_job group by status;"
```

## Recovery order

1. Stop the bleeding: disable the failing integration with its feature flag
   (`app.gateway.provider=dummy`, `app.whatsapp.enabled=false`).
2. Restore service from the last known-good release; do not hand-edit production rows.
3. Reconcile money from the immutable journal (`/ledger/journal`, bank reconciliation) before
   re-enabling writes.
4. Replay idempotent jobs (rent run, reminders, SLA escalation) only after confirming their keys
   were not already processed.

## Post-incident

- Write a blameless review within 5 business days.
- Add a regression test for every code defect.
- Update this runbook and the risk register.
- For a personal-data breach, follow the DPDP runbook's 72-hour notification path.
