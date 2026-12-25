# Deployment
`docker compose up --build` runs database, API and web. For production add: HTTPS in front (then
`SECURE_COOKIES=true`), managed PostgreSQL with backups and restore drills, secrets manager, log shipping and
uptime monitoring. Docker images have not been built or verified yet.

## First administrator
Register an account, copy the Account ID from Settings, set `ADMIN_USER_IDS` to it and restart. Without an
administrator, no business can be approved.

## Optional settings added in 0.16.0
All are off when unset.

| Variable | Effect |
|---|---|
| `FILE_ENCRYPTION_KEY` | 32 bytes in base64 (`openssl rand -base64 32`). New files are encrypted. Losing the key loses them. |
| `S3_BUCKET`, `S3_REGION`, `S3_ENDPOINT` | Store files in S3; credentials from `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY`. Existing local files are not moved. |
| `CLAMAV_HOST`, `CLAMAV_PORT` | Scan uploads with a clamd server. Uploads are refused while it is unreachable. |
| `AI_FALLBACK_PROVIDER`, `_BASE_URL`, `_API_KEY`, `_MODEL` | Used when the first AI service fails. |
| `AI_INPUT_COST_PER_MTOK`, `AI_OUTPUT_COST_PER_MTOK` | Prices for the cost estimate. |
| `PLANTNET_API_KEY`, `INATURALIST_ENABLED`, `EBIRD_API_KEY` | Outside data services. Check each one's terms first. |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` | JSON logs. |

These must be passed to the `api` service (they are read from `.env` through `env_file`).

## Optional settings added in 0.17.0 to 0.20.0
| Variable | Effect |
|---|---|
| `MFA_KEY` | Encrypts two-step secrets. Without it the key comes from `JWT_SECRET`. Set it before people enrol. |
| `ADMIN_MFA_REQUIRED=true` | Administrator screens need two-step sign-in. |
| `AI_MODEL_<TASK>` | Another model for one task, for example `AI_MODEL_AGENT_SOIL`. |
| `PLAN_PRICE_<PLAN>_MINOR` | Price in paise for `FAMILY`, `PROFESSIONAL`, `COMMUNITY`, `ENTERPRISE`. |
| `AI_EMBEDDING_MODEL`, `_BASE_URL`, `_API_KEY` | Search by meaning. Needs pgvector. |
| `GOOGLE_PLAY_PACKAGE`, `_SERVICE_EMAIL`, `_PRIVATE_KEY` | Verify Play subscriptions. |
| `APPLE_BUNDLE_ID`, `APPLE_ISSUER_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY` | Verify App Store transactions. |
| `STORE_PRODUCT_<PLAN>` | Store product id that grants a plan. |
| `REQUIRE_VERIFIED_EMAIL` | `true` blocks posting, selling and publishing until the email is verified. |
| `SENSOR_KEEP_DAYS` | Days of sensor readings kept. Default 400; `0` keeps all. |

PostGIS and pgvector are optional. The application enables them if its database user may; otherwise have an
administrator run `create extension postgis; create extension vector;` and restart.

## Backups
`scripts/backup.sh <dir>` then `scripts/restore-check.sh <dump>`. Run both on a schedule and copy the results elsewhere.

## HTTPS and monitoring
`deploy/docker-compose.prod.yml` adds Caddy. `deploy/monitor.sh` is for cron on a second machine.
