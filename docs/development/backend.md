# Backend development

The Java 21 / Spring Boot 3.4.5 backend exposes REST endpoints for users, reservations, tables, layouts, dishes, messages and billing.

## Configuration

The backend requires a PostgreSQL database and these environment variables:

| Variable | Purpose |
| --- | --- |
| `JDBC_URL` | JDBC URL for the target PostgreSQL database |
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | Database credentials |
| `JWT_SECRET` | JWT signing secret (at least 32 random bytes) |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile |
| `CORS_ALLOWED_ORIGINS` | Allowed origins for a separately hosted browser frontend |

`application.yml` configures Flyway migrations and JPA schema validation. The `prod` profile disables API documentation and does not seed test users.

When running the backend on the host against PostgreSQL started with Docker Compose, use a host-addressable JDBC URL such as `jdbc:postgresql://localhost:5432/restaurant_db`, rather than the Compose-only hostname `postgres`.

## Run

From the repository's `backend/` directory, after configuring the environment variables:

```bash
mvn spring-boot:run
```

To build the application:

```bash
mvn clean package
```

The repository's CI workflow provides PostgreSQL and runs backend tests. For full-stack startup and isolated external testing, use [local setup](local-setup.md) and [developer verification](../architecture/test-framework-developer-verification.md).

## Sample data

The `generateData` profile seeds fixed sample accounts and restaurant records. Use it only with an isolated, disposable local database. The `prod` profile does not seed an initial administrator. See the [account generator](../../backend/src/main/java/com/spring/restaurant/backend/datagenerator/ApplicationUserDataGenerator.java).

Backend API contracts and authorization details are indexed in the [technical documentation](../README.md).
