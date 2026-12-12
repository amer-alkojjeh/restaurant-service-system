# Reservation-to-invoice workflow

This guide describes the staff workflow represented by the Angular application. Reservation completion and checkout are separate operations.

## 1. Prepare tables and the menu

An administrator maintains the floor layout, table coordinates and capacities, and the dish catalogue. Authorized staff can read the tables and menu when handling reservations or billing.

The [floor-plan authorization contract](../floorplan-authorization.md) and [billing authorization contract](../billing-announcement-authorization.md) define operation-specific permissions.

## 2. Create and manage a reservation

Open **Reservations** and use the reservation form to enter the guest information, party size, start and end times, and selected tables. The backend checks the reservation and table constraints.

Staff can filter reservations by guest, time period or table, inspect a reservation and modify or delete it. The floor-plan view shows seating context. Table deactivation that would affect a future multi-table reservation is blocked with a conflict response rather than silently deleting the booking.

See [reservation authorization](../reservation-authorization.md) and [staging acceptance](../staging-acceptance.md).

## 3. Complete a reservation

The reservation interface provides a **Finish reservation** operation. It updates the reservation's end time. This does **not** automatically issue an invoice.

Source: [finish-reservation component](../../frontend/src/app/components/pages/reservation/reservation-finish/reservation-finish.component.ts).

## 4. Record purchases and issue an invoice

From **Billing**, staff can open a checkout dialog and select menu items. Checkout submits a bill request to `POST /api/v1/bills`, creating purchase records and an invoice.

The checkout dialog can also receive a reservation context (including the reservation's start time and served tables). It preserves the submitted request and its UUID idempotency key if an HTTP failure makes the result uncertain. Repeating the same checkout with the same key does not create a second invoice; changing the selection starts a new checkout identity.

Source: [billing component](../../frontend/src/app/components/pages/billing/billing.component.ts), [checkout dialog](../../frontend/src/app/components/pages/billing/billing-add/billing-add.component.ts) and [idempotency contract](../checkout-idempotency.md).

## 5. Retrieve the invoice

The billing page lists invoice summaries. Selecting an invoice opens its generated PDF through the backend's invoice endpoint.

The invoice and purchases are stored in PostgreSQL. Verification of PDF contents, persistence, restore and live-environment behavior is covered by the [staging acceptance checklist](../staging-acceptance.md).

## Current boundary

This project implements internal restaurant billing, not external payment-provider settlement or an automatic guest-notification workflow. Separate release acceptance is required before treating the application as operationally deployed.
