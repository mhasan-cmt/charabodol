#!/usr/bin/env bash
# Nightly backup (EC43): Postgres dump + a copy of every stored object, into backups/<UTC timestamp>/.
# Keeps KEEP_DAYS days. Cron (docs/DEPLOY.md):  15 2 * * *  /opt/plantswap/infra/scripts/backup.sh >> /var/log/plantswap-backup.log 2>&1
# Copy backups/ off the server too (rclone, rsync to another box) — a backup on the same disk isn't one.
source "$(dirname "$0")/common.sh"
trap 'alert "backup FAILED at line $LINENO"' ERR

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
dest="$BACKUP_DIR/$stamp"
mkdir -p "$dest"
log "backup → $dest"

# Custom format: compressed, restorable table by table.
compose exec -T postgres pg_dump -U "$DB_USER" -d "$DB_NAME" --format=custom --no-owner --no-privileges > "$dest/db.dump"

# Objects: mirror the bucket out through a throwaway mc container on the stack's network.
mc_run "$dest" mirror --quiet "s3/$S3_BUCKET" /backup/objects >/dev/null

# A dump that can't be read isn't a backup: list its contents as a cheap integrity check.
compose exec -T postgres pg_restore --list < "$dest/db.dump" >/dev/null
# (searched from $dest: objects/ doesn't exist while the bucket is still empty)
objects="$(find "$dest" -path "$dest/objects/*" -type f | wc -l | tr -d ' ')"
size="$(du -sh "$dest" | cut -f1)"
log "done: db.dump $(du -h "$dest/db.dump" | cut -f1), $objects objects, $size total"

find "$BACKUP_DIR" -mindepth 1 -maxdepth 1 -type d -mtime +"$KEEP_DAYS" -exec rm -rf {} + || true
