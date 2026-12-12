<h1 align="center">Service Operations Management System</h1>

<p align="center">
  <a href="https://github.com/amer-alkojjeh/restaurant-service-system/actions/workflows/production-readiness-ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/amer-alkojjeh/restaurant-service-system/production-readiness-ci.yml?branch=master&label=CI&logo=github"></a>
</p>

<p align="center">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-red?style=plastic&logo=openjdk&logoColor=white">
  <img alt="Spring Boot 3.4.5" src="https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?style=plastic&logo=springboot&logoColor=white">
  <img alt="Angular 19" src="https://img.shields.io/badge/Angular-19-DD0031?style=plastic&logo=angular&logoColor=white">
  <img alt="PostgreSQL 15.2" src="https://img.shields.io/badge/PostgreSQL-15.2-4169E1?style=plastic&logo=postgresql&logoColor=white">
  <img alt="Docker Compose" src="https://img.shields.io/badge/Docker-Compose-2496ED?style=plastic&logo=docker&logoColor=white">
</p>

<p align="center">
  <a href="#core-functionality">Functionality</a> ·
  <a href="#system-architecture">Architecture</a> ·
  <a href="#getting-started">Getting started</a> ·
  <a href="#documentation">Documentation</a>
</p>

## Core functionality

| Reservations | Floor plan | Billing |
| :---: | :---: | :---: |
| Create, edit and filter reservations. Validate table availability and overlapping bookings. | Manage table layouts, seating capacity and table assignments. | Record orders, issue invoices, retrieve PDFs and handle repeated checkout requests safely. |

Additional functions: menu administration, user and role management, account blocking and staff announcements.

## Technology stack

| Area | Technologies |
| --- | --- |
| Backend | <img alt="Spring Security" src="https://img.shields.io/badge/Spring%20Security-6DB33F?style=plastic&logo=springsecurity&logoColor=white"> <img alt="Spring Data JPA" src="https://img.shields.io/badge/Spring%20Data%20JPA-6DB33F?style=plastic&logo=spring&logoColor=white"> <img alt="Hibernate ORM" src="https://img.shields.io/badge/Hibernate-ORM-59666C?style=plastic&logo=hibernate&logoColor=white"> |
| Frontend | <img alt="TypeScript 5.4" src="https://img.shields.io/badge/TypeScript-5.4-3178C6?style=plastic&logo=typescript&logoColor=white"> <img alt="HTML5" src="https://img.shields.io/badge/HTML-5-E34F26?style=plastic&logo=html5&logoColor=white"> <img alt="Bootstrap 5" src="https://img.shields.io/badge/Bootstrap-5-7952B3?style=plastic&logo=bootstrap&logoColor=white"> |
| Data | <img alt="Flyway 10.10.0" src="https://img.shields.io/badge/Flyway-10.10.0-CC0200?style=plastic&logo=flyway&logoColor=white"> |
| Infrastructure and tests | <img alt="Nginx" src="https://img.shields.io/badge/Nginx-009639?style=plastic&logo=nginx&logoColor=white"> <img alt="GitHub Actions" src="https://img.shields.io/badge/GitHub-Actions-2088FF?style=plastic&logo=githubactions&logoColor=white"> <img alt="JUnit" src="https://img.shields.io/badge/JUnit-25A162?style=plastic&logo=junit5&logoColor=white"> <img alt="pytest" src="https://img.shields.io/badge/pytest-0A9EDC?style=plastic&logo=pytest&logoColor=white"> <img alt="Selenium" src="https://img.shields.io/badge/Selenium-43B02A?style=plastic&logo=selenium&logoColor=white"> |

## System architecture

<picture>
  <img src="docs/assets/restaurant-service-architecture.png" width="700" alt="Restaurant Service System runtime architecture">
</picture>

## Getting started

Install Docker with Compose support. From the repository root:

```bash
cp .env.example .env
# Set a new database password and JWT secret in .env.
docker compose --env-file .env up --build -d
```

Open <http://localhost:4200>. Stop the services with `docker compose --env-file .env down`; the PostgreSQL volume is retained.

The `prod` profile does not seed an initial administrator account. See [local setup](docs/development/local-setup.md) for provisioning requirements and safe development profiles.

## Testing

GitHub Actions runs backend, frontend and disposable integration checks. External API and browser tests use pytest and Selenium. See [developer verification](docs/architecture/test-framework-developer-verification.md) and [GitHub Actions](https://github.com/amer-alkojjeh/restaurant-service-system/actions).

CI results do not establish acceptance of an independently deployed staging or production environment.

## Documentation

| Engineering | Operations |
| --- | --- |
| [Documentation index](docs/README.md) | [Local setup](docs/development/local-setup.md) |
| [Application architecture](docs/architecture/application-overview.md) | [Reservation-to-invoice workflow](docs/usage/reservation-to-invoice.md) |
| [Testing and verification](docs/architecture/test-framework-developer-verification.md) | [Release requirements](docs/production-release.md) |
