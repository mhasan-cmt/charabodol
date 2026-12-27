# State Machines (source of truth)

All transitions go through the owning state service. Anything not listed is illegal → `409` with code `<ENTITY>_INVALID_TRANSITION`.

## 1. Listing
```
DRAFT → ACTIVE → RESERVED → COMPLETED
           ↑         │
           └─────────┘ (deal cancelled/expired)
ACTIVE|DRAFT → ARCHIVED (owner)
any → REMOVED (admin, or system for a deleted account)
```
| From | To | Actor | Trigger |
|---|---|---|---|
| DRAFT | ACTIVE | owner | publish (needs ≥1 photo) |
| ACTIVE | RESERVED | system | a deal on it is ACCEPTED |
| RESERVED | ACTIVE | system | that deal is CANCELLED/EXPIRED |
| RESERVED | COMPLETED | system | deal COMPLETED |
| RESERVED | ACTIVE | owner | re-publish after a disputed deal (EC06); only when no open deal involves the listing |
| ACTIVE, DRAFT | ARCHIVED | owner | archive |
| RESERVED | ARCHIVED | owner | after a disputed deal; only when no open deal involves the listing |
| any | REMOVED | admin | moderation (open deals on it end first) |
| any | REMOVED | system | the owner deleted their account (EC41) |

Only ACTIVE listings accept new offers/requests and can be offered in a swap.

## 2. Deal (type SWAP, GIVEAWAY or SELL — SELL behaves like GIVEAWAY)
```
PROPOSED → ACCEPTED → SCHEDULED → COMPLETED
    │          │          │
    ├→ DECLINED│          │
    ├→ WITHDRAWN          │
    └→ EXPIRED └──────────┴→ CANCELLED
```
- `requester` = the user making the offer/request; `owner` = owner of the target listing.

| From | To | Actor | Rules / side effects |
|---|---|---|---|
| — | PROPOSED | requester | target ACTIVE; SWAP: offered listing ACTIVE, owned by requester, type SWAP; no other open deal between the same pair on the same listing; GIVEAWAY: requester has < 5 open requests; SELL: no cap. Delivery requested only if the target offers it (`422 DELIVERY_NOT_OFFERED`). `expires_at = now + 7d` |
| PROPOSED | ACCEPTED | owner | target (and offered, for SWAP) still ACTIVE → set RESERVED; auto-DECLINE all other PROPOSED deals involving either listing; `expires_at = now + 14d` |
| PROPOSED | DECLINED | owner | optional reason |
| PROPOSED | WITHDRAWN | requester | — |
| PROPOSED | EXPIRED | system | `expires_at` passed (scheduled job, hourly) |
| ACCEPTED | SCHEDULED | other party confirms | one party proposes handover (method, place, time); the other confirms → SCHEDULED. Re-proposals allowed while ACCEPTED |
| SCHEDULED | SCHEDULED | other party confirms | reschedule (new proposal + confirmation) |
| ACCEPTED, SCHEDULED | CANCELLED | either | reason required; listings → ACTIVE |
| ACCEPTED, SCHEDULED | EXPIRED | system | `expires_at` (accept + 14d) passed and nobody has confirmed receipt (confirmed swaps follow EC05 instead); listings → ACTIVE |
| SCHEDULED | COMPLETED | — | SWAP: both `owner_confirmed_at` and `requester_confirmed_at` set. GIVEAWAY/SELL: `requester_confirmed_at` set (the owner can't confirm). Listings → COMPLETED; open rating window (14d) |

Every transition writes a `deal_events` row and posts a system message in the linked conversation.

Received-confirmations (`confirm-received`) are allowed only in SCHEDULED and are idempotent per user.

**One-sided confirmation (SWAP, EC05):** when one side has confirmed and the other hasn't, send a reminder after 48h. After 7 days from the first confirmation, the system moves the deal to COMPLETED unless the other side has reported a problem.

**Report problem (EC06):** either party on a SCHEDULED deal can `POST /deals/{id}/report-problem` `{reason, details}` → CANCELLED (reason `DISPUTE`) + a `reports` row with `target_type = DEAL`. Both listings stay RESERVED; each listing's owner then re-publishes (RESERVED → ACTIVE) or archives it (§1).

**Concurrency (EC01, EC04):** accept, expire and auto-complete re-read listing and deal status under lock in the same transaction; listings use optimistic locking (`version` column).

## 3. Article
```
DRAFT → PENDING_REVIEW → PUBLISHED → UNPUBLISHED
            │                ↑            ├→ PUBLISHED (admin)
            └→ REJECTED → (edit) DRAFT    └→ (edit) DRAFT (author)
```
| From | To | Actor | Rules |
|---|---|---|---|
| DRAFT | PENDING_REVIEW | author (user) | title, body, category, language required |
| DRAFT | PUBLISHED | admin author | admins skip review (single-admin mode; with `BLOG_SINGLE_ADMIN=false` they submit like users and can't approve their own, EC35) |
| PENDING_REVIEW | PUBLISHED | admin | sets `published_at` |
| PENDING_REVIEW | REJECTED | admin | `review_note` required |
| REJECTED | DRAFT | author | on edit |
| PENDING_REVIEW | DRAFT | author | withdraw to edit |
| PUBLISHED | UNPUBLISHED | admin or author | — |
| UNPUBLISHED | PUBLISHED | admin (incl. admin author) | — |
| UNPUBLISHED | DRAFT | author (user) | on edit; must go through review again |

Non-admins can't edit a PUBLISHED article (`409 ARTICLE_NOT_EDITABLE`): they unpublish, edit (→ DRAFT) and resubmit. Admin authors edit PUBLISHED/UNPUBLISHED articles in place. PENDING_REVIEW is locked for everyone until withdrawn. (Revisions that keep the live version up during review — `article_revisions` — moved to the backlog in M7.)
