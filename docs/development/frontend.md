# Frontend development

The Angular frontend contains the restaurant floor plan, reservation workflow, menu, billing, staff administration and announcements.

## Prerequisites

Use Node.js 20 and npm for the documented container build. The checked-in frontend [Dockerfile](../../frontend/Dockerfile) uses `node:20-alpine` to build the production bundle.

## Install and run

From `frontend/`:

```bash
npm ci
npm start
```

The development server runs at `http://localhost:4200`.

The development environment calls `http://localhost:8080/api/v1` directly. Run the backend on port 8080 and allow `http://localhost:4200` in its `CORS_ALLOWED_ORIGINS` setting. The development server does not use the production Nginx API proxy.

## Build and tests

```bash
npm run build -- --configuration production
npm test
```

The production build uses `/api/v1` as its API base path. The provided [Nginx configuration](../../frontend/nginx.conf) serves Angular assets and proxies API requests to the backend in Docker Compose.

For full-stack startup, use [local setup](local-setup.md). Browser acceptance and repeatable external tests are documented in the [developer verification guide](../architecture/test-framework-developer-verification.md).
