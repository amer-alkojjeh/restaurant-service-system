# Engineering handoff — 2026-12-08

**Repository:** [amer-alkojjeh/restaurant-service-system](https://github.com/amer-alkojjeh/restaurant-service-system)  
**Working branch:** `deployment/production-readiness`  
**Application-code baseline at the pause:** `741efe03d689ac3ea01a03bba0e2c2e9cc8e8488`  
**Last verified CI run for that baseline:** [48089941683](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48089941683) — **success, 4/4 jobs**  
**Status:** Implementation paused for testing architecture review; documentation only is authorized here.

> This document records a tested baseline, not a production-readiness certification. New documentation commits may advance the branch HEAD beyond the application-code baseline above; verify CI against the precise commit being considered for release.

## 1. Verified working baseline

The baseline CI run completed successfully on 2026-12-08:

| Job | Verified result |
| --- | --- |
| Backend verification | PASS — Maven build, 226 tests, 0 failures/errors |
| Frontend verification | PASS — production Angular build and unit tests |
| Fresh PostgreSQL migration verification | PASS — fresh/repeat migration, legacy schema and application-start checks |
| Container and Compose verification | PASS — images, runtime routing, database persistence, API/business workflows, real Chrome browser workflows and database restore |

**Observed functional checks in the disposable full-stack run:**

- Nginx -> Spring Boot routing; anonymous authentication/authorization boundaries.
- Valid same-origin browser login with an `Origin` header; rejection of a foreign origin; incorrect-password handling.
- Administrator/waiter role restrictions; JWT invalidation when a user is blocked.
- Administrative creation of a dish and two tables; multi-table reservation and overlap rejection; safe table-deactivation conflict.
- Checkout and idempotent retry behavior, altered retry conflict, single invoice and stored PDF checks.
- Real Angular Chrome/Selenium interactions: admin login via form, user list, invoice display, modal checkout, logout + route guard, waiter navigation and permitted billing view.
- Disposable PostgreSQL persistence after recreation and restore into a **separate** test database; verify users, dish, reservation, purchases and PDF.

This coverage does not claim complete manual UI acceptance, performance testing, real staging verification or production data restoration.

## 2. Current test implementation

| Scope | Implementation | Location | Execution |
| --- | --- | --- | --- |
| Backend unit/integration | Java 21, Spring Boot testing dependencies, JUnit 5 tests (with some JUnit 4 assertions/dependency) | `backend/src/test/java`, `backend/pom.xml` | Maven, locally or CI with appropriate dependencies |
| Angular unit | TypeScript, Jasmine/Karma, ChromeHeadless | `frontend/src`, `frontend/package.json` | npm, locally or CI |
| Full-stack API/business/backup restore | Python standard library: `urllib`, `subprocess`, JSON/SQL helpers | `scripts/ci/disposable_full_stack_smoke.py` | GitHub Actions only as currently guarded |
| Real browser E2E | Python, Selenium WebDriver 4.38.0, headless Chrome | `scripts/ci/disposable_browser_smoke.py` | Invoked by the full-stack Python script in CI |
| CI orchestration | GitHub Actions, Docker Compose, Java/Maven, Node/npm, Python | `.github/workflows/production-readiness-ci.yml` | On branch pushes and configured pull requests |

The full-stack Python script currently refuses to execute unless both `GITHUB_ACTIONS=true` and `CI_DISPOSABLE_STACK=1` are set. The browser test is invoked from it, uses a headless Chrome session and has no independently supported local runner.

### Important local safety issue

The existing `docker-compose.yml` declares fixed container names and a persistent named database volume `postgres_data`. The CI job uses `docker compose ... down -v` to clean up **its disposable environment**. It is not safe to copy that cleanup command blindly into a normal developer setup: it could remove a database volume in use by local development. A separate disposable Compose project/configuration, generated test-only credentials, explicit scope verification and collision avoidance are required **before** supporting local test execution. Do not bypass the existing guard merely by setting `GITHUB_ACTIONS=true` locally.

## 3. Recent defect and correction

A real Chrome login test initially found HTTP `403 Invalid CORS request` on `POST /api/v1/authentication`; API requests without a browser `Origin` header had not detected it.

In the Docker Nginx proxy, forwarding `Host: $host` dropped the externally visible port (`:4200`). The fix forwards `Host: $http_host`. Regression tests now assert that browser-origin login succeeds and an untrusted origin remains rejected. Both the API regression and browser login passed in [run 48089941683](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48089941683).

This Docker proxy fix does not establish that Azure Static Web Apps has matching routing semantics.

## 4. Release and infrastructure boundaries (unchanged)

- **No merge** into `master`, no Azure deployment and no production database modification have been authorized as part of this work.
- Production Azure credentials/resources and API routing still require independent verification; the existing deployment workflows are manual (`workflow_dispatch`) only.
- Historically committed `.env.azure` credentials remain a release blocker. Rotating exposed secrets and any Git history rewrite require separate approval; neither has been performed here.
- A real staging environment, actual legacy database backup/restore rehearsal, browser/manual acceptance and operational acceptance are not replaced by disposable CI success.
- Relevant release gates: [production-release.md](../production-release.md) and [staging-acceptance.md](../staging-acceptance.md).

## 5. Architecture governance and paused next task

Python for full-stack integration and Selenium browser checks, and CI-only execution of those checks, were introduced without advance architecture review. Their **functional test coverage is useful**, but the testing architecture is now under review.

**Pending task (not yet implemented):** [Migrate Python full-stack/API and browser tests to Java, with safe local and CI execution](../tasks/replace-python-with-java-testing.md).

User-requested constraints for the next task:

1. Replace the Python tests with a Java 21 test implementation.
2. Keep parity for the current API, browser, security, invoice and recovery checks.
3. Support independent local execution and IDE debugging **as well as** automated CI.
4. Isolate all destructive fixtures, credentials, database backup/restore and cleanup from non-test resources.
5. Present and obtain approval for the final test-framework/orchestration design **before implementation**.
6. Do not expand business functionality, modify Azure, merge branches, rotate live secrets or rewrite history as part of this migration.

**Next action:** Review the proposed task plan and architecture choices. Implement only after explicit approval.
