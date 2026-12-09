# TFAS-001 — WP-08 source-to-implementation cutover ledger

**Date:** 2026-12-09  
**Reference implementation:** `deployment/production-readiness` at commit `fb57721f069578954d56661c6a373c733a8dab51`  
**Status:** implementation audit and parallel verification **complete through Gate 8 AC-15**; **legacy retirement blocked** until native Windows acceptance and final owner sign-off.  
**Original inventory:** [frozen Gate 1 matrix](test-framework-parity-matrix.md). The frozen line references below are unchanged; this ledger corrects outdated *proposed* successor identifiers without editing the historical matrix.

## Evidence and how to interpret it

The original inventory contains **79 obligations**: **28 API**, **19 browser/UI**, **13 environment**, **8 recovery**, **11 established CI gates**. A successor owner is not itself proof of a runtime assertion. Evidence is split by domain:

- [Gate 4 API](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749358) and [Gate 5 browser](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749618) — independently exercised pytest cases against isolated running Nginx/Spring/Angular.
- [Gate 6 recovery](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749437) — live PostgreSQL persistence, separate dump/restore and six original count checks on Ubuntu.
- [Gate 2 safety](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749329) and [Gate 3 framework](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749362) — environment ownership safety and architecture/source contracts on Linux and Windows.
- [Gate 7 three full-suite runs](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749331) — three clean, independent Ubuntu stacks, each with 25/25 API/browser pytest cases and sanitized JUnit evidence; **not** native Windows Docker Desktop or actual visible-Chrome debugging.
- [Gate 8 cutover-readiness/AC-15](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749487) — all 25 cases independently selectable, 25/25 reversed-order suite, temporary API and browser extension tests pass through the local CLI, and temporary probes are removed with existing runners/unrelated test hashes unchanged.
- [Original production-readiness workflow](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749369) — backend, frontend, Flyway upgrades and legacy CI smoke remain unchanged and passing.

**Do not treat this ledger as permission to delete the legacy smoke.** ENV-12 and ENV-13 intentionally remain **parallel**: the original CI container job retains the CI-only Selenium/full-stack scripts and original cleanup, while the new separately owned and verified disposable stack is available in dedicated workflows. The original source-contract descriptions remain frozen; no stronger runtime claim (for example byte-for-byte PDF identity, Windows native headed Chrome, staging restoration or production behavior) is made.

## Complete frozen-obligation mapping

