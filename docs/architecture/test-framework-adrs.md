# Test Framework Architecture Decision Records — ADR Register

**Version:** 1.0  
**Status:** Accepted architecture baseline for documentation and planning  
**Date:** 2026-12-08  
**Governing specification:** [TFAS-001](test-framework-architecture-specification.md)  
**Repository baseline:** e8cc05df7d217703ad5227fdd6b8c6d1549d6207  
**Scope:** deployment/production-readiness only

An ADR records a chosen architecture, alternatives, constraints and consequences. Accepted decisions establish the planning baseline; implementation remains controlled by TFAS-001 work-package and safety gates. If evidence contradicts an assumption, do not quietly change an accepted decision: propose a superseding ADR.

---

## ADR-001 — Keep Python at the external testing boundary

**Status:** Accepted for architecture baseline.

**Context:** The production backend is Java 21/Spring Boot and the frontend is Angular/TypeScript. Both working external acceptance scripts already use Python. The actual defect is coupling, CI-only invocation and environment ownership, rather than a limitation of Python.

**Decision:** Python SHALL remain a test-only language for black-box HTTP/API and real-browser E2E tests. Java/JUnit owns internal backend/database integration; Angular Jasmine/Karma owns frontend unit checks.

**Considered alternatives:** Rewrite external tests into Java/JUnit/REST Assured; rewrite browser tests into TypeScript/Playwright; continue unstructured Python scripts.

**Consequences:** No duplicate Java rewrite cost; Python toolchain and dependency management become formally supported in development and CI. External Python tests have no right to modify PostgreSQL directly.

**Revisit if:** A clear organization-wide test-language mandate or demonstrable framework limitation arises.

## ADR-002 — pytest is the shared external test runner

**Status:** Accepted for architecture baseline.

**Context:** The existing full-stack script uses one main() and calls the entire browser acceptance function. Test cases cannot be run as individually isolated pytest-style units.

**Decision:** Refactor into independently collected pytest cases with reusable fixtures, parametrization, markers and JUnit XML-compatible reports.

**Alternatives:** Continue custom main() scripts; Python unittest; introduce a new full-stack platform.

**Consequences:** Existing scenarios must be mapped and migrated incrementally. pytest business tests cannot import or invoke each other; shared setup must be in support/fixtures. CI and local use the same test files.

**Evidence gate:** AC-01 through AC-04 and AC-15.

## ADR-003 — Preserve Selenium/Chrome with Page Objects

**Status:** Accepted for architecture baseline.

**Context:** Selenium 4.38.0 already exercises the compiled Angular frontend in real headless Chrome, including login, billing modal, checkout, logout and waiter permissions. Today the script is only called from the full-stack API script.

**Decision:** Retain Selenium/Chrome. Introduce independent pytest browser cases, reusable Page Objects for recurring screens, explicit waits, selectable headed/headless mode and sanitized diagnostics.

**Alternatives:** Migrate to Playwright Java/Python/TypeScript; keep the monolithic browser_acceptance() function.

**Consequences:** Selenium/Chrome compatibility must be controlled; browser selectors should be encapsulated. Do not mix an unrelated automation-tool migration into parity refactoring.

**Revisit if:** Measured reliability/feature needs require another browser framework after the migration baseline is green.

## ADR-004 — Separate external business assertions from infrastructure operations

**Status:** Accepted for architecture baseline.

**Context:** disposable_full_stack_smoke.py both asserts HTTP behavior and invokes SQL, pg_dump, createdb, pg_restore, account mutation and Selenium. This concentrates unrelated responsibilities.

**Decision:** Python API/browser tests SHALL use HTTP/browser interfaces. Infrastructure owns initial admin bootstrap, DB lifecycle, backup/restore and container persistence checks. Java tests own repository behavior, transactions and database-related business logic. Flyway keeps schema migration verification.

**Alternatives:** Keep all operational checks inside Python API script; shift all database checks into Java.

**Consequences:** Recovery and bootstrap require separately runnable, safely bounded tooling. Existing stored-PDF and business-record restore comparisons remain mandatory.

**Evidence gate:** AC-01, AC-12, AC-18.

## ADR-005 — Isolated, positively identified disposable Compose environments

**Status:** Accepted for architecture baseline.

**Context:** docker-compose.yml has fixed container names (frontend_restaurant, backend_restaurant, postgres-restaurant), regular localhost ports and a named persistent postgres_data volume. The existing CI-only guard must not be bypassed on a developer machine.

**Decision:** Create a separate test-only Compose definition with generated project/run IDs, distinct data volume, temporary synthetic credentials, loopback-only published ports, discovered host endpoints and verifiable resource identity. Refuse remote Docker contexts and any unverified cleanup target.

**Alternatives:** Reuse the normal developer Compose project; merely set GITHUB_ACTIONS=true locally; rely only on a configurable TEST=true boolean; make production/staging a shared test target.

**Consequences:** Additional lifecycle/controller code and negative safety tests are required before enabling local destructive fixtures. Docker cleanup is limited to exactly the authorized test resources. The ordinary developer PostgreSQL volume must never be touched.

**Evidence gate:** AC-05, AC-08, AC-09, AC-16, AC-17.

