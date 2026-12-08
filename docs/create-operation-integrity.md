# Create-operation integrity audit

## Confirmed problem

Four backend creation services accepted entity IDs originating in HTTP request
bodies and passed the resulting entities into Spring Data JPA `save()`.
When the supplied ID belonged to an existing row, JPA updated that row
instead of creating a new record.

This is distinct from the existing PUT/PATCH update behavior and violates the
POST contract. It can modify historical bookings, menu entries, floor layouts
or table metadata.

## Reproducible failing baseline

The PostgreSQL-backed `CreateEndpointIntegrityTest` exercised each POST
with the identifier of an existing row and attempted to change its contents.

| POST operation | Before correction |
| --- | --- |
| `/api/v1/dishes` | Reused the original dish row ID |
| `/api/v1/tables` | Reused the original table row ID |
| `/api/v1/layout` | Reused the original floor-layout row ID |
| `/api/v1/reservations` | Reused the original reservation row ID |

The test-only branch run executed 208 backend tests: 4 failures, 0 errors,
with exactly these four test cases failing. They failed on the identity
assertion before later preservation assertions, so the exact extent of
unintended mutation was not separately measured in that baseline.

## Correction

The four corresponding *service-layer create methods* now clear the incoming
persisted ID before validation/persistence:

- `SimpleDishService.add`
- `SimpleRestaurantTableService.add`
- `SimpleFloorLayoutService.add`
- `SimpleReservationService.createReservation`

Existing update operations remain unchanged. The database allocates a new
identity for each successful POST. The regression tests assert that the new
identity differs, the original entity properties remain intact, and the
repository contains both records.

No schema migration is necessary for this correction.

## Boundaries and next reviews

- The create-identity invariant does not provide idempotency for all POST
  endpoints. Normal checkout has its own key-based retry contract.
- Nested identifiers on related objects (for example a table's coordinate
  point) require separate validation; clearing the top-level ID alone does
  not prove nested associations cannot be reused.
- Table cloning under concurrent requests and complete REST error mapping
  require separate regression audits.
- Production readiness still requires staging end-to-end testing and the
  release checks in `docs/production-release.md`.

Successful CI is necessary but does not certify complete semantic correctness.
