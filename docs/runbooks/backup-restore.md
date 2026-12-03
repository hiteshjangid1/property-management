# Backup and restore

## What is backed up

| Asset | Method | Frequency | Retention |
| --- | --- | --- | --- |
| PostgreSQL | Managed snapshot + WAL archiving | Continuous WAL, daily snapshot | 35 days |
| Uploaded documents | Object-store versioning and replication | Continuous | 35 days |
| Configuration and secrets | Secret manager export, encrypted | On change | 1 year |
| Audit export | Daily CSV to immutable storage | Daily | 8 years |

## Backup verification

Run daily after the snapshot:

```bash
./scripts/backup.sh
```

The script takes a compressed `pg_dump`, records a SHA-256 checksum and refuses to finish if the
dump is empty. Confirm the object is present in the off-site bucket and that the checksum file
matches. A backup is not considered good until a restore has been proven.

## Restore

```bash
DATABASE_URL=postgresql://user:pass@host:5432/property_management \
  ./scripts/restore.sh /backups/property_management-2026-12-03.dump
```

The restore script requires an explicit `--yes` confirmation, refuses to run against a database
whose name does not end in `_restore` or `_drill` unless forced, and verifies the journal balance
after loading. Always restore into a new database, validate, then switch the application.

## Monthly restore test

1. Restore the newest dump into `property_management_restore`.
2. Run `select sum(debit) - sum(credit) from journal_line;` and expect `0`.
3. Start the API against the restored database and check health, login and trial balance.
4. Record the date, dump id, checksum, duration and result.
5. Delete the test database.

## Failure handling

- **Dump fails:** page the platform lead; the previous day's snapshot remains the RPO.
- **Checksum mismatch:** treat the backup as corrupt, re-run and investigate storage.
- **Restore fails:** capture the error, try the previous dump, and open a P1.