## ADR-006 — Identical test sources in local development and CI

**Status:** Accepted for architecture baseline.

**Context:** Current Python acceptance is guarded for GitHub Actions only. A developer cannot reproduce a CI failure through a supported local test workflow.

**Decision:** Provide Windows PowerShell and POSIX shell commands to start/status/stop/recover an approved disposable stack, then invoke individual pytest modules/tests directly from CLI or IDE. GitHub Actions shall execute the same Python test files, with different configuration only where necessary.

**Alternatives:** Separate CI and local test code; local use only the general development database; CI-only E2E.

**Consequences:** Dependency lock, Chrome compatibility, discovered host endpoints, reusable run manifest and debug-friendly environment lifetime are necessary.

**Evidence gate:** AC-03 through AC-07, AC-16, AC-19.

## ADR-007 — Centralized reusable fixtures and browser abstractions, without central test coupling

**Status:** Accepted for architecture baseline.

**Context:** Current Selenium browser test obtains admin/waiter passwords and an invoice ID as arguments passed from the monolithic API script. CSS selectors are embedded in procedural user journeys.

**Decision:** Introduce typed test configuration, a reusable HTTP client, API data factories, narrow-scoped pytest fixtures and Page Objects for login/user/billing/checkout. Each case must own its assertions and invoke fixtures independently.

**Alternatives:** Continue large sequential workflows; create one global fixture holding mutable data for all tests; duplicate setup in every test.

**Consequences:** Fixture lifecycle, cleanup and unique data identifiers become first-class tested contracts. The abstraction layer should remain minimal and justified by real reuse rather than speculative extensibility.

**Evidence gate:** AC-03, AC-11, AC-12, AC-15.

## ADR-008 — Bootstrap only the initial administrator through protected infrastructure

**Status:** Accepted for architecture baseline.

**Context:** UserEndpoint is protected by ROLE_ADMIN and provides POST /api/v1/users and PUT /api/v1/users/changeUserBlockedValue/{id}. A fresh DB cannot use the administrator-only registration API until an administrator exists. The existing script directly inserts both admin and waiter and later changes the blocked flag with SQL.

**Decision:** Permit a narrowly scoped SQL bootstrap only for initial disposable test administrator in the verified test database. Use REST admin APIs for subsequent user/business setup and blocked-user security workflows. Explicitly validate registration DTO/validator constraints during implementation.

**Alternatives:** Permit direct SQL throughout external tests; expose an unauthenticated production test-only bootstrap endpoint; rely on persistent pre-seeded database.

**Consequences:** Bootstrap must enforce project/data identity and avoid leaking generated credentials. Security tests now exercise actual administrator behavior end-to-end.

**Evidence gate:** AC-01, AC-08, AC-09.

## ADR-009 — Retain urllib as initial HTTP transport

**Status:** Accepted for initial parity migration; future transport change requires a focused decision.

**Context:** Existing Python API assertions use urllib.request and urllib.error from the Python standard library. The current issue does not require adding a new HTTP dependency.

**Decision:** Put urllib behind a small reusable test-only client interface for URL composition, authentication headers, explicit timeouts, JSON handling and status assertions. Keep business test assertions out of transport code.

**Alternatives:** requests, httpx, additional external API-testing framework.

**Consequences:** Lower migration complexity; transport is replaceable later without rewriting business test modules.

**Evidence gate:** AC-01 through AC-04.

## ADR-010 — Enforce quality, dependency and safety rules automatically

**Status:** Accepted for architecture baseline.

**Context:** Documentation alone cannot prevent accidental import-layer coupling, SQL/Docker access from business tests, leaked diagnostic secrets or unsafe test cleanup.

**Decision:** Introduce pytest framework self-tests, automated dependency-boundary checks, Ruff formatting/linting, scoped mypy type checks and locked Python dependencies. Use a documented CPython 3.12 initial baseline pending compatibility verification. Browser/driver versions shall be recorded/controlled. Parallel execution deferred until isolation evidence supports it.

**Alternatives:** Manual review only; an unpinned global Python environment; enabling parallel pytest by default.

**Consequences:** Additional dev/CI gates and maintenance duties. New testing dependencies and framework changes require justification and review. Runtime/version compatibility must be proven rather than presumed.

**Evidence gate:** AC-08, AC-10 through AC-14, AC-18 and AC-19.

---

## ADR change governance

- **Status transitions:** Proposed → Accepted → Superseded, or Proposed → Rejected.
- **Approval authority:** Project technical owner.
- **Revisions:** Existing accepted ADR text remains historically intelligible; material changes add a dated amendment or a superseding ADR with rationale.
- **Protected invariants:** Data isolation, no unintended remote tests, no broad volume deletion, black-box external tests and CI/local parity may not be relaxed by an ordinary implementation change.
- **Implementation constraint:** Documentation/ADR acceptance is not permission to deploy, merge or run destructive test operations before the safety gates pass.

## Traceability

- [TFAS-001](test-framework-architecture-specification.md)
- [Existing behavior inventory](test-framework-parity-matrix.md)
- [Original engineering handoff](../handoffs/2026-12-08-testing-architecture-handoff.md)
- [Current staging acceptance boundary](../staging-acceptance.md)
