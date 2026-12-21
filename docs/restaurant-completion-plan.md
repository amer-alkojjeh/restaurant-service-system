# Restaurant Service System — Completion Plan

> **Canonical work plan for the existing application (branch: `testing/agentic-sdlc-platform`).**
>
> **Purpose:** Complete the existing Restaurant Service System; preserve its original user workflows; correct confirmed functional and architectural defects; establish reliable verification and delivery readiness.
>
> **Status:** IN PROGRESS — **0 of 6 component groups accepted**. Some individually verified tasks are checked below; all incomplete or partially tested requirements remain open. No application or release GO has been granted.
>
> **Evidence boundary:** Checked tasks with an OCI run/commit were verified in the **persistent OCI working copy / disposable test environment**. The associated local application commits have **not** been pushed to this GitHub branch. Therefore a checked test is **not proof** that the corresponding fix is available in GitHub or deployed. Component acceptance additionally requires complete requirements, architecture and regression verification.

## Scope and completion definition

Complete the **existing** Angular → Spring Boot → PostgreSQL application, not rebuild it. The application is done only when all six component groups **A–F** meet their functional, integration and architectural acceptance criteria and the mandatory [engineering and system-wide acceptance rules](#engineering-and-system-wide-acceptance-guidelines) pass. The project is **delivery-ready** only after testing-framework, independent environment, deployment, administrator provisioning and documentation obligations in [Delivery readiness](#delivery-readiness) are also satisfied.

**Plan structure:** A–F are the only application work groups. Architecture, tests, system acceptance and release gates are governing conditions, **not additional application phases**. This document is the consolidated plan; prior task numbering does not govern execution.

## A — Reservations

**Owners and responsibilities**
- `ReservationFilterComponent`: search criteria, reservation results and opening the original modal.
- `ReservationFormComponent`: original fields, validation, selected table IDs and submit event.
- `ReservationAddComponent`: create reservation; close modal on confirmed success.
- `ReservationEditComponent`: update reservation; close modal on confirmed success.
- `ReservationService`: defined booking, availability and table suggestion operations.
- Reusable canvas (where layout exists): render tables and emit selection only; **no booking business logic**.

**Required work**
- [ ] Preserve the existing **Add / Edit / Details** modal and interaction model, including guest name, number of guests, date, start/end times, table selection, Cancel and Add/Save actions. Confirm Delete and cancellation behavior in the surrounding existing workflow.
- [x] **Verified locally:** Reservations can be created, edited and deleted through real browser workflows on a disposable database without a saved Floorplan (27/27 E2E run `164e735c9d214a61a9eb3f4eba1c379e`; local code only).
- [ ] Complete acceptance of the original modal's table-list fallback and all Add/Edit/Details/Cancel/Delete, failure and lifecycle paths without a Floorplan, including architectural removal of the mandatory `getLayoutWithId(1)` coupling.
- [ ] Replace file-level `let component` with instance-safe event handling.
- [ ] Apply form values before triggering availability recalculations; correct first and subsequent RxJS filter emissions.
- [ ] Replace the one-millisecond clock refresh with a controlled interval and cleanup; dispose of subscriptions, canvas handlers and timers on modal close.
- [ ] Distinguish selected, suggested, reserved and inactive table states; retain form and selections after unsuccessful submissions.
- [x] **Verified locally:** Administrator and waiter **Add/Edit/Delete** browser CRUD scenarios passed in an owner-verified disposable run (`164e735c9d214a61a9eb3f4eba1c379e`, 27/27 total E2E).
- [ ] Verify **Details, Cancel**, remaining validation/conflict/failure paths and workflows **with an existing saved layout**; review full modal lifecycle behavior.

**Acceptance:** Existing modal remains intact; booking works without Floorplan; all user workflows and error recovery work; selection/availability is correct; no UI state leaks or unwanted dependencies.

## B — Tables and reservation availability

**Required work**
- [ ] Replace `SimpleRestaurantTableService` → concrete `SimpleReservationService` coupling with an explicit service contract and one-way dependencies.
- [ ] Keep authoritative booking decisions, table availability and suggestions in Spring Boot. Migrate suggestion ownership into the reservation capability while preserving API compatibility.
- [ ] Make distance/geometric suggestions safe when coordinates are missing, with results consistent with booking validation.
- [ ] Prevent table deactivation from silently deleting future reservations. Reject an unsafe deactivation pending explicit reassignment or cancellation.
- [ ] Return a defined deactivation-impact response so Angular does not independently implement booking rules.
- [x] **Verified locally:** PostgreSQL-backed contention tests passed for simultaneous same-table requests, overlapping multi-table requests and independent-table requests (commit `4468c506f0347cdb96c107fcffc23034a41b7110`; backend suite passing).
- [ ] Complete capacity/suggestion/interval validation matrix and prove deletion/deactivation impact and history protection; previous contention tests do **not** verify the deactivation requirement.

**Acceptance:** No reservation is lost silently; table lifecycle rules and suggestions match authoritative booking validation; backend capabilities have consistent ownership and explicit contracts.

## C — Floorplan

**Target responsibilities**
- `FloorLayoutComponent`: room layout editing and table placement.
- `TableComponent`: table properties and lifecycle interaction.
- `CanvasControlsService`: Fabric controls and graphical interaction.
- `FloorLayoutService`: existing layout API.
- Reusable canvas: visual geometry and statuses only.

**Required work**
- [ ] Restore the existing **Save Layout** interaction through the existing API.
- [ ] Use `Table.id` as canonical identity; `tableNum` is display only. Keep graphical and backend table identity consistent.
- [ ] Define explicit serialization/deserialization of graphical objects and one authoritative position per table; preserve geometry separately from booking availability.
- [ ] Provide deterministic fallback positions when coordinates do not exist.
- [ ] Verify **save → reload → edit → save again**, including compatibility with existing layouts.
- [ ] Prevent duplicate canvas objects, release Fabric resources on destruction, and verify graphical update/selection behavior.
- [ ] Integrate reserved, available, selected and inactive table displays with Reservations **without** giving Floorplan authority over availability.

**Acceptance:** Editing and persistence work reliably; graphical identity and position are stable; visualization follows real booking state while Reservations remain usable without any saved layout.

## D — Shared API contracts

**Required work**
- [ ] Stop exposing `Set<RestaurantTable>` (backend domain entities) through `ReservationDto`; introduce a defined table-reference or table-summary DTO, with backward-compatible migration.
- [ ] Define canonical table ID vs display number consistently in Angular and Spring Boot.
- [ ] Standardize reservation time ranges and Europe/Vienna date handling.
- [ ] Standardize validation, authorization failures, structured API errors and client-side error interpretation.
- [ ] Specify empty responses and absent optional visualization data without impacting booking functionality.
- [x] **Verified locally:** Reservation POST endpoint mapping regression and corresponding browser/API reservation creation succeeded in disposable tests (local corrections; 27/27 E2E).
- [ ] Verify **full** frontend/backend DTO compatibility, schema/time/error handling and backward-compatibility regressions at the affected API boundaries.

**Acceptance:** Clients and server agree on identity, data types, time, errors and optional data; API migration preserves supported existing workflows.

## E — Users, Authentication, Dishes and Messages

**Required work**
- [ ] **Authentication:** null-safe handling of invalid token expiry and reliable session-state restoration.
- [ ] **Users:** consistent frontend route and UI authorization without weakening backend role/security enforcement.
- [ ] **Dishes:** show Add/Edit/Delete controls according to actual permissions; enforce authorization on the server.
- [ ] **Dishes:** update feature state after creation without forcing full application reload.
- [ ] **Messages:** clear input only after the asynchronous create operation succeeds; retain the message on failure.
- [ ] **Shared errors:** normalize error presentation instead of assuming a fixed nested error shape; provide meaningful, human-readable UI errors.
- [x] **Verified locally:** Administrator and waiter authenticated browser login and reservation CRUD flows executed successfully on disposable test data (27/27 E2E run `164e735c9d214a61a9eb3f4eba1c379e`).
- [ ] Verify remaining permissions, blocked/invalid sessions, form errors and all other authenticated feature/UI flows.

**Acceptance:** Correct authorized behavior, consistent role-aware UI and backend security, retained data after failures, no unnecessary reload or new cross-feature dependencies.

## F — Billing

**Required work**
- [ ] Preserve the existing `BillingAddComponent` checkout modal, dish selection, quantities and idempotent billing semantics.
- [ ] Replace passing the full reservation object with **minimal billing context**; coordinate the modal transition at the top-level workflow, not through reservation-form internals.
- [ ] Verify identical idempotency key **and request body** across retries, including concurrent duplicates.
- [x] **Verified locally:** Server-authoritative catalogue price check: forged client 0.01 price did not alter 2 × €12.50 = €25.00 persisted invoice total (backend test `BillEndpointTest.clientSuppliedDishPriceCannotChangePersistedInvoiceTotalOrPdf`, 236/236 suite, job `1f7ff3b582e64eb195809f7bd257833a`).
- [ ] Complete independently traceable verification of rounding, invoice-number integrity and all relevant totals/currencies beyond the targeted pricing regression.
- [x] **Verified locally:** Persisted invoice/PDF byte identity and extracted PDF text (invoice number, catalog dish, VAT label and `25.00 EUR`) passed in 236/236 backend suite, job `1f7ff3b582e64eb195809f7bd257833a`, local commit `e8ab3d72ad8afe4425f22cb8fe2a64112321d011`.
- [ ] Verify full PDF visual/layout rendering, invoice retrieval permissions and remaining invoice access/error scenarios.
- [ ] Verify complete reservation-to-checkout browser workflow, retry/failure recovery, invoice visibility and authorization.

**Acceptance:** Checkout works end-to-end through existing UI and backend, preserving correct totals, idempotency and invoice data, without unnecessary coupling to reservation implementation.

## Engineering and system-wide acceptance guidelines

These apply to **every A–F group**, not as competing plan phases.

### Architectural boundaries

- Preserve the existing modular architecture and user interactions; no unrelated feature expansion, mandatory new layer, microservice extraction or database redesign.
- Angular components own presentation and local UI interaction; feature services own typed API calls; Spring REST DTOs validate/map transport; backend service contracts/implementations own business operations.
- Booking and table lifecycle decisions belong in Spring Boot. Floorplan supplies geometry; Billing owns checkout calculations. Cross-feature operations have **one** authoritative owner.
- Enforce dependency reduction: `ReservationFilter` and `ReservationForm` must not directly own FloorLayout/Fabric/Table internals; `FloorLayoutComponent` must not own ReservationService; `TableComponent` uses table lifecycle API; `SimpleRestaurantTableService` uses a service interface; `BillingAddComponent` accepts minimal context; `ReservationDto` uses dedicated transport references.
- Establish automated **Angular and Java application-module architectural guards**. Existing external test-harness dependency checks alone do not prove application boundaries.

### Implementation and verification policy

1. **Baseline and test audit:** inventory current source, integration points, existing tests and intended requirements. Identify wrong, missing or misleading assertions rather than taking all green tests at face value.
2. **Reproduce first:** for a confirmed defect, capture expected vs observed behavior and write a regression that fails before the correction wherever feasible.
3. **Smallest justified correction:** preserve unrelated code, persistent storage, user interaction and public API compatibility.
4. **Verify after each component change:** targeted tests, required complete existing regression suites, backend/frontend integration, real browser cases when applicable, error/negative behavior, architectural guards and affected persistence constraints.
5. **Explicit GO / NO-GO:** no group is accepted on test count alone. Record checked requirement, exact revision, job/run, scenario, result and remaining risk. Failed or unexecuted mandatory verification = **NO-GO**.
6. **Cross-component acceptance:** test A–F together: real browser workflows, authentication/authorization, concurrent booking/checkout, error recovery, serialization, migrations, data integrity, role separation and graphical integration.
7. **Safe infrastructure:** maintain the current protected OCI workspace and application slots; preserve both persistent database volumes. Destructive integration/recovery tests run **only** on genuinely new, marker/owner-verified disposable environments with guarded cleanup. No broad host/Docker/SSH bypass, no secrets in logs.
8. **Publication and deployment:** source code is locally developed/tested on the existing branch; Git publication, merge and production deployments require separate authorization. Completion of local acceptance does not imply Azure staging/production approval.

### System acceptance gate

- [ ] A–F requirements and all architectural dependency guards accepted.
- [ ] Existing backend, Angular, framework, API and Selenium suites pass; coverage has been audited for correctness, not merely count.
- [ ] Real authenticated browser workflows, screenshots and negative/error cases accepted across all modules.
- [ ] Concurrency, authorization, idempotency, invoice integrity and table lifecycle verified on isolated test data.
- [ ] Existing deployment health, PostgreSQL volume identity and preservation checked non-destructively; disposable backup/restore and recovery obligations verified.
- [ ] Reviewable evidence and remaining-risk disposition exist for each acceptance criterion.

## Delivery readiness

Delivery work is **not another component plan** and must not be confused with A–F application defects.

### Testing and environment
- [ ] Confirm reproducible and isolated testing framework, including actual API/browser suites, safe ownership checks and repeatable cleanup.
- [ ] Validate supported local **Windows** execution or explicitly record a supported-platform decision and limitation.
- [ ] Complete the legacy-to-current testing-framework cutover, removing duplicated execution routes only after parity and safety verification.

### Deployment and operations
- [ ] Verify production-safe first-administrator provisioning without insecure default credentials.
- [ ] Verify Azure backend authentication/credentials for deployment.
- [ ] Verify frontend deployment configuration and frontend-to-backend API routing on Azure.
- [ ] Complete **independent staging acceptance** with controlled test data, runtime/health, role workflows, persistence and recovery as applicable.
- [ ] Authorize production release separately; local acceptance is **not** release authorization.

### Documentation and handover
- [ ] Update component documentation to match verified current behavior and contracts.
- [ ] Capture genuine, representative application screenshots after visual acceptance; avoid credentials or personal data.
- [ ] Preserve reproducible setup/test instructions, decisions, known limitations and operational handover evidence.

## Current completion assessment

| Scope | Verified progress | Acceptance |
| --- | --- | --- |
| **A — Reservations** | No-Floorplan reservation creation/edit/delete; admin/waiter disposable browser CRUD | **OPEN** — remaining modal, Details/Cancel, resource/architecture checks |
| **B — Tables** | Concurrent same-table/multi-table/independent booking tests | **OPEN** — deactivation safeguard, suggestions and service interfaces |
| **C — Floorplan** | No completed editor Save/reload acceptance evidence | **OPEN** |
| **D — API contracts** | Reservation POST mapping/API creation regression | **OPEN** — canonical DTO/time/error contracts |
| **E — Other modules** | Admin/waiter authenticated test flows | **OPEN** — module-specific UI and authorization requirements |
| **F — Billing** | Authoritative pricing and persisted invoice PDF text/bytes | **OPEN** — checkout integration, context decoupling and complete acceptance |
| **Cross-cutting** | 236/236 isolated backend and 27/27 disposable E2E passed in recorded runs | **OPEN** — full architecture, migration/recovery, staging and delivery gates |

**Status semantics:** `[x]` marks a **specific, locally verified result**, not acceptance of an entire component and not evidence that local code changes are published. `[ ]` identifies outstanding verification or correction. No phase should be declared GO from this table alone.

## Verified evidence currently available

The following is a **historical evidence snapshot**, not acceptance of unchecked items. Because the active OCI working copy contains commits not published on GitHub, **the repository's default branch may not yet contain these fixes**.

- **Latest backend:** isolated PostgreSQL-backed Java suite **236/236 passed**, OCI job `1f7ff3b582e64eb195809f7bd257833a`; latest local OCI commit `e8ab3d72ad8afe4425f22cb8fe2a64112321d011` (not pushed).
- **Browser/API:** **27/27** real disposable end-to-end tests passed, job `164e735c9d214a61a9eb3f4eba1c379e`, run `tfas-852be4558fa59468`, with verified disposal. This includes administrator/waiter reservation CRUD.
- **Reservations:** POST mapping, no-Floorplan booking/table selection and concurrency checks have targeted test evidence; full modal architectural and lifecycle acceptance remains outstanding.
- **Billing:** server-authoritative dish prices, idempotency/invoice storage and parsed invoice PDF text tested; comprehensive frontend checkout/coupling acceptance remains outstanding.
- **Earlier baseline:** Angular 66/66 tests; Java 226/226 and Python framework 82/82 plus 97 subtests were earlier snapshots and must not be presented as the newest full-suite results.
- **Not yet accepted:** original contract/architecture target list, safe table deactivation, full Floorplan editor save/reload/lifecycle, all E corrections, complete billing UI integration, Windows/cutover, independent recovery/redeploy evidence, Azure/staging release gates and documentation.

**Status maintenance:** Update checkboxes only when the stated criterion is fully accepted. Record concise, date-stamped verification evidence without changing the stable agreed scope. The next work item is selected from unaccepted requirements considering prerequisites: first shared contract/architecture guards, then table lifecycle protection and remaining reservation acceptance; Floorplan and the E modules can proceed once their shared prerequisites are met.
