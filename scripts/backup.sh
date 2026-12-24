#!/usr/bin/env bash
# Writes a database dump and an archive of uploaded files. Usage: backup.sh <out-dir>
# Uses the standard PG* variables (PGHOST, PGUSER, PGPASSWORD, PGDATABASE) and STORAGE_DIR.
set -euo pipefail
out="${1:?usage: backup.sh <out-dir>}"
stamp="$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "$out"
umask 077
pg_dump --format=custom --file="$out/db-$stamp.dump"
if [ -d "${STORAGE_DIR:-}" ]; then tar -C "$STORAGE_DIR" -czf "$out/files-$stamp.tar.gz" .; fi
echo "$out/db-$stamp.dump"
