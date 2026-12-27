# API Contract (v1)

Base: `/api/v1`. JSON. Auth: `Authorization: Bearer <access JWT>` (15 min); refresh token in httpOnly cookie (30 days, rotated). Errors: RFC 7807 with `code`. 🔒 = auth, ✅ = verified email, 🛡 = admin.

## Auth
| Method | Path | Notes |
|---|---|---|
| POST | /auth/register | `{name, email, password, areaId, locale?}` → `202`, no body, sends OTP. Same `202` if the email exists (that inbox gets an "already have an account" mail instead — EC38). |
| POST | /auth/verify-email | `{email, code}` → `200 {accessToken, expiresIn}` + refresh cookie (verifying logs you in) |
| POST | /auth/resend-otp | `{email}` → `202` always; 3 per 15 min per email+IP, 10/hour per email |
| POST | /auth/login | `{email, password}` → `200 {accessToken, expiresIn}` + refresh cookie. Unverified users may log in; ✅ endpoints return `403 AUTH_EMAIL_NOT_VERIFIED` (JWT claim `ev`). |
| POST | /auth/refresh | refresh cookie → new access token + rotated cookie. Reusing a rotated token revokes the whole family (`401 AUTH_REFRESH_REUSED`, EC39) |
| POST | /auth/logout | revokes the cookie's token family, clears the cookie → `204` |
| POST | /auth/forgot-password | `{email}` → `202` always (EC38) |
| POST | /auth/reset-password | `{email, code, newPassword}` → `204`; signs out every device |

Refresh cookie: `refresh_token`, httpOnly, `SameSite=Lax`, `Path=/api/v1/auth`, `Secure` in prod. OTP codes accept Bangla digits (EC28). Rate limits (EC16/EC10): credential endpoints 10/min/IP (refresh/logout excluded), signups 5/day/IP, login 20/15 min per email, code checks 10/15 min per email, avatar uploads 10/hour per user → `429 RATE_LIMITED` + `Retry-After`.

## Users
| Method | Path | Notes |
|---|---|---|
| GET / PATCH | /me 🔒 | own account. PATCH: null = unchanged; `""` clears `bio`/`phone`; phone normalised (Bangla digits, `+88`) |
| POST | /me/avatar 🔒 | multipart `file`: JPEG/PNG/WebP by magic bytes, ≤10 MB, re-encoded to 512px WebP without metadata |
| GET | /users/{publicId} | public profile + `stats` `{completedSwaps, completedGiveaways, averageRating, ratingCount}` (rating counts revealed reviews only; `averageRating` null = none) |
| GET | /users/{publicId}/listings | ACTIVE listings |
| GET | /users/{publicId}/reviews | revealed reviews about the user, newest first, `page, size` → `{rating, comment, reviewer, createdAt}` |
| POST/DELETE | /users/{publicId}/block 🔒 | `204`. EC14: ends open deals between the two (PROPOSED declined, ACCEPTED/SCHEDULED cancelled, reason `USER_BLOCKED`), chats become read-only, offers/messages `403 USER_BLOCKED`, each other's listings hidden from the signed-in viewer's `GET /listings` |
| GET | /me/blocks 🔒 | people I blocked `[{publicId, displayName, avatarUrl}]` |

## Master data
GET /areas · GET /species?q= · GET /article-categories

