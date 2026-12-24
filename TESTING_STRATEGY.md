# Testing strategy
By owner instruction, formal testing starts after coding is complete. No feature is marked Tested or Verified.

A small automated starter set exists and runs in CI:
- `cd backend && mvn verify`: care engine, plant health triage, site area, image cleaning, password rules, and HTTP
  checks (garden privacy, replayed offline records, 18+ confirmation). The HTTP checks need `TEST_DB_URL`.
- `cd web && npm test`: garden planning helpers and translation completeness.

Still to do in formal testing: authorization tests for every domain, Testcontainers, browser journeys from section 51
of the brief, device testing, accessibility and performance checks, AI output evaluation, payment sandbox tests.
