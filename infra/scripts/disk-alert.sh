#!/usr/bin/env bash
# EC48: warn before the disk fills (uploads, logs, backups all live here).
# Cron: */30 * * * *  /opt/plantswap/infra/scripts/disk-alert.sh >> /var/log/plantswap-disk.log 2>&1
source "$(dirname "$0")/common.sh"
THRESHOLD="${DISK_ALERT_PERCENT:-85}"

for mount in / /var/lib/docker; do
  [[ -d "$mount" ]] || continue
  used="$(df -P "$mount" | awk 'NR==2 {gsub("%", "", $5); print $5}')"
  if (( used >= THRESHOLD )); then
    alert "disk $mount is ${used}% full (threshold ${THRESHOLD}%)"
  fi
done
