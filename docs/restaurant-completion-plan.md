# Restaurant Service System — Practical A–F Working Plan

> **Working reference for continuing the Restaurant Service System project**
>
> **Provenance:** Reconstructed on 21 December 2026 from the practical development sequence and evidence discussed on 18–20 December 2026. **Not a verbatim recovery of an independently approved original document.** The original architectural P0–P8 plan is separate background material; do not silently substitute it for this practical A–F working sequence.
>
> **Repository / branch:** `amer-alkojjeh/restaurant-service-system` · `testing/agentic-sdlc-platform`
>
> **Execution principle:** Preserve completed implementation. Before changing code, check the current OCI source and existing test evidence. Do not equate an unchecked item or missing acceptance record with an unimplemented feature. Record **implemented**, **tested**, and **accepted (GO)** separately. Never manufacture work to satisfy an old checklist.
>
> **Latest known working position:** Step A core reservation CRUD was implemented and passed disposable E2E testing. Step B B1–B6 are now implemented and regression-verified, including a targeted real-browser conflict-resolution journey (**Step B GO**). **A formal, comprehensive Step A GO decision was not documented.** Other A acceptance cases remain unconfirmed; they must not be presented as new defects.

## 1. Practical working sequence

| Step | Scope | Known position as of 21 December 2026 |
| --- | --- | --- |
| **Preparation — Protected verification infrastructure** | Ensure backend, frontend and disposable API/browser regression tests run safely on existing OCI infrastructure. Preserve persistent database volumes and application slots. | Substantial work completed; test runs recorded below. |
| **A — Reservations** | Correct and verify existing Add/Edit/Details/Cancel/Delete workflows, booking without saved Floorplan, form state, selection, filtering and lifecycle. | Core Create/Edit/Delete workflows implemented and E2E tested; exhaustive A acceptance not established. |
| **B — Tables and availability** | Service boundaries, backend availability and suggestions, null-coordinate handling, safe table lifecycle and frontend response. | **GO — B1–B6 implemented and verified on disposable backend, Angular and E2E runs (21 Dec 2026).** |
| **C — Floorplan** | Restore graphical editing, Save, serialization, reload, table identity and positioning; dispose graphical resources correctly. | **GO — verified:** 72/72 Angular and 29/29 fresh-build disposable E2E, including real drag/save/reload and reservation modal regression. |
| **D — Shared API contracts** | Align Angular and Spring Boot DTOs, table identity, time, validation and errors. | Reservation POST mapping corrected; broader contract status not established. |
| **E — Users / Authentication / Dishes / Messages** | Repair identified feature-specific authorization, UI-state and error handling problems. | Authenticated admin/waiter reservation workflows exercised; feature-specific acceptance not established. |
| **F — Billing** | Preserve existing checkout UI, reduce cross-feature coupling, verify idempotency, pricing, totals, invoices and PDF. | Backend pricing, invoice persistence and PDF text tests passed; UI integration acceptance not established. |
| **Final system verification** | Full regression, actual browser journeys, dependency/architecture checks, data integrity and isolated recovery evidence. | Not complete. |

**This table is the practical work sequence used in December 18–20 conversations, not a declaration that all dependencies are resolved.** The architectural P0–P8 phase breakdown and acceptance constraints still describe technical dependencies where relevant, but are not a second or replacement operational task queue.

## 2. Execution and acceptance rule for each step

1. Inspect the present code, relevant prior decisions and test evidence **before** declaring work incomplete.
2. Keep the existing UI and supported workflows. Correct only verified failures or agreed architectural defects; do not redesign unaffected components.
3. For each confirmed defect, capture a focused regression where feasible; ensure the test checks intended behavior rather than preserving the bug.
4. Run relevant unit/integration tests and full required regression suites; use real browser/API tests with **new, explicitly owned disposable data** when required.
5. Protect the OCI application slots, all persistent database volumes and unrelated infrastructure. Do not equate disposable tests with staging or production approval.
6. Record the exact revision, test/run reference, evidence and remaining risk. State **GO** only when the step's acceptance criteria are met; otherwise record the specific gap rather than repeating completed work.
7. Do not automatically create issues, change deployment settings, push unreviewed application changes or initiate destructive operations.

