# Application architecture

## Runtime structure

The local Docker Compose deployment has three services:

```text
Browser
  |
  v
Nginx / Angular
  |  /api/* proxy
  v
Spring Boot REST endpoints
  |
  +-- authentication and authorization
  +-- application services
  +-- JPA repositories
  |
  v
PostgreSQL
  +-- Flyway migrations
```

- **Frontend:** Angular routes and components for reservations, floor layout, dishes, users, announcements and billing. HTTP services call the backend REST API.
- **Reverse proxy:** Nginx serves the compiled Angular application, handles SPA route fallback and forwards `/api/` to the backend within the Compose network.
- **Backend:** Spring Boot endpoints validate requests and delegate business rules to service implementations. JPA repositories persist the application's entities.
- **Database:** PostgreSQL stores users, reservations, tables, layouts, dishes, purchases, bills and messages. Flyway manages the schema; Hibernate validates it.

Source: [Angular routes](../../frontend/src/app/app.routes.ts), [Nginx configuration](../../frontend/nginx.conf), [backend endpoints](../../backend/src/main/java/com/spring/restaurant/backend/endpoint), [services](../../backend/src/main/java/com/spring/restaurant/backend/service), [entities](../../backend/src/main/java/com/spring/restaurant/backend/entity) and [Compose definition](../../docker-compose.yml).

## Application modules

| Module | Responsibility | Main REST path |
| --- | --- | --- |
| Authentication | Authenticate staff and issue JWTs; reject blocked accounts | `/api/v1/authentication` |
| Reservations | Create, retrieve, filter, update and delete reservations; validate table assignments | `/api/v1/reservations` |
| Tables and floor layout | Maintain tables, coordinates and seating information; check deactivation conflicts | `/api/v1/tables`, `/api/v1/layout` |
| Menu | Read dishes and maintain the menu through administrator operations | `/api/v1/dishes` |
| Billing | Record purchases, allocate invoice numbers and retrieve invoices | `/api/v1/bills` |
| Users | Manage staff accounts and blocked status | `/api/v1/users` |
| Announcements | Read staff messages; restrict message creation to administrators | `/api/v1/messages` |

Role boundaries vary by endpoint and operation; the detailed contracts are in [reservation authorization](../reservation-authorization.md), [floor-plan authorization](../floorplan-authorization.md) and [billing/announcement authorization](../billing-announcement-authorization.md).

## Reservation and checkout boundaries

A reservation stores its time interval, guest details and associated tables. Reservation logic validates overlapping use and seat capacity. Deactivating a table can conflict with future multi-table reservations; the backend performs the final check.

Checkout is a separate billing operation, not an automatic consequence of finishing a reservation. The billing interface selects dishes and sends them to `POST /api/v1/bills`. The backend allocates invoice numbers and persists purchases. A stable `Idempotency-Key` prevents duplicate checkouts on retries with the same actor and request details. See [checkout retry integrity](../checkout-idempotency.md) and [staff workflow](../usage/reservation-to-invoice.md).

## Environments

The checked-in Compose stack uses same-origin Nginx routing. Its frontend is published on port 4200 by default; the backend and PostgreSQL host ports are loopback-only.

Azure Static Web Apps deploys frontend assets separately and does not provide the Compose Nginx proxy. Azure authentication, API routing, independent staging tests and release approval are separate requirements. See [staging acceptance](../staging-acceptance.md) and the [production release checklist](../production-release.md).

## Verification

Backend behavior is covered by Java tests; frontend behavior by Angular tests; external API/browser checks by pytest and Selenium; migration and recovery checks run in disposable environments. See the [documentation index](../README.md#testing) for current test commands and CI evidence.
