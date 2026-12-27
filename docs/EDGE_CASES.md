# Edge Cases

Each case has an ID, the milestone that must handle it, and the expected behaviour. Every case needs a test (or a manual check for ops items) before its milestone is done. Reference IDs in test names, e.g. `EC04_concurrentAccept_onlyOneSucceeds`.

## Deals & concurrency
| ID | M | Case | Expected behaviour |
|---|---|---|---|
| EC01 | M4 | Two deals involving the same listing are accepted at the same time | Lock listings in the accept transaction (`@Version` optimistic lock on `listings`, retry once, else `409 LISTING_NOT_ACTIVE`). Exactly one deal wins. |
| EC02 | M4 | Offered listing gets archived/reserved/removed while its offer is PROPOSED | Auto-DECLINE those offers with system reason `OFFERED_LISTING_UNAVAILABLE`. |
| EC03 | M4 | Double tap / network retry on accept, confirm, offer | Endpoints idempotent: same actor + same target state → `200` with current deal, no duplicate events. `POST /deals` accepts `Idempotency-Key` header. |
| EC04 | M4 | Expiry job runs while a user acts on the same deal | Job and actions both re-read status under lock; loser gets `409 DEAL_INVALID_TRANSITION`. Job uses UTC. |
| EC05 | M4 | Only one side confirms receipt | Reminder notification at 48h; auto-complete 7 days after first confirmation unless the other side reports a problem (see STATE_MACHINES §2). |
| EC06 | M4/M6 | Dispute: no-show, dead/wrong plant | "Report problem" on a SCHEDULED deal → CANCELLED with reason + auto-created report linked to the deal. Cancelled deals are never rateable. |
| EC07 | M8 | User suspended with open deals | Cancel their open deals (reason `USER_SUSPENDED`), restore counterpart listings to ACTIVE, notify counterparts, hide suspended user's listings. |
| EC08 | M4 | Owner tries to offer/request own listing, or offers a GIVEAWAY listing in a swap | `422 DEAL_OWN_LISTING` / `422 VALIDATION_FAILED`. |
| EC09 | M4 | Listing edited after offers were made (e.g. photos/size changed) | Allowed only while ACTIVE; post a system message to open conversations: "listing was updated". Not editable when RESERVED/COMPLETED. |

## Abuse & safety
| ID | M | Case | Expected behaviour |
|---|---|---|---|
| EC10 | M2/M4 | Multi-account giveaway hoarding | Verified email required; rate-limit sign-ups per IP (5/day) and giveaway requests per IP; admin view of accounts sharing IPs. |
| EC11 | M5 | Scam: "pay delivery fee via bKash/Nagad" | Messages matching money patterns (bKash, Nagad, Rocket, ৳, taka, টাকা, 01XXXXXXXXX next to payment words) show an inline safety warning to the recipient (not on SELL listings, where price talk is expected). Message still delivered. |
| EC12 | M3/M5 | Asking money on a swap/giveaway | SWAP/GIVEAWAY title/description with price patterns → warning on submit ("post it as Sell"); repeated → auto-report for admin. SELL listings are exempt. |
| EC13 | M6 | Revenge ratings | Reviews hidden until both parties rate or the 14-day window closes; then revealed together. |
| EC14 | M5/M6 | Block enforcement | Blocked pairs: hide each other's listings in browse/search, reject offers/messages (`403 USER_BLOCKED`), existing conversations become read-only, open deals between them auto-cancelled. |
| EC15 | M3/M7 | Personal info in public text | Detect phone numbers/emails in listing descriptions, articles and comments → warn the author before submit. |
| EC16 | M2+ | Rate limits | Auth 10/min/IP, OTP resend 3/15min, offers 20/day, messages 30/min, reports 10/day, article submits 5/day. Return `429 RATE_LIMITED` with `Retry-After`. |

## Uploads
| ID | M | Case | Expected behaviour |
|---|---|---|---|
| EC17 | M2/M3 | Fake/malicious files | Check magic bytes (JPEG/PNG/WebP/HEIC only), max 10 MB, reject SVG. Re-encode every image (never serve originals). |
| EC18 | M2/M3 | GPS leak via EXIF | Strip all EXIF/metadata on re-encode; honour orientation before stripping. Test with a GPS-tagged fixture. |
| EC19 | M3 | Huge or extreme-aspect photos | Cap decode dimensions (e.g. 8000 px), reject decompression bombs, process in a bounded thread pool. |
| EC20 | M3/M5 | Orphan uploads | Uploads not attached within 24h deleted by nightly job. |
| EC21 | M3 | iPhone HEIC uploads | Converted to WebP server-side (or reject with a clear message if unsupported). |