## Listings
| Method | Path | Notes |
|---|---|---|
| GET | /listings | ACTIVE only. `type, areaId, speciesId, plantSize, careLevel, q, sort=newest|near, fromAreaId, page, size`. `size` is the page size (CLAUDE.md convention); the plant-size filter is `plantSize`. `sort=near` orders by `fromAreaId`: same area, then `area_neighbours`, then the rest (ignored without `fromAreaId`). |
| GET | /listings/{id} | ACTIVE/RESERVED/COMPLETED for anyone; DRAFT/ARCHIVED/REMOVED only for the owner (else 404). `warnings` (EC12/EC15 codes `PRICE_MENTIONED`, `CONTACT_INFO`) filled only for the owner. |
| POST | /listings ✅ | creates DRAFT → `201`. `areaId` defaults to the owner's area. Needs `speciesId` or `speciesText`; SWAP needs `openToOffers`, `lookingFor` or `wantedSpeciesIds`; SELL needs `price` (`400 LISTING_PRICE_REQUIRED`, ignored for other types); `homeDelivery: true` needs `deliveryCharge` (`400 LISTING_DELIVERY_CHARGE_REQUIRED`). `PRICE_MENTIONED` isn't raised for SELL. Max 20 drafts. |
| PATCH | /listings/{id} ✅ | owner; DRAFT/ACTIVE only (`409 LISTING_NOT_EDITABLE`). null = unchanged, `""` clears text, `speciesId: 0` clears the picked species; `homeDelivery: false` turns delivery off. Type is fixed. |
| POST | /listings/{id}/images ✅ | multipart `file`, one photo per request, ≤6 (`409 LISTING_IMAGE_LIMIT`); 1600px WebP + 400px thumb, metadata stripped. 60/hour per user. |
| DELETE | /listings/{id}/images/{imageId} ✅ | an ACTIVE listing keeps ≥1 photo (`422 LISTING_PHOTO_REQUIRED`) |
| PUT | /listings/{id}/images/order ✅ | `{imageIds}` — every current id exactly once; first = cover |
| POST | /listings/{id}/publish ✅ | DRAFT→ACTIVE; needs ≥1 photo; max 20 ACTIVE+RESERVED (`409 LISTING_LIMIT_REACHED`) |
| POST | /listings/{id}/archive ✅ | DRAFT/ACTIVE→ARCHIVED |
| GET | /me/listings 🔒 | all statuses, optional `status`, newest-updated first |

## Deals
| Method | Path | Actor |
|---|---|---|
| POST | /deals ✅ | `{targetListingId, offeredListingId?, message?, deliveryAddress?}` — type inferred from target; an address asks for home delivery (`422 DELIVERY_NOT_OFFERED` if the listing has none). Response has `price` and `delivery {charge, address}` (snapshots) |
| GET | /me/deals 🔒 | `role=owner|requester, status` |
| GET | /deals/{id} 🔒 | participants |
| POST | /deals/{id}/accept | owner |
| POST | /deals/{id}/decline | owner, `{reason?}` |
| POST | /deals/{id}/withdraw | requester |
| POST | /deals/{id}/cancel | either, `{reason}` |
| POST | /deals/{id}/handover | either, `{method, place, at}` (proposal) |
| POST | /deals/{id}/handover/confirm | the other party |
| POST | /deals/{id}/confirm-received | per rules |
| POST | /deals/{id}/review ✅ | participant, `{rating 1–5, comment?}` → `201` with the same body as the GET below. COMPLETED deals only (`409 REVIEW_NOT_ALLOWED`, EC06), within 14 days of completion (`409 REVIEW_WINDOW_CLOSED`), once (`409 REVIEW_DUPLICATE`) |
| GET | /deals/{id}/reviews 🔒 | participant → `{canReview, windowEndsAt, mine, theirs}`; `theirs` is null until both have rated or the window closed (EC13) |
| POST | /deals/{id}/report-problem | either, SCHEDULED only, `{reason, details}` (EC06) |
| DELETE | /me 🔒 | EC41: `{password, deleteArticles}` → `204`; wrong password `422 AUTH_INVALID_CREDENTIALS`. Open deals end (`ACCOUNT_DELETED`), listings → REMOVED, sessions end, name/email/phone/photo/bio erased; the account row stays as `DELETED` with an empty `displayName` (clients show "deleted user"). Articles deleted or kept anonymously |

`POST /deals` accepts an `Idempotency-Key` header (EC03): first call `201`, a replay with the same key `200` with the same deal (keys live 24h, per user). Deal actions are idempotent without a key: repeating an action whose result is already in place returns `200` with the current deal and writes no event.

