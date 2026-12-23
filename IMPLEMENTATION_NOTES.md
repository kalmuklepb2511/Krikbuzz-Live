# KRiKBUZZ LIVE — implementation and verification notes

This archive retains the supplied project structure and adds the following hardening changes.

## Changes made in this update

- Prediction form now retrieves the signed-in user's prediction for the exact next over, restores the selected result, disables repeat submission, and refreshes after a 409 conflict.
- Added authenticated `GET /api/matches/{id}/predictions/mine?innings=N&over=N`.
- Prediction insertion and ball insertion use the same match-row database lock. The database method independently checks that the requested innings/over is the exact next unopened over; the unique constraint remains the duplicate guard.
- Tightened `Sim.canPredict` to accept only the exact next open over.
- Fixed cricket delivery display: the displayed ball slot advances on legal balls only; wides and no-balls count toward runs but do not advance the legal-ball slot.
- Expanded AI grounding checks to detect both initial-plus-surname and ordinary two-part names, and extended unit tests for invented names.
- Ask the Match now returns the fixed safe refusal if Gemini is unavailable, rather than returning HTTP 503 or attempting to guess.
- Updated contract tests for prediction retrieval and safe Ask fallback.
- Removed the insecure default Docker admin password. Docker Compose now requires `ADMIN_PASSWORD`; `.env.example` is included and `.env` is ignored by Git.
- Updated README/API documentation and load-test instructions.

## Requirement coverage retained from the supplied archive

- M1: signup/login, BCrypt, bearer tokens, FAN/ADMIN separation, admin-only simulation.
- M2: persisted sequenced deliveries, scoreboard totals, legal-ball overs and run rate.
- M3: WebSocket delivery, sequence replay/resync and multi-instance event fan-out through Redis.
- M4: one prediction per fan/innings/over, exact-next-over locking, 10/3/0 scoring, persistent leaderboard.
- M5: persistent fan chat, shared Redis rate limiting when configured, moderation with conservative local fallback.
- M6: asynchronous ball commentary, SQL-grounded Ask with refusal and validation.
- M7: responsive React client, loading/error/empty states, keyboard/screen-reader support.
- G1: Redis pub/sub, shared rate limiting and simulator leader coordination.
- G2: three SQL-derived innings highlights with guarded AI rewording.
- Bonus: PWA/offline score cache, browser-based wicket notifications and voice Ask where supported by the browser.

## Verification status

The source and tests were updated, but this build environment did not have Maven installed and could not complete `npm ci` before timeout (the package registry was unavailable). Therefore, no claim is made that Maven tests, frontend tests/build, Docker startup, or the 50-client load test passed in this environment. Run the commands in `README.md` on the target machine before submission. The Dockerfile builds the React source during the image build, so the Docker deployment will package the updated frontend. For local `mvn spring-boot:run`, run `npm run build` first or use the Vite dev server.
