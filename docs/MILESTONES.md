# Milestones

Give Claude Code one milestone per session: *"Read CLAUDE.md and docs/. Implement M{n}. Stop when acceptance criteria pass."*

## M1 — Foundation
- [x] Monorepo: `/backend` (Spring Boot 4, Java 21, Maven), `/frontend` (Next.js, TS, pnpm), `/infra`
- [x] `infra/docker-compose.dev.yml`: Postgres 16, Redis, MinIO (+ bucket init), Mailpit
- [x] Backend: Flyway, springdoc, ProblemDetail handler, health endpoint, Testcontainers base test
- [x] Frontend: next-intl (`bn` default, `en`), Tailwind + shadcn/ui, Bangla font, layout with language toggle, `gen:api` script
- [x] GitHub Actions: backend `verify`, frontend lint/typecheck/test/build
- [x] `.env.example` for both apps
- [x] Edge cases: EC30, EC32, EC45 (CI translation-key check, Bangla font, UTC/TZ test setup)
**Accept:** `docker compose up` + both apps run; `/bn` and `/en` render; CI green.
> M1 status: compose, both apps, `/bn` + `/en` and all CI commands verified locally; GitHub Actions run pending first push. EC32 conjunct rendering checked in Chrome with Android mobile emulation; still confirm once on a real Android device.

## M2 — Accounts
- [x] Areas + species seed migrations
- [x] Register, email OTP verify, login, refresh rotation, logout, forgot/reset password
- [x] `/me` get/update, avatar upload (resize → WebP), public profile
- [x] Rate limiting on auth (Redis / bucket4j)
- [x] Frontend: auth pages, verification screen, profile edit, auth-aware header
- [x] Edge cases: EC10, EC16, EC17, EC18, EC28, EC37–EC40, EC42
**Accept:** full signup→verify→login→refresh flow tested; unverified users blocked from ✅ endpoints.
> M2 status: 46 backend tests + frontend checks green; flow verified in a browser against the dev stack. ✅ blocking is proven on a test-only endpoint (`@RequiresVerifiedEmail`) until M3 adds real ✅ routes — re-point the test then. Prod must set `TRUSTED_PROXIES` to the Nginx address (M8) or per-IP limits see the proxy's IP.

## M3 — Listings
- [x] Listing CRUD, image upload (≤6, resize + thumb), reorder, publish, archive
- [x] Browse with filters, Bangla/English search, `near` sort via area_neighbours
- [x] Frontend: home (latest swaps + giveaways), browse page with filters, listing detail (SSR + OG tags), create/edit wizard, "My listings"
- [x] Edge cases: EC12, EC15, EC17–EC21, EC27
**Accept:** listing lifecycle tests per STATE_MACHINES §1; search finds Bangla titles.
> M3 status: 101 backend tests + frontend checks/build green; full create→photos→publish→search flow verified in a browser. Every §1 transition (legal and illegal, 97 combos) is unit-tested; admin removal and RESERVED/COMPLETED are service-only until M4/M8 call them. Search folds শ/ষ→স, ী→ি, ূ→ু, ণ→ন so spelling variants match (14 Bangla/mixed queries in `ListingSearchIntegrationTest`). EC20: listing photos attach in the same request, and a failed attach deletes the stored objects; the `uploads` table + nightly orphan job arrive with chat images (M5). EC21: HEIC is rejected with `IMAGE_HEIC_UNSUPPORTED` (no pure-Java decoder). EC09's "listing was updated" chat message waits for M5 conversations. Prod MinIO must allow anonymous download on `listings/` as well as `avatars/` (done in dev compose).

## M4 — Deals
- [x] `DealStateService` implementing STATE_MACHINES §2 exactly, with `deal_events`
- [x] Offer (pick one of my swap listings) / request flows; accept/decline/withdraw/cancel
- [x] Handover propose/confirm, confirm-received, completion
- [x] Scheduled expiry job
- [x] Frontend: "Make offer"/"Request" on listing, incoming offers on my listing, My deals (tabs by status), deal detail with timeline + actions
- [x] Edge cases: EC01–EC06, EC08, EC09 (incl. concurrent-accept test with two threads)
**Accept:** a test for every legal and illegal transition; auto-decline + reservation side effects verified.
> M4 status: 126 backend tests + frontend checks/build green; offer → accept → handover → confirm flow checked in a browser with two users. Transitions: the §2 table is unit-tested for all 192 (from, to, actor) combos, and `DealIllegalActionsIntegrationTest` fires every action as both roles at every status, checking the API offers exactly the documented actions and that everything else changes nothing. Decisions agreed this milestone (docs updated): disputed deals leave listings RESERVED and each owner re-publishes/archives (two owner rows added to §1); accepted deals expire 14 days after acceptance unless someone confirmed receipt (then EC05). Locking: every deal path locks its listings (id order) then the deal, so EC01/EC04 races serialise — both have two-thread tests. Deferred: system messages in the deal's conversation (M5 — there are no conversations yet), the EC05 48h reminder (needs notifications, M6), reviews (M6).

