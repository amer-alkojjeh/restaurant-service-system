# Checkout retry integrity

## Problem confirmed from source and tests

The normal `POST /api/v1/bills` route previously allocated a new invoice
number on every successful HTTP invocation. After an uncertain network result,
sending the same checkout again therefore created a second invoice and another
set of purchases. Disabling repeated clicks in Angular did not prevent that.

Eight database-backed integration scenarios were introduced before correction.
Five failed against the original implementation: sequential retry, parallel
retry, conflicting payload, cross-account key reuse and malformed key.

## HTTP contract

The normal checkout route accepts an optional `Idempotency-Key` header
containing a canonical UUID, e.g.:

```http
POST /api/v1/bills
Idempotency-Key: 8a05a1ef-5368-466e-a13c-e54cfdbd0c77
Content-Type: application/json
```

- **First successful request:** Creates the invoice and purchases atomically,
  returning HTTP 200 and their normal purchase response.
- **Same key, actor and checkout contents:** Returns HTTP 200 with the
  original purchase records and invoice number; no new invoice or purchases.
- **Same key with a different actor, timestamp, table context, dish IDs or
  quantities:** Returns HTTP 409; no data is modified and no historical
  invoice content is disclosed.
- **Malformed UUID header:** Returns HTTP 400 before persistence.
- **Failed validation or rolled-back transaction:** Does not reserve the key.
  The request may be retried after correcting the issue.
- **Different keys:** Represent different checkouts and can create
  distinct invoices even when the items are identical.
- **Omitted header:** Preserves the existing HTTP contract. These clients
  remain exposed to duplicate submissions; they must supply stable keys to
  obtain idempotent semantics.
- **Legacy `POST /api/v1/bills/{invoiceNumber}`:** Remains administrator-only,
  with its original invoice-number uniqueness rules, outside this new
  header-based contract.

The client must retain both the key and **identical checkout contents** on
retry. The Angular dialog now caches them after the first submission. A
selection edit starts a new logical checkout and resets the key.

## Persistence and concurrency

Flyway V3 adds nullable `bill.checkout_key` and
`bill.checkout_fingerprint` columns, plus a unique index on the key.
Historical invoices and compatibility requests retain NULL keys.

For keyed requests, the backend acquires a transaction-scoped PostgreSQL
advisory lock derived from the UUID **before** checking for an existing
invoice. This serializes simultaneous requests with the same key across
application instances, even when the invoice does not yet exist.
The unique index provides a second database-enforced invariant.

A SHA-256 fingerprint is built from the authenticated user, payment timestamp,
reservation/table context and sorted dish identifiers including multiplicity.
Client-supplied dish prices and persistence IDs are excluded because they
are not authoritative. A successful retry returns purchases belonging to
the original invoice, in stored ID order.

## Verification and release limitations

- `CheckoutIdempotencyTest` verifies sequential, concurrent and
  cross-account retries, payload conflicts, invalid keys, failed requests,
  distinct checkouts and compatibility without keys.
- Angular tests verify that requests carry their header and that the dialog
  reuses both key and original request on a network-error retry.
- These tests use disposable PostgreSQL; actual production data still
  requires backup/restore and V3 migration rehearsal.
- A successful replay guarantees **no second invoice/purchase** for the same
  key, not byte-for-byte identical responses if the live dish catalogue
  changes subsequently.
- This change does not add payment-provider integration, a refund workflow,
  or a new invoice editing feature. A production client that omits its key
  cannot receive the retry guarantee.
