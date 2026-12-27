# Hero guide video

Makes `frontend/public/guide/guide.mp4` (+ `guide.bn.vtt` captions, `guide-poster.webp`), the Bangla how-to video opened from the hero's "কীভাবে কাজ করে, ভিডিওতে দেখুন" button. Everything on screen is the real app, recorded from a separate demo database with fictional people. Your dev data is never shown. On top of the app the recorder draws step badges, icon callouts with pop animations, click ripples, success bursts and an end card; the music and sound effects are synthesised in `sound.py` (no third-party audio, no licences).

Re-record it whenever the screens it shows change (home, browse, listing, deal, chat, post form).

## What's here
| File | Role |
|---|---|
| `narration.json` | Voice-over text per scene (also used for the captions) |
| `seed_users.py`, `seed_listings.py`, `demo_api.py` | Create the 5 demo people and 8 listings through the API |
| `record.cjs` | Playwright: drives the app scene by scene, draws the effects and saves 1080p frames plus a timed log of sound cues (labels come from `bn.json`) |
| `sound.py` | Synthesised soft background music (80 BPM pad + pluck loop) and UI sounds: click, key tap, pop, swish, whoosh, chime, ding, send, receive, outro |
| `assemble.py` | Frames → video; voice + sound effects at their logged times + music ducked under the voice (−22 dB below speech, −16 dB in pauses) → H.264/AAC MP4 at −16 LUFS, faststart; captions; poster. Tune `MUSIC_GAIN` / `MUSIC_DUCKED` / `SFX_GAIN` at the top |
| `photos/` | 12 plant photos from Wikimedia Commons, all CC0 or public domain (`photos/CREDITS.json`) |

## Steps
1. Demo database + backend on it (raised signup limits, only for seeding):
   ```
   docker compose -f infra/docker-compose.dev.yml exec -T postgres psql -U plantswap -d plantswap -c "DROP DATABASE IF EXISTS charabodol_demo;" -c "CREATE DATABASE charabodol_demo OWNER plantswap;"
   cd backend && DB_URL=jdbc:postgresql://localhost:5432/charabodol_demo ./mvnw spring-boot:run -Dspring-boot.run.arguments="--app.rate-limit.signups-per-day=200 --app.rate-limit.auth-per-minute=200"
   ```
   and `pnpm dev` in `frontend`.
2. Seed: `python seed_users.py && python seed_listings.py` (writes the demo password to `infra/dev-accounts.local.md` the first time).
3. Voice: generate each scene of `narration.json` with Cartesia (Sonic 3.5, language `bn`, voice "Viral Voice 1" `46b35ef5-21ad-4545-9c37-fb8e424be405`, WAV 44.1 kHz) into `work/audio/s1.wav … s9.wav`, then write their lengths to `work/audio/durations.json` (`{"s1": 11.6, …}`). Scenes last at least as long as their audio.
4. Record: `npm install` once, then `node record.cjs --rehearse` (checks every selector, clicks nothing irreversible), then `node record.cjs`. If a scene fails, `work/error-*.png` shows the page. A scene that doesn't depend on the deal (s1, s2, s9) can be redone alone with `--only s1`. `--from s6` resumes, but deal scenes (s3–s6) depend on each other, so after a failure there it's cleanest to reset the database and re-run.
5. Build: `python assemble.py`.
6. Switch the backend back to the normal dev database.

Serving: the files ship in `public/guide` (Nginx serves them with range requests). To serve them from object storage or a CDN instead, upload the three files and set `NEXT_PUBLIC_GUIDE_VIDEO_URL`, `NEXT_PUBLIC_GUIDE_POSTER_URL`, `NEXT_PUBLIC_GUIDE_CAPTIONS_URL`.
