#!/usr/bin/env bash
# Shared settings for the ops scripts. Source it; don't run it.
# Override COMPOSE_FILE / ENV_FILE to point the scripts at another stack (the restore drill uses the dev stack).
set -euo pipefail

# Two layouts: on the server CI copies these scripts to /opt/plantswap/scripts, next to docker-compose.yml
# and .env; in the repo they sit in infra/scripts and default to the prod compose file.
BASE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [[ -f "$BASE/docker-compose.yml" ]]; then
  COMPOSE_FILE="${COMPOSE_FILE:-$BASE/docker-compose.yml}"
  ENV_FILE="${ENV_FILE:-$BASE/.env}"
  BACKUP_DIR="${BACKUP_DIR:-$BASE/backups}"
else
  REPO_ROOT="$(cd "$BASE/.." && pwd)"
  COMPOSE_FILE="${COMPOSE_FILE:-$REPO_ROOT/infra/docker-compose.prod.yml}"
  ENV_FILE="${ENV_FILE:-$REPO_ROOT/infra/.env.prod}"
  BACKUP_DIR="${BACKUP_DIR:-$REPO_ROOT/backups}"
fi
KEEP_DAYS="${KEEP_DAYS:-14}"

if [[ -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi
DB_NAME="${DB_NAME:-plantswap}"
DB_USER="${DB_USER:-plantswap}"
S3_BUCKET="${S3_BUCKET:-plantswap}"

compose() {
  if [[ -f "$ENV_FILE" ]]; then docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" "$@"
  else docker compose -f "$COMPOSE_FILE" "$@"; fi
}

# Host path for a docker -v mount. On Linux it's the path itself; under Git Bash on Windows (local
# drills) it needs converting, and MSYS must not rewrite the argument again (see mc_run).
host_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

# Runs the MinIO client on the stack's network with a local folder mounted at /backup.
mc_run() {
  local folder="$1"; shift
  local network
  # MinIO is on the stack's private network and, in production, on "edge" too: use the private one.
  local networks
  networks="$(compose ps -q minio | xargs docker inspect -f '{{range $k, $v := .NetworkSettings.Networks}}{{println $k}}{{end}}')"
  network="$(echo "$networks" | grep '_internal$' | head -1 || true)"   # no match is fine (dev stack): fall back below
  [[ -n "$network" ]] || network="$(echo "$networks" | grep -v '^$' | head -1)"
  # As the calling user, so the backup files stay deletable by whoever runs the scripts (gitlab-runner, cron).
  MSYS_NO_PATHCONV=1 docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp --network "$network" -v "$(host_path "$folder"):/backup"     -e "MC_HOST_s3=http://${S3_ACCESS_KEY:-plantswap}:${S3_SECRET_KEY:-plantswap-secret}@minio:9000"     pgsty/mc:latest "$@"
}

log() { printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }

# Posts to ALERT_WEBHOOK_URL (Slack/Discord-style JSON) when set; always logs.
alert() {
  log "ALERT: $*"
  if [[ -n "${ALERT_WEBHOOK_URL:-}" ]]; then
    curl -fsS -m 10 -H 'Content-Type: application/json' \
      -d "{\"text\": \"[plantswap $(hostname)] $*\", \"content\": \"[plantswap $(hostname)] $*\"}" \
      "$ALERT_WEBHOOK_URL" >/dev/null || log "could not reach the alert webhook"
  fi
}
