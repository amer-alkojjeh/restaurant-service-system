# Restaurant Service System

[![CI](https://img.shields.io/github/actions/workflow/status/amer-alkojjeh/restaurant-service-system/production-readiness-ci.yml?branch=master&label=CI&logo=github)](https://github.com/amer-alkojjeh/restaurant-service-system/actions/workflows/production-readiness-ci.yml)

## Features

- **Reservations and seating:** Create, filter, edit and finish reservations; assign tables from an interactive floor plan; detect overlapping bookings and suggest available seating.
- **Table management:** Manage table capacity, coordinates and availability, with safeguards for reservations affected by deactivation.
- **Menu and billing:** Manage dishes, record purchases, issue invoices and retrieve PDF invoices. Checkout supports idempotent retries when the client supplies an `Idempotency-Key`.
- **Staff administration:** Administrator and waiter roles, JWT-based authentication, user management and account blocking.
- **Announcements:** Publish staff announcements and view existing messages.

## Technology stack

The badges below describe technologies used in the repository. CI status is reported separately above.

<table>
  <tr>
    <th align="left">Backend</th>
    <td>
      <img src="https://img.shields.io/badge/Java-21-red?style=plastic&logo=openjdk&logoColor=white" alt="Java 21" />
      <img src="https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?style=plastic&logo=springboot&logoColor=white" alt="Spring Boot 3.4.5" />
      <img src="https://img.shields.io/badge/Spring%20Security-6DB33F?style=plastic&logo=springsecurity&logoColor=white" alt="Spring Security" />
      <img src="https://img.shields.io/badge/Spring%20Data%20JPA-6DB33F?style=plastic&logo=spring&logoColor=white" alt="Spring Data JPA" />
      <img src="https://img.shields.io/badge/Hibernate-ORM-59666C?style=plastic&logo=hibernate&logoColor=white" alt="Hibernate" />
    </td>
  </tr>
  <tr>
    <th align="left">Frontend</th>
    <td>
      <img src="https://img.shields.io/badge/Angular-19-DD0031?style=plastic&logo=angular&logoColor=white" alt="Angular 19" />
      <img src="https://img.shields.io/badge/TypeScript-5.4-3178C6?style=plastic&logo=typescript&logoColor=white" alt="TypeScript 5.4" />
      <img src="https://img.shields.io/badge/HTML-5-E34F26?style=plastic&logo=html5&logoColor=white" alt="HTML5" />
      <img src="https://img.shields.io/badge/Bootstrap-5-7952B3?style=plastic&logo=bootstrap&logoColor=white" alt="Bootstrap 5" />
    </td>
  </tr>
  <tr>
    <th align="left">Database</th>
    <td>
      <img src="https://img.shields.io/badge/PostgreSQL-15.2-4169E1?style=plastic&logo=postgresql&logoColor=white" alt="PostgreSQL 15.2" />
      <img src="https://img.shields.io/badge/Flyway-10.10.0-CC0200?style=plastic&logo=flyway&logoColor=white" alt="Flyway 10.10.0" />
    </td>
  </tr>
  <tr>
    <th align="left">Infrastructure &amp; testing</th>
    <td>
      <img src="https://img.shields.io/badge/Docker-Compose-2496ED?style=plastic&logo=docker&logoColor=white" alt="Docker Compose" />
      <img src="https://img.shields.io/badge/Nginx-009639?style=plastic&logo=nginx&logoColor=white" alt="Nginx" />
      <img src="https://img.shields.io/badge/GitHub-Actions-2088FF?style=plastic&logo=githubactions&logoColor=white" alt="GitHub Actions" />
      <img src="https://img.shields.io/badge/JUnit-25A162?style=plastic&logo=junit5&logoColor=white" alt="JUnit" />
      <img src="https://img.shields.io/badge/pytest-0A9EDC?style=plastic&logo=pytest&logoColor=white" alt="pytest" />
      <img src="https://img.shields.io/badge/Selenium-43B02A?style=plastic&logo=selenium&logoColor=white" alt="Selenium" />
      <img src="https://img.shields.io/badge/Azure-deployment-0078D4?style=plastic&logo=microsoftazure&logoColor=white" alt="Azure deployment configuration" />
    </td>
  </tr>
</table>

## Architecture

The local Docker Compose deployment consists of three services:

```text
Browser
   |
   v
Nginx — Angular frontend and /api/ proxy
   |
   v
Spring Boot REST API — /api/v1
   |
   v
PostgreSQL — Flyway-managed schema
```

The backend handles authentication, authorization, reservation and table rules, menu management, billing and persistence. The Angular frontend communicates through REST APIs. See [application architecture](docs/architecture/application-overview.md) for module boundaries and the distinction between local Compose routing and Azure deployment.

## Getting started

Install Docker with Compose support. From the repository root:

```bash
cp .env.example .env
# Replace the database password and JWT secret in .env.
docker compose --env-file .env up --build -d
```

Open [http://localhost:4200](http://localhost:4200). Stop the application with `docker compose --env-file .env down`; the PostgreSQL volume is retained.

The default `prod` profile does **not** create user accounts. For first-run account provisioning, local demo data and development requirements, see [local setup](docs/development/local-setup.md). Do not use the sample-data profile in a public deployment.

## Testing

[GitHub Actions](https://github.com/amer-alkojjeh/restaurant-service-system/actions) runs backend, frontend, database migration and disposable full-stack checks. Separate pytest and Selenium suites cover external API and browser behavior, including isolated database recovery tests. Details: [testing and developer verification](docs/README.md#testing).

Automated checks do not constitute acceptance of an independently deployed staging or production environment.

## Documentation

[Documentation index](docs/README.md) · [Local setup](docs/development/local-setup.md) · [Application architecture](docs/architecture/application-overview.md) · [Reservation-to-invoice workflow](docs/usage/reservation-to-invoice.md) · [Release requirements](docs/production-release.md)
