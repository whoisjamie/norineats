# Norin Eats

Telegram-native food delivery prototype for nearby villages. Customers order through a Mini App, and operators use a separate dashboard to manage dispatch.

## Components

- `backend/` contains the Kotlin and Ktor API, Telegram webhook, and PostgreSQL migrations.
- `apps/miniapp/` contains the React customer app.
- `apps/admin/` contains the React dispatch dashboard.
- `infra/` contains the local Docker Compose stack.

## Run locally

Use Node.js, npm, and Docker Compose. Copy `.env.example` to `.env` and configure local credentials. From the repository root:

```sh
npm ci
docker compose -f infra/docker-compose.yml up --build postgres backend
```

Start the frontends in separate terminals with `npm run dev:miniapp` and `npm run dev:admin`. Run `npm run build` to build both frontends. Use a dedicated development bot and database for Telegram testing.
