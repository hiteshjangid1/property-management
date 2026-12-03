# Disaster-recovery drill

## Targets

| Metric | Target |
| --- | --- |
| Recovery point objective (RPO) | 15 minutes for transactional data |
| Recovery time objective (RTO) | 4 hours for the API and database |
| Backup retention | 35 daily, 12 monthly, 7 yearly |

## Scenario

Primary database and application host in `ap-south-1` are unavailable. Restore into a clean
environment and prove the API serves the last committed transaction.

## Drill steps

1. Announce the drill and freeze non-essential changes.
2. Record the current max ids and a checksum of the journal:
   ```sql
   select count(*), max(created_at) from journal_entry;
   select sum(debit) - sum(credit) from journal_line;
   ```
   The balance difference must be zero.
3. Restore the latest snapshot plus WAL/point-in-time recovery into the standby database using
   the [backup and restore runbook](backup-restore.md).
4. Point a staging application at the restored database with integrations disabled
   (`GATEWAY_PROVIDER=dummy`, `WHATSAPP_ENABLED=false`).
5. Verify: login, property list, lease list, trial balance, one owner statement PDF, one receipt
   PDF and the audit-chain check (`GET /audit-events/verify`).
6. Reconcile the restored journal against the pre-drill checksum.
7. Measure the elapsed time from declaration to verified service and compare with the RTO.
8. Re-enable integrations, announce completion and destroy the drill environment.

## Evidence

Attach the timeline, the pre/post checksums, the restore command output and the verification
screenshots to the go-live tracker. If the RTO is missed, raise a P1 remediation item and repeat
the drill within two weeks.
