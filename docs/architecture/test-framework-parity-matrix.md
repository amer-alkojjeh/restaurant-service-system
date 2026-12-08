# TFAS-001 — Existing Test Assertions and Ownership Matrix (Gate 1 Inventory)

**Version:** 0.1 — Source-grounded initial inventory; successor cases not yet implemented  
**Date:** 2026-12-08  
**Working branch:** deployment/production-readiness  
**Inspected source revision:** e8cc05df7d217703ad5227fdd6b8c6d1549d6207  
**Functional code baseline:** 741efe03d689ac3ea01a03bba0e2c2e9cc8e8488  
**Reference CI:** [run 48098635816](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48098635816)  
**Governing document:** [TFAS-001](test-framework-architecture-specification.md)

This document maps verified existing behavior to *proposed* successor ownership. It is not evidence that successor tests exist, and does not change the actual test suite. Final Gate 1 acceptance requires explicitly confirming all assertions/side effects against the complete original scripts and attaching successor pytest node IDs or infrastructure check names as they are introduced. Source line numbers below refer to the **inspected revision**, not to future modified files.

## Source inventory

| ID | Verified source | Present implementation |
| --- | --- | --- |
| S1 | [disposable_full_stack_smoke.py](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/scripts/ci/disposable_full_stack_smoke.py) | 357 lines; HTTP/business tests plus SQL provisioning, Selenium invocation, DB recovery |
| S2 | [disposable_browser_smoke.py](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/scripts/ci/disposable_browser_smoke.py) | 167 lines; actual Chrome browser interactions and assertions |
| S3 | [production-readiness-ci.yml](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/.github/workflows/production-readiness-ci.yml) | 359 lines; backend/frontend/Flyway/container gates, persistence, browser, recovery |
| S4 | [UserEndpoint.java](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/backend/src/main/java/com/spring/restaurant/backend/endpoint/UserEndpoint.java) | Admin-only user-create, user-list, change-blocked status and other endpoints |
| S5 | [nginx.conf](https://github.com/amer-alkojjeh/restaurant-service-system/blob/e8cc05df7d217703ad5227fdd6b8c6d1549d6207/frontend/nginx.conf) | Proxy passes Host as $http_host to preserve public origin port |

## A. External API and HTTP behavior — preserve in pytest API suite

| Test ID | Source lines (S1) | Existing verified check / expectation | Target owner | Candidate successor |
| --- | --- | --- | --- | --- |
| API-01 | 117–125, 187–190 | Frontend root returns 200, anonymous /api/v1/users returns 401, stack becomes ready through Nginx | Environment readiness + HTTP smoke | test_proxy_routing |
| API-02 | 192–194 | Wrong admin password receives 401 | Python API | test_wrong_credentials_rejected |
| API-03 | 199–205 | POST authentication with actual browser Origin succeeds with 200 and compact JWT | Python API | test_same_origin_authentication |
| API-04 | 206–211 | Foreign Origin https://untrusted.example.invalid receives 403 | Python API | test_untrusted_origin_denied |
| API-05 | 213–223 | Admin/waiter JWTs have three compact components and payload subject matches requested identities | Python API | test_auth_token_subjects |
| API-06 | 225–227 | Waiter can read permitted /api/v1/messages; administrator can read /api/v1/users | Python API | test_permitted_role_routes |
| API-07 | 228–243 | Waiter GET /api/v1/users is denied 403 through both proxy and direct backend; denied POST /api/v1/tables similarly; mismatches fail at end | Python API | test_forbidden_role_routes_proxy_and_direct |
| API-08 | 244–246 | Anonymous POST /api/v1/tables returns 401 | Python API | test_anonymous_write_denied |
| API-09 | 248–266 | Administrator creates dish (201), creates two tables (200), new table IDs differ | Python API | test_create_catalog_and_tables |
| API-10 | 268–285 | Reservation uses future Vienna-local window; waiter creates two-table booking (201) | Python API | test_multi_table_reservation |
| API-11 | 286–287 | Overlapping multi-table booking rejected (422) | Python API | test_reservation_collision |
| API-12 | 288–295 | Deactivating reserved table rejected (409); original booking ID and two table associations retained | Python API | test_reserved_table_deactivation_guard |
| API-13 | 297–315 | Checkout creates two purchases (200); retry with same Idempotency-Key returns identical result; purchase entries share invoice ID | Python API | test_checkout_idempotent_retry |
| API-14 | 317–319 | Same idempotency key with changed purchase request receives 409 | Python API | test_checkout_key_payload_mismatch |
| API-15 | 321–329 | Bill lookup succeeds; PDF field is valid base64, decodes to %PDF- header and length >100 | Python API | test_invoice_pdf |
| API-16 | 330–334 | Total amount equals 25.0 and admin invoice listing contains exactly one matching invoice | Python API | test_invoice_total_and_uniqueness |
| API-17 | 343–347 | Previously issued blocked waiter token now gets 401; administrator token remains valid (200) | Python API | test_blocked_user_token_revocation |
| API-18 | 350–353 | Accumulated proxied/direct role status discrepancies turn the smoke result into failure | Python API | incorporated into API-07 as per-case assertions |

**Regression note:** API-03 and API-04 caught a real Nginx/Spring same-origin CORS regression. The successor MUST use the actual dynamically discovered browser-visible origin, including its port. API-07 must retain the direct-backend-vs-proxy comparison through verified loopback endpoints.

**Behavioral limitation:** Current script does not prove JWT expiry handling; do not describe that as existing parity coverage. New assertions outside the baseline require a separate explicit scope decision.

## B. External browser behavior — preserve in independent pytest Selenium cases

| Test ID | Source lines (S2) | Existing verified check / expectation | Target owner | Candidate successor |
| --- | --- | --- | --- | --- |
| UI-01 | 21–56, 90–94 | Enter administrator email/password into Angular login form; route becomes /message and token exists in localStorage; admin sees Users navigation | Python browser | test_admin_login |
| UI-02 | 96–101 | Navigate to /users and find generated administrator in user list | Python browser | test_admin_user_listing |
| UI-03 | 103–109 | Navigate to /billing; invoice created through API fixture is visible | Python browser | test_existing_invoice_visible |
| UI-04 | 111–141 | Open actual checkout modal, select fixture dish, quantity becomes 1, submit, modal closes, invoice row count increases, displayed price is 12.50 or 12,50 | Python browser | test_checkout_modal |
| UI-05 | 143–150 | Logout clears stored auth token; navigating to protected billing redirects to /login | Python browser | test_logout_protected_route |
| UI-06 | 152–165 | Waiter sees Billing not Users; direct /users navigation lacks admin controls; billing list remains accessible | Python browser | test_waiter_role_navigation |
| UI-07 | 78–89, 166–167 | Chrome currently forced headless; Selenium driver always quit in finally | Python browser support | webdriver fixture with headed/headless and reliable teardown |
| UI-08 | 28–53 | Login timeout generates route/token-presence/error/HTTP resource/browser console diagnostics without printing JWT | Python browser support | sanitized login diagnostics helper |

**Dependency removal:** Currently S1 invokes browser_acceptance() at lines 337–341 after provisioning API-created invoice data. UI-01 through UI-06 must each acquire their own prerequisites through shared fixtures, not through prior business test executions.

## C. Test environment bootstrap and database recovery — move out of external tests

| Test/operation ID | Source | Current effect/check | Target owner | Successor check |
| --- | --- | --- | --- | --- |
| ENV-01 | S1:21–27 | Hard-coded 127.0.0.1:4200, database user/name and shared Compose command | Environment controller | Generated run manifest, verified identity, assigned loopback ports |
| ENV-02 | S1:30–32 | CI-only restriction through GITHUB_ACTIONS and CI_DISPOSABLE_STACK | Environment safety layer | Multi-factor disposable identity; remove CI-only guard only after negative tests pass |
| ENV-03 | S1:35–55 | SQL and Compose execution against Postgres service | Infra bootstrap/recovery support only | No SQL/Docker access from business tests |
| ENV-04 | S1:117–125 | Wait for browser-proxy root 200 and protected API 401 | Environment controller | Bounded readiness |
| ENV-05 | S1:128–142 | INSERT admin and waiter with random bcrypt passwords; pgcrypto extension | Infra bootstrap first admin; remaining users via REST fixture | Synthetic initial admin, subsequent waiter created by administrator HTTP endpoint |
| ENV-06 | S1:343–344 | UPDATE application_user blocked flag with SQL | Python API (business behavior via admin HTTP) | REST blocked status endpoint |
| REC-01 | S1:153–171 | Original DB SQL counts admin, waiter, dish, reservation, invoice with PDF bytes and purchase count | Infra recovery | Compare source DB business record signatures |
| REC-02 | S1:173–180 | pg_dump compressed archive, createdb separate restore DB, pg_restore with exit-on-error | Infra recovery | Independent isolated dump/restore |
| REC-03 | S1:181–184 | Restored data has expected counts and nonempty stored PDF | Infra recovery | Restore reconciliation with source |
| REC-04 | S3:297–315 | Insert synthetic persistence row, docker compose down (without -v), up, check row retained | Infra persistence | Dedicated test project retention check |
| REC-05 | S3:330–332 | CI cleanup down -v --remove-orphans | Scoped infra lifecycle | Scoped identity-verified test-only cleanup; never generic dev project down -v |

**Bootstrap caution:** The first-admin SQL exception is necessary for an empty admin-only API. Validate the existing UserRegisterDto/registration rules and obtain the created waiter ID from the published API before using the blocked-user endpoint. No application test-only privileged endpoint is proposed.

## D. Existing independent quality gates — preserve unchanged in ownership

| Gate ID | Source S3 | Current coverage | Target |
| --- | --- | --- | --- |
| GATE-BE | 20–58 | Java 21 backend Maven tests/package | Keep backend job |
| GATE-FLY | 59–259 | Fresh Flyway migration, previous-schema upgrade, preservation and app startup | Keep migrations job |
| GATE-CMP | 260–333 | Compose validation, image builds, full-stack routing, DB persistence, Python/browser/recovery checks | Keep job, replace only current test harness/orchestration with approved safe interfaces |
| GATE-FE | 334–359 | Angular dependency install, production bundle, Jasmine/Karma in ChromeHeadless | Keep frontend job |

**Validated baseline:** [run 48098635816](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48098635816) finished successfully on branch revision e8cc05d. Historical baseline recorded 226 passing backend tests. No additional green-run claim is made for implementation not yet completed.

## E. Current verification, unresolved checks and exit gate

- [x] Inventory identified current API business/security assertions and their source locations.
- [x] Inventory identified browser journeys, embedded fixtures and diagnostic/cleanup responsibilities.
- [x] Inventory separated infrastructure bootstrap, persistence and recovery from external test logic.
- [x] Inventory retained original four CI quality gates and CORS/direct proxy regression checks.
- [ ] Technical-owner review of source coverage mapping and any intentional behavior changes.
- [ ] Finalize one-to-one successor pytest node IDs and independent recovery check names during implementation.
- [ ] Demonstrate direct selection of each successor test and API/browser/recovery suite independence.
- [ ] Run equivalence comparison; confirm every original assertion is preserved, refined or explicitly waived.
- [ ] Retire original scripts only after approved parity verification and CI/local gate success.

No statements in this document imply that the new tests have been implemented or executed.

## Architecture references

- [TFAS-001](test-framework-architecture-specification.md)
- [ADR register](test-framework-adrs.md)
- [Engineering handoff](../handoffs/2026-12-08-testing-architecture-handoff.md)
- [Current staging acceptance boundary](../staging-acceptance.md)
