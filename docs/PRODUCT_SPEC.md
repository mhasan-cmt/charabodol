# Product Spec — Charabodol (চারাবদল)

## 1. Goal
A trusted place, with no fees, for plant owners in Dhaka to swap, give away or sell plants, talk to each other, arrange handover or home delivery, and share plant-care knowledge.

## 2. Scope
**v1 (this spec):** Dhaka only · swap + giveaway + sell · in-app chat · self-arranged handover (meetup / pickup / drop-off) or owner-priced home delivery · ratings · blog with admin approval · moderation · Bangla + English UI.
**Later:** online payments, courier booking (Pathao/Steadfast), push notifications, phone OTP, wishlist alerts, mobile app, other cities.

## 3. Roles
| Role | Can |
|---|---|
| Visitor | Browse listings, profiles, published articles |
| User | Everything below after email verification |
| Admin | Approve/reject articles, publish directly, manage areas/species/categories, handle reports, suspend users, remove listings |

## 4. Features

### 4.1 Accounts
- Sign up with name, email, password, home area (Dhaka area list). Email OTP verification required before listing, offering, chatting, or writing.
- Profile: display name, avatar, area, bio, preferred language, stats (completed swaps/giveaways), average rating, member since.
- Phone number optional, never shown publicly; shared in chat only if the user chooses.

### 4.2 Listings
- Type: `SWAP`, `GIVEAWAY` or `SELL`.
- SELL only: price in whole taka (1–1,000,000). The buyer pays the seller directly (cash/bKash/Nagad); the site never handles money and takes no fee.
- Any type: optional home delivery with a charge the owner sets (0–10,000 ৳; 0 = free delivery), paid directly to the owner.
- Posting is one screen: photos + details + Publish. Title is optional (defaults to the plant's name); size, care level and light sit under "More details" with defaults.
- Fields: title, species (pick from list or free text), description, size (`SMALL|MEDIUM|LARGE`), pot included (bool), care level (`EASY|MODERATE|EXPERT`), light need, area, 1–6 photos.
- SWAP only: "looking for" (free text + optional species tags), or "open to offers".
- Browse: filter by type, area, species, size, care level; keyword search (Bangla + English); sort by newest or "near me" (same area first, then neighbouring areas).
- Limits: max 20 active listings per user.

### 4.3 Deals
- **Swap offer:** user B offers one of their ACTIVE SWAP listings for A's listing, with an optional message.
- **Giveaway request:** user B requests A's GIVEAWAY listing with a short note. Max 5 open giveaway requests per user.
- **Buy request:** user B requests A's SELL listing (same flow as a giveaway request; no open-request cap). The deal keeps the price at request time.
- **Delivery:** on a listing that offers it, the requester can choose home delivery and gives an address (≤300 chars, seen only by the two participants). The deal keeps the charge at request time; otherwise it's pickup/meetup.
- Owner accepts one; other open deals on that listing are auto-declined. Full lifecycle in `STATE_MACHINES.md`.
- Handover: agree method (`MEETUP|PICKUP|DROPOFF`), place, date/time. Either side can propose; the other confirms.
- Completion: swap → both confirm received; giveaway/sale → recipient confirms received.
- Users can't act on their own listings; blocked users can't interact.

### 4.4 Messaging
- 1:1 conversation per (listing, two users). Can start before an offer ("Is this still available?"); the deal links to that conversation.
- Text + images, real-time over WebSocket, unread counts, read receipts (simple "seen").
- System messages are posted on deal events (offer sent, accepted, handover scheduled, completed…).
- Safety banner in chat: meet in public places; pay only once the plant is in your hands, never in advance.
- Optional tips to the site itself: a footer "support us" link to an external Superchat BD page (`NEXT_PUBLIC_SUPPORT_URL`). The site never handles payments, and tips have nothing to do with deals.

### 4.5 Ratings
- After COMPLETED, each participant can rate the other once (1–5 + optional comment) within 14 days. Shown on profile.

### 4.6 Blog
- Any verified user can write; admin approves. Admin articles publish directly.
- Rich text (TipTap), cover image, category, tags, language (`bn|en`), excerpt, auto slug.
- Comments by verified users; admin can hide comments.
- SEO: server-rendered, meta/OG tags, sitemap, RSS.

### 4.7 Notifications (in-app + email)
New offer/request, accepted/declined, new message (email only if unread > 30 min), handover proposed/confirmed, deal completed, article approved/rejected.

### 4.8 Moderation
- Report a user, listing, message, article, or comment with a reason.
- Block a user (hides each other, prevents deals/chat).
- Admin panel: reports queue, article review queue, user suspend, listing removal, master data (areas, species, categories).

## 5. Bilingual rules
- UI: Bangla default, English toggle; preference saved on the profile.
- Master data (areas, species, categories) stores `name_bn` + `name_en`.
- User content is stored as written; articles carry a `language` field and blog can filter by it.
- Search must work for Bangla text (pg_trgm + `simple` text search config).

## 6. Non-functional
- Mobile-first; LCP < 2.5s on 4G for listing pages.
- Images resized server-side (max 1600px + 400px thumb, WebP).
- Rate limits: auth endpoints, offers, messages, reports.
- Backups: daily Postgres dump + object storage.
- Privacy: no exact addresses stored on listings — area only.