## 3. Step A — Reservations

**Goal:** Preserve the existing Add/Edit/Details modal and user interaction model, including guest fields, date/time selectors, table selection, Cancel and Add/Save; ensure Delete works in the surrounding existing workflow. Booking must work **without** a saved Floorplan.

**Agreed corrections / verification targets:**
- Eliminate mandatory layout loading from booking, with a working table-list fallback.
- Use instance-safe event handling; fix stale form values and initial/later RxJS filter emissions.
- Replace the one-millisecond clock loop with a controlled interval; clean subscriptions, canvas events and timers on destruction.
- Separate current selection from suggested, reserved and inactive states.
- Preserve form values and selection after failed submissions.
- Verify Add, Edit, Details, Cancel and Delete through the real application, including no-Floorplan and failure paths.
- Keep reservation business logic in the backend; reduce direct Floorplan/Fabric coupling without changing the user-facing modal.

**Implemented and verified evidence:**
- Angular → Spring Boot → disposable PostgreSQL browser/API reservation **Create/Edit/Delete** for administrator and waiter, with booking **without** a saved Floorplan.
- Disposable E2E run: **27/27 passed**, OCI job `164e735c9d214a61a9eb3f4eba1c379e`, run `tfas-852be4558fa59468`.
- Current OCI component code inspection found instance-level state, form values set before availability refresh, `BehaviorSubject`/`switchMap` filtering, a 1-second clock with destruction cleanup, table fallback UI, reserved/inactive selection prevention and error handlers that leave Add/Edit modals open.
- Reservation POST route mapping and concurrency regressions were also addressed. These tests are evidence for the tested cases, **not blanket sign-off on every A criterion**.

**Not yet comprehensively evidenced:** Details/Cancel browser journeys; failed-save browser recovery/selection retention; behavior with an existing saved graphical layout; remaining suggestion/timer subscription management and architectural decoupling. A recorded formal GO was not found.

**Working decision:** Do **not** rebuild or restart reservation CRUD. Preserve all verified changes while proceeding to B and revisit only specifically unaccepted A acceptance criteria.

## 4. Step B — Tables and reservation availability

**Goal:** Ensure the table lifecycle never silently destroys bookings; availability and table suggestions must match authoritative booking validation.

| Task | Agreed work | Current inspection |
| --- | --- | --- |
| **B1** | Replace direct coupling between concrete table and reservation services with defined interfaces. | **Implemented and verified:** `SimpleRestaurantTableService` now injects `ReservationService` interface instead of concrete implementation. |
| **B2** | Centralize authoritative availability and table suggestions in the reservation/backend capability; preserve API compatibility. | **Implemented and regression-verified:** reservation service now computes available IDs and suggestions; table service delegates to its interface, preserving the `/api/v1/tables` suggestion endpoint. |
| **B3** | Handle geometric suggestions safely when table coordinates are absent. | **Implemented in inspected code:** comparator uses stable fallback for null coordinates. |
| **B4** | Prevent table deactivation from silently deleting future reservations. | **GO — verified:** backend rejects conflicts without deleting bookings; 238/238 backend PostgreSQL tests and 27/27 fresh-build E2E pass. |
| **B5** | Require explicit reassignment/cancellation on affected future bookings; define conflict behavior. | **GO:** all affected future bookings block deactivation; HTTP 409 returns exact impact IDs; no booking is implicitly cancelled or reassigned. |
| **B6** | Return a defined deactivation-impact response so Angular does not independently coordinate booking rules. | **GO:** structured JSON conflict and read-only impact endpoint; Angular conflict modal and resolution page rely on backend reservation IDs. |

**Additional completed evidence:**
- PostgreSQL-backed concurrent booking tests passed for same-table contention, overlapping multi-table reservations and independent tables; OCI local commit `4468c506f0347cdb96c107fcffc23034a41b7110`.
- `TableComparatorByEuclidianDistanceToReferencePoint` explicitly handles missing coordinates and stable fallback order.