Every deal response carries `myRole` (`OWNER|REQUESTER`) and `allowedActions` (`ACCEPT, DECLINE, WITHDRAW, CANCEL, PROPOSE_HANDOVER, CONFIRM_HANDOVER, CONFIRM_RECEIVED, REPORT_PROBLEM`) for the caller; `GET /deals/{id}` and action responses also include `events` (timeline; `actor = null` = system). Non-participants get `404`. Actions not allowed in the current status/role → `409 DEAL_INVALID_TRANSITION`. Limits: 20 new deals/day per user, 10 giveaway requests/day per IP (EC10), 5 open giveaway requests per user (`409 GIVEAWAY_REQUEST_LIMIT`). `GET /me/deals` also takes `page, size`; without `role` it returns both sides.
| GET | /listings/{id}/deals ✅ | owner: incoming offers/requests |

## Chat
| Method | Path |
|---|---|
| POST | /conversations ✅ `{listingId}` → get-or-create with owner. New ones only on ACTIVE listings (`409 LISTING_NOT_ACTIVE`); own listing `422 CHAT_OWN_LISTING`; blocked `403 USER_BLOCKED` |
| GET | /conversations 🔒 (with last message + unread), `page, size`; only conversations with at least one message |
| GET | /conversations/unread-count 🔒 → `{count}` (other people's messages after my read pointer; system messages don't count) |
| GET | /conversations/{id} 🔒 participants only (404 otherwise) — includes `readOnly` + `readOnlyReason` (`BLOCKED`, `LISTING_REMOVED`, `USER_SUSPENDED` — EC14/EC26), both read pointers, linked `deals` |
| GET | /conversations/{id}/messages?before=&after=&size= — always oldest → newest; `before` pages back, `after` catches up after a reconnect (EC23); size ≤ 100 |
| POST | /conversations/{id}/messages ✅ (REST fallback) `{kind: TEXT\|IMAGE, body?, imageKey?, clientId?}` → `201`. Same `clientId` again → the original message (EC23). Body ≤ 2000 (EC25), 30/min per user (`429`). Read-only → `409 CONVERSATION_READ_ONLY` / `403 USER_BLOCKED` |
| POST | /conversations/{id}/images ✅ multipart → `{imageKey}`; send it in an IMAGE message (once, by the uploader). Unused uploads are deleted after 24h (EC20). Image URLs in messages are signed, 6h |
| POST | /conversations/{id}/read `{lastMessageId}` → `204`; pointers only move forward |

Messages carry `safetyWarning` (EC11: money/payment patterns) — clients show it to the recipient. Bodies are plain text; clients never render HTML or auto-link (EC25). System messages have `senderId = null`, a `systemCode` (`DEAL_<status or event>` e.g. `DEAL_ACCEPTED`, `DEAL_HANDOVER_PROPOSED`, or `LISTING_UPDATED` — EC09) and a `systemPayload` (`dealId`, `actor`, …); clients translate them.

**WebSocket**: STOMP over `/ws` (plain WebSocket, JWT as `Authorization: Bearer …` in the CONNECT frame). Clients may only SEND to `/app/**` and SUBSCRIBE to `/user/queue/**`. Once the token expires, the next frame gets an ERROR frame with message `AUTH_TOKEN_EXPIRED`; the client refreshes and reconnects (EC22). Heartbeats 20s.
- Send: `/app/conversations/{id}/send` `{kind, body?, imageKey?, clientId}` (same rules as the REST send)
- `/user/queue/messages` — every session of both participants (EC24): `{type: "MESSAGE", conversationId, message}` or `{type: "READ", conversationId, reader, lastReadMessageId}`
- `/user/queue/deals` — `{dealId, status}` on every deal event
- `/user/queue/errors` — `{code, conversationId, clientId}` when a STOMP send fails
- `/user/queue/notifications` — the new notification `{id, type, payload, readAt, createdAt}`
- Typing indicators are not implemented