## Chat & real-time
| ID | M | Case | Expected behaviour |
|---|---|---|---|
| EC22 | M5 | Access token expires during an open WebSocket | Server closes with auth error code; client refreshes token and reconnects automatically. |
| EC23 | M5 | Flaky mobile network / reconnect | On reconnect, client fetches messages after its last known message id. `clientId` de-duplicates resends (unique per sender). |
| EC24 | M5 | Multiple tabs/devices | Messages and read state pushed to all of a user's sessions; unread count consistent. |
| EC25 | M5 | Long/HTML/spam messages | Max 2000 chars, rendered as plain text (no HTML), links not auto-clickable to unknown domains, flood → rate limit (EC16). |
| EC26 | M5 | Chat on a listing that becomes REMOVED or user deleted | Conversation stays readable, sending disabled, banner explains why. |

## Bangla & bilingual
| ID | M | Case | Expected behaviour |
|---|---|---|---|
| EC27 | M3 | Bangla search: partial words, spelling variants, mixed queries | pg_trgm similarity + `simple` tsvector; species search matches `name_bn`, `name_en`, scientific name. Test set of ≥10 Bangla/mixed queries. |
| EC28 | M2+ | Bangla digits in inputs (০১৭…) | Normalise Bangla digits to ASCII on the backend for phone/number fields. |
| EC29 | M7 | Bangla article slugs | Transliterate to Latin for slugs; fall back to `article-{shortId}`; slug unique, old slugs redirect (301). |
| EC30 | M1 | Missing translation keys | CI script fails if `bn.json` and `en.json` key sets differ. |
| EC31 | M6 | Email language | Emails rendered in the recipient's `locale`, not the actor's. |
| EC32 | M1 | Bangla rendering | Font loaded with `bengali` subset, line-height adjusted; check conjuncts render correctly on Android Chrome. |

## Blog
| ID | M | Case | Expected behaviour |
|---|---|---|---|
| EC33 | M7 | XSS via editor/comments | Server-side sanitisation (OWASP Java HTML Sanitizer allow-list) from TipTap JSON; comments plain text only. |
| EC34 | M7 | Author edits while admin reviews | Approve/reject uses article `version`; stale version → `409`, admin reloads. |
| EC35 | M7 | Self-approval | Admins can't approve their own *submitted* drafts if more than one admin exists (config flag); single-admin mode publishes directly. |
| EC36 | M7 | Rejected article resubmitted unchanged | Allowed, but rate-limited (EC16) and review note history kept. |

## Auth & account
| ID | M | Case | Expected behaviour |
|---|---|---|---|
| EC37 | M2 | OTP brute force | 5 attempts per code, 10-minute expiry, codes hashed. |
| EC38 | M2 | Account enumeration | Register/forgot-password return the same response whether or not the email exists (send "you already have an account" email instead). |
| EC39 | M2 | Refresh token reuse | Reuse of a rotated token revokes the whole token family and forces re-login. |
| EC40 | M2 | Expired/used OTP | Clear error code + resend option; resend invalidates previous codes. |
| EC41 | M8 | Account deletion | User can delete account: open deals cancelled, listings removed, messages kept but shown as "Deleted user", PII erased, articles kept with anonymised author (or deleted, user's choice). |
| EC42 | M2 | Email case/whitespace | Emails trimmed and compared case-insensitively (citext). |

## Ops (before launch)
| ID | M | Case | Check |
|---|---|---|---|
| EC43 | M8 | Backups actually work | Restore Postgres + MinIO backup into a fresh environment once. |
| EC44 | M8 | Migrations on real data | Run migrations against a copy of production data before each deploy. |
| EC45 | M1+ | Timezones | DB/JVM in UTC; UI displays Asia/Dhaka; scheduled jobs use UTC; tests run with a non-UTC default TZ to catch bugs. |
| EC46 | M8 | WebSocket in production | Nginx `proxy_read_timeout` ≥ 1h, upgrade headers set; load-test e.g. 500 concurrent sockets. |
| EC47 | M8 | Email deliverability | SPF, DKIM, DMARC configured; test OTP delivery to Gmail and Outlook inboxes (not spam). |
| EC48 | M8 | Monitoring | Sentry (backend + frontend), uptime check, disk-space alert, log retention. |
| EC49 | M8 | Legal pages | Privacy policy, terms, community guidelines (bn + en) linked in footer and at sign-up. |
| EC50 | M8 | Secrets & config | No secrets in repo/images; prod `.env` only on server; JWT keys rotated from dev values. |