**B4 implementation update — 21 December 2026 (OCI workspace, not yet published):**
- In `SimpleRestaurantTableService.setActive()`, reject deactivation if **any future reservation** uses the table; do not call reservation deletion.
- Updated four existing `RestaurantTableEndpointTest` cases that incorrectly expected future booking deletion; expectations now require HTTP 409, active table unchanged, and reservations preserved. Existing multi-table negative test also expects the new conflict message.
- Added isolated unit regression tests for conflicting future bookings and successful deactivation without future bookings.
- Focused unit suite `SimpleRestaurantTableServiceTest`: **11/11 passed**, OCI job `ffa6e11b49a44d4c97c1abe0c99538f6`.
- Additional database-independent regression on the changed OCI source: **18/18 passed across four test classes** (`SimpleRestaurantTableServiceTest` 11; `TableComparatorByEuclidianDistanceToReferencePointTest` 3; `PointTest` 3; `ReservationEndpointMappingTest` 1). Maven command's post-test reporting helper failed because `python3` is absent from the Java tool container; Surefire XML was subsequently read directly. Maven test execution itself passed.
- The OCI isolated execution containers have **no PostgreSQL server or Docker/Podman binary**; both table endpoint integration and broader Spring integration suites fail at application-context/database initialization, **before tests execute**. Verification therefore remains blocked and cannot be treated as a code failure or as a passing full regression.
- OCI jobs: pure suite `910fc07fb93943a7bfcd78beeb15b0c5`; report verification `6a1e5390e9ad492587b6fe293c929be8`.
- Integration attempt via offline Maven **blocked before tests**: no PostgreSQL server at `localhost:5432`, OCI job `870e541b8de443118f12f58e62721489`. The current change has **not** passed full PostgreSQL-backed regression or browser acceptance.
- **B4 status: code implemented; acceptance pending isolated PostgreSQL integration and full regression.** B1/B2/B5/B6 remain outstanding. Preserve application slots and persistent volumes; do not deploy, push or declare GO.

**Immediate B work:** Run the corrected table lifecycle integration tests in a fresh owned disposable PostgreSQL environment, then full regression. Once proven, finish service ownership and deactivation-impact API/Angular work.

**Acceptance:** No silent reservation loss on table lifecycle changes. Availability checks and suggestions agree with backend booking validation. Protect existing customer and historical data.

## 5. Step C — Floorplan

- Restore the existing **Save Layout** interaction through the existing API.
- Use `Table.id` as canonical identity; `tableNum` is display only.
- Make graphical serialization/deserialization and table positions stable and explicit; use deterministic positions if coordinates are missing.
- Preserve room geometry separately from booking availability.
- Verify **save → reload → edit → save again** against existing layouts.
- Avoid duplicate canvas objects and release Fabric resources on destruction.
- Integrate status visualization with Reservations while preserving booking without Floorplan.

**Acceptance:** Editing, saving and reloading work independently from reservation availability; graphical identity remains stable. Full acceptance not established.

## 6. Step D — Shared API contracts

- Replace `ReservationDto`'s exposure of `Set<RestaurantTable>` with defined table-reference/summary DTOs while preserving supported compatibility.
- Use canonical table IDs and distinct display numbers across Angular and Spring Boot.
- Align reservation time ranges, Europe/Vienna date handling and validation.
- Normalize structured API errors and authorization failure handling.
- Handle empty results and optional/missing layout data explicitly.

**Known result:** Reservation POST mapping was corrected and exercised during E2E verification. Full D acceptance not established.

## 7. Step E — Users, authentication, dishes and messages

- **Authentication:** safe invalid/expired-token handling and session restoration.
- **Users:** consistent frontend route/UI authorization and retained backend enforcement.
- **Dishes:** show Add/Edit/Delete according to permissions; refresh UI state without a full reload.
- **Messages:** clear text only after confirmed successful submission.
- **Shared errors:** normalize error presentation across modules.

**Known result:** Admin/waiter authenticated reservation tests passed; this does not establish completion of all E modules.

## 8. Step F — Billing

- Preserve the existing `BillingAddComponent` checkout modal, dish selection and quantities.
- Pass minimal reservation billing context, keeping checkout calculations out of the reservation form.
- Preserve idempotency across identical retries (key **and request body**) and verify concurrent duplicates.
- Verify authoritative catalogue pricing, totals, rounding and invoice number integrity.
- Verify invoice record/PDF generation and retrieval with authorization.
- Verify the full reservation-to-checkout browser workflow and error recovery.