## Articles
| Method | Path | Notes |
|---|---|---|
| GET | /articles | published, newest first; `lang (bn|en), category (slug), tag (slug), q (≤100 chars), page, size` → cards\|en), category (slug), tag (slug), q, page, size` → cards |
| GET | /articles/{slug} | published only; counts a view. An old slug answers `301` to `/api/v1/articles/{current}` (EC29) |
| GET | /me/articles 🔒 | my articles, every status, recently updated first |
| GET | /me/articles/{id} 🔒 | one of mine with `bodyJson`, `reviewNote`, `version`, `warnings` (EC15 `CONTACT_INFO`, `PRICE_MENTIONED`) |
| POST | /articles ✅ | `{language, title, excerpt?, bodyJson? (TipTap doc), categoryId?, tags? (≤5 names)}` → `201` DRAFT. Slug from the title (EC29). Blank excerpt → first ~200 chars of the body. 10/day |
| PATCH | /articles/{id} ✅ | author; null = unchanged, `excerpt: ""` = automatic again. 120/hour. REJECTED/UNPUBLISHED → DRAFT (§3); PENDING_REVIEW, or PUBLISHED for non-admins → `409 ARTICLE_NOT_EDITABLE` |
| POST | /articles/{id}/submit ✅ | → PENDING_REVIEW (admin in single-admin mode → PUBLISHED). Needs title, body, category (`422 ARTICLE_INCOMPLETE`). 5/day (EC36) |
| POST | /articles/{id}/withdraw ✅ | PENDING_REVIEW → DRAFT |
| POST | /articles/{id}/unpublish ✅ | author: PUBLISHED → UNPUBLISHED |
| POST | /articles/{id}/cover ✅ | multipart `file`; re-encoded to WebP (EC17/18), public under `articles/` |
| GET | /articles/{id}/comments | published article's visible comments, oldest first, `page, size` |
| POST | /articles/{id}/comments ✅ | `{body ≤1000}` plain text (EC33), published articles only, 20/hour |
| GET | /sitemap | `{articles: [{slug, language, updatedAt}], listings: [{publicId, updatedAt}]}` — published articles + active listings, ≤5000 each, for the frontend's sitemap.xml |

Bodies are rendered server-side from TipTap JSON to allow-listed HTML (`bodyHtml`, EC33); readers never get `bodyJson`. Article responses carry `version` for EC34.

## Notifications
GET /notifications 🔒 `page, size` → newest first `{id, type, payload, readAt, createdAt}` · POST /notifications/read 🔒 `{ids}` or `{all: true}` → `204` · GET /notifications/unread-count 🔒 → `{count}`

One notification per deal event, for everyone in the deal except whoever acted (system events: both sides; an automatic decline: the requester only). `type` = `DEAL_PROPOSED, DEAL_ACCEPTED, DEAL_DECLINED, DEAL_WITHDRAWN, DEAL_EXPIRED, DEAL_CANCELLED, DEAL_HANDOVER_PROPOSED, DEAL_HANDOVER_CONFIRMED, DEAL_RECEIVED_CONFIRMED, DEAL_COMPLETED, DEAL_RECEIPT_REMINDER` (EC05, 48h after a one-sided confirmation, once); `payload` = `{dealId, listingTitle, actorName?}`; clients translate. Emailed in the recipient's locale (EC31): proposed, accepted, declined, cancelled, handover proposed/confirmed, completed, receipt reminder. New chat messages are not stored as notifications — the inbox and its unread count are their in-app notice; a message still unread after 30 minutes is emailed once (checked every 5 minutes). `ARTICLE_APPROVED` / `ARTICLE_REJECTED` go to the author (in-app + email) with `payload = {articleId, articleTitle, slug, note?}`.

## Reports
POST /reports ✅ `{targetType: USER|LISTING|MESSAGE|ARTICLE|COMMENT, targetId, reason: SPAM|SCAM|ABUSE|INAPPROPRIATE|OTHER, details?}` → `204`. `targetId` is the public id for users, listings and articles; the numeric id for messages (only messages sent to you) and comments (visible ones on published articles). Your own things, or things you can't see → `404`. Reporting the same target again while your report is open adds nothing. 10/day per user (EC16). Deals are reported with `/deals/{id}/report-problem`.

## Admin 🛡 (`/admin/...`)
- GET /admin/articles?status=PENDING_REVIEW (oldest first, full articles with `version`) · POST /admin/articles/{id}/approve `{version, note?}` · POST /admin/articles/{id}/reject `{version, note}` (note required, `400 ARTICLE_REVIEW_NOTE_REQUIRED`) · stale `version` → `409 ARTICLE_VERSION_CONFLICT` (EC34) · self-approval with several admins → `403 ARTICLE_SELF_APPROVAL` (EC35) · POST /admin/articles/{id}/unpublish · POST /admin/articles/{id}/publish (UNPUBLISHED → PUBLISHED). Built in M7; the admin UI comes in M8. Admin role is checked against the database, not just the token
- GET /admin/reports?status=OPEN|ACTIONED|DISMISSED (open: oldest first) → `{id, targetType, targetRef, targetLink, preview, targetOwnerId, targetOwnerName, reason, details, reporterId, reporterName, status, resolutionNote, createdAt, handledAt}` · POST /admin/reports/{id}/action `{action: DISMISS|REMOVE_CONTENT|SUSPEND_USER, note?}` → `204`; closes every open report on the same target. REMOVE_CONTENT: listing → REMOVED, article → UNPUBLISHED, comment → hidden, message → body/photo erased (`removed: true` in chat); not for users/deals (`409 REPORT_ACTION_NOT_APPLICABLE`). Already closed → `409 REPORT_ALREADY_HANDLED`
- GET /admin/users?q=&status= (name/email search; live listings, open reports, accounts sharing the signup IP) · POST /admin/users/{id}/suspend · /unsuspend → `204`. EC07: open deals end (`USER_SUSPENDED`, counterparts notified), their listings are hidden, sessions revoked. Admins can't be suspended (`409 ADMIN_CANNOT_SUSPEND_ADMIN`)
- GET /admin/listings?q=&status= · POST /admin/listings/{id}/remove → `204` (open deals on it end first, releasing the partner's listing)
- GET/POST /admin/areas, PUT /admin/areas/{id} · same for /admin/species · GET/POST/PUT/DELETE /admin/article-categories. Areas and species are switched off with `active`, never deleted; a category in use can't be deleted (`409 CATEGORY_IN_USE`); duplicate slug → `409 CONFLICT`
- POST /admin/comments/{id}/hide → `204` (built in M7)
- GET /admin/stats → `{users, suspendedUsers, activeListings, pendingArticles, openReports, dealsByStatus}`

## Error codes (non-exhaustive)
`AUTH_INVALID_CREDENTIALS, AUTH_EMAIL_NOT_VERIFIED, AUTH_ACCOUNT_SUSPENDED, AUTH_REFRESH_INVALID, AUTH_REFRESH_REUSED, OTP_INVALID, OTP_EXPIRED, OTP_ATTEMPTS_EXCEEDED, AREA_INVALID, IMAGE_UNSUPPORTED_TYPE, IMAGE_HEIC_UNSUPPORTED, IMAGE_INVALID, IMAGE_DIMENSIONS_TOO_LARGE, PAYLOAD_TOO_LARGE, CONFLICT, UNAUTHORIZED, LISTING_NOT_ACTIVE, LISTING_LIMIT_REACHED, CHAT_OWN_LISTING, CONVERSATION_READ_ONLY, AUTH_TOKEN_EXPIRED (STOMP), LISTING_INVALID_TRANSITION, LISTING_HAS_OPEN_DEAL, LISTING_NOT_EDITABLE, LISTING_PHOTO_REQUIRED, LISTING_IMAGE_LIMIT, LISTING_SPECIES_REQUIRED, LISTING_WANT_REQUIRED, SPECIES_INVALID, IMAGE_BUSY, DEAL_INVALID_TRANSITION, DEAL_DUPLICATE, DEAL_OWN_LISTING, GIVEAWAY_REQUEST_LIMIT, USER_BLOCKED, REVIEW_NOT_ALLOWED, REVIEW_WINDOW_CLOSED, REVIEW_DUPLICATE, ARTICLE_INVALID_TRANSITION, ARTICLE_INCOMPLETE, ARTICLE_NOT_EDITABLE, ARTICLE_BODY_INVALID, ARTICLE_CATEGORY_INVALID, ARTICLE_VERSION_CONFLICT, ARTICLE_SELF_APPROVAL, ARTICLE_REVIEW_NOTE_REQUIRED, ADMIN_CANNOT_SUSPEND_ADMIN, REPORT_ALREADY_HANDLED, REPORT_ACTION_NOT_APPLICABLE, CATEGORY_IN_USE, RATE_LIMITED, FORBIDDEN, NOT_FOUND, VALIDATION_FAILED`
