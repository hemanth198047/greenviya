# Deployment
`docker compose up --build` runs database, API and web. For production add: HTTPS in front (then
`SECURE_COOKIES=true`), managed PostgreSQL with backups and restore drills, secrets manager, log shipping and
uptime monitoring. Docker images have not been built or verified yet.

## First administrator
Register an account, copy the Account ID from Settings, set `ADMIN_USER_IDS` to it and restart. Without an
administrator, no business can be approved.