**Known evidence:**
- Isolated backend **236/236 passed**, OCI job `1f7ff3b582e64eb195809f7bd257833a`, local application revision `e8ab3d72ad8afe4425f22cb8fe2a64112321d011` (not confirmed published).
- The targeted billing regression rejected client-supplied pricing: 2 × €12.50 = €25.00 in persisted billing.
- PDF bytes/text verified, including invoice number, dish name, VAT label and `25.00 EUR`.

**Not fully evidenced:** Complete UI checkout, retry/failure recovery, invoice retrieval permissions and full architectural acceptance.

## 9. Current evidence and change-control boundaries

- **Latest recorded backend:** **236/236 passed** in isolated PostgreSQL-backed tests.
- **Latest recorded E2E:** **27/27 passed** with an owned disposable database; administrator/waiter reservation CRUD.
- **Earlier recorded Angular:** **66/66 passed**; this is an earlier snapshot, not evidence of a current full UI acceptance.
- **Application commits in OCI** may not be pushed to GitHub; do not interpret this documentation commit as publishing those code changes.
- This file is a **working plan and historical progress record**, not a substitute for inspecting the current code, executing a required test or obtaining explicit release authorization.

## 9A. B4 retry — 21 December 2026

**Executed:** Dedicated OCI `restaurant-test-e2e` with `profile=web`, job `daabe7b9f34943ea831a1a898945ab7a`, run `tfas-6baf849fb84cf1ce`.

- Dedicated disposable PostgreSQL, Flyway migrations 1–3, frontend and backend readiness, DB identity marker: **PASS**.
- **25/27 E2E tests passed; two failed**: administrator and waiter reservation-modal create/edit/delete workflows, both at reservation creation.
- Browser request was `POST /api/v1/reservations/` → **HTTP 405**.
- Inspected current Angular source `frontend/src/app/services/reservation.service.ts`: `createReservation` posts to `reservationBaseUri` **without slash**. Inspected Spring `ReservationEndpoint.java`: `@PostMapping({"", "/"})` permits both mappings.
- The runner's diagnostic JavaScript bundle still posts to `reservationBaseUri + "/"`, unlike current source. **Build/source mismatch is strongly indicated; exact underlying staging mechanism not yet proven.** Do not modify known-correct source merely to make the stale bundle pass. Investigate how the runner selects/builds frontend and backend images, then retry with verified fresh source artifacts.
- **Scoped disposable cleanup verified** by runner. Live application slots and persistent volumes were not used.
- **B4 acceptance: NO-GO;** do not treat 25 passing tests as B4 acceptance, and do not claim today's change passed the PostgreSQL-backed suite.

## 9B. Rebuild and E2E retry — 21 December 2026

- Investigated current Angular source (`frontend/src/app/services/reservation.service.ts`): `createReservation` sends POST to the base URI **without trailing slash**. Current Spring `ReservationEndpoint.java` maps both slash and no-slash POST.
- Found old workspace build `frontend/dist/spring-frontend/main.js` from **18 December** containing the obsolete `reservationBaseUri + "/"`.
- Successfully rebuilt Angular with `npm run build -- --configuration production` in isolated `node` profile, job `0f4c7462da0d4ac98f19bde967199aed`; output `main.007cb64f025f94fe.js` confirmed to send `post(this.reservationBaseUri,e)` without trailing slash. This rebuilt local build artifact is **not deployed**.
- Reran dedicated `restaurant-test-e2e`: OCI job `99f8fd423d394377ae38baceaa331faf`, disposable run `tfas-8e0d7fdd9b55998f`. **25 passed, 2 failed**, same admin/waiter reservation-creation browser tests with POST `/api/v1/reservations/` → HTTP 405. Runner diagnostics still show obsolete JavaScript `post(this.reservationBaseUri+"/",e)`.
- **Conclusion supported by evidence:** The dedicated E2E runner does **not** consume the just-rebuilt frontend artifact in the approved workspace. Its exact source/image selection remains unverified. Repeating the same runner command or modifying correct reservation source is not an appropriate fix.
- Dedicated runner reported **scoped disposable cleanup verified**. No live slots or persistent database volumes touched.
- **Status:** B4 code corrected and database-independent tests pass, but **B4 integration GO remains blocked** until the runner is pointed at a verified fresh frontend/backend release and affected table-deactivation tests run against disposable PostgreSQL.

