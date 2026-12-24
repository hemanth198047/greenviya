#!/usr/bin/env bash
# Proves a dump can be restored, into a throwaway database. Usage: restore-check.sh <dump>
set -euo pipefail
dump="${1:?usage: restore-check.sh <dump>}"
db="restore_check_$$"
createdb "$db"
trap 'dropdb --if-exists "$db"' EXIT
pg_restore --dbname="$db" --no-owner --exit-on-error "$dump"
psql -d "$db" -Atc "select 'migrations', count(*) from flyway_schema_history where success union all select 'users', count(*) from users"
echo "restore ok"
