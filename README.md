# Restaurant Service System

An Angular and Spring Boot application for managing restaurant tables, reservations, menu items, users and billing. The application stores business data in PostgreSQL and can run as a Docker Compose stack with an Nginx frontend and API proxy.

[![Production Readiness CI](https://img.shields.io/github/actions/workflow/status/amer-alkojjeh/restaurant-service-system/production-readiness-ci.yml?branch=master&label=production-readiness-ci&logo=github)](https://github.com/amer-alkojjeh/restaurant-service-system/actions/workflows/production-readiness-ci.yml)
[![Backend Azure Deployment](https://img.shields.io/github/actions/workflow/status/amer-alkojjeh/restaurant-service-system/master_restaurant-backend.yml?branch=master&label=backend-deployment&logo=github)](https://github.com/amer-alkojjeh/restaurant-service-system/actions/workflows/master_restaurant-backend.yml)
[![Frontend Azure Deployment](https://img.shields.io/github/actions/workflow/status/amer-alkojjeh/restaurant-service-system/azure-static-web-apps-jolly-coast-0df939010.yml?branch=master&label=frontend-deployment&logo=github)](https://github.com/amer-alkojjeh/restaurant-service-system/actions/workflows/azure-static-web-apps-jolly-coast-0df939010.yml)

The CI badge reports builds and tests on `master`. The Azure badges report separate deployment workflows, which require manual execution. A deployment failure is not necessarily a compilation or test failure.

## Functionality

- **Tables and reservations:** interactive floor layout, multi-table bookings, reservation-conflict checks and protection against deactivating reserved tables.
- **Users and access control:** administrator and waiter permissions, JWT authentication and rejection of tokens belonging to blocked users.
- **Menu and billing:** dish management, checkout with idempotency keys, stored invoices and PDF invoice output.
- **Persistence:** PostgreSQL storage with Flyway-managed schema migrations.

## Architecture

The local and disposable CI environment runs three services:

```text
Browser
   |
   v
Nginx (Angular assets and /api/v1 proxy)
   |
   v
Spring Boot REST API (authentication and business logic)
   |
   v
PostgreSQL (schema managed with Flyway)
```

Nginx serves the Angular build and forwards API requests to Spring Boot. The backend and database communicate on the Compose network. Backend and PostgreSQL host ports are bound to loopback in the checked-in Compose configuration.

The Azure deployment workflows are separate from this Compose setup. In particular, Azure Static Web Apps does not automatically provide the same Nginx API proxy; the deployed frontend-to-backend routing requires its own configuration and acceptance tests.

## Technology

| Component | Stack |
| --- | --- |
| Frontend | Angular 19, TypeScript, Bootstrap |
| Backend | Java 21, Spring Boot 3.4.5, Spring Security, Spring Data JPA |
| Database | PostgreSQL 15.2, Flyway 10.10.0 |
| Runtime | Docker Compose, Nginx |
| Verification | Maven/JUnit, Python 3.12/pytest, Selenium/Chrome, GitHub Actions |

## Run locally

Install Docker with Compose support, then create a local environment file from the supplied template:

```bash
cp .env.example .env
```

Replace the placeholder database password and JWT secret in `.env` before starting the services. Use new local credentials; never reuse production secrets or commit `.env`.

```bash
docker compose --env-file .env up --build -d
```

By default, the frontend is available at `http://localhost:4200` and the backend is also bound to `127.0.0.1:8080`. The frontend uses the same-origin Nginx route for `/api/v1` requests.

Stop the stack with:

```bash
docker compose --env-file .env down
```

This leaves the named PostgreSQL volume intact. Removing the volume destroys the local database contents.

## Testing and verification

The [production-readiness workflow](.github/workflows/production-readiness-ci.yml) checks backend tests, frontend verification, PostgreSQL migrations and a disposable full-stack Compose run with API, browser and recovery checks.

An additional isolated test framework covers API and Selenium browser cases, disposable environment ownership and PostgreSQL persistence/restore. Gate 7 verified three independent Ubuntu suite runs; Gate 8 checked individual case selection, reversed-order execution and temporary test extensions. The original CI smoke scripts remain in place alongside the new framework.

**Recorded evidence (12 December 2026):** the [post-merge production-readiness run on `master`](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48924806766) passed. The [Gate 8 pull-request run](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48922913301) also passed. These runs verify the tested revisions and environments; they do not establish that an Azure staging or production deployment is operational.

Test environments use isolated databases and generated credentials. Do not direct disposable recovery tests at a developer, staging or production database.

## Release status

PR [#2](https://github.com/amer-alkojjeh/restaurant-service-system/pull/2) was merged into `master` on 12 December 2026. **That merge did not deploy the application to Azure.** Both Azure deployment workflows are manual-only.

Remaining release work includes:

- Native Windows Docker Desktop full-suite verification and a visible Chrome debugging session (WP-07).
- Owner-approved decision on retiring the original CI smoke and completing the testing-framework cutover (WP-08).
- Credential rotation and remediation of previously exposed configuration history.
- Verification of Azure application identity, deployment credentials, frontend API routing and an independently provisioned staging environment.
- Completion of the production release checklist and explicit deployment approval.

The most recent Azure deployment attempts reviewed (6 December 2026) failed during Azure authentication/deployment, not the preceding backend or frontend builds.

## Documentation

- [Developer test workflow and Windows acceptance](docs/architecture/test-framework-developer-verification.md)
- [Testing-framework parity and cutover ledger](docs/architecture/test-framework-cutover-ledger.md)
- [Staging acceptance requirements](docs/staging-acceptance.md)
- [Production release checklist](docs/production-release.md)
