# TFAS-001 — Test Framework Architecture Specification

**Version:** 1.0  
**Status:** Accepted architecture baseline for documentation and planning; implementation subject to work-package gates  
**Date:** 2026-12-08  
**Repository:** amer-alkojjeh/restaurant-service-system  
**Working branch:** deployment/production-readiness  
**Inspected baseline HEAD:** e8cc05df7d217703ad5227fdd6b8c6d1549d6207  
**Functional code baseline:** 741efe03d689ac3ea01a03bba0e2c2e9cc8e8488  
**Verified CI:** [run 48098635816](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48098635816), 4/4 jobs successful  
**Owner:** Project technical owner  
**Companions:** [ADR register](test-framework-adrs.md) · [Assertion and ownership inventory](test-framework-parity-matrix.md)

> Approval of the architecture baseline does not authorize implementation beyond documentation, baseline inventory and approved work-package gates. It does not authorize merging, deploying to Azure, altering live databases, or rewriting Git history. Prior Java-replacement proposals are superseded.

## 1. Purpose, scope and normative language

Define a maintainable, extensible, inspectable, reproducible, safety-bounded test architecture for the existing Angular → Nginx → Spring Boot → PostgreSQL application, with the same test implementations locally and in GitHub Actions.

This specification governs component responsibilities, dependency directions, local/CI execution contracts, fixture and environment lifecycles, database safety, verification gates and architectural change control.

**SHALL / MUST** are mandatory, **SHOULD** is the default with documented exception, and **MAY** is optional. "External tests" means tests that consume the already-running application's HTTP and browser interfaces, not tests of internal Java/Persistence implementation.

**In scope:** reorganizing existing external Python tests, isolated local test infrastructure, reusable support, controlled dependencies, diagnostics, architecture enforcement, and separation of database recovery verification. **Out of scope:** production application features, arbitrary application refactoring, Azure provisioning, production/staging data, master-branch merge, credential rotation and history rewriting.

## 2. Source-grounded current state

| Verified source | Current fact | Architectural implication |
| --- | --- | --- |
| backend/pom.xml | Java 21, Spring Boot testing dependencies, JUnit 4 compatibility and Maven Surefire | Keep existing backend tests; do not rewrite as Python |
| frontend/package.json | Angular 19, TypeScript, Jasmine/Karma | Keep Angular unit tests in frontend |
| scripts/ci/disposable_full_stack_smoke.py | One Python main() drives HTTP assertions, SQL user provisioning/account mutation, Selenium launch and pg_dump/pg_restore | Split business assertions, bootstrap and recovery into distinct owners |
| scripts/ci/disposable_browser_smoke.py | Browser suite is a callable Selenium function invoked by the API script; Chrome headless is hard-coded | Convert to independent pytest test cases and headed/headless configuration |
| scripts/ci/disposable_full_stack_smoke.py:30-32 | Requires GITHUB_ACTIONS=true and CI_DISPOSABLE_STACK=1 | Replace CI-only restriction *only after* strong disposable-resource checks |
| docker-compose.yml | Fixed container_name entries, persistent postgres_data, published ports | Never reuse the ordinary developer stack as destructive test runtime |
| .github/workflows/production-readiness-ci.yml | Four verification jobs; external tests are CI-only; Selenium 4.38.0 dynamically installed | Preserve 4 gates and run the same new Python suite in CI and locally |
| frontend/nginx.conf | Proxy forwards Host as $http_host to preserve browser-visible port | Preserve same-origin Origin/CORS regression coverage |
| backend/.../endpoint/UserEndpoint.java | Administrator-only POST /api/v1/users and PUT /api/v1/users/changeUserBlockedValue/{id} exist | Provision subsequent test users and block users via public admin APIs |
| docs/staging-acceptance.md | Disposable CI tests do not establish independently provisioned cloud staging acceptance | Never treat framework tests as production readiness authorization |

Verification basis: exact GitHub branch revision above. The existing green jobs are evidence of the current CI baseline; they do not prove local execution, code-coverage completeness or future flake-free behavior.

## 3. Goals and architecture invariants

