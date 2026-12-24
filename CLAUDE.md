# Greenviya: instructions for every new session

Greenviya is a plant, garden and nature-restoration platform. "Grow Life. Restore Nature. Together."

## Read first
1. `docs/MASTER_PROMPT.md`: the full product brief (the owner's prompt, renamed from Floraviyo to Greenviya).
2. `IMPLEMENTATION_STATUS.md` and `project-status.json`: what exists and what is left.
3. `KNOWN_ISSUES.md`.

## Standing instructions from the owner (24 Dec 2026)
- Implement in batches of **at least 10 features** each.
- Finish **all coding first**. Formal testing starts only after coding is declared complete from a coding perspective.
  Do not mark anything Tested or Verified before then. Compiling and booting are still required before a push.
- Commit and **push to `main`** after each set of changes.
- Never commit secrets or tokens.

## Layout
- `backend/` Java 21, Spring Boot 4.1, JdbcClient, Flyway, PostgreSQL. One package per domain under `com.greenviya`.
- `web/` React 19, TypeScript, Vite. PWA shell.
- `mobile/` Expo (React Native) app.
- `scripts/status.py` is the source of the status files. Edit it, then run `python3 scripts/status.py`.

## Build
- Backend: `cd backend && mvn -q -DskipTests package`
- Web: `cd web && npm install && npm run build`
- Mobile: `cd mobile && npm install && npm run typecheck`
- Run: see `README.md`.

## Rules that matter
- Authorization for gardens and plants goes through `GardenAccess`. Non-members get 404.
- Schema changes are new Flyway migrations. Never edit an applied one.
- External services sit behind provider interfaces and report "not configured" when unset.
- No fake data, no dead buttons, no claims that an unverified integration works.