## 9C. B4 accepted — verified fresh-build test run (21 December 2026)

**Root cause of prior 25/27 failures:** The existing `restaurant_tfas.py` explicitly selects `restaurant_runtime.active_release(1)['images']` when `build_job` is omitted. Thus prior E2E runs exercised application Slot 1's old image rather than the changed source. **No runner or service modification was needed.**

- Invoked approved `restaurant-build` operation; OCI build job `ac677b14f5a84555a97a1271aab43256`, image revision `e64ce45ed7126359ab32bb584e4147dd2aca4dd8c88d8c35954cf8fa49d8b7ea`; offline backend and Angular builds succeeded.
- Invoked `restaurant-test-e2e ac677b14f5a84555a97a1271aab43256`, enforcing manifest-matched fresh images rather than Slot 1. E2E OCI job `425e1bcbde604d109cf537944485be87`, disposable run `tfas-41707301850cef3b`: **27/27 passed, exit 0**. Private PostgreSQL/Flyway/database marker checks passed; scoped disposable cleanup verified.
- Executed PostgreSQL-backed `restaurant-test-java`, OCI job `ab667c7a223041a88d9703d3d4132221`: **238 tests, 4 failures** in four newly rewritten B4 tests. Analysis showed test setup's `TEST_TABLE_ACTIVE = false` contradicted the four tests' assumption that tables were initially active. HTTP 409 assertions had already passed. Corrected **only the four test fixtures** to set table active before persistence.
- Re-ran PostgreSQL-backed `restaurant-test-java`, OCI job `f01677d264f64f2eb45c0b73c211754b`: **238 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; exit 0**.
- **B4 decision: GO.** The table-deactivation fix is implemented and verified in a disposable environment. B1, B2, B5 and B6 remain outstanding; B3 is implemented.
- **Change boundaries:** Application code and test fixture modifications remain in the OCI project workspace; no application Git push, live application slot restart/replacement, or persistent database change. Only this shared documentation file is committed on GitHub.

## 9D. B1/B2 implementation and verification — 21 December 2026

**Change:** Preserved the existing table-suggestion HTTP API while removing concrete service coupling. `SimpleRestaurantTableService` injects the `ReservationService` interface and delegates `findTableSuggestion`; `SimpleReservationService` now owns date/guest validation, reservation overlap discovery, reservation-ID exclusion, active-table filtering using **table IDs**, seating checks and the existing suggestion strategy. No new service layer, endpoint or database schema.

- PostgreSQL-backed full backend `restaurant-test-java`: OCI job `4d428f13309141e59dbb0062a625b20d`, **238 tests passed, zero failures/errors/skips**, including table suggestion integration and existing reservation tests.
- A preliminary run `dd744c200026455faf792e4c9ac200cd` exposed seven `UnsupportedOperationException` errors because the existing suggestion strategy sorted an immutable input list. The code now passes a mutable `ArrayList`; the full rerun passed.
- Offline backend/frontend image build: OCI job `706ad2c142994588b7aa6d9424e166be`, revision `0f40bf375618e2f6fab0d822e771cc017127fcf926f714eb480e0f03301903b9`.
- Fresh-build E2E `restaurant-test-e2e 706ad2c142994588b7aa6d9424e166be`: OCI job `e3a475c1812543658d2e6ddc65257c41`, disposable run `tfas-86260a303a988057`, **27/27 passed, exit 0**. Private PostgreSQL readiness and Flyway checks passed; scoped disposable cleanup verified.
- **B1/B2 verdict:** Implemented and passed the project regression gates. Follow-up contract work in B5/B6 remains. The application source changes are still local to the OCI workspace; neither live app slots nor persistent DB volumes were modified, and no application Git push/deployment occurred.

## 9E. B5/B6 implementation and Step B acceptance — 21 December 2026

