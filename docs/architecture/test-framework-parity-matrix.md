# TFAS-001 — Frozen Source Assertion-to-Successor Traceability Matrix (Gate 1)

**Version:** 1.0 — Static baseline reviewed against source, successor tests NOT yet implemented  
**Date:** 2026-12-08  
**Working branch:** deployment/production-readiness  
**Inspected source revision:** e8cc05df7d217703ad5227fdd6b8c6d1549d6207  
**Functional code baseline:** 741efe03d689ac3ea01a03bba0e2c2e9cc8e8488  
**Reference green CI:** [run 48098635816](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48098635816) (4/4 jobs)  
**Governing specification:** [TFAS-001](test-framework-architecture-specification.md) · [ADRs](test-framework-adrs.md)

This is the **Gate 1 frozen static source inventory**, not proof of parity after implementation. Every row below is one source-grounded behavioral assertion, supporting contract or quality gate mapped to exactly one candidate successor owner. Several related source assertions may intentionally share one pytest test case; the mapping is one-source-obligation-to-one-target-owner, *not* an invented claim that every atomic assertion requires its own Python test function.

**Source identifiers:**

- **S1** — [scripts/ci/disposable_full_stack_smoke.py](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/scripts/ci/disposable_full_stack_smoke.py) (blob \`7bc2733886ec1a785ed5a42ca1e000157c82a1f5\`)
- **S2** — [scripts/ci/disposable_browser_smoke.py](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/scripts/ci/disposable_browser_smoke.py) (blob \`735037fba2513696215ebd5917802e83e63815b1\`)
- **S3** — [.github/workflows/production-readiness-ci.yml](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/.github/workflows/production-readiness-ci.yml) (blob \`6167cc29260a54c700f2d010471d47ac3968e3ff\`)

**Classification:** API-* = Python pytest API; UI-* = Python pytest Selenium; ENV-* = support/isolated infrastructure and lifecycle; REC-* = infrastructure PostgreSQL recovery; GATE-* = established CI quality gates. Future successor locations/names are **proposals**, not existing files, executable node IDs or test results.


## A. Existing API/HTTP behavioral assertions

| ID | Frozen source lines | Exact existing obligation or preserved contract | Proposed successor owner and test/check ID |
| --- | --- | --- | --- |
| API-01 | S1:193-194 | Incorrect administrator password returns HTTP 401 | `tests/external/api/test_authentication.py::test_wrong_password` |
| API-02 | S1:199-204 | Browser-visible Origin request through Nginx returns HTTP 200 for authentication | `tests/external/api/test_authentication.py::test_same_origin_login` |
| API-03 | S1:204-205 | Same-origin authentication yields a three-part compact JWT (format only) | `tests/external/api/test_authentication.py::test_same_origin_login` |
| API-04 | S1:206-210 | Untrusted Origin authentication request returns HTTP 403 | `tests/external/api/test_authentication.py::test_untrusted_origin_rejected` |
| API-05 | S1:145-150,213-214 | Valid administrator and waiter credentials each yield HTTP 200 and JWT compact format | `tests/external/api/test_authentication.py::test_admin_and_waiter_login` |
| API-06 | S1:217-223 | Decoded JWT subject equals the matching administrator/waiter email (payload inspection, not proof of cryptographic verification) | `tests/external/api/test_authentication.py::test_login_token_subjects` |
| API-07 | S1:225 | Authenticated waiter GET /api/v1/messages succeeds with HTTP 200 | `tests/external/api/test_authorization.py::test_permitted_roles` |
| API-08 | S1:227 | Authenticated administrator GET /api/v1/users succeeds with HTTP 200 | `tests/external/api/test_authorization.py::test_permitted_roles` |
| API-09 | S1:229-243,350-352 | Waiter GET /api/v1/users returns HTTP 403 both via Nginx and directly to backend; deferred failures are still fatal | `tests/external/api/test_authorization.py::test_waiter_denials_proxy_and_direct` |
| API-10 | S1:229-243,350-352 | Waiter POST /api/v1/tables returns HTTP 403 both via Nginx and directly to backend | `tests/external/api/test_authorization.py::test_waiter_denials_proxy_and_direct` |
| API-11 | S1:244-245 | Anonymous POST /api/v1/tables returns HTTP 401 | `tests/external/api/test_authorization.py::test_anonymous_table_create_rejected` |
| API-12 | S1:248-252 | Administrator POST /api/v1/dishes returns HTTP 201 and a parseable dish ID | `tests/external/api/test_catalog.py::test_dish_and_table_creation` |
| API-13 | S1:254-263 | Administrator creates two tables with HTTP 200 each | `tests/external/api/test_catalog.py::test_dish_and_table_creation` |
| API-14 | S1:264-265 | Two created tables have distinct identities | `tests/external/api/test_catalog.py::test_dish_and_table_creation` |
| API-15 | S1:268-285 | Waiter POST multi-table reservation succeeds HTTP 201 with 2 tables and six guests at future Vienna-local time | `tests/external/api/test_reservations.py::test_multitable_reservation` |
| API-16 | S1:286-287 | Conflicting reservation on same tables and times returns HTTP 422 | `tests/external/api/test_reservations.py::test_reservation_collision` |
| API-17 | S1:288-289 | PATCH attempted deactivation of reserved table returns HTTP 409 | `tests/external/api/test_reservations.py::test_reserved_table_cannot_deactivate` |
| API-18 | S1:290-294 | GET original reservation returns HTTP 200 and preserves original ID and two table associations | `tests/external/api/test_reservations.py::test_reserved_table_cannot_deactivate` |
| API-19 | S1:297-307,312-313 | First checkout POST /api/v1/bills returns HTTP 200, list has 2 purchase records | `tests/external/api/test_billing.py::test_idempotent_checkout` |
| API-20 | S1:297-313 | Second checkout with same Idempotency-Key/body returns HTTP 200 and exactly the original purchase result | `tests/external/api/test_billing.py::test_idempotent_checkout` |
| API-21 | S1:314-316 | Both purchased items reference the same invoice ID | `tests/external/api/test_billing.py::test_idempotent_checkout` |
| API-22 | S1:317-319 | Same idempotency key with altered dish list returns HTTP 409 | `tests/external/api/test_billing.py::test_idempotency_payload_conflict` |
| API-23 | S1:321-323 | GET invoice by ID returns HTTP 200 | `tests/external/api/test_billing.py::test_invoice_pdf_and_total` |
| API-24 | S1:324-329 | Invoice pdf field is a string containing valid base64, decoded bytes begin %PDF- and length is greater than 100; NOT full PDF validation | `tests/external/api/test_billing.py::test_invoice_pdf_and_total` |
| API-25 | S1:330-331 | Invoice totalCost differs from 25.0 by no more than 0.001 | `tests/external/api/test_billing.py::test_invoice_pdf_and_total` |
| API-26 | S1:332-334 | Administrator GET /api/v1/bills returns HTTP 200 and exactly one listing record has the invoice ID | `tests/external/api/test_billing.py::test_invoice_list_uniqueness` |
| API-27 | S1:343-346 | Previously issued waiter JWT rejected with HTTP 401 after blocking account | `tests/external/api/test_authorization.py::test_blocked_user_token_revocation` |
| API-28 | S1:346 | Existing administrator JWT still permits GET messages with HTTP 200 | `tests/external/api/test_authorization.py::test_blocked_user_token_revocation` |

## B. Existing browser/Selenium assertions and support contracts

| ID | Frozen source lines | Exact existing obligation or preserved contract | Proposed successor owner and test/check ID |
| --- | --- | --- | --- |
| UI-01 | S2:21-28,92 | Actual Angular /login screen loads; username/password fields are entered and login button clicked; route becomes /message | `tests/external/browser/test_login.py::test_admin_login` |
| UI-02 | S2:54-56 | After login, a nonempty authToken key exists in localStorage (value is not printed) | `tests/external/browser/test_login.py::test_admin_login` |
| UI-03 | S2:92-94 | Administrator navigation exposes visible Users link | `tests/external/browser/test_login.py::test_admin_login` |
| UI-04 | S2:96-101 | Admin /users table includes generated administrator email | `tests/external/browser/test_user_navigation.py::test_admin_user_list` |
| UI-05 | S2:103-109 | Admin /billing table includes precreated invoice identifier | `tests/external/browser/test_checkout.py::test_preexisting_invoice_visible` |
| UI-06 | S2:112-117 | Checkout modal opens when plus action clicked | `tests/external/browser/test_checkout.py::test_checkout_modal` |
| UI-07 | S2:118-124 | Modal presents generated dish and add button can be clicked | `tests/external/browser/test_checkout.py::test_checkout_modal` |
| UI-08 | S2:125-127 | Modal dish quantity becomes text 1 | `tests/external/browser/test_checkout.py::test_checkout_modal` |
| UI-09 | S2:128-134 | Submitting checkout closes modal | `tests/external/browser/test_checkout.py::test_checkout_modal` |
| UI-10 | S2:135 | Billing table row count increases by one after checkout | `tests/external/browser/test_checkout.py::test_checkout_modal` |
| UI-11 | S2:136-140 | New invoice displayed price contains 12.50 or 12,50 | `tests/external/browser/test_checkout.py::test_checkout_modal` |
| UI-12 | S2:143-147 | Logout clears localStorage authToken | `tests/external/browser/test_logout.py::test_logout_and_protected_route` |
| UI-13 | S2:148-150 | Direct navigation to protected billing route redirects to /login | `tests/external/browser/test_logout.py::test_logout_and_protected_route` |
| UI-14 | S2:152-153 | Waiter login through actual form reaches message view and visible Billing link | `tests/external/browser/test_user_navigation.py::test_waiter_navigation` |
| UI-15 | S2:154-155 | Waiter does not see visible Users navigation link | `tests/external/browser/test_user_navigation.py::test_waiter_navigation` |
| UI-16 | S2:156-162 | Opening /users as waiter does not render recognized administrator user-controls header; this is a UI negative check, NOT a direct HTTP 403 assertion | `tests/external/browser/test_user_navigation.py::test_waiter_navigation` |
| UI-17 | S2:163-165 | Waiter /billing displays at least the expected invoice row count | `tests/external/browser/test_user_navigation.py::test_waiter_billing` |
| UI-18 | S2:29-53 | On login timeout, diagnostic includes route, boolean token presence, alerts, auth-resource status/duration and severe console errors; preserve intent but sanitize all diagnostics | `tests/external/support/browser_diagnostics.py::capture_login_failure` |
| UI-19 | S2:78-90,166-167 | Headless Chrome configuration and unconditional driver.quit teardown; new fixture permits headed locally and headless in CI | `tests/external/support/browser_factory.py::browser_fixture` |

## C. Current infrastructure, bootstrap and runtime contracts

| ID | Frozen source lines | Exact existing obligation or preserved contract | Proposed successor owner and test/check ID |
| --- | --- | --- | --- |
| ENV-01 | S1:21-27 | Fixed base URL, Compose command, DB identifiers and test emails become validated per-run configuration | `infra/testing/lifecycle::generate_and_verify_manifest` |
| ENV-02 | S1:30-32 | Old GITHUB_ACTIONS/CI_DISPOSABLE_STACK guard replaced only after identity-negative tests pass | `infra/testing/safety::verify_disposable_target` |
| ENV-03 | S1:35-55 | SQL/Compose subprocess wrappers removed from external suite; infra-only command failures remain fatal and do not echo SQL with passwords | `infra/testing/bootstrap::restricted_database_commands` |
| ENV-04 | S1:58-114 | HTTP helper handles expected response status and JSON conversion, connection and request timeout 20s; new reusable client preserves these semantics | `tests/external/support/api_client.py::request_and_assert_status` |
| ENV-05 | S1:117-125 | Readiness retries up to 60 times with 2-second delay, validating GET / HTTP 200 and anonymous users HTTP 401 before use | `infra/testing/lifecycle::wait_until_ready` |
| ENV-06 | S1:128-142 | Generate random credentials and seed initial administrator using pgcrypto bcrypt in verified disposable database; later waiter creation through protected POST /api/v1/users | `infra/testing/bootstrap::create_initial_administrator` |
| ENV-07 | S1:228-239 | Direct-backend endpoint currently hardcoded to 127.0.0.1:8080; successor discovers verified loopback endpoint | `infra/testing/lifecycle::discover_backend_url` |
| ENV-08 | S1:337-341 | Browser acceptance invoked by API main(); successor removes import/call and uses independently collected pytest cases | `tests/framework/test_dependency_rules.py::test_no_cross_suite_invocation` |
| ENV-09 | S1:343-344 | Direct SQL blocked flag update replaced by existing administrator PUT endpoint; retrieve generated waiter ID from admin GET /api/v1/users | `tests/external/support/data_factories.py::block_user_via_admin_api` |
| ENV-10 | S2:87-89 | Old Chrome and driver provisioning relies on GitHub runner; successor records controlled Chrome/driver compatibility | `tests/external/support/browser_factory.py::create_webdriver` |
| ENV-11 | S3:267-279 | CI checks Compose validity, builds both images and starts full stack | `infra/testing/lifecycle::start_verified_stack` |
| ENV-12 | S3:317-328 | CI installs selenium==4.38.0 then executes old Python main(); replace with locked pytest and unchanged local test source | `.github/workflows/production-readiness-ci.yml::external_pytest_steps` |
| ENV-13 | S3:330-332 | Old CI cleanup uses down -v --remove-orphans; successor performs project-identity-verified scoped resource cleanup | `infra/testing/lifecycle::stop_verified_stack` |

## D. Persistence and database recovery assertions

| ID | Frozen source lines | Exact existing obligation or preserved contract | Proposed successor owner and test/check ID |
| --- | --- | --- | --- |
| REC-01 | S1:153-156 | Invoice ID must consist only of decimal digits before recovery SQL | `infra/testing/recovery::verify_invoice_identifier` |
| REC-02 | S1:158-171 | Source DB has exactly one each matching admin, waiter, dish and reservation | `infra/testing/recovery::verify_source_records` |
| REC-03 | S1:158-171 | Source DB has exactly one matching bill with OCTET_LENGTH(pdf)>100 and exactly two purchases for invoice | `infra/testing/recovery::verify_source_records` |
| REC-04 | S1:175-176 | pg_dump -Fc archive made from disposable application DB within PostgreSQL container | `infra/testing/recovery::dump_test_database` |
| REC-05 | S1:177-180 | Created separate named restore DB then pg_restore --exit-on-error --no-owner | `infra/testing/recovery::restore_to_separate_database` |
| REC-06 | S1:181-184 | Restored DB matches same expected six COUNT conditions; current check does NOT compare PDF bytes or full record equality | `infra/testing/recovery::verify_restored_counts` |
| REC-07 | S3:297-302 | CI inserts synthetic persistence-only row into disposable PostgreSQL | `infra/testing/recovery::seed_persistence_probe` |
| REC-08 | S3:303-315 | CI down without -v and up without rebuild, waits for pg_isready, confirms persisted synthetic row count=1 | `infra/testing/recovery::verify_recreate_persistence` |

## E. Existing independent CI gates

| ID | Frozen source lines | Exact existing obligation or preserved contract | Proposed successor owner and test/check ID |
| --- | --- | --- | --- |
| GATE-01 | S3:20-55 | Java 21 backend Maven clean verify against CI Postgres service | `.github/workflows/production-readiness-ci.yml::backend` |
| GATE-02 | S3:59-86 | Fresh database Flyway 10.20 migration | `.github/workflows/production-readiness-ci.yml::migrations` |
| GATE-03 | S3:88-105 | Repeat migration without change; check history and insert synthetic row | `.github/workflows/production-readiness-ci.yml::migrations` |
| GATE-04 | S3:108-147 | Build current backend and verify it starts against Flyway fresh schema | `.github/workflows/production-readiness-ci.yml::migrations` |
| GATE-05 | S3:149-203 | Checkout pinned legacy SHA, build old backend and generate previous-version schema with Hibernate | `.github/workflows/production-readiness-ci.yml::migrations` |
| GATE-06 | S3:204-219 | Insert legacy invoice 12345; baseline old schema and migrate forward | `.github/workflows/production-readiness-ci.yml::migrations` |
| GATE-07 | S3:221-227 | Verify legacy invoice preserved, uniqueness index exists and invoice sequence nextval greater than 12345 | `.github/workflows/production-readiness-ci.yml::migrations` |
| GATE-08 | S3:229-257 | Verify current backend starts against upgraded legacy schema | `.github/workflows/production-readiness-ci.yml::migrations` |
| GATE-09 | S3:260-295 | CI validates Compose, builds both images, frontend 200 and anonymous protected API 401 | `.github/workflows/production-readiness-ci.yml::container-images` |
| GATE-10 | S3:297-332 | Container job retains persistence probe, Selenium/API business flows, restore and eventual safe scoped cleanup | `.github/workflows/production-readiness-ci.yml::container-images` |
| GATE-11 | S3:334-358 | Node 20 npm ci, Angular production build and Jasmine/Karma ChromeHeadless | `.github/workflows/production-readiness-ci.yml::frontend` |


## F. Source-derived findings and migration hazards

**F-01 — Registered user fixture is not a drop-in replacement for SQL.** The current S1 script seeds both administrator and waiter directly by SQL. The current backend \`UserEndpoint.java\` exposes administrator-only \`POST /api/v1/users\` with \`201 Created\` and **void response**, so this endpoint does **not** return the created user's ID. \`CustomUserDetailService.registerNewUser\` validates nonempty first name, last name, email, password and SSNR, enforces email/SSNR uniqueness, and resets any supplied ID to null. \`UserRegisterDto\` annotates \`id\` with \`@NotNull\`, but the inspected registration endpoint accepts \`@RequestBody\` without \`@Valid\`; do **not** assume an incoming ID is mandatory or accepted. The proposed waiter factory must generate unique synthetic SSNR and email, create through admin API and fetch the created ID through \`GET /api/v1/users\` before invoking \`PUT /api/v1/users/changeUserBlockedValue/{id}\`. Verify end-to-end before claiming parity. There is no reason to introduce a test-only production endpoint.

**F-02 — Actual CORS origin is required.** S1 same-origin HTTP request includes \`Origin: http://127.0.0.1:4200\`, and the current Nginx proxy forwards \`Host $http_host\`. The planned dynamically published frontend port must be reflected in the Origin header; preserve 200/403 expectations without treating all origin failures as browser failures.

**F-03 — Existing PDF assertions are limited.** S1 proves valid base64, \`%PDF-\` file header and file length >100; source/restore SQL only checks \`OCTET_LENGTH(pdf)>100\` and record counts. Neither a fully parseable PDF nor byte-for-byte identical restore is proven. Such enhancements may be proposed separately; never misreport them as existing test parity.

**F-04 — Role denial is deferred.** S1 collects four proxy/direct waiter 403 mismatches and fails only at the end. Replacement assertions should fail locally in the specific case without relaxing any expected status.

**F-05 — UI route guard assertion is weak.** S2 waiter navigation to \`/users\` only checks absence of recognized admin controls after document readiness. This is not equivalent to a direct backend authorization assertion. Strengthening may be considered, but its original baseline must not be overstated.

**F-06 — Time and test identities.** S1 uses Vienna-local future reservation values converted to naive timestamps (via \`replace(tzinfo=None)\`) and static test table numbers/emails. Successors must preserve API time semantics but generate unique run/test identities and avoid collisions. Date rollover/DST stability needs explicit tests, not guesses about backend semantics.

**F-07 — Existing CI is not fully portable.** S3 uses fixed published ports, GitHub-hosted Chrome with an installed Selenium 4.38.0, and generic \`docker compose ... down -v\` in disposable CI. These commands do not make safe local execution. Separate test-only Compose, verified identity and scoped teardown come first.

**F-08 — Current baseline does not cover everything.** JWT expiry, concurrent reservation contention, browser compatibility matrix, production database restoration and byte-for-byte document verification are *not* established by the current Python scripts. New test requirements must be separately scoped and should not be counted as preserved coverage.

**F-09 — Permission checks are not seed constraints.** Admin-only \`GET /api/v1/users\`, \`POST /api/v1/users\` and block endpoint are verified in current backend source. Fixture creation must respect the real registration validation and should not make unverified assumptions about DTO validation annotations.

## G. Gate 1 exit evidence and Gate 2 contract

### Completed static evidence

- [x] Reopened all three original source files at the frozen revision and inspected behavior and control flow.
- [x] Cross-referenced every externally asserted business route, Selenium flow, SQL/recovery action and distinct CI quality gate with exactly one candidate successor responsibility.
- [x] Distinguished existing checks from stronger future aspirations (for example PDF byte equality and JWT expiration).
- [x] Recorded implementation risks for registration, CORS/proxy origin, role-denial semantics and legacy database operations.
- [x] Fixed source revision and blob SHAs for repeatable comparison.

### Not yet completed — do not claim implemented coverage

- [ ] Successor pytest modules, named functions and infrastructure checks created.
- [ ] Fresh disposable test environment with safety-negative tests accepted.
- [ ] Each successor verified locally by test node ID and debugger.
- [ ] Comparative assertion-level parity from runtime evidence and CI.
- [ ] Obsolete scripts removed **only** after final parity and safety verification.

**Gate 1 result:** Static source ownership/traceability baseline completed. Runtime parity and test isolation remain unverified and belong to later gates. The original source scripts must remain intact until the cutover gate.

**Next gate:** WP-02 / Gate 2 — implement only dedicated isolated test environment and safety guards. Explicit safety-negative tests must pass before any destructive local run. No \`GITHUB_ACTIONS=true\` spoofing, no developer \`.env\` reuse and no broad Docker volume cleanup. Preserve the normal Compose file and existing CI behavior until the replacement infrastructure has been tested.

## References

- [TFAS-001](test-framework-architecture-specification.md)
- [ADR register](test-framework-adrs.md)
- [Engineering handoff](../handoffs/2026-12-08-testing-architecture-handoff.md)
- [Staging acceptance boundaries](../staging-acceptance.md)


## Implementation traceability addendum (WP-08)

The 79 rows above are a deliberately **frozen source inventory**, including the original proposed successor identifiers. The source contracts and references have not been rewritten. The [WP-08 cutover ledger](test-framework-cutover-ledger.md) resolves every row to an actually present successor path/function, cites passing Ubuntu CI evidence, and explicitly records dual-run CI boundaries and outstanding native Windows acceptance. Legacy smoke retirement remains blocked until the remaining gate is satisfied and the owner authorizes cutover.
