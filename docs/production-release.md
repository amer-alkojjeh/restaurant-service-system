# Production release checklist

This document describes the release gates for the restaurant-service-system.
The `deployment/production-readiness` branch is verified in disposable CI
environments. **Do not treat CI success as proof of production readiness.**

## Deployment control

- The Azure Static Web Apps and Azure Web App workflows are intentionally
  `workflow_dispatch` only. Creating a pull request or merging into
  `master` must not automatically deploy the application.
- The independent production-readiness workflow tests pushes to both
  `deployment/production-readiness` and `master`.
- Only execute Azure deployment workflows after explicit release approval.
  Validate the intended Azure subscription, tenant, app and environment first.

## Credentials and exposed history — blocking

A former tracked `.env.azure` contained credentials, including a database
password and JWT signing secret. The file has been removed from the current
working tree, but **its content remains accessible in previous Git commits**.

Before enabling a public deployment:

1. Generate a new JWT signing secret (at least 32 cryptographically random bytes).
   Configure it in the runtime environment or a managed secret store.
   Changing the secret invalidates JWTs signed with the previous key.
2. Rotate the database password and update both the PostgreSQL account and
   the runtime configuration. Verify backups and application access.
3. Revoke and replace any compromised deployment tokens or Azure credentials.
   Audit access logs for unexpected use during the exposure period.
4. Review the historical commit exposure and plan a **separate, approved**
   history rewrite if required. Such a rewrite changes commit IDs, affects
   clones and forks, and must never be attempted without explicit approval.
5. Keep real credentials out of Git and logs; `.env.example` contains only
   placeholders. Use repository, environment, or Azure-managed secrets.

**No credential rotation or history rewrite has been performed by this branch.**

## Azure deployment — blocking

The most recent master deployments inspected on December 7, 2026 failed:

- Frontend, run 47669878153 on December 6:
  *No matching Static Web App was found or the API key was invalid.*
  Verify the target Static Web App resource and its deployment token.
- Backend, run 47669878152 on December 6: Azure login failed with
  `AADSTS700016` (application ID not found in the selected tenant).
  Verify the app registration or federated identity, tenant, subscription,
  and permissions before attempting another deployment.

The Docker deployment and the original Azure Static Web Apps deployment
have **different routing assumptions**. Docker serves Angular and proxies
`/api/v1` through Nginx to the backend container. The Azure Static Web Apps
workflow uploads static assets; it does not deploy that Nginx proxy. Before
activating Azure deployment, choose and verify a supported same-origin API
routing/integration strategy or an explicitly configured external API origin.
Do not assume the Docker proxy exists in Azure Static Web Apps.

CORS is denied by default for cross-origin browser clients. Set
`CORS_ALLOWED_ORIGINS` to an explicit comma-separated list of trusted origins
only when necessary; the same-origin Docker deployment needs no allowance.

## Database migration and data protection — blocking for live upgrades

- Back up the real database and **test restoring that backup**.
- Compare the real legacy schema and Flyway history with the baseline.
  CI generates the original pre-Flyway schema using Hibernate mappings from pinned commit `64c5170350afc9830456ea62f5c2b5c30a589d1b`, then tests the baseline and forward migration. Pinning prevents the test from silently changing after `master` advances. This still does not replace testing against a restored copy of the actual production database.
- Audit existing invoice IDs for duplicates and NULL values before applying
  uniqueness constraints; preserve every historical invoice and purchase.
- Verify that V2 initializes `invoice_id_seq` above the highest historical invoice.
  New invoice numbers are allocated by PostgreSQL; API clients handle them as
  decimal strings to preserve 64-bit precision.
- Verify that Flyway's baseline-version=1 behavior fits the actual schema.
- Rehearse upgrade, application startup and rollback/recovery on a disposable
  copy of the real database. Never run the archived destructive V0 reset.
- Verify persistence after restart and confirm that table/dish deletion does
  not erase reservation or purchase history.

## Reservation cancellation behavior

Deactivating a table with no future bookings succeeds. Deactivating a table
that has only single-table future bookings preserves the existing cancellation
behavior for those bookings. A future reservation associated with more than
one table prevents deactivation: the backend returns HTTP 409 and preserves
**all** affected reservations, including single-table bookings that would
otherwise be cancelled. The Angular dialog disables deactivation when a
multi-table booking is known and offers the existing conflict-resolution path.
The backend check remains authoritative if bookings change after the UI loads.
Historical reservations are always preserved.

The application currently has no automated guest-notification workflow for
cancelled single-table bookings. Before operational use, the restaurant must
define who contacts affected guests and how cancellations are recorded.
Validate this workflow during staging acceptance.

## Quality gates

The branch CI checks:

- Java 21 Maven tests and packaging with PostgreSQL
- Angular production compilation and unit tests
- Fresh PostgreSQL Flyway migration and a repeated migration
- Previous-version Hibernate schema upgrade with preserved invoice and sequence initialization
- Spring Boot startup with Hibernate schema validation
- Docker backend/frontend image builds and Compose validation
- Nginx-to-backend request routing and database persistence across recreation

For a release, additionally verify real end-to-end flows: login, admin and
waiter permissions, blocked-user token rejection, reservation conflicts,
table deactivation, invoice creation, PDF output and restore procedures.

## Final release decision

1. Confirm all CI checks are green for the exact release commit.
2. Complete credentials, Azure resource configuration, production routing,
   real-database upgrade and recovery checks.
3. Review the branch diff and commit metadata.
4. Obtain explicit authorization before merging or manually deploying.

A successful merge is not a deployment authorization.
