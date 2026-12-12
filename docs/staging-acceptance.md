# Staging acceptance and release gates

This document distinguishes **disposable CI verification** from acceptance of a
real staging deployment. A green build does not authorize a merge, an Azure
deployment, or access to a production database.

## Scope of the automated full-stack test

The workflow at .github/workflows/production-readiness-ci.yml builds the frontend
and backend images, starts the Compose stack with .env.example, validates the
Nginx API proxy, tests persistence across container recreation, and runs
scripts/ci/disposable_full_stack_smoke.py.

The smoke script:

- Sends an actual same-origin browser-style login request with an `Origin` header
  through Nginx, and verifies that a foreign origin is rejected. The proxy
  preserves the browser-visible host *including its port* for Spring's
  same-origin CORS check; the source of a prior HTTP 403 login defect.
- Uses only http://127.0.0.1:4200, the workflow's disposable database and
  randomly generated CI-only passwords.
- Verifies login success/failure, anonymous rejection, administrator/waiter
  authorization and blocked-user token rejection.
- Creates two tables and a dish, creates a multi-table reservation, rejects an
  overlapping reservation and preserves the original when table deactivation
  conflicts with that booking.
- Completes checkout over HTTP, repeats it with the same idempotency key,
  rejects a mismatched retry, retrieves the invoice, checks PDF file bytes
  and verifies that the invoice exists only once.
- Backs up the disposable PostgreSQL database using pg_dump, restores it
  into a **separate database** and checks that users, dish, reservation,
  purchases and stored PDF have been preserved.

The same disposable CI run also drives headless Chrome with Selenium against
Angular's production bundle. It logs in using the actual browser form, checks
administrator-only navigation and the user list, opens billing, completes a
checkout through the Angular modal, verifies the new invoice appears, confirms
logout and protected-route redirection, and checks waiter navigation and the
billing view. This uses fresh CI accounts and does not inject a browser token.

These are API-level business-flow and automated browser acceptance checks through
the running Nginx/Java stack. They do **not** substitute for manual browser
acceptance, performance/load testing, or verification of an independently
provisioned cloud staging system.
The restore test covers CI-generated data and is **not** evidence that a
backup from the actual deployed database can be restored.

### Safety boundary

The script requires both GITHUB_ACTIONS=true and CI_DISPOSABLE_STACK=1,
uses a hard-coded loopback origin and the CI .env.example, and writes only
to the workflow's short-lived environment. The workflow removes the stack and
Docker volume with down -v on completion. Never reuse the script or fixture
injection on a real staging or production database. No real credentials or
guest personal information belong in CI.

## Additional isolated test-framework verification (parallel WP-08 migration)

The approved [TFAS-001 architecture](architecture/test-framework-architecture-specification.md)
now has an independently runnable Python pytest API suite (28 original API
obligations), Selenium/Chrome browser suite (19 original UI obligations), and
infrastructure-owned PostgreSQL persistence/backup/restore checks (8 original
recovery obligations). The [frozen source-to-successor ledger](architecture/test-framework-cutover-ledger.md)
maps all **79** original testing and CI obligations to real source owners.

The new safety controller uses a distinct labeled Compose project, generated
test identities and passwords, random local loopback ports and strict scoped
teardown. At revision `fb57721`, Linux GitHub Actions verified independent API
and browser acceptance, live PostgreSQL recovery, and **three distinct complete
25-case API/browser pytest runs** with successful cleanup. Gate 8 additionally
verified all 25 cases individually, reversed-order execution, and temporary API
and browser test extensions through the local CLI; the probes were removed and
the runner and unrelated test-file hashes remained unchanged. See [Gate 7](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749331), [Gate 8](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749487), and [Gate 6 recovery](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749437). The dependency-locked Windows runner has passed parsing, timezone and fake-Docker safety checks on hosted Windows CI, **not** native local Docker Desktop/visible Chrome acceptance.

The original `.github/workflows/production-readiness-ci.yml` workflow and
both `scripts/ci/disposable_*.py` smoke scripts are intentionally **retained
and active** until the pending Windows WP-07 gate and final WP-08 sign-off.
The original legacy CI path still uses `.env.example` and its own short-lived
Compose project. The new isolated controller's resource guarantees must not
be attributed to that unchanged legacy path. Use the new controller only
when explicitly testing its owned disposable environment.

None of these runs proves real Azure staging, production database recovery,
manual browser acceptance, secret rotation, deployed API routing, or readiness
to merge/deploy. The independent requirements below remain mandatory.

## Required independent staging verification

Before treating a *real staging release* as accepted, record the exact commit
SHA, target Azure tenant/subscription/resources and staging hostname. Create
independent staging credentials and test accounts, with no production data or
live customer details.

1. **Credential and identity isolation.** Confirm the leaked historical
   credentials have been rotated, managed secrets are in use, and staging
   identities have the minimum required permissions. Document token revocation
   after a user is blocked or loses the relevant role.
2. **Runtime and routing.** Verify TLS, the intended same-origin or explicitly
   configured API origin, and the complete SPA-to-backend route through the
   actual cloud frontend. The Compose Nginx proxy is *not* automatically
   available in Azure Static Web Apps. Verify CORS and failed-login behavior.
3. **Browser acceptance.** With administrator and waiter accounts, use the
   Angular UI to create/edit tables and dishes, create a reservation, resolve
   an overlap, reject unsafe table deactivation and complete checkout. Capture
   screenshots/defects, not personal guest information.
4. **Billing and generated document.** Confirm invoice numbers, line-item
   totals and taxation, open the actual PDF in a reader, and ensure the stored
   document is available after application restart.
5. **Idempotency and authorization.** Confirm a repeated checkout returns the
   original invoice, altered retries return conflict, unauthorized writes are
   forbidden, and expired/blocked sessions lose access.
6. **Migration and recovery.** Take a backup of the *staging* database,
   independently verify the backup can be restored, rehearse upgrade from a
   representative **restored copy** of the legacy schema, and prove that
   application and invoice history survive recovery.
7. **Operational behavior.** Review logs/metrics, expected error responses,
   restart behavior, rollbacks and contact procedures for guests whose
   reservations are cancelled. Confirm known limitations have assigned owners.

Capture for each acceptance run: commit SHA, environment, date, tester, outcome
per step, defect references, PDF verification result, restore evidence and
unresolved issues. Do not copy passwords, tokens, invoice PDF bytes or real
guest data into CI logs or issue descriptions.

## Release decision

- All four branch CI jobs must pass for the exact release commit.
- All independent staging checks above must be accepted with recorded evidence.
- Resolve the known production blockers in docs/production-release.md.
- Review the full branch diff and commit metadata.
- Obtain **explicit approval** before merging, rewriting history, deploying
  manually, rotating production credentials or changing a live database.

A CI success is evidence of disposable-stack behavior, not a production-ready
or real-staging acceptance certificate.
