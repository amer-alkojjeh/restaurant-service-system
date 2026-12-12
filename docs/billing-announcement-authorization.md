# Billing and announcement authorization contract

This document records the staff permissions implied by the existing Angular
workflow and enforced by the Spring Boot controllers. The scope is role access,
not changes to checkout calculations, invoice persistence or announcement data.

## Source evidence

- The authenticated navigation exposes both Billing and Announcements to staff.
- The billing page loads invoice summaries, downloads existing invoice PDFs, and
  opens the checkout dialog, with no administrator-only UI condition.
- The reservation page also opens the checkout dialog for logged-in staff.
- The checkout dialog uses `POST /api/v1/bills`, where PostgreSQL allocates a
  new invoice number; it does not use the legacy client-number route.
- The announcement page lists messages and opens their details for staff.
- The announcement creation button uses `authService.isAdmin()`.
- Existing dish endpoints let authenticated staff read the catalogue, while
  creation, editing and deletion remain administrator-only.

## Permission matrix

| Operation | Administrator | Waiter (ROLE_USER) | Anonymous |
| --- | --- | --- | --- |
| POST /api/v1/bills (server-generated invoice number) | Allow | Allow | Deny (401) |
| GET /api/v1/bills (invoice summaries) | Allow | Allow | Deny (401) |
| GET /api/v1/bills/{invoiceNumber} (invoice/PDF) | Allow | Allow | Deny (401) |
| POST /api/v1/bills/{invoiceNumber} (legacy client-number route) | Allow | Deny (403) | Deny (401) |
| GET /api/v1/messages | Allow | Allow | Deny (401) |
| GET /api/v1/messages/{id} | Allow | Allow | Deny (401) |
| POST /api/v1/messages | Allow | Deny (403) | Deny (401) |

The billing controller accepts both staff roles at the class level but retains
`@Secured("ROLE_ADMIN")` for the legacy checkout route. The announcement
controller accepts both staff roles, with a method-level administrator requirement
for publication.

## Test evidence

The integration tests `BillingRoleAccessTest` and
`AnnouncementRoleAccessTest` cover these role boundaries using real JWT
authentication, persistence checks, anonymous rejection, and blocked-account
handling. Existing billing, message and security tests verify administrator
functionality and related constraints.

The pre-fix run recorded five HTTP 403 authorization mismatches in the expected
waiter operations. A separate fixture-isolation issue was fixed in the new
billing tests before applying the controller corrections.

## Unresolved business-policy and production risks

- Existing UI behavior demonstrates *intended staff access*, but does not
  independently approve giving every waiter access to the full historical
  invoice archive or all PDF contents. Confirm data minimization and retention
  with the application owner before production rollout.
- Invoice finalization must remain auditable. The code creates new invoices and
  does not implement a general edit/delete invoice API.
- Ordinary checkout may still need server-side idempotency protection to prevent
  duplicate purchases after network retries. Frontend double-click suppression
  alone does not establish that guarantee.
- Role tests and CI do not replace browser-based workflows, staging, backup
  recovery and real Azure configuration verification.
