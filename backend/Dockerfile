# Build the executable Spring Boot application.
FROM maven:3.9.5-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml .
# Maven Central can throttle concurrent disposable CI builds (HTTP 429).
# Force updates so a failed negative lookup is not reused, and retry with
# bounded backoff. Permanent POM/build errors still fail after four attempts.
RUN set -eu; \
    attempt=1; \
    while [ "$attempt" -le 4 ]; do \
      if mvn --batch-mode --no-transfer-progress -U dependency:go-offline; then \
        exit 0; \
      else \
        status=$?; \
      fi; \
      if [ "$attempt" -eq 4 ]; then exit "$status"; fi; \
      delay=$((attempt * 15)); \
      echo "Maven dependency prefetch failed; retrying in ${delay}s (attempt ${attempt}/4)"; \
      sleep "$delay"; \
      attempt=$((attempt + 1)); \
    done; \
    exit 1

COPY src ./src
RUN mvn --batch-mode --no-transfer-progress clean package -DskipTests

# Run the application as an unprivileged user.
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build --chown=10001:10001 /workspace/target/backend-0.0.1-SNAPSHOT.jar /app/backend.jar

USER 10001:10001

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/backend.jar"]