- **G1 — Clear ownership:** each layer has a single functional responsibility.
- **G2 — Individual execution:** each test runs alone and in varying order without invoking another test case.
- **G3 — Local and CI parity:** local IDE/CLI and GitHub Actions execute the same Python test sources.
- **G4 — Safety:** non-test resources cannot be modified or removed by test infrastructure.
- **G5 — Change isolation:** adding a test or changing an application screen does not require editing unrelated tests or a global monolithic script.
- **G6 — Diagnostic value:** failed tests explain which contract failed, with useful redacted evidence.
- **G7 — Coverage preservation:** no existing assertion disappears without explicit disposition in the assertion inventory.
- **G8 — Sustainable maintenance:** dependencies, versions, architectural boundaries and acceptance checks are enforced.

## 4. Component ownership and interfaces

| Component | Owned behavior | Technology | Forbidden responsibilities |
| --- | --- | --- | --- |
| Backend tests | Java business services, repository mapping, database constraints/transactions | Java 21, JUnit, Spring Boot Test | Selenium, external Compose control |
| Frontend tests | Angular component behavior and presentation logic | TypeScript, Jasmine/Karma | PostgreSQL restoration |
| API test suite | Authentication, authorization, HTTP status/contracts, CORS, reservations, billing, idempotency, externally observable PDF | Python, pytest, HTTP client | SQL writes, Docker, backup/restore, launching browser tests |
| Browser suite | Actual Angular login, navigation, user roles, billing modal, checkout, logout | Python, pytest, Selenium/Chrome | Direct database access, Docker, invoking API test cases |
| Shared external support | Typed configuration, API clients, fixtures, factories, Page Objects, bounded waits | Python | Production business logic, running tests by importing them |
| Disposable environment controller | Project identity, ephemeral credentials, Compose startup/readiness, scoped cleanup, manifest | PowerShell + POSIX shell + Docker Compose | HTTP/business assertions |
| Initial administrator bootstrap | Provision first test-only administrator in verified isolated DB | Infrastructure support / restricted SQL | General business fixture ownership |
| DB migration verification | Fresh/legacy Flyway upgrade and schema compatibility | SQL/Flyway + CI | Browser validation |
| DB persistence/recovery | Container recreation, dump/restore into distinct DB, data reconciliation | Docker + PostgreSQL utilities | API/browser test logic |
| CI controller | Invoke shared runners and collect verified outcomes | GitHub Actions YAML | Duplicated CI-only assertions |

Cross-component integration uses exposed HTTP routes for external tests, the browser for E2E, and independently verified Docker/SQL interfaces solely inside the infrastructure component.

**Bootstrap exception:** The running application's administrator-only API requires an existing administrator; infrastructure may create the first synthetic administrator after verification of the disposable DB. The API fixture thereafter uses POST /api/v1/users to create additional users; blocked-user token revocation uses PUT /api/v1/users/changeUserBlockedValue/{id}. Validate required registration DTO fields and service rules while migrating tests. No production-only test endpoint is proposed.

## 5. Dependency and module-boundary contract

Permitted flow:

~~~text
external/api tests ──→ api fixtures ──→ API client ──→ HTTP transport
external/browser tests ──→ Page Objects ──→ Selenium WebDriver ──→ Chrome
                       └─→ shared API setup fixtures ──→ API client
local runner / CI ──→ test environment controller ──→ dedicated Compose
                  ├─→ pytest suites (unchanged test sources)
                  └─→ infrastructure recovery verification
~~~

Mandatory rules:

- **DEP-01:** API test modules SHALL NOT import browser test modules.
- **DEP-02:** Browser test modules SHALL NOT import API test modules or invoke another test function; shared setup belongs to fixtures/support.
- **DEP-03:** Individual external tests SHALL NOT invoke SQL/psql, Docker, pg_dump, createdb or pg_restore.
- **DEP-04:** Page Objects SHALL own browser locators and user interactions; test cases SHALL own business assertions.
- **DEP-05:** Infrastructure scripts SHALL NOT import business test cases or Page Objects.
- **DEP-06:** Shared fixtures SHALL have bounded scope and no execution-order coupling.
- **DEP-07:** CI SHALL invoke the same test sources as local execution, without a second implementation.
- **DEP-08:** No hard-coded external host/port, shared persistent credentials, or static globally colliding business identifiers in tests.
- **DEP-09:** No new production API endpoints exclusively to support the testing harness without a separate approved architecture decision.
- **DEP-10:** Test-architecture self-checks SHALL detect prohibited imports and runtime/tooling calls.

The dependency contract SHALL be enforced with automated checks, not only documentation.

