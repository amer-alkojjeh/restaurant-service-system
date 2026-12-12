<h1 align="center">Service Operations Management System</h1>

<p align="center">
  <a href="https://github.com/amer-alkojjeh/restaurant-service-system/actions/workflows/production-readiness-ci.yml?query=branch%3Adeployment%2Fproduction-readiness"><img alt="Development CI" src="https://img.shields.io/github/actions/workflow/status/amer-alkojjeh/restaurant-service-system/production-readiness-ci.yml?branch=deployment%2Fproduction-readiness&label=Development%20CI&labelColor=24292F&logo=githubactions&logoColor=FFFFFF&style=flat-square"></a>
</p>

<p align="center">
  <a href="#core-functionality">Functionality</a> ·
  <a href="#system-architecture">Architecture</a> ·
  <a href="#getting-started">Getting started</a> ·
  <a href="#documentation">Documentation</a>
</p>


## Technology stack

| Area | Technologies |
| --- | --- |
| Backend | <img alt="Java 21" src="https://img.shields.io/badge/Java%2021-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=openjdk&logoColor=FFFFFF"> <img alt="Spring Boot 3.4.5" src="https://img.shields.io/badge/Spring%20Boot%203.4.5-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=springboot&logoColor=6DB33F"> <img alt="Spring Security" src="https://img.shields.io/badge/Spring%20Security-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=springsecurity&logoColor=6DB33F"> <img alt="Spring Data JPA" src="https://img.shields.io/badge/Spring%20Data%20JPA-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=spring&logoColor=6DB33F"> <img alt="Hibernate" src="https://img.shields.io/badge/Hibernate-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=hibernate&logoColor=BCAE79"> <img alt="Apache Maven" src="https://img.shields.io/badge/Apache%20Maven-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=apachemaven&logoColor=C71A36"> |
| Frontend | <img alt="Angular 19" src="https://img.shields.io/badge/Angular%2019-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=angular&logoColor=DD0031"> <img alt="TypeScript 5.4" src="https://img.shields.io/badge/TypeScript%205.4-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=typescript&logoColor=3178C6"> <img alt="HTML5" src="https://img.shields.io/badge/HTML5-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=html5&logoColor=E34F26"> <img alt="Bootstrap 5.3" src="https://img.shields.io/badge/Bootstrap%205.3-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=bootstrap&logoColor=7952B3"> <img alt="GoJS 3" src="https://img.shields.io/badge/GoJS%203-24292F?style=flat-square&labelColor=24292F&color=24292F"> |
| Data | <img alt="PostgreSQL 15.2" src="https://img.shields.io/badge/PostgreSQL%2015.2-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=postgresql&logoColor=4169E1"> <img alt="Flyway 10.10.0" src="https://img.shields.io/badge/Flyway%2010.10.0-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=flyway&logoColor=F15A5B"> |
| Infrastructure | <img alt="Docker" src="https://img.shields.io/badge/Docker-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=docker&logoColor=2496ED"> <img alt="Nginx" src="https://img.shields.io/badge/Nginx-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=nginx&logoColor=28B75D"> <img alt="GitHub Actions" src="https://img.shields.io/badge/GitHub%20Actions-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=githubactions&logoColor=2088FF"> |
| Testing | <img alt="JUnit" src="https://img.shields.io/badge/JUnit-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=junit5&logoColor=25A162"> <img alt="pytest" src="https://img.shields.io/badge/pytest-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=pytest&logoColor=0A9EDC"> <img alt="Selenium" src="https://img.shields.io/badge/Selenium-24292F?style=flat-square&labelColor=24292F&color=24292F&logo=selenium&logoColor=43B02A"> |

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