## M5 — Messaging
- [x] Conversations get-or-create, history pagination, read state, image messages
- [x] STOMP over `/ws` with JWT auth; user queues; Redis relay not required yet (single instance)
- [x] System messages from deal events
- [x] Block enforcement
- [x] Frontend: inbox, chat view (real-time, optimistic send, unread badges), deal panel beside the chat, safety banner
- [x] Edge cases: EC11, EC14, EC22–EC26
**Accept:** two browsers chat in real time; deal actions appear as system messages.
> M5 status: 142 backend tests + frontend checks/build green. Real-time is tested with real STOMP sessions (two tabs of one user + the other user, error queue, deal pushes, expired token → `AUTH_TOKEN_EXPIRED`). In the browser: a message typed in the UI reached the other user, their reply and two deal events appeared live without a reload, EC11 warning and "Seen" shown. The second side was driven through the API, not a second browser window — worth one manual check with two browsers. Also done here: EC09 "listing updated" system message (deferred from M4), EC20 orphan-upload job for chat images, block endpoints (`POST/DELETE /users/{id}/block`, `GET /me/blocks`). Chat photos are private (signed URLs); prod must set `S3_PRESIGN_ENDPOINT` to the browser-facing storage host. Known limit: the public browse page is server-rendered without a token, so blocked users' listings are hidden only in signed-in API calls (offers/chat are still refused). Deferred: `/user/queue/notifications` (M6), typing indicators (optional, skipped), Redis STOMP relay (backlog).

## M6 — Trust & notifications
- [x] Reviews after completion (14-day window), profile rating + stats
- [x] In-app notifications (WS push + list), email notifications (templates in bn/en per user locale), delayed unread-message email
- [x] Reports + blocks
- [x] Edge cases: EC06 (report link), EC13, EC14, EC31
**Accept:** notification fired for every event in PRODUCT_SPEC §4.7.
> M6 status: 155 backend tests + frontend checks/build green. In a browser (one seeded user): unread badge → notifications list → badge clears; a review submitted on a completed deal revealed both reviews together (EC13); the profile shows rating, count and the review in Bangla; a user report was filed from the profile. Every deal event notifies the other side (`NotificationIntegrationTest` walks §4.7 event by event, in-app + email); emails follow the recipient's locale (EC31). Also done here: the EC05 48h receipt reminder (deferred from M4). Decisions (docs updated): new chat messages are not rows in the notification list — the inbox badge is their in-app notice — and are emailed once after 30 minutes unread; cancellation and the receipt reminder are emailed too; one-sided reviews are revealed by an hourly job when the 14 days end. Blocks (EC14) were finished in M5; the public browse page still can't hide blocked users' listings because it renders without a token (same known limit). Deferred: article approved/rejected notifications and ARTICLE/COMMENT report targets (M7 — no articles yet), the admin reports queue (M8). Not checked by hand: a notification arriving live in an open tab (covered by `StompIntegrationTest`), and how the emails look in Mailpit.

## M7 — Blog
- [x] Article CRUD with TipTap JSON → sanitized HTML, cover upload, slug, tags, categories
- [x] STATE_MACHINES §3; comments
- [x] Frontend: blog index (filter lang/category/tag), article page (SSR, OG, JSON-LD), editor, My articles, sitemap.xml, RSS
- [x] Edge cases: EC15, EC29, EC33–EC36
**Accept:** user article requires approval; admin article publishes directly; sitemap includes published articles and active listings.
> M7 status: 209 backend tests + frontend lint/typecheck/test/build green. In a browser (Bangla UI): wrote an article in the TipTap editor (heading + bold), submitted it, the form locked while pending; approved via the admin API; the public page rendered server-side with OG, canonical and JSON-LD, the author got the "published" notification, a comment with a Bangla phone number showed the EC15 warning and its `<script>` text stayed text. Filters, RSS (`/{locale}/blog/rss.xml`, one feed per language) and `/sitemap.xml` checked with curl. Every §3 transition (legal and illegal, 75 combos) is unit-tested; `ArticleIntegrationTest` covers the flow and EC15/29/33/34/36, `EC35_MultiAdminIntegrationTest` the multi-admin mode. Decisions (docs updated): non-admins can't edit a published article — they unpublish, edit (new `UNPUBLISHED → DRAFT` edge) and resubmit; `article_revisions` moved to the backlog. Admin review/hide endpoints are built and tested; their UI is M8. `BLOG_SINGLE_ADMIN` (default true) switches EC35 mode. EC29: Bangla is transliterated phonetically (no ICU4J) — slugs are readable, not standard romanisation. New deps: `owasp-java-html-sanitizer` (EC33), `@tiptap/react`, `@tiptap/pm`, `@tiptap/starter-kit` (spec'd editor). Prod: MinIO must allow anonymous download on `articles/` too, and set `NEXT_PUBLIC_SITE_URL` for absolute sitemap/RSS/OG URLs. Known limit (pre-existing, all SSR pages): an unknown slug streams the 404 page with `noindex` but HTTP 200.

