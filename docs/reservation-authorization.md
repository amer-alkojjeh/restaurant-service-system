# Reservation authorization contract

This document records the role expectations supported by the existing Angular
reservation workflow and the Spring Boot authorization tests. It does not change
reservation business rules, conflict detection, or data retention.

## Evidence from the current application

- The reservation page is linked for all logged-in users and guarded by
  `AuthGuard`, which checks login state rather than administrator status.
- The reservation page presents list, date-range lookup, guest/table filtering,
  detail, create, update, finish and delete operations without an administrator-only
  UI condition.
- `ReservationService` uses `GET`, `POST`, `PUT`, and `DELETE` on
  `/api/v1/reservations` and `GET /api/v1/reservations/filter`.
- Reservation forms also depend on waiter access to the table list, table
  suggestions, and saved layout, which are covered separately in
  `docs/floorplan-authorization.md`.
- The original `ReservationEndpoint` class-level `@Secured("ROLE_ADMIN")`
  prevented waiters from using all of these flows.

## Role matrix

| Operation | Administrator | Waiter (ROLE_USER) | Unauthenticated |
| --- | --- | --- | --- |
| GET /api/v1/reservations | Allow | Allow | 401 |
| GET /api/v1/reservations with start/end date parameters | Allow | Allow | 401 |
| GET /api/v1/reservations/filter | Allow | Allow | 401 |
| GET /api/v1/reservations/{id} | Allow | Allow | 401 |
| POST /api/v1/reservations | Allow | Allow | 401 |
| PUT /api/v1/reservations | Allow | Allow | 401 |
| DELETE /api/v1/reservations/{id} | Allow | Allow | 401 |

The contract follows the **existing UI**. It is not evidence that a restaurant
has independently approved unlimited waiter visibility of customer contact details,
historical reservations, or unrestricted deletion. A stricter business permission
model would require a separately agreed specification and changes to both UI and API.

## Test evidence

The nine tests in `ReservationRoleAccessTest` cover waiter read/list/filter,
create, update, and delete operations, anonymous access rejection, and revocation
of access after a waiter is blocked. They check persisted state as well as HTTP
status codes. Existing `ReservationEndpointTest` and reservation service
regression tests cover administrator behavior and reservation business validation.

Before changing the endpoint annotation, the new tests failed in five waiter
scenarios with HTTP 403 while the anonymous and blocked-token checks passed.
The permission correction changes only the endpoint's accepted roles.

After granting the intended waiter access, the guest-name-only filter exposed an
independent PostgreSQL error for nullable date parameters ("could not determine
data type of parameter $5"). The repository now explicitly casts nullable
start/end parameters to the timestamp type. Regression tests cover guest-only,
no optional criteria, individual date bounds and table-only filters.

## Adjacent authorization issues to verify separately

The reservation page also exposes an invoice action, but `BillEndpoint` is
administrator-restricted. The announcement navigation is displayed for logged-in
staff while `MessageEndpoint` is administrator-restricted. These permissions
require their own workflow analysis and regression tests; this change does not
grant access to billing, messages, or any unrelated management API.

Release sign-off also requires real browser workflows and a policy decision about
reservation personal-data access and deletion rules. Passing CI alone cannot
establish those operational requirements.
