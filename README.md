# Greenviya

Grow Life. Restore Nature. Together.

## Run with Docker
    cp .env.example .env      # set JWT_SECRET and DB_PASSWORD
    docker compose up --build
Web: http://localhost:8081 · API docs (set API_DOCS=true): http://localhost:8080/swagger-ui.html

## Run for development
Needs Java 21, Maven, Node 22 and PostgreSQL 16.

    createdb greenviya
    cd backend && JWT_SECRET=$(openssl rand -base64 48) SECURE_COOKIES=false DB_USER=... DB_PASSWORD=... mvn spring-boot:run
    cd web && npm install && npm run dev      # http://localhost:5173

Weather is off by default. `WEATHER_PROVIDER=open-meteo` enables it (free tier is non-commercial only).

The product name is configurable with `PRODUCT_NAME` in the API. The web shell still carries the name in static files.

AI is off by default; see `AI_ARCHITECTURE.md`. Mobile: `cd mobile && npm install && npm start` (see `mobile/.env.example`).

## Documents
See `CLAUDE.md`, then `IMPLEMENTATION_STATUS.md`.
