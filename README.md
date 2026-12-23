# Krikbuzz Live

Real-time cricket match centre. **Spring Boot 3 (Java 21)**, native WebSockets, Postgres (H2 for local dev), Redis pub/sub (optional), Gemini for AI. The mobile-first **React (Vite)** client lives in `frontend/` and is served by the same app from `/`.

## Run
```
export GEMINI_API_KEY=...       # optional: without it commentary uses templates and moderation uses the blocklist only
export ADMIN_PASSWORD='use-a-long-random-password' # creates admin@krikbuzz.live (ADMIN_EMAIL to change). Signup only ever creates fans.
mvn spring-boot:run             # http://localhost:8080  (local H2 file DB in ./data)
mvn test                        # unit + contract tests (in-memory H2, simulator off, no network)
docker compose up --build       # after setting ADMIN_PASSWORD in .env; 2 instances + Redis + Postgres + nginx on :8080 (G1 demo)
```
Other env: `DATABASE_URL, DB_USER, DB_PASSWORD, REDIS_URL, GEMINI_MODEL (default gemini-2.5-flash-lite), PORT, SIM_ENABLED`.

## Frontend (React)
Source in `frontend/` (React 18, react-router, Vite). The production build is already committed in `src/main/resources/static`, so `mvn spring-boot:run` needs no Node.
```
cd frontend && npm install
npm run build    # refreshes the packaged React client in src/main/resources/static
npm run dev      # http://localhost:5173 with hot reload, proxies /api and /ws to the backend on :8080
npm test         # unit + render tests (vitest)
npm run build    # writes into ../src/main/resources/static
```
Structure: `hooks/useMatch.js` (REST load, WebSocket with `since=<last seq>` reconnect, offline cache), `hooks/useWicketAlerts.js`, `components/*` (Hero, Feed, Predict, Summary, Leaderboard, Ask, Chat, Alert), `pages/*` (Match, Login/Register as separate routes `/login` and `/register`).

## Requirement map
| Req | Where |
|---|---|
| M1 auth, roles | `Api` (BCrypt, bearer tokens in DB, admin only via env seed), `simulate` 401/403 |
| M2 feed, scoreboard | `Sim.bowl` stores each delivery with `seq` and running totals (legal balls only) |
| M3 realtime, replay | `Hub` per-client `last` seq, DB replay before live; `Bus` fan-out |
| M4 predictions | `Store.addPredictionIfOpen` (atomic lock), unique (match,user,innings,over), `scoreOver`, `Rules.points` |
| M5 chat | `Api.chat`: 5 msgs/10 s (429), blocklist + Gemini moderation (422) |
| M6 AI | `Sim.commentate` (async, ball data only), `Api.ask` (SQL facts only, fixed refusal) |
| M7 UX | `frontend/` (React) responsive, loading/empty/error states, skip link, aria-live, focus styles |
| G1 | `Bus` + `docker-compose.yml`: Redis pub/sub, leader lock for the simulator, DB as shared source of truth |
| G2 | `Sim.summarize`: 3 SQL highlights, LLM may only reword them (digit check), `GET /summaries`, WS `summary` |
| Bonus | wicket notifications (service worker), PWA offline scorecard (`sw.js`, `manifest.json`, local cache), voice Ask (Web Speech API in/out) |

## API contract
`GET /api/health`, `POST /api/auth/signup|login`, `GET /api/matches`, `GET /api/matches/:id/balls?since=`, `GET /api/matches/:id/state`,
`POST /api/matches/:id/predictions {innings,over,bucket}`, `GET /api/matches/:id/predictions/mine?innings=&over=`, `GET .../leaderboard`, `POST|GET .../chat`, `POST .../ask`, `GET .../summaries`, `POST .../simulate` (admin).
WebSocket `/ws?matchId=demo&since=<seq>`: `ball` messages with increasing `seq`; also `commentary`, `chat`, `leaderboard`, `summary` events.
Ball fields: `over` is 0-based completed overs (over 3, ball 2 = "3.2"); `ball` = legal-ball slot within the over (wides/no-balls do not advance it); `overs`/`runRate` count legal balls only.