| ID | Frozen source | Original obligation (unchanged) | Verified code owner | State |
| --- | --- | --- | --- | --- |
| API-01 | S1:193-194 | Incorrect administrator password returns HTTP 401 | `tests/external/api/test_authentication.py::test_wrong_password` | verified in CI |
| API-02 | S1:199-204 | Browser-visible Origin request through Nginx returns HTTP 200 for authentication | `tests/external/api/test_authentication.py::test_same_origin_login` | verified in CI |
| API-03 | S1:204-205 | Same-origin authentication yields a three-part compact JWT (format only) | `tests/external/api/test_authentication.py::test_same_origin_login` | verified in CI |
| API-04 | S1:206-210 | Untrusted Origin authentication request returns HTTP 403 | `tests/external/api/test_authentication.py::test_untrusted_origin_rejected` | verified in CI |
| API-05 | S1:145-150,213-214 | Valid administrator and waiter credentials each yield HTTP 200 and JWT compact format | `tests/external/api/test_authentication.py::test_admin_and_waiter_login` | verified in CI |
| API-06 | S1:217-223 | Decoded JWT subject equals the matching administrator/waiter email (payload inspection, not proof of cryptographic verification) | `tests/external/api/test_authentication.py::test_login_token_subjects` | verified in CI |
| API-07 | S1:225 | Authenticated waiter GET /api/v1/messages succeeds with HTTP 200 | `tests/external/api/test_authorization.py::test_permitted_roles` | verified in CI |
| API-08 | S1:227 | Authenticated administrator GET /api/v1/users succeeds with HTTP 200 | `tests/external/api/test_authorization.py::test_permitted_roles` | verified in CI |
| API-09 | S1:229-243,350-352 | Waiter GET /api/v1/users returns HTTP 403 both via Nginx and directly to backend; deferred failures are still fatal | `tests/external/api/test_authorization.py::test_waiter_denials_proxy_and_direct` | verified in CI |
| API-10 | S1:229-243,350-352 | Waiter POST /api/v1/tables returns HTTP 403 both via Nginx and directly to backend | `tests/external/api/test_authorization.py::test_waiter_denials_proxy_and_direct` | verified in CI |
| API-11 | S1:244-245 | Anonymous POST /api/v1/tables returns HTTP 401 | `tests/external/api/test_authorization.py::test_anonymous_table_create_rejected` | verified in CI |
| API-12 | S1:248-252 | Administrator POST /api/v1/dishes returns HTTP 201 and a parseable dish ID | `tests/external/api/test_catalog.py::test_dish_and_table_creation` | verified in CI |
| API-13 | S1:254-263 | Administrator creates two tables with HTTP 200 each | `tests/external/api/test_catalog.py::test_dish_and_table_creation` | verified in CI |
| API-14 | S1:264-265 | Two created tables have distinct identities | `tests/external/api/test_catalog.py::test_dish_and_table_creation` | verified in CI |
| API-15 | S1:268-285 | Waiter POST multi-table reservation succeeds HTTP 201 with 2 tables and six guests at future Vienna-local time | `tests/external/api/test_reservations.py::test_multitable_reservation` | verified in CI |
| API-16 | S1:286-287 | Conflicting reservation on same tables and times returns HTTP 422 | `tests/external/api/test_reservations.py::test_reservation_collision` | verified in CI |
| API-17 | S1:288-289 | PATCH attempted deactivation of reserved table returns HTTP 409 | `tests/external/api/test_reservations.py::test_reserved_table_cannot_deactivate` | verified in CI |
| API-18 | S1:290-294 | GET original reservation returns HTTP 200 and preserves original ID and two table associations | `tests/external/api/test_reservations.py::test_reserved_table_cannot_deactivate` | verified in CI |
| API-19 | S1:297-307,312-313 | First checkout POST /api/v1/bills returns HTTP 200, list has 2 purchase records | `tests/external/api/test_billing.py::test_idempotent_checkout` | verified in CI |
| API-20 | S1:297-313 | Second checkout with same Idempotency-Key/body returns HTTP 200 and exactly the original purchase result | `tests/external/api/test_billing.py::test_idempotent_checkout` | verified in CI |
| API-21 | S1:314-316 | Both purchased items reference the same invoice ID | `tests/external/api/test_billing.py::test_idempotent_checkout` | verified in CI |
| API-22 | S1:317-319 | Same idempotency key with altered dish list returns HTTP 409 | `tests/external/api/test_billing.py::test_idempotency_payload_conflict` | verified in CI |
| API-23 | S1:321-323 | GET invoice by ID returns HTTP 200 | `tests/external/api/test_billing.py::test_invoice_pdf_and_total` | verified in CI |
| API-24 | S1:324-329 | Invoice pdf field is a string containing valid base64, decoded bytes begin %PDF- and length is greater than 100; NOT full PDF validation | `tests/external/api/test_billing.py::test_invoice_pdf_and_total` | verified in CI |
| API-25 | S1:330-331 | Invoice totalCost differs from 25.0 by no more than 0.001 | `tests/external/api/test_billing.py::test_invoice_pdf_and_total` | verified in CI |
| API-26 | S1:332-334 | Administrator GET /api/v1/bills returns HTTP 200 and exactly one listing record has the invoice ID | `tests/external/api/test_billing.py::test_invoice_list_uniqueness` | verified in CI |
| API-27 | S1:343-346 | Previously issued waiter JWT rejected with HTTP 401 after blocking account | `tests/external/api/test_authorization.py::test_blocked_user_token_revocation` | verified in CI |
| API-28 | S1:346 | Existing administrator JWT still permits GET messages with HTTP 200 | `tests/external/api/test_authorization.py::test_blocked_user_token_revocation` | verified in CI |
| UI-01 | S2:21-28,92 | Actual Angular /login screen loads; username/password fields are entered and login button clicked; route becomes /message | `tests/external/browser/test_login.py::test_admin_login` | verified in CI |
| UI-02 | S2:54-56 | After login, a nonempty authToken key exists in localStorage (value is not printed) | `tests/external/browser/test_login.py::test_admin_login` | verified in CI |
| UI-03 | S2:92-94 | Administrator navigation exposes visible Users link | `tests/external/browser/test_login.py::test_admin_login` | verified in CI |
| UI-04 | S2:96-101 | Admin /users table includes generated administrator email | `tests/external/browser/test_user_navigation.py::test_admin_user_list` | verified in CI |
| UI-05 | S2:103-109 | Admin /billing table includes precreated invoice identifier | `tests/external/browser/test_checkout.py::test_preexisting_invoice_visible` | verified in CI |
| UI-06 | S2:112-117 | Checkout modal opens when plus action clicked | `tests/external/browser/test_checkout.py::test_checkout_modal` | verified in CI |
| UI-07 | S2:118-124 | Modal presents generated dish and add button can be clicked | `tests/external/browser/test_checkout.py::test_checkout_modal` | verified in CI |
| UI-08 | S2:125-127 | Modal dish quantity becomes text 1 | `tests/external/browser/test_checkout.py::test_checkout_modal` | verified in CI |
| UI-09 | S2:128-134 | Submitting checkout closes modal | `tests/external/browser/test_checkout.py::test_checkout_modal` | verified in CI |
| UI-10 | S2:135 | Billing table row count increases by one after checkout | `tests/external/browser/test_checkout.py::test_checkout_modal` | verified in CI |
| UI-11 | S2:136-140 | New invoice displayed price contains 12.50 or 12,50 | `tests/external/browser/test_checkout.py::test_checkout_modal` | verified in CI |
| UI-12 | S2:143-147 | Logout clears localStorage authToken | `tests/external/browser/test_logout.py::test_logout_and_protected_route` | verified in CI |
| UI-13 | S2:148-150 | Direct navigation to protected billing route redirects to /login | `tests/external/browser/test_logout.py::test_logout_and_protected_route` | verified in CI |
| UI-14 | S2:152-153 | Waiter login through actual form reaches message view and visible Billing link | `tests/external/browser/test_user_navigation.py::test_waiter_navigation` | verified in CI |
| UI-15 | S2:154-155 | Waiter does not see visible Users navigation link | `tests/external/browser/test_user_navigation.py::test_waiter_navigation` | verified in CI |
| UI-16 | S2:156-162 | Opening /users as waiter does not render recognized administrator user-controls header; this is a UI negative check, NOT a direct HTTP 403 assertion | `tests/external/browser/test_user_navigation.py::test_waiter_navigation` | verified in CI |
| UI-17 | S2:163-165 | Waiter /billing displays at least the expected invoice row count | `tests/external/browser/test_user_navigation.py::test_waiter_billing` | verified in CI |
| UI-18 | S2:29-53 | On login timeout, diagnostic includes route, boolean token presence, alerts, auth-resource status/duration and severe console errors; preserve intent but sanitize all diagnostics | `tests/external/support/browser_diagnostics.py::capture_login_failure` | verified in CI |
| UI-19 | S2:78-90,166-167 | Headless Chrome configuration and unconditional driver.quit teardown; new fixture permits headed locally and headless in CI | `tests/external/browser/conftest.py::browser` | headless verified; local headed pending |
| ENV-01 | S1:21-27 | Fixed base URL, Compose command, DB identifiers and test emails become validated per-run configuration | `tests/external/support/config.py::load_run_config` | verified in CI |
| ENV-02 | S1:30-32 | Old GITHUB_ACTIONS/CI_DISPOSABLE_STACK guard replaced only after identity-negative tests pass | `tests/framework/test_environment_safety.py` | verified in CI |
| ENV-03 | S1:35-55 | SQL/Compose subprocess wrappers removed from external suite; infra-only command failures remain fatal and do not echo SQL with passwords | `scripts/test-e2e.sh` | verified in CI |
| ENV-04 | S1:58-114 | HTTP helper handles expected response status and JSON conversion, connection and request timeout 20s; new reusable client preserves these semantics | `tests/external/support/api_client.py::ApiClient.request` | verified in CI |
| ENV-05 | S1:117-125 | Readiness retries up to 60 times with 2-second delay, validating GET / HTTP 200 and anonymous users HTTP 401 before use | `scripts/test-e2e.sh` | verified in CI |
| ENV-06 | S1:128-142 | Generate random credentials and seed initial administrator using pgcrypto bcrypt in verified disposable database; later waiter creation through protected POST /api/v1/users | `scripts/test-e2e.sh` | verified in CI |
| ENV-07 | S1:228-239 | Direct-backend endpoint currently hardcoded to 127.0.0.1:8080; successor discovers verified loopback endpoint | `tests/external/support/config.py::load_run_config` | verified in CI |
| ENV-08 | S1:337-341 | Browser acceptance invoked by API main(); successor removes import/call and uses independently collected pytest cases | `tests/framework/test_dependency_rules.py::TestExternalDependencyRules.test_api_and_browser_tests_never_import_each_other_or_test_cases` | verified in CI |
| ENV-09 | S1:343-344 | Direct SQL blocked flag update replaced by existing administrator PUT endpoint; retrieve generated waiter ID from admin GET /api/v1/users | `tests/external/api/test_authorization.py::test_blocked_user_token_revocation` | verified in CI |
| ENV-10 | S2:87-89 | Old Chrome and driver provisioning relies on GitHub runner; successor records controlled Chrome/driver compatibility | `tests/external/support/browser_factory.py::create_browser` | headless verified; local headed pending |
| ENV-11 | S3:267-279 | CI checks Compose validity, builds both images and starts full stack | `scripts/test-e2e.sh` | verified in CI |
| ENV-12 | S3:317-328 | CI installs selenium==4.38.0 then executes old Python main(); replace with locked pytest and unchanged local test source | `.github/workflows/tfas-gate7-repeatability.yml` | dual-run (retirement blocked) |
| ENV-13 | S3:330-332 | Old CI cleanup uses down -v --remove-orphans; successor performs project-identity-verified scoped resource cleanup | `scripts/test-e2e.sh` | dual-run (retirement blocked) |
| REC-01 | S1:153-156 | Invoice ID must consist only of decimal digits before recovery SQL | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| REC-02 | S1:158-171 | Source DB has exactly one each matching admin, waiter, dish and reservation | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| REC-03 | S1:158-171 | Source DB has exactly one matching bill with OCTET_LENGTH(pdf)>100 and exactly two purchases for invoice | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| REC-04 | S1:175-176 | pg_dump -Fc archive made from disposable application DB within PostgreSQL container | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| REC-05 | S1:177-180 | Created separate named restore DB then pg_restore --exit-on-error --no-owner | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| REC-06 | S1:181-184 | Restored DB matches same expected six COUNT conditions; current check does NOT compare PDF bytes or full record equality | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| REC-07 | S3:297-302 | CI inserts synthetic persistence-only row into disposable PostgreSQL | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| REC-08 | S3:303-315 | CI down without -v and up without rebuild, waits for pg_isready, confirms persisted synthetic row count=1 | `scripts/test-recovery.sh` | Ubuntu verified; Windows pending |
| GATE-01 | S3:20-55 | Java 21 backend Maven clean verify against CI Postgres service | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-02 | S3:59-86 | Fresh database Flyway 10.20 migration | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-03 | S3:88-105 | Repeat migration without change; check history and insert synthetic row | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-04 | S3:108-147 | Build current backend and verify it starts against Flyway fresh schema | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-05 | S3:149-203 | Checkout pinned legacy SHA, build old backend and generate previous-version schema with Hibernate | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-06 | S3:204-219 | Insert legacy invoice 12345; baseline old schema and migrate forward | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-07 | S3:221-227 | Verify legacy invoice preserved, uniqueness index exists and invoice sequence nextval greater than 12345 | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-08 | S3:229-257 | Verify current backend starts against upgraded legacy schema | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-09 | S3:260-295 | CI validates Compose, builds both images, frontend 200 and anonymous protected API 401 | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-10 | S3:297-332 | Container job retains persistence probe, Selenium/API business flows, restore and eventual safe scoped cleanup | `.github/workflows/production-readiness-ci.yml` | retained and green |
| GATE-11 | S3:334-358 | Node 20 npm ci, Angular production build and Jasmine/Karma ChromeHeadless | `.github/workflows/production-readiness-ci.yml` | retained and green |

