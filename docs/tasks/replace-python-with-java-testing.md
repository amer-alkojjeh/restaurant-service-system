# Superseded proposal — Replace Python full-stack and browser tests with Java

> **SUPERSEDED — historical proposal, not an active implementation task.** The accepted architectural direction is to **retain Python for external API/browser testing**, adopt pytest and independent Selenium tests, and put database recovery under infrastructure ownership. See [TFAS-001 v1.0](../architecture/test-framework-architecture-specification.md), the [ADR register](../architecture/test-framework-adrs.md), and the [assertion parity matrix](../architecture/test-framework-parity-matrix.md). The current implementation task is [GitHub Issue #1](https://github.com/amer-alkojjeh/restaurant-service-system/issues/1). This original proposal is preserved for historical decision context only.


**Status: SUPERSEDED — do not implement this Java-migration proposal.**  
**Priority:** High — correct the CI-only developer testing workflow before increasing E2E coverage.  
**Repository/branch:** `amer-alkojjeh/restaurant-service-system` / `deployment/production-readiness`  
**Functional baseline:** `741efe03d689ac3ea01a03bba0e2c2e9cc8e8488`, [successful CI run 48089941683](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48089941683).  
**Context:** [2026-12-08 engineering handoff](../handoffs/2026-12-08-testing-architecture-handoff.md).

## 1. Problem and objective

Two Python scripts were added on the working branch:

- `scripts/ci/disposable_full_stack_smoke.py` — API/business-flow and SQL/backup/restore verification using Python standard-library HTTP and subprocess calls.
- `scripts/ci/disposable_browser_smoke.py` — Selenium WebDriver browser acceptance against the real Angular bundle, invoked from the first script.

They supply valuable regression coverage, but the full-stack script is **hard-gated to GitHub Actions** by `GITHUB_ACTIONS=true` and `CI_DISPOSABLE_STACK=1`. Developers cannot run or debug the complete suite locally through the supported workflow, and Python added a third language to a Java/Angular project without prior architecture approval.

**Deliverable:** an equivalently capable **Java 21** integration + browser test suite with **one shared test implementation** executable safely on developer machines (CLI and IDE) and in GitHub Actions. Retire the Python scripts only after coverage, safety and execution parity have been proven.

This task is a **testing architecture migration**, not a feature-development or Azure-deployment task.

## 2. Proposed architecture — decision required

These are recommendations, NOT already approved technology choices.

| Concern | Proposed choice | Reason / alternative to review |
| --- | --- | --- |
| Test language | Java 21 | Fits backend developer toolchain; user-requested replacement of Python |
| Test project boundary | Independent `e2e-tests/` Maven module | Keeps black-box app/system tests separate from Spring Boot unit tests; alternative: dedicated Maven profile/module in backend |
| Test runner | JUnit Jupiter (JUnit 5) and Maven Failsafe | Test discovery, assertions, IDE breakpoints, XML reports, integration-test lifecycle |
| HTTP/API assertions | REST Assured for Java | Expressive request/response/status assertions; alternative: built-in Java HttpClient with JUnit |
| Browser automation | Selenium WebDriver **Java** + Chrome | Preserves current proven browser engine and Selenium semantics while replacing Python; assess Playwright Java only as an explicit separate decision |
| Database verification and fixtures | JDBC for data setup/assertions plus `pg_dump`/`pg_restore` (or `psql`) for a realistic backup/restore test | Preserve actual PostgreSQL behavior and byte-level document checks; database operations restricted to disposable resources |
| Application runtime | Docker Compose with a separate, test-only Compose project | Same Angular -> Nginx -> Spring Boot -> PostgreSQL topology; no Azure required |
| Local orchestration | Cross-platform wrapper(s) plus direct Maven/IDE test execution | Windows PowerShell + macOS/Linux shell; headed or headless Chrome mode |
| CI orchestration | Existing `production-readiness-ci.yml` invoking the same Maven suite | Keep existing 4 quality gates; no Python or extra cloud resources at completion |

### Proposed file layout (illustrative, not yet created)

```text
restaurant-service-system/
  e2e-tests/
    pom.xml
    src/test/java/.../
      support/            disposable-environment and fixture guards
      api/                auth, authorization, reservations, billing
      browser/            login, navigation, checkout, roles
      recovery/           PostgreSQL backup/restore verification
  tests/compose.e2e.yml   standalone isolated Compose configuration
  scripts/run-e2e.ps1     Windows local test runner (proposed)
  scripts/run-e2e.sh      Linux/macOS local test runner (proposed)
  .github/workflows/production-readiness-ci.yml
```

The test code must work when invoked from an IDE against an *already running disposable* application, without requiring the full launch/teardown wrapper for each breakpoint run.

## 3. Non-negotiable isolation and security design

**Design this before executing a local test.** The current repository's general-purpose `docker-compose.yml` uses fixed container names and a named persistent volume `postgres_data`. Blind use of `docker compose down -v` could delete local development data.

The new design MUST:

1. Use a dedicated test-only Compose definition with **no shared fixed container names**, a unique Compose project name, a unique disposable PostgreSQL volume and project-specific identification/labels.
2. Generate **test-only** database passwords and JWT secrets on each run; never pull real credentials from developer `.env`, GitHub production secrets, Azure, or production/staging servers.
3. Bind all exposed test ports to loopback; accommodate local port collisions rather than assuming that 4200, 5432 and 8080 are free.
4. Refuse test writes unless the target is explicitly identifiable as a disposable, approved local test database (for example via both environment identity and test-only database marker); reject unexpected URLs, remote hosts and existing non-test volumes.
5. Seed fresh accounts/test data; avoid actual customer records; keep passwords, tokens, PDFs and personal information out of logs, screenshots and uploaded test artifacts.
6. Restore PostgreSQL backups into a **separate disposable restore database**, never into the application's live test database. Verify recovery results and PDF persistence.
7. Scope cleanup to the **exact disposable Compose project and its own resources** only; verify the project identity before any destructive cleanup. Never use general developer Compose or run destructive cleanup against unknown project names.
8. Support clean failure handling and finalization in both shell and PowerShell, including unexpected interrupts; minimize orphan containers without putting existing resources at risk.
9. Remove the `GITHUB_ACTIONS`-only guard only **after** these stronger resource-identity and disposal safeguards are present; do not advise developers to spoof CI variables locally.

The scope of "local" means a developer machine (including Windows + Docker Desktop), **not** pointing automated fixtures at an arbitrary external environment.

## 4. Required test-by-test parity

Retain or strengthen the following already verified behavior. The exact existing Python assertions are the parity reference, not this summary alone.

| Area | Java parity acceptance |
| --- | --- |
| Stack and routing | Nginx -> API routing, anonymous rejections and route health |
| Browser-origin CORS | Same-origin `Origin` login succeeds; foreign origin rejected; prevent return of the previously fixed `403 Invalid CORS request` defect |
| Authentication | Correct credentials work, incorrect credentials rejected, JWT use and expiry boundaries |
| Authorization | Administrator/waiter permissions, direct-vs-proxied role denials, blocked-user JWT revocation |
| Catalogue/table setup | Create test dish and two test tables; verify persisted results |
| Reservations | Multi-table booking, conflicting booking rejection, deactivation conflict and unchanged reservation history |
| Checkout/invoicing | Successful checkout, duplicate idempotency key returns same result, mismatched retry rejected, correct totals, exactly one invoice |
| PDF | Fetch stored base64 PDF, validate real PDF header/document persistence and restored data |
| Browser login/admin | Interact with actual Angular login form, admin-only navigation and user list |
| Browser billing | Render existing invoice; use modal to select dish and complete checkout; observe new invoice |
| Browser auth/roles | Logout removes browser auth state; protected navigation redirects; waiter cannot see admin controls and can use billing |
| Persistence | Data survives Docker container recreation |
| Backup/restore | Dump disposable PostgreSQL database; restore into distinct disposable DB; verify users, dish, booking, purchases and PDF |

Do not regress the independent Java 21 backend verification (226 passing tests in the baseline), Angular Jasmine/Karma tests, Flyway fresh and legacy migrations, or backend startup checks. These are **not** candidates for rewriting under this task.

## 5. Implementation phases and review gates

**Gate 0 — approve architecture (STOP until approved).**

- Confirm Java 21 is the new language for **both** API and browser tests.
- Approve/test alternatives for Maven module placement, JUnit 5/Failsafe, REST Assured vs Java HttpClient, Selenium Java vs Playwright Java, and local orchestration design.
- Approve security constraints, local operating systems and the definition of coverage parity.
- Document accepted choices in an Architecture Decision Record (ADR), with consequences and rejected alternatives.

**Phase 1 — baseline and parity inventory.**

- Freeze and enumerate the behavior of both Python scripts and their helper methods.
- Record CI baseline and all current stdout assertions, database artifacts, runtime prerequisites and execution boundaries.
- Create a traceability matrix mapping each Python check to a named planned Java test; distinguish shared prerequisites from assertions.

**Phase 2 — safe local test environment.**

- Add a dedicated isolated Docker Compose test runtime, dynamic project identity, ephemeral credentials and isolated ports/volume.
- Build Windows PowerShell and Unix shell launch/cleanup entry points.
- Implement a guard that refuses any test-target or cleanup action outside the disposable environment; demonstrate a refusal case against a normal development Compose project.
- Prove local bootstrap and cleanup on a test-only stack **before** enabling data-writing tests.

**Phase 3 — Java API integration migration.**

- Introduce the approved Maven test module/dependencies and structured JUnit reporting.
- Reproduce authentication, authorization, CORS, catalogue, reservations, table deactivation, checkout, invoice and idempotency assertions.
- Make fixtures deterministic and independently reproducible; do not rely on a pre-existing arbitrary database.
- Allow a developer to run one Java API test under an IDE debugger against the disposable stack.

**Phase 4 — Java Selenium browser migration.**

- Reproduce all existing Angular browser workflows against the compiled production frontend.
- Support headless mode for CI and optional visible (headed) Chrome for local work; use explicit waits and robust selectors.
- Capture sanitized failure diagnostics/reports; ensure no credentials, JWTs or real customer data are disclosed.
- Confirm that the fixed browser-origin login problem remains covered.

**Phase 5 — persistence and disaster-recovery checks.**

- Port persistence-across-recreation checks and the dump/restore verification to the disposable test environment.
- Preserve separation of the application DB and restore DB; check critical rows, business relations, invoice uniqueness and PDF content.
- Exercise failure and cleanup paths; verify that interrupted runs cannot affect developer data.

**Phase 6 — CI/local parity and comparison.**

- Wire the **same Java test classes** into the existing four-job GitHub Actions workflow.
- During transition, run old Python and new Java checks on independent disposable runs where needed. Compare the parity matrix and failure signals.
- Validate a Windows local run (Docker Desktop, Java 21, Maven, Chrome), a POSIX local run where available, a single-test IDE debug run, and the GitHub-hosted CI run.
- Verify that runtime/browser differences and time-zone assumptions do not cause flaky tests.
- Treat noncompliant local platform verification as **open**, not silently as passing.

**Phase 7 — cutover and removal.**

- Only after Phase 6 acceptance: remove the two Python scripts and Selenium pip/venv CI setup.
- Retain the tests' behavioral coverage in Java; update workflows, README/test instructions, runbooks and staging-acceptance docs.
- Review final diff and run all four CI jobs for the exact cutover commit.
- Request separate approval before merging into `master`; a successful CI run is not deployment authorization.

## 6. Developer experience — required user-facing interface

Proposed local entry points (names and syntax **examples only; they do not yet exist**):

- Windows: `./scripts/run-e2e.ps1 -Suite All -Browser Headed`
- Linux/macOS: `./scripts/run-e2e.sh --suite all --browser headless`
- IDE/direct Maven: start an approved disposable stack once, then execute a single JUnit test in the IDE or with `mvn -f e2e-tests/pom.xml -Dtest=... test` (exact Maven plugin/test naming to be finalized).

Required outcomes:

- One command starts and cleans up the disposable stack.
- One failed test is reproducible and debuggable locally without a GitHub push.
- The browser is visible locally when explicitly requested.
- JUnit test reports are available locally and as CI artifacts.
- CI uses the **same test sources/assertions**, not separate scripts that drift.
- An existing development database/Compose project remains untouched.

## 7. Definition of done and evidence

All must be met:

- [ ] Architecture ADR reviewed and explicitly accepted by the project owner.
- [ ] Every check in the Python-to-Java parity matrix is mapped and passing.
- [ ] Same real Chrome UI journeys and same SQL/backup/restore assertions pass.
- [ ] Local Windows execution, controlled test-data cleanup and visible browser verified with evidence.
- [ ] A developer can run and debug a single test in the IDE using the same Java code.
- [ ] GitHub CI runs the Java suite successfully, plus the 226 existing backend tests, frontend unit tests and PostgreSQL migration checks.
- [ ] Isolated environment guard demonstrably refuses non-disposable targets and cleanup.
- [ ] No Python invocation/import/pip Selenium requirement remains in the final full-stack test execution path.
- [ ] Documentation, test commands, responsibilities and traceability updated.
- [ ] No merge, Azure deployment, production credential changes or production DB access during migration.

## 8. Risks and mitigations

| Risk | Mitigation |
| --- | --- |
| Rewriting working tests loses assertions | Freeze inventory; traceability matrix; run both suites before removing Python |
| Data loss from `docker compose down -v` | Dedicated named project/volumes, isolation checks, no cleanup of default Compose stack |
| Flaky browser automation | Explicit waits, controlled test data and timing, detailed sanitized failure artifacts |
| Different Chrome/Java installations on local machines | Document/prerequisite checks and Selenium-managed driver; separate platform verification |
| Hidden ordering or SQL fixture dependence | Refactor helpers toward independent fixtures; verify independent/repeated runs |
| Increased complexity of Java for process orchestration | Keep environment lifecycle in small cross-platform wrappers, application assertions in JUnit/JDBC |
| Per-environment test divergence | One source tree and one Maven runner for CI and local use |

## 9. Scope exclusions and approval request

**Excluded:** new business functionality, unrelated backend/frontend refactoring, Azure resource creation, cloud deployment, production data migration, production credentials rotation, Git history rewrite, and merge to `master`. Any newly discovered application defect should be reported and reviewed separately unless specifically approved.

**Decision requested from owner, before implementation:**

1. Approve an independent `e2e-tests/` Maven module with Java 21 + JUnit 5 + REST Assured + Selenium Java.
2. Approve a dedicated Docker Compose test runtime plus PowerShell/shell local runners, supporting headed and headless browser execution.
3. Approve parallel parity verification before Python code is removed.
4. Approve the seven-phase plan and security gates.

**Current decision state:** Not yet approved. **No implementation work is authorized by this proposal.**
