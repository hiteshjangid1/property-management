#!/usr/bin/env bash
# Restore a logical backup into an explicit, non-production database.
#
# Usage:
#   DATABASE_URL=postgresql://user:pass@host:5432/property_management_restore \
#     ./scripts/restore.sh /backups/property_management-20261203T000000Z.dump --yes
#
# Safety: the target database name must end in _restore or _drill unless --force is passed.
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: DATABASE_URL=... $0 <backup.dump> [--yes] [--force]" >&2
  exit 2
fi

DUMP="$1"
CONFIRM="${2:-}"
FORCE="${3:-}"
: "${DATABASE_URL:?DATABASE_URL is required}"

if [[ ! -s "${DUMP}" ]]; then
  echo "ERROR: backup file not found or empty: ${DUMP}" >&2
  exit 1
fi

DB_NAME="${DATABASE_URL##*/}"
DB_NAME="${DB_NAME%%\?*}"
if [[ "${DB_NAME}" != *_restore && "${DB_NAME}" != *_drill && "${FORCE}" != "--force" ]]; then
  echo "ERROR: refusing to restore into '${DB_NAME}'. Use a *_restore or *_drill database." >&2
  echo "       Pass --force only after a written approval." >&2
  exit 1
fi

if [[ "${CONFIRM}" != "--yes" && "${FORCE}" != "--force" ]]; then
  read -r -p "Restore ${DUMP} into ${DB_NAME}? Type 'restore' to continue: " answer
  [[ "${answer}" == "restore" ]] || { echo "Aborted"; exit 1; }
fi

if [[ -f "${DUMP}.sha256" ]]; then
  echo "Verifying checksum"
  sha256sum --check "${DUMP}.sha256"
fi

echo "Restoring into ${DB_NAME}"
pg_restore --clean --if-exists --no-owner --no-privileges --dbname="${DATABASE_URL}" "${DUMP}"

echo "Verifying the journal balances"
psql "${DATABASE_URL}" -v ON_ERROR_STOP=1 -c \
  "select coalesce(sum(debit),0) - coalesce(sum(credit),0) as imbalance from journal_line;"

echo "Restore complete. Start the API against ${DB_NAME}, verify health/login/trial balance, then switch traffic."
