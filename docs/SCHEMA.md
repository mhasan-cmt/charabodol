# Database Schema (PostgreSQL 16)

Conventions: `version INT` (optimistic lock) on `listings`, `deals`, `articles`; `id BIGSERIAL` PK (expose `public_id UUID` in APIs for users, listings, deals, articles), `created_at/updated_at timestamptz`, enums as `varchar` + CHECK, extensions `pg_trgm`, `unaccent` not needed.

## Identity
**users**: id, public_id, email (unique, citext), password_hash, display_name, avatar_key, bio, area_id → areas, phone (nullable, private), locale (`bn|en`), role (`USER|ADMIN`), status (`ACTIVE|SUSPENDED|DELETED`; EC41 keeps a DELETED row with personal data erased), email_verified_at, last_seen_at, signup_ip (EC10: spot accounts sharing an IP)

**email_otps**: id, user_id, code_hash, purpose (`VERIFY|RESET`), expires_at, attempts, used_at

**refresh_tokens**: id, user_id, family_id (EC39: rotation chain, revoked together on reuse), token_hash, expires_at, revoked_at, user_agent

**user_blocks**: blocker_id, blocked_id, created_at — PK (blocker_id, blocked_id)

## Master data
**areas**: id, slug, name_bn, name_en, zone (e.g. `NORTH|SOUTH|EAST|WEST|CENTRAL`), sort_order, active
**area_neighbours**: area_id, neighbour_id — used for "near me" sort
**plant_species**: id, slug, name_bn, name_en, scientific_name, care_level_default, active
**article_categories**: id, slug, name_bn, name_en

Seed: ~50 Dhaka areas (Mirpur, Dhanmondi, Uttara, Gulshan, Banani, Mohammadpur, Badda, Rampura, Bashundhara, Motijheel, Old Dhaka, Khilgaon, Tejgaon, Farmgate, Shyamoli, Jatrabari…) with neighbour links; ~100 common houseplants with Bangla names.

## Listings
**listings**: id, public_id, owner_id, type (`SWAP|GIVEAWAY|SELL`), price (int taka, set iff SELL), delivery_charge (int ≥0, NULL = no home delivery), status (see state machine), title, description, species_id (nullable), species_text (nullable), size, pot_included, care_level, light (`LOW|MEDIUM|BRIGHT_INDIRECT|DIRECT`), area_id, looking_for (nullable), open_to_offers (bool), view_count, published_at, search_vector (tsvector, generated from title/description/species_text using `simple`)
- Indexes: (status, type, area_id, published_at desc), GIN(search_vector), GIN(title gin_trgm_ops)

**listing_images**: id, listing_id, storage_key, thumb_key, width, height, position
**listing_wanted_species**: listing_id, species_id

## Deals
**deals**: id, public_id, type, status, price (snapshot), delivery_charge (snapshot, NULL = pickup), delivery_address (≤300, set iff delivery_charge), target_listing_id, offered_listing_id (nullable; SWAP only), owner_id, requester_id, conversation_id, message, decline_reason, cancel_reason, cancelled_by, handover_method (`MEETUP|PICKUP|DROPOFF`), handover_place, handover_at, handover_proposed_by, handover_confirmed_at, owner_confirmed_at, requester_confirmed_at, expires_at, accepted_at, completed_at
- Partial unique index: one open deal (PROPOSED/ACCEPTED/SCHEDULED) per (target_listing_id, requester_id)
- `conversation_id` has no FK until `conversations` exists (M5); also `version` (optimistic lock) and `created_at/updated_at`

**deal_events**: id, deal_id, actor_id (nullable = system), from_status, to_status, payload jsonb, created_at

## Chat
**conversations**: id, public_id, listing_id, user_a_id, user_b_id (a < b), last_message_at, created_at — unique (listing_id, user_a_id, user_b_id)
**conversation_reads**: conversation_id, user_id, last_read_message_id — PK (conversation_id, user_id); pointer only moves forward
**messages**: id, conversation_id, sender_id (nullable for system), kind (`TEXT|IMAGE|SYSTEM`), body (≤2000), image_key, client_id, system_code, system_payload jsonb, created_at, removed_at (moderation erased body/photo)
- Index: (conversation_id, id desc); unique (sender_id, client_id) where client_id is not null (EC23)
- `deals.conversation_id` → conversations (FK added in M5)

## Reviews
**reviews**: id, deal_id, reviewer_id, reviewee_id, rating (1–5), comment (≤1000), created_at, revealed_at (nullable — hidden until both rated or window closes, EC13) — unique (deal_id, reviewer_id). Set for both rows when the second review arrives; an hourly job sets it once `deals.completed_at` is 14 days old

## Blog
**articles**: id, public_id, author_id, slug (unique), language (`bn|en`), title, excerpt, body_json (TipTap JSON), body_html (sanitized, rendered), cover_key, category_id, status, review_note, reviewed_by, published_at, view_count, search_vector
**tags**: id, slug, name · **article_tags**: article_id, tag_id
**article_comments**: id, article_id, author_id, body, hidden (bool), created_at
**article_slug_redirects** (EC29): slug (PK), article_id — old slugs of published articles; `GET /articles/{old}` → 301
**article_reviews** (EC36): id, article_id, reviewer_id, decision (`APPROVED|REJECTED`), note, created_at — every review decision; `articles.review_note` holds the latest
**article_revisions** (backlog): id, article_id, title, excerpt, body_json, status, review_note, created_at

## Notifications & moderation
**notifications**: id, user_id, type, payload jsonb, read_at, created_at — index (user_id, read_at, created_at desc). `type` is the deal event code (`DEAL_PROPOSED`, `DEAL_ACCEPTED`, … `DEAL_RECEIPT_REMINDER`); payload `{dealId, listingTitle, actorName?}`
**unread_message_emails**: conversation_id, user_id, message_id — PK (conversation_id, user_id); the newest message that person has been emailed about, so the "unread for 30 min" mail is sent once per batch
**uploads**: id, owner_id, storage_key (unique), purpose (`LISTING|AVATAR|CHAT|ARTICLE_COVER`), attached_at (nullable — orphan cleanup EC20), created_at — used for chat images (stored before they're sent); listing photos and avatars attach in the same request, so they skip it

**idempotency_keys** (EC03) — kept in Redis, not a table: `idem:deal:{userPublicId}:{key}` → `pending` or the created deal's public id, 24h TTL. Only `POST /deals` needs it; actions are idempotent by state.

**reports** (created in M3 for EC12 auto-reports; `reporter_id` NULL = system): id, reporter_id, target_type (`USER|LISTING|MESSAGE|ARTICLE|COMMENT|DEAL`), target_id, reason (`SPAM|SCAM|ABUSE|INAPPROPRIATE|OTHER`), details, status (`OPEN|ACTIONED|DISMISSED`), handled_by, handled_at, resolution_note