## M8 — Admin & launch
- [x] Admin panel: stats, article review queue, reports queue, users, listings, master data
- [x] Security pass: CORS, headers, upload validation, rate limits on offers/messages/reports
- [x] Production: `infra/docker-compose.prod.yml`, Nginx + TLS, backups (pg_dump + MinIO), logging
- [ ] Lighthouse mobile ≥ 90 on home, listing, article
- [ ] Edge cases: EC07, EC41, EC43–EC50 (pre-launch checklist)
**Accept:** deployed to the VPS on a domain; backup restore tested once.
> M8 status (code half done, launch pending): backend `verify` + frontend lint/typecheck/test/build green; admin panel checked in a browser with live data. EC07 suspension and EC41 account deletion are built and tested (`AdminIntegrationTest`); EC49 legal pages bn+en are drafts that need a legal review. Security: Nginx adds HSTS/CSP/frame/referrer/permissions headers and per-IP limits (API 20 r/s, auth 2 r/s) on top of the existing per-user limits; uploads were already re-encoded (EC17/18); API docs and actuator aren't exposed. Production: Dockerfiles (non-root, UTC JVM), `docker-compose.prod.yml`, Nginx template (`nginx -t` passes), certbot, `infra/scripts/` (backup, restore, deploy, init-letsencrypt, disk-alert), runbook in `docs/DEPLOY.md`. Both images build; the frontend image serves pages. EC43: local drill — dev backup restored into a fresh Postgres + MinIO with identical counts and Flyway version; repeat once on the server. EC48: Sentry (backend logback appender, frontend SDK) is off until DSNs are set; JSON logs, log rotation, disk/backup alerts via webhook. Lighthouse (mobile, production build): accessibility/best-practices/SEO 100 on all three (after moving metadata into `<head>`). Performance score not measured — the Lighthouse CLI run was blocked here; DevTools traces at Slow 4G + 4× CPU: home LCP 2.0 s / CLS 0.09, article 1.6 s / 0.01, listing 2.7 s / 0.00 (the full 1600 px cover photo; a medium image size would help). Still open: deploy to the VPS on a domain, SPF/DKIM/DMARC once an email provider is chosen (EC47), WebSocket load test (EC46), an official Lighthouse performance run. Also done here: the listing form's plant pickers are now type-to-search (Bangla spelling-tolerant) with chips for "plants you'd like".

## M8.1 — Selling, delivery, one-page posting, rename (2026-11-17)
- [x] Rename to Charabodol / চারাবদল (name per locale in `site.ts` and `app.name`/`app.name-bn`; emails use the recipient's language)
- [x] SELL listings with a price; buy requests follow the giveaway flow (buyer confirms receipt); payment is direct, no fees
- [x] Optional owner-priced home delivery on any listing; requester picks pickup or delivery + address; deal keeps price/charge snapshots (`V10__sell_and_delivery.sql`)
- [x] One-page "post a plant" form (photos + details + Publish; title optional; size/care/light folded under "More details")
- [x] Copy updated where it said "no money ever" (chat safety, footer, terms, guidelines); EC11/EC12 skip SELL
- [x] Tests: `SellAndDeliveryIntegrationTest`, `listings.test.ts`
- [x] Hero "watch how it works" video (2:03, Bangla voice-over via Cartesia + captions), recorded from the real app on a demo database; files in `frontend/public/guide`, pipeline in `infra/guide-video`
- [x] CI/CD moved to GitLab (git.connektifyglobal.com/connektify-teams/plantswap), same shape as the Haatly sites: `.gitlab-ci.yml` (checks on MR; on main: build, back up, deploy to `/opt/plantswap`, health checks, automatic rollback). The app joins the shared Nginx on the `edge` network behind Cloudflare at charabodol.connektifyglobal.com; media is served from the same host (`/plantswap/…`). Replaces the GitHub Actions workflow, the bundled Nginx/certbot and `deploy.sh`. Email via the cPanel mailbox shafin@connektifyglobal.com. Runbook: `docs/DEPLOY.md`

## Backlog (v2+)
Article revisions (edit a published article while the live version stays up) · Courier integration · push notifications (FCM) · phone OTP · wishlist alerts · plant-care reminders · Redis STOMP relay for multi-instance · mobile app
