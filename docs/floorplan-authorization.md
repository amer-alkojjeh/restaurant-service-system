# Floorplan authorization contract

This document records the role boundaries implemented for the existing restaurant
floorplan and table-management API. It is derived from the application's current
Angular workflows, Spring Security annotations and integration tests. A separately
approved business-policy change is required before widening write privileges.

## Evidence from the application

- The floorplan navigation is visible to logged-in users.
- The floorplan and reservation form load table data for logged-in users.
- The reservation form reads the saved layout and requests table suggestions.
- The table management UI displays create, edit and delete controls only to admins.
- The table active/inactive control is available to logged-in users.
- Deletion of a table may update the saved layout; table deletion is admin-only.
- Backend services enforce reservation-history protections on table deactivation.

## Role matrix

| Operation | Administrator | Waiter (ROLE_USER) | Anonymous |
| --- | --- | --- | --- |
| GET /api/v1/tables and /api/v1/tables/{id} | Allow | Allow | Deny |
| GET /api/v1/tables with table-suggestion parameters | Allow | Allow | Deny |
| GET /api/v1/layout/{id} | Allow | Allow | Deny |
| PATCH /api/v1/tables (active status) | Allow | Allow | Deny |
| POST /api/v1/tables; POST /api/v1/tables/clone/{id} | Allow | Deny | Deny |
| PUT /api/v1/tables; DELETE /api/v1/tables/{id} | Allow | Deny | Deny |
| PATCH /api/v1/tables/coordinates | Allow | Deny | Deny |
| POST /api/v1/layout; PATCH /api/v1/layout | Allow | Deny | Deny |

A denied unauthenticated request returns 401; an authenticated user without
the necessary role receives 403. Normal domain validation and not-found
handling are independent of this authorization contract.

## Regression verification

`FloorplanRoleAccessTest` verifies role-specific reads, waiter status changes,
administrator-only writes, rejected anonymous requests, and persistence after
rejected writes. Existing table and floor-layout integration tests verify
administrator operations and deactivation constraints.

## Separate workflow observation

The Angular navigation exposes reservations to logged-in users, but
`ReservationEndpoint` currently has class-level `ROLE_ADMIN` authorization.
The floorplan access corrections deliberately do not change reservation CRUD
permissions. The intended waiter reservation-management policy must be
confirmed and tested during the separate reservation authorization review.

Passing these access tests does not establish full end-to-end authorization or
production readiness.
