#!/usr/bin/env bash
# Restores a backup made by backup.sh into the stack named by COMPOSE_FILE/ENV_FILE (EC43).
#   infra/scripts/restore.sh backups/20261117T021500Z
# DESTRUCTIVE: replaces the database and the bucket contents. Stop the backend first so nothing writes
# meanwhile (on the server, in /opt/plantswap):  docker compose stop backend
source "$(dirname "$0")/common.sh"

src="${1:?usage: restore.sh <backup dir>}"
src="$(cd "$src" && pwd)"
[[ -f "$src/db.dump" ]] || { echo "no db.dump in $src" >&2; exit 1; }

if [[ "${CONFIRM:-}" != "yes" ]]; then
  read -r -p "Replace database '$DB_NAME' and bucket '$S3_BUCKET' with $src? Type 'yes': " answer
  [[ "$answer" == "yes" ]] || { echo "aborted"; exit 1; }
fi

log "restoring database from $src/db.dump"
compose exec -T postgres psql -U "$DB_USER" -d postgres -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS \"$DB_NAME\" WITH (FORCE);" -c "CREATE DATABASE \"$DB_NAME\";"
compose exec -T postgres pg_restore -U "$DB_USER" -d "$DB_NAME" --no-owner --no-privileges --exit-on-error < "$src/db.dump"

if [[ -d "$src/objects" ]]; then
  log "restoring objects"
  mc_run "$src" mirror --quiet --overwrite --remove /backup/objects "s3/$S3_BUCKET" >/dev/null
fi

users="$(compose exec -T postgres psql -U "$DB_USER" -d "$DB_NAME" -tAc 'SELECT count(*) FROM users')"
log "restored: $users users. Start the backend again; Flyway checks the schema version on boot."