## 6. Proposed repository structure

~~~text
tests/
  external/
    conftest.py
    api/
      test_authentication.py
      test_authorization.py
      test_reservations.py
      test_billing.py
    browser/
      test_login.py
      test_user_navigation.py
      test_checkout.py
    pages/
      login_page.py
      user_page.py
      billing_page.py
    support/
      config.py
      api_client.py
      data_factories.py
      browser_factory.py
  framework/
    test_environment_guards.py
    test_fixture_lifecycle.py
    test_dependency_rules.py
infra/
  testing/
    compose.e2e.yml
    bootstrap/
    recovery/
scripts/
  test-e2e.ps1
  test-e2e.sh
pyproject.toml
requirements/
  external-test.lock
docs/architecture/
  test-framework-architecture-specification.md
  test-framework-adrs.md
  test-framework-parity-matrix.md
~~~

This is a target proposal, not a declaration that these paths exist today. Files storing secrets, run manifests, screenshots, test reports, caches, virtual environments and generated artifacts must be excluded from Git.

## 7. Technology and version policy

- **Runner:** pytest. Named tests use pytest discovery, markers for api/browser/smoke, shared fixtures, independent selection and JUnit XML output.
- **HTTP:** begin with existing urllib.request encapsulated in reusable API client; introduce a new HTTP library only through an ADR supported by need.
- **Browser:** retain Selenium/Chrome. Preserve Selenium 4.38.0 behavior at the migration baseline, then separately review upgrades.
- **Python:** CPython 3.12 is the initial specified baseline to verify against Windows and Linux execution; compatibility and patch-policy evidence are required before implementation acceptance.
- **Dependencies:** approved lock mechanism shall pin direct/transitive Python dependencies. Prefer hash-verified pip-compatible lock output and installation; no unconstrained CI-time dependency resolution.
- **Quality:** Ruff for lint/format; mypy for support/configuration typing (expand scope as validated); automated architecture checks.
- **Browser versions:** explicitly record Chrome and compatible driver; use pinned browser distribution in CI or another demonstrably reproducible management mechanism. Developer support matrix records any differences.
- **Parallelism:** not enabled in the first migration; only permit after proven isolation under separate review.
- **API contract tool:** no additional contract-testing framework selected. Revisit only when inter-service compatibility requirements exist.

No exact new dependency patch versions, browser build or type-checker release is asserted without testing them in the target environment.

## 8. Execution contracts

### 8.1 Mandatory workflows

| Mode | Required result |
| --- | --- |
| start | Create uniquely named, independently disposable Nginx/Angular/Spring/Postgres stack |
| status | Display verified project identity, run ID and discovered loopback frontend/backend URLs |
| api | Run only API pytest modules |
| browser | Run only browser pytest modules without first executing API tests |
| single | Run any one test via pytest node ID |
| debug | Keep stack alive for multiple IDE/CLI executions and optional visible Chrome |
| all | Run full external suite and emit standard report |
| recovery | Run independent infrastructure persistence/recovery checks |
| stop | Remove exactly the resources owned by the verified disposable run |
| recover | Identify and safely handle abandoned test-only resources |

Windows PowerShell and POSIX shell wrappers SHALL provide equivalent workflows; Python test suites SHALL remain invokable directly from an IDE after safe environment startup. Example target commands:

~~~powershell
.\scripts\test-e2e.ps1 start
python -m pytest tests/external/api -v
python -m pytest tests/external/browser/test_login.py -vv
.\scripts\test-e2e.ps1 stop
~~~

These commands are future contracts, not commands presently supported by the repository.

### 8.2 Run configuration

An independently generated test run ID SHALL identify the Compose project, owned resources and test manifest. The manifest contains non-secret project identifiers, version metadata, loopback URLs, browser mode and explicit approved environment context; secrets are stored separately and never committed.

Ports SHALL be dynamically allocated/discovered (not assumed 4200/8080/5432). The Nginx public-origin URL SHALL match the origin forwarded to the backend and preserve the published port. Direct-backend role checks MAY use an isolated loopback backend port from the same verified environment.

### 8.3 Determinism and fixture scope

Tests SHALL use generated run-scoped identifiers. Mutable business fixtures SHOULD be function-scoped. Avoid relying on prior persistent data, test order, prior invocation or another pytest test case. Use bounded explicit waits and deterministic assertions, and avoid arbitrary sleeps except where unavoidable in infrastructure readiness polling.