**Change:** The backend owns table-deactivation impact. `SimpleRestaurantTableService.setActive` rejects any future linked reservation without deletion, raising the typed `TableDeactivationConflictException`; `GlobalExceptionHandler` returns JSON HTTP **409** with `code: TABLE_DEACTIVATION_CONFLICT`, `message`, `tableId`, sorted distinct `reservationIds`, and `affectedReservationCount`. A read-only `GET /api/v1/tables/{id}/deactivation-impact` returns current impact without mutating state.

**Angular integration:** `TableComponent` attempts the authoritative backend status change and displays the structured conflict impact instead of pre-filtering reservations by dates/table number. The deactivation modal no longer claims or offers automatic cancellation, shows affected reservation IDs, and links to the existing resolution page. For deactivation, the resolution page loads current impact by table ID and retrieves each identified reservation, then continues to use existing explicit edit/delete booking modals. The final deactivation attempt re-checks impact on the server. No novel reassignment mechanism or automatic booking modification was introduced.

**Verification:**
- PostgreSQL-backed complete `restaurant-test-java`: OCI job `0d933c1fac794feba23bc9532315c520`, **239 tests, zero failures/errors/skips**, including read-only impact and HTTP 409 contract/preservation assertions.
- Dedicated headless Angular `restaurant-test-angular`: OCI job `216560f3e3744a6d9471ea71f1505ae9`, **65/65 passed**, including tests that the conflict modal displays backend reservation IDs and cannot initiate automatic cancellation.
- Offline fresh backend/frontend image build: OCI job `055b3287831f419786481b2608463e22`, revision `b9f74a85192a1b06a12070ed161588e1f7cf6cf4128be8b2bfe827502a44856d`.
- Initial existing fresh-build E2E: OCI job `751e62c457744913b6a2bba315ea735b`, **27/27 passed**.
- Added real-browser journey `tests/external/browser/test_table_deactivation.py` using an independently created disposable future multi-table booking. Early Selenium attempts encountered pointer interception because the browser clicked while smooth scrolling had not finished; amended test to scroll instantly and wait until the toggle is visible. This changed **only test interaction timing**, not application logic.
- Final targeted + full browser/API E2E `restaurant-test-e2e 055b3287831f419786481b2608463e22`: OCI job `a5504658efcb4a8887b782f3a2a85a70`, disposable run `tfas-4748db44d390320d`, **28/28 passed, exit 0**. Verified browser conflict message, server impact ID, navigation to the resolution page, and persisted booking/table unchanged. Private PostgreSQL/Flyway/database marker checks passed; scoped disposable cleanup verified.
- **Decision: Step B GO — B1/B2/B3/B4/B5/B6 regression and integration acceptance achieved against fresh isolated build.** This is **not deployment acceptance**. No live application slot was modified, no persistent volume touched and no application source changes committed or pushed; only working-plan documentation was updated on GitHub.

## 9F. Step C partial work and failed acceptance gate — 22 December 2026

**Existing functionality inspected in OCI workspace:** `FloorLayoutComponent` already implements editable Fabric table groups, `tableId = table.id` (not display number), serialized `tablePositions`, preservation of legacy layout JSON fields, current-layout GET, create/patch, dirty state, redraw with canvas clear, and Fabric disposal on destroy. Corresponding Angular tests already existed. Do not replace these with the old canvas baseline or reimplement completed features.

**Targeted changes made in OCI workspace (uncommitted, undeployed):**
- `floor-layout.component.ts`: Save captures submitted table positions and keeps the editor dirty when coordinates change while the save request is in flight; on table refresh, positions of deleted table IDs are removed, while surviving table positions are retained.
- `floor-layout.component.spec.ts`: Added tests for movement during pending save and stale position pruning while preserving unrelated/legacy JSON content.
- `reservation-form.component.ts`: Changed floorplan lookup from hard-coded `getLayoutWithId(1)` to `getCurrentLayout()`, preserving the existing list-selection fallback when no usable graphical plan exists. Updated the corresponding Angular test mock.
- Existing `tests/external/browser/test_floorplan_persistence.py` already exercises real browser dragging, save and reload; did not overwrite that file because it was present. A small diagnostic-only change in `test_reservation_ui.py` retains screenshot evidence in artifacts while avoiding a huge inline base64 error.
  
