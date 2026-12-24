# Architecture

    web (React PWA) ─┐
    mobile (Expo)  ──┼─ REST /api/v1 ── Spring Boot modular monolith ── PostgreSQL
                                         └─ provider interfaces ── weather, AI

- One package per domain. SQL is explicit through `JdbcClient`; no ORM.
- Stateless access tokens (15 min) and rotating refresh tokens stored as hashes.
- Web keeps the refresh token in an HttpOnly, SameSite=Strict cookie, so web and API must be same-site.
- Background jobs use Spring scheduling. They assume one application instance; add a lock before scaling out.
- The auth rate limit is in memory, per instance.
- PostGIS and pgvector arrive with the modules that need them (discovery/restoration, retrieval).
- Redis is not used.