## Walkthrough answers
- **Reconnecting fan:** connects with `since=<last seq>`. The hub keeps `last` per client, replays `seq > since` from the DB in order, and only sends a live ball if it is exactly `last+1` (a gap triggers a DB resync). Nothing is missed or reordered.
- **No invented stats:** commentary prompt holds only that ball's fields; Ask gets SQL aggregates only at temperature 0, with a fixed refusal sentence; summaries are SQL-computed and the LLM output is rejected if any digit differs; AI failure falls back to deterministic commentary or the fixed Ask refusal, never a guess.
- **What breaks first at 100,000 fans:** the per-instance socket fan-out (threads, memory, send buffers), then DB resync storms when many clients reconnect together. Next steps: more instances behind the load balancer (already supported by the Redis bus), serialise each ball once and reuse the bytes, serve replays from an in-memory ring buffer of recent balls instead of the DB, and put the scoreboard behind a CDN with short-TTL polling as a fallback.

## Hardening (what protects each guarantee)
| Concern | Mechanism |
|---|---|
| Prediction lock race | `Store.lock()` takes a row lock (`select ... for update`) on the match inside one DB transaction for BOTH "insert ball" and "insert prediction", so they are serialised across threads and instances; the prediction insert only succeeds if no delivery of that over exists and the innings has not ended |
| Chat rate limit | Redis sliding window (Lua, atomic) shared by all instances; in-memory fallback without Redis |
| Moderation never fails open | local filter (leetspeak, spaced letters, Hinglish) then Gemini (3 s timeout, circuit breaker); if the AI is down or unclear, a stricter local list is applied instead of allowing |
| AI answers validated in code | `Api.direct` answers common questions straight from SQL; anything LLM-written must pass `Guard.grounded` (every number and player name must exist in the data given) or it is replaced by the refusal sentence |
| G2 summaries | highlights computed in SQL; the LLM may only reword, and `Guard.sameFacts` rejects any line whose numbers or names changed |
| Simulator leader lock | atomic acquire-or-renew in Lua (only the owner can renew), release on shutdown, plus fencing: a leader never bowls within 2 s of the last ball |
| Redis outage | publish failure falls back to local delivery; lagging clients resync from the DB on the next ball |
| Slow or dead sockets | bounded send buffer (dropped, never blocks others), 25 s ping |

## Realtime check (50 clients, reconnect chaos)
```
java loadtest/LoadTest.java ws://localhost:8080 50 60      # or your live URL: wss://your-app.onrender.com
```
Prints fan-out spread, latency, gaps and PASS/FAIL (PASS = zero gaps for every client, including ones that drop and reconnect, and every ball reaching all steady clients within 1 s). Multi-instance: `docker compose up --build`, then run it against http://localhost:8080 (ws://localhost:8080).

## Known limits
Single demo match; "Ask the match" sees the last two innings; wicket alerts work while the browser or installed PWA is running (no server-side Web Push); tokens do not expire and login is not rate limited; without a Gemini key, commentary uses deterministic templates, moderation uses the local rules, and unsupported Ask questions return a safe refusal. The load-test program is included, but its PASS result must be recorded from an actual run in the target deployment environment.


## Phase 4 hardening included in this build
- The prediction API exposes `GET /api/matches/demo/predictions/mine?innings=N&over=N` so the UI can restore the signed-in fan's prediction and prevent accidental resubmission.
- The backend accepts only the exact next unopened over. The same database match-row lock is shared by ball insertion and prediction insertion, so a concurrent first delivery cannot race a prediction into a locked over. The unique key remains the final duplicate-submission guard.
- The prediction form disables itself after a successful submission and reloads the server-side prediction after a conflict (for example, when another browser tab already submitted).
- The simulator's displayed ball slot advances only on legal deliveries; wides and no-balls add runs but do not advance the legal-ball position.
- Ask the Match returns a fixed refusal when Gemini is unavailable. AI-generated answers are rejected if numbers or detected player names are not present in the SQL facts.
