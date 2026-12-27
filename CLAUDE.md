# CLAUDE.md — Charabodol (চারাবদল)

Platform (no fees) for plant owners in **Dhaka** to **swap**, **give away** or **sell** plants, chat, arrange handover or home delivery, and read/write plant-care articles. Bilingual **Bangla (default) + English**.

> The brand name (Charabodol / চারাবদল) lives ONLY in `backend/src/main/resources/application.yml` (`app.name`, `app.name-bn`) and `frontend/src/config/site.ts` (`siteName(locale)`). Never hardcode it elsewhere. Java packages stay `com.plantswap` (internal only).

## Read before any task
1. `docs/PRODUCT_SPEC.md` — what we're building and the rules
2. `docs/STATE_MACHINES.md` — listing, deal, article lifecycles (source of truth)
3. `docs/SCHEMA.md` — database design
4. `docs/API.md` — REST + WebSocket contract
5. `docs/MILESTONES.md` — current milestone and acceptance criteria
6. `docs/EDGE_CASES.md` — every `EC##` tagged with the current milestone must be handled and tested (name tests `EC##_...`)

Work on **one milestone at a time**. Don't start the next until acceptance criteria pass.

## Repo layout
```
/backend    Spring Boot 4, Java 21, Maven
/frontend   Next.js (App Router), TypeScript
/infra      docker-compose, nginx, deploy scripts
/docs       specs (keep in sync with code)
```

## Commands
```
docker compose -f infra/docker-compose.dev.yml up -d   # postgres, redis, minio, mailpit
cd backend && ./mvnw spring-boot:run
cd backend && ./mvnw verify                            # unit + integration tests
cd frontend && pnpm dev
cd frontend && pnpm gen:api                            # regenerate client from OpenAPI
cd frontend && pnpm lint && pnpm typecheck && pnpm test
```

## Backend conventions
- Package by feature: `com.plantswap.{auth,user,area,listing,deal,chat,review,article,notification,moderation,common}`.
- Each feature: `controller / service / repository / domain / dto / mapper`. Controllers never return entities — DTOs only (MapStruct).
- Bean Validation on all request DTOs. Global `@RestControllerAdvice` returns RFC 7807 `ProblemDetail` with a stable `code` field (e.g. `DEAL_INVALID_TRANSITION`). Frontend translates codes — **backend never returns user-facing text**.
- Flyway migrations in `db/migration`, `V{n}__{desc}.sql`. **Never edit an applied migration**; add a new one.
- State transitions go through one service method per machine (`DealStateService.transition(...)`) that validates against `STATE_MACHINES.md`. No direct status setters elsewhere.
- Ownership/authorization checked in services, not just controllers.
- Times stored as `timestamptz` (UTC). Display timezone `Asia/Dhaka`.
- Pagination: `?page=&size=` → `{ items, page, size, total }`.
- Tests: JUnit 5 + Testcontainers (Postgres) for repositories/integration; every state transition has a test, including illegal ones.
- springdoc-openapi exposes `/v3/api-docs`; keep annotations accurate — the frontend client is generated from it.

## Frontend conventions
- App Router with locale segment: `/[locale]/...`, locales `bn` (default) and `en`, via `next-intl`.
- **No hardcoded UI strings.** All text in `messages/bn.json` and `messages/en.json`; add both keys together.
- Bangla font: Hind Siliguri or Noto Sans Bengali; format numbers/dates via `Intl` with the active locale.
- Public pages (home, listings, listing detail, profiles, blog) = Server Components with proper metadata for SEO. Interactive/authenticated parts = Client Components with TanStack Query.
- API calls only through the generated client in `src/lib/api`. Don't hand-write fetch calls to backend endpoints.
- UI: Tailwind + shadcn/ui. Mobile-first — most users are on phones.
- Forms: react-hook-form + zod.

## Rules for Claude
- If code and docs disagree, stop and ask; if a change is agreed, update the doc in the same change.
- Don't add new dependencies without stating why.
- Keep secrets in `.env` (gitignored); maintain `.env.example`.
- At the end of a milestone: run all tests/lint, tick items in `docs/MILESTONES.md`, summarize what changed.