## Build dependency resilience exception

The only backend-path change permitted by the WP-08 read-only branch audit is
`backend/Dockerfile`: its Maven dependency-prefetch layer now uses
`-U` and at most four bounded attempts (15/30/45-second backoff) because
GitHub Actions evidence showed Maven Central returning HTTP 429 while several
independent disposable stacks built concurrently. The Java source tree,
application dependencies, frontend source, runtime configuration and database
schema are unchanged. The later `clean package -DskipTests` command and final
runtime image remain the same. The audit allowlists exactly this Dockerfile;
all other backend/frontend paths remain prohibited.

## Cutover conditions and explicitly withheld actions

- [x] Source-to-owner mapping for all 79 frozen obligations; owners are actual paths/functions, checked by Gate 8 source tests.
- [x] API 28 and UI 19 behavioral obligations have black-box successor tests or support contracts with live Ubuntu CI evidence, while backend/frontend/Flyway stay in their original toolchains.
- [x] Recovery 8 obligations have separate infra-owned Ubuntu live evidence.
- [x] Three fresh Ubuntu full-suite runs are green and produce sanitized JUnit artifacts; environment safety checks reject unverified targets.
- [x] Original four CI jobs remain represented and green; new workflows are additional and non-deploying.
- [ ] **Native Windows Docker Desktop** full-suite execution and actual **headed Chrome** debugger acceptance (WP-07). Keep WP-07 open as explicitly requested.
- [x] Independently recorded single-node/reordered test execution, redacted failure-injection review and API/browser extension exercise at `fb57721` (Gate 2 and Gate 8).
- [ ] Owner approval to retire legacy scripts and switch the original container job to identity-guarded pytest/recovery execution. Do not remove the GitHub Actions-only safety guard beforehand.
- [ ] Final branch diff/commit audit on the **exact cutover commit**, followed by separate merge/deployment authorization if ever requested.

**Explicitly retained (read-only original CI behavior):** `scripts/ci/disposable_full_stack_smoke.py`, `scripts/ci/disposable_browser_smoke.py`, and `.github/workflows/production-readiness-ci.yml`. Legacy retirement and workflow replacement are deferred, not silently counted as complete. The [staging acceptance requirements](../staging-acceptance.md) and [production release requirements](../production-release.md) are separate and unchanged by this testing migration.
