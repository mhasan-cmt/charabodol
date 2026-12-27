# Deploying

Production: **https://charabodol.connektifyglobal.com**, on the same server and the same way as the Haatly
sites: GitLab CI builds and deploys on every merge to `main`; the server's shared Nginx (on the external
Docker network `edge`) terminates TLS behind Cloudflare.

```
browser ─https─▶ Cloudflare ─▶ shared nginx ─┬─ /            ▶ plantswap-frontend:3000 (Next.js)
                                             ├─ /api, /ws     ▶ plantswap-backend:8080  (Spring Boot)
                                             └─ /plantswap/   ▶ plantswap-minio:9000    (images, GET only)
                    Postgres, Redis: private network only
```

Repo: https://git.connektifyglobal.com/connektify-teams/plantswap

## Pipeline (`.gitlab-ci.yml`)

| Job | Runner | What |
|---|---|---|
| `frontend-check` | `build-shafins-macmini` | i18n keys, lint, typecheck, unit tests |
| `backend-test` | `deploy-shafins-macmini` | `mvnw verify` in a JDK container; Testcontainers uses the host's Docker |
| `deploy-production` (main only) | `deploy-shafins-macmini` | builds both images tagged with the commit, copies the compose file and ops scripts to `/opt/plantswap`, **backs up** (EC44), starts the new version, waits for both health checks, **rolls back** to the previous images if either fails, keeps the last 5 images |

Roll back by hand: Build → Pipelines → an older pipeline → retry `deploy-production`. Database migrations are
additive and are not undone.

## One-time setup

### 1. GitLab
- The project must be able to use the `build-shafins-macmini` and `deploy-shafins-macmini` runners (Settings → CI/CD → Runners; they're shared the same way as for the Haatly projects).

### 2. Server folder and config (EC50)
```bash
sudo mkdir -p /opt/plantswap/backups
sudo cp infra/.env.prod.example /opt/plantswap/.env
# Deploy jobs run as gitlab-runner: it must own the folder (it writes the compose file, scripts and backups)
# and be the only one able to read .env. Edit the file with sudo.
sudo chown -R gitlab-runner:gitlab-runner /opt/plantswap
sudo chmod 700 /opt/plantswap && sudo chmod 600 /opt/plantswap/.env
openssl rand -base64 48   # once each for DB_PASSWORD, JWT_SECRET, S3_SECRET_KEY
```
Fill every `CHANGE_ME` in `/opt/plantswap/.env`, including `MAIL_PASSWORD` (the Brevo SMTP key
password from cPanel). The file never leaves the server. Use secrets without `$`, quotes or spaces (base64 is fine).

### 3. DNS (Cloudflare, zone connektifyglobal.com)
`charabodol` → the server, **proxied** (orange cloud), like `demo.connektifyglobal.com`. No `media.` record is
needed: images are served from the same host.

### 4. Nginx (the shared one)
Copy `infra/nginx/charabodol.connektifyglobal.com.conf` into its config folder, check the certificate paths match
the server's `*.connektifyglobal.com` Cloudflare origin certificate, then **after the first deploy** (the upstream
containers must exist): `nginx -t` and reload. nginx looks up container IPs only when it loads, so every deploy
reloads it (`docker exec nginx nginx -s reload`; set `NGINX_CONTAINER` in `.gitlab-ci.yml` if yours is named
differently). A 502 right after a deploy, with healthy containers, means that reload didn't happen.

### 5. Email (EC47)
App mail (codes, notifications) goes out through Brevo SMTP (`smtp-relay.brevo.com:587`, STARTTLS), free plan
300 mails/day. The company mailboxes stay on cPanel: MX and SPF are untouched. The cPanel relay signed with the
host's own domain and failed DKIM, so Gmail put codes in spam.

`connektifyglobal.com` is authenticated in Brevo (Senders, domains, IPs). Cloudflare DNS holds the
`brevo-code:` TXT on `@` and the CNAMEs `brevo1._domainkey` / `brevo2._domainkey` → `b1`/`b2.connektifyglobal-com.dkim.brevo.com`
(DNS only, not proxied). Keep the single existing `_dmarc` record; don't add Brevo's suggested one next to it.
`MAIL_USERNAME` is the Brevo SMTP login, `MAIL_PASSWORD` an SMTP key (Brevo → SMTP & API → SMTP).
Then send a sign-up code to a Gmail and an Outlook address: it should land in the inbox ("Show original": SPF/DKIM/DMARC PASS, DKIM domain connektifyglobal.com).

### 6. First deploy
GitLab → Build → Pipelines → **Run pipeline** on `main`. Flyway creates the schema on the empty database.

Make yourself admin: sign up on the site, verify the email, then
```bash
docker exec plantswap-postgres psql -U plantswap -d plantswap -c "UPDATE users SET role='ADMIN' WHERE email='you@example.com';"
```
Log out and in again (the role is in the login token).

### 7. Cron (`sudo crontab -u gitlab-runner -e`)
```cron
15 2 * * *   /opt/plantswap/scripts/backup.sh     >> /opt/plantswap/backup.log 2>&1
*/30 * * * * /opt/plantswap/scripts/disk-alert.sh >> /opt/plantswap/disk.log 2>&1
```
Copy `backups/` off the machine as well (e.g. `rclone sync /opt/plantswap/backups remote:plantswap-backups`).

## Restore (EC43)
```bash
cd /opt/plantswap
docker compose stop backend
scripts/restore.sh backups/<timestamp>        # asks you to type "yes"
docker compose start backend
```
Drill done on 2026-11-17 (dev data): backup → fresh empty Postgres + MinIO → restore; users, listings,
articles, messages, Flyway version and object count all matched. Repeat the drill once on the server.

## Monitoring (EC48)
- **Uptime:** check every 5 min on `https://charabodol.connektifyglobal.com/bn` and `/api/v1/areas` (both must return 200).
- **Errors:** two Sentry projects (Java, Next.js); DSNs in `SENTRY_DSN` / `FRONTEND_SENTRY_DSN`, then redeploy. Empty = off.
- **Disk / backups:** `disk-alert.sh` and `backup.sh` post to `ALERT_WEBHOOK_URL`.
- **Logs:** `docker logs -f plantswap-backend` (JSON lines, ECS); each container keeps 5 × 20 MB.
- **WebSockets (EC46):** Nginx keeps idle sockets up to 1 h (heartbeat every 20 s). Load-test ~500 sockets with k6 before launch.

## Before launch (M8 checklist)
- [ ] DNS proxied, Nginx site loaded, `https://charabodol.connektifyglobal.com` loads
- [ ] DKIM + DMARC; OTP reaches Gmail and Outlook inboxes
- [ ] Admin account set; legal pages reviewed by someone qualified
- [ ] Backups in cron, copied off the machine, one restore done on the server
- [ ] Uptime check, Sentry DSNs, alert webhook
- [ ] Lighthouse mobile ≥ 90 on home, a listing and an article
