#!/usr/bin/env bash
# Nightly logical backup for the property-management PostgreSQL database.
#
# Required:
#   DATABASE_URL   postgresql://user:password@host:5432/property_management
# Optional:
#   BACKUP_DIR     default ./backups
#   BACKUP_S3_URI  e.g. s3://company-pm-backups/production
#
# The script fails if pg_dump produces an empty file or the checksum cannot be written.
set -euo pipefail

: "${DATABASE_URL:?DATABASE_URL is required}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
FILE="${BACKUP_DIR}/property_management-${STAMP}.dump"

mkdir -p "${BACKUP_DIR}"

echo "Backing up to ${FILE}"
pg_dump --format=custom --no-owner --no-privileges --file="${FILE}" "${DATABASE_URL}"

if [[ ! -s "${FILE}" ]]; then
  echo "ERROR: backup file is empty" >&2
  rm -f "${FILE}"
  exit 1
fi

sha256sum "${FILE}" > "${FILE}.sha256"
echo "Checksum written to ${FILE}.sha256"

if [[ -n "${BACKUP_S3_URI:-}" ]]; then
  echo "Uploading to ${BACKUP_S3_URI}"
  aws s3 cp "${FILE}" "${BACKUP_S3_URI}/$(basename "${FILE}")" --only-show-errors
  aws s3 cp "${FILE}.sha256" "${BACKUP_S3_URI}/$(basename "${FILE}").sha256" --only-show-errors
fi

# Keep 35 daily dumps locally.
find "${BACKUP_DIR}" -name 'property_management-*.dump' -mtime +35 -delete
find "${BACKUP_DIR}" -name 'property_management-*.dump.sha256' -mtime +35 -delete

echo "Backup complete: ${FILE}"
