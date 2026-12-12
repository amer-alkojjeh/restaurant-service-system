# Local development setup

## Prerequisites

- Docker Engine or Docker Desktop with Docker Compose v2.
- Free host ports 4200, 8080 and 5432, unless changed in `.env`.
- For development without Docker: Java 21 and Maven for the backend; Node.js compatible with Angular 19 for the frontend.

Use the repository-root [Compose definition](../../docker-compose.yml) for the documented full-stack setup.

## Configure

From the repository root:

```bash
cp .env.example .env
```

Replace `POSTGRES_PASSWORD` and `JWT_SECRET` with new local values. The JWT secret must contain at least 32 cryptographically random bytes. Do not commit `.env` or reuse staging/production secrets.

The template defines:

| Variable | Purpose |
| --- | --- |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | PostgreSQL database and login |
| `JDBC_URL` | Backend database URL; the Compose hostname is `postgres` |
| `JWT_SECRET` | JWT signing secret |
| `SPRING_PROFILES_ACTIVE` | Spring profile; defaults to `prod` |
| `CORS_ALLOWED_ORIGINS` | Explicit browser origins for a separate frontend dev server |
| `CLIENT_PORT`, `SERVER_PORT`, `POSTGRES_PORT` | Published host ports |

## Run the Compose stack

```bash
docker compose --env-file .env up --build -d
docker compose --env-file .env ps
```

Open `http://localhost:4200`. Nginx serves Angular and proxies `/api/` requests to Spring Boot.

```bash
docker compose --env-file .env logs --tail=100 backend
docker compose --env-file .env down
```

`down` retains the named PostgreSQL volume. Removing the volume deletes local application data.

The backend listens on `127.0.0.1:8080` and PostgreSQL on `127.0.0.1:5432` by default. The frontend's Compose port mapping is not restricted to loopback; do not expose a development or sample-data environment to an untrusted network.

## First-run accounts and sample data

The default `prod` profile runs Flyway migrations but **does not seed an administrator account**. An empty database therefore cannot be used to log in until an authorized first administrator is provisioned.

The `generateData` profile contains fixed sample users, dishes, tables and reservations. It is suitable only for an isolated, disposable development database. It must not be used for a shared, public, staging or production deployment. See [sample-user generator](../../backend/src/main/java/com/spring/restaurant/backend/datagenerator/ApplicationUserDataGenerator.java).

Do not change a real environment's profile merely to obtain a sample login. The production-safe administrator bootstrap process needs separate verification before operational deployment.

## Develop the frontend and backend independently

- [Frontend commands](../../frontend/README.md) — Angular development server, build and tests.
- [Backend commands](../../backend/Readme.md) — Maven and required application variables.

The checked-in Angular development environment calls `http://localhost:8080/api/v1`. Unlike the production Angular build, it does not use the Compose Nginx proxy. When running `ng serve` separately, set `CORS_ALLOWED_ORIGINS=http://localhost:4200` for the backend.

## Testing

Do not run destructive integration or recovery procedures against the ordinary Compose database. The separate testing controller creates and checks its own disposable project and database.

- [Developer verification](../architecture/test-framework-developer-verification.md)
- [Disposable test environment](../../infra/testing/README.md)
- [Production release requirements](../production-release.md)