**Verification evidence:**
- OCI `restaurant-test-angular` job `0336085e68be49a6b01d730a62cba7af`: **72/72 Chrome Headless tests passed, exit 0** (after current-layout lookup change).
- Fresh isolated build job `8ca8a20b6b134f7cb7d1197d68ec491d` succeeded, revision `2aa08566d4d4142773603abdbffc716435356cff693cbbabd88c31ad802f9bee`.
- Fresh-build full `restaurant-test-e2e 8ca8a20b6b134f7cb7d1197d68ec491d` job `ca8075fc01fb47358ebeb951731f294d`: **26 passed, 3 failed**; failures in real floorplan drag/save/reload and admin/waiter reservation-modal create/edit/delete workflows. Diagnostic rerun `924a047a593c4b73977e2aa0e051212b` gave the **same 26/29**. Private PostgreSQL/Flyway/database marker succeeded; scoped disposable cleanup verified. Do not claim Step C regression acceptance or assign the reservation failures to a specific cause without additional evidence.
- **Decision: Step C NO-GO / partial implementation.** First investigate the floorplan browser failure and the apparent interaction with reservation-modal behavior when a persisted floorplan exists. Preserve working Step A/B functionality and the old/current workspace, do not modify live slots or persistent volumes; do not stage/commit/push application changes until accepted.

## 9G. Step C resolved and accepted — 23 December 2026

**Root causes and fixes:**
- The saved floorplan consists of the authoritative `tablePositions` by persistent database table ID; it may contain no Fabric `objects` array. The reservation form now loads `/api/v1/layout/current` rather than hard-coding ID 1 and **safely falls back to the list-based table selector** for position-only layouts, without passing malformed/incomplete Fabric JSON to `loadFromJSON`.
- Selenium reservation-modal tests failed at the Add button near the bottom of the page, due to incomplete smooth scrolling. Updated the existing `ReservationPage.open_add_modal` test helper to scroll instantly and wait until the button is inside the viewport before clicking. Real browser pointer input is retained.
- Real floorplan drag test diagnosed `FLOORPLAN_NO_MODIFIED_EVENT`; browser `elementFromPoint` showed the **lower-canvas** at coordinates expected to hit the interactive Fabric upper canvas, with **no events reaching upper canvas**. The scoped `floor-layout.component.scss` had applied `position: relative; z-index: 1` to the lower canvas, putting it above Fabric's interaction layer. Removed that stacking override. The real browser drag test now exercises pointer down/move/up, confirms dirty state, saves the changed position and verifies reload from the persisted layout.
- Prior save-in-flight and stale deleted-table geometry corrections remain intact. Extra diagnostics added to existing browser tests preserve the original workflow and avoid excessively large inline exception output.

**Verification:**
- OCI `restaurant-test-angular` job `5144fcd02e7b403183a7be1d9d52d167`: **72/72 passed, exit 0** (latest code including CSS correction).
- Fresh isolated backend/frontend image build job `242dfc6ce01c421baee106b54b4786cb` succeeded, revision `88a5a13a519532e2e82355fe4938d1f294ab875f2dc4b99fa12b1456ddae1005`.
- Full fresh-build `restaurant-test-e2e 242dfc6ce01c421baee106b54b4786cb`, OCI job `05c2f6721ed64d658ef59a1c0a24e455`, disposable run `tfas-0fd1873c8203c49c`: **29/29 passed, exit 0**. Includes real floorplan drag/save/reload, admin/waiter reservation CRUD UI, and previously accepted Step B regression. Private PostgreSQL/Flyway/database marker checks passed; scoped disposable cleanup verified.
- **Decision: Step C GO for isolated integration/regression acceptance**, not live deployment acceptance. No live slot or persistent database changed; application code remains in existing OCI workspace, uncommitted and unpushed. Only this shared plan documentation is updated on GitHub.

## 10. Next practical action

**Step C GO; proceed to Step D (Shared API contracts)** after reviewing existing endpoint/DTO mappings and tests. Preserve the verified Step A/B/C behavior, prioritize real contract mismatches and regression evidence. Continue using isolated builds and disposable databases; do not modify live slots or persistent volumes or commit/push application code without explicit request.

**Do not reopen A or introduce a new implementation phase solely because today's replacement checklist marked an old task unchecked.**