### 8.4 CI

Existing four GitHub Actions jobs SHALL remain represented: backend verification, frontend verification, PostgreSQL migration verification and container/Compose verification. The container job MAY have independent API/browser/recovery steps but SHALL invoke the same pytest suite files and infrastructure controller as the local developer.

The exact commit SHA, runtime versions and tests executed SHALL be recorded in CI. CI output must not publish secret values, JWTs, customer data or unredacted invoice documents. Existing Nginx Origin/CORS regression SHALL remain mandatory.

## 9. Safety and data-protection policy

**SAFE-01 — Fail closed.** Test writes and destructive cleanup are forbidden when any identity prerequisite fails.

**SAFE-02 — Isolate Docker.** The disposable test definition SHALL NOT reuse fixed container names or the regular postgres_data volume. Verify selected Docker context is local/approved; reject remote or unknown contexts.

**SAFE-03 — Validate ownership.** A generated run ID SHALL be checked against Compose project identity, container/volume ownership metadata and an independent disposable DB marker. A boolean such as GITHUB_ACTIONS or CI_DISPOSABLE_STACK alone is never authorization.

**SAFE-04 — Restrict endpoints.** Infrastructure and destructive fixtures SHALL use verified loopback endpoints; arbitrary remote staging/production addresses are forbidden. Shared developer environment settings (.env) and actual credentials SHALL NOT be used.

**SAFE-05 — Generate secrets.** Test administrator/passwords and JWT/database secrets are generated for the run, never reused from developer, Azure or production settings.

**SAFE-06 — Bootstrap narrowly.** Initial administrator SQL provisioning only by controlled bootstrap against a verified disposable database. All subsequent business changes through HTTP public APIs.

**SAFE-07 — Scope cleanup.** Teardown MAY remove only confirmed resources belonging to the current disposable run. Never invoke down -v against ordinary development Compose, and never broadly prune unrelated Docker resources.

**SAFE-08 — Restore separately.** Recovery uses a new disposable restore database, not the application DB; validation must precede backup creation, restoration and removal.

**SAFE-09 — Sanitize.** Do not log passwords, tokens, auth headers, secrets, invoice PDF bytes or personal data. Screenshots/test artifacts shall use synthetic data and be checked/redacted as needed.

**SAFE-10 — Verify safety itself.** Automated negative tests SHALL demonstrate rejection for remote Docker context, non-loopback target, missing/mismatched run ID, non-test volume, missing DB marker, unexpected database, wrong project labels, mismatched cleanup target and invalid credentials scope. Resource snapshots before/after SHALL prove protected resources are unchanged.

The old CI-only guard SHALL NOT be removed until SAFE-01 through SAFE-10 can be demonstrated.

## 10. Observability, maintainability and growth

- Use standard pytest failures and reports; identify request method/path, expected/observed status, test case and correlation/run ID without leaking sensitive payloads.
- On browser failure, capture sanitized current URL route, relevant messages, console diagnostics and optional screenshot. Do not copy browser local storage tokens to reports.
- Support headed local Chrome and headless CI with the identical test body.
- Implement Page Objects for recurring login, navigation, user admin, billing and checkout modal surfaces, with stable selectors reviewed separately if application UI changes are needed.
- Add a new API/business test by composing existing clients and factories without modifying runner logic or unrelated tests.
- Introduce new test-domain directories only when justified; avoid abstract framework layers with no consumer.
- Protect test support with framework unit/self-tests.
- Use reviewable, conventional commits and an ADR for architectural deviations.
- Determine execution-time budgets from measurement; green CI alone is insufficient proof of reproducibility or maintainability.

## 11. Acceptance criteria — required evidence

| ID | Measurable acceptance | Evidence |
| --- | --- | --- |
| AC-01 | Every original business/security/browser/recovery assertion mapped to a passing successor or explicit approved retirement | Reviewed line-level inventory and successor IDs |
| AC-02 | API and browser suites execute separately | Independent successful runs |
| AC-03 | Every external case selectable and order-independent | pytest node-ID runs and reordered runs |
| AC-04 | Local and CI execute identical Python test sources | Compared commands and artifact hashes/commit |
| AC-05 | Clean Windows local start/run/stop succeeds | Recorded run and resource inspection |
| AC-06 | Single API and browser test debuggable in IDE | Breakpoint demonstrations |
| AC-07 | Browser suites work headed locally and headless in CI | Two passing mode records |
| AC-08 | Every specified unsafe-target check rejects and changes zero protected resources | Negative tests plus before/after snapshots |
| AC-09 | Fresh disposable environment provisions all synthetic prerequisites | Fresh-run record |
| AC-10 | Three consecutive clean full-suite runs show no unexplained failure | Three reports (not a statistical flake guarantee) |
| AC-11 | Controlled API and UI failures yield usable redacted reports | Failure-injection report review |
| AC-12 | Zero forbidden dependency edges and zero prohibited external SQL/Docker invocations | Automated architecture checks |
| AC-13 | Approved Ruff/mypy scopes pass | CI quality gate |
| AC-14 | All identified safety branch/decision cases covered | Framework safety test matrix |
| AC-15 | Adding one API and one browser test does not alter runner or unrelated existing tests | Reviewed extension exercise diff |
| AC-16 | Two isolated test projects share no DB volumes and have no published-port conflicts | Concurrent environment proof |
| AC-17 | Normal and failed workflows only clean own resources | Cleanup/failure injection records |
| AC-18 | Original 4 CI verification jobs remain green on exact final code revision | CI run |
| AC-19 | Developer setup, debugging, extension, dependency update and failure handling documented | Independent walkthrough |
| AC-20 | No production/Azure/master/history mutation introduced | Final diff and action audit |

An assertion with a genuinely incorrect prior expectation may be corrected only with documented evidence and technical-owner approval. No scenario is silently dropped.

## 12. Implementation gates and dependency order

1. **Gate 0 — Architecture and ADR baseline:** approve this specification, its ADR register and initial risk decisions; documentation only.
2. **Gate 1 / WP-01 — Inventory:** freeze all existing assertions, classify ownership, specify successor case IDs and baseline CI evidence.
3. **Gate 2 / WP-02 — Safe environment:** add dedicated Compose, verified bootstrap, identity guard and cleanup; pass safety negative tests **before running any local destructive test**.
4. **Gate 3 / WP-03 — Test runner foundation:** pytest project, locked dependencies, Ruff/mypy, architecture self-tests and reports.
5. **Gate 4 / WP-04 — API migration:** split HTTP behavior into independent tests/fixtures; use admin APIs for normal business fixtures.
6. **Gate 5 / WP-05 — Browser migration:** independent Page Object tests, headed/headless option, failure diagnostics.
7. **Gate 6 / WP-06 — Recovery separation:** independent persistent-volume and backup/restore validation.
8. **Gate 7 / WP-07 — Local and CI parity:** validate Windows + CI Linux, reproduce failures, three consecutive clean runs and all existing CI jobs.
9. **Gate 8 / WP-08 — Cutover:** retire old scripts after parity, update documentation, check final diff and metadata.

WP-02 and WP-03 may be designed in parallel but no unsafe local actions precede WP-02 safety verification. WP-04 and WP-05 depend on the verified environment and runner. The old scripts remain until the final parity gate.

Every phase requires recorded exit evidence. Missing safety evidence blocks subsequent destructive test execution. Successful gates do not authorize deployment or merge.

## 13. Governance and exceptions

Any proposed new test language, browser framework, production test-only API, direct-SQL external assertion, alternative container lifecycle, permission expansion or change to accepted safety invariants requires a superseding ADR and technical-owner review. Tool patch updates within the approved stack may be handled by normal dependency review and CI evidence.

Current decision records are maintained in [test-framework-adrs.md](test-framework-adrs.md). Existing assertion-to-owner inventory is maintained in [test-framework-parity-matrix.md](test-framework-parity-matrix.md).

## 14. Source references

- [Current full-stack script](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/scripts/ci/disposable_full_stack_smoke.py)
- [Current browser script](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/scripts/ci/disposable_browser_smoke.py)
- [Docker Compose](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/docker-compose.yml)
- [GitHub Actions workflow](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/.github/workflows/production-readiness-ci.yml)
- [Backend user endpoint](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/backend/src/main/java/com/spring/restaurant/backend/endpoint/UserEndpoint.java)
- [Existing handoff](../handoffs/2026-12-08-testing-architecture-handoff.md)
- [Staging acceptance restrictions](../staging-acceptance.md)
