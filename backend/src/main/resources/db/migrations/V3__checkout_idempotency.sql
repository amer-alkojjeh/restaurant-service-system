-- Store successful checkout request identities so repeated HTTP submissions
-- can safely return their original invoice and purchases.
-- Historical bills have NULL checkout keys and remain unchanged.
ALTER TABLE bill ADD COLUMN checkout_key varchar(36);
ALTER TABLE bill ADD COLUMN checkout_fingerprint varchar(64);

-- PostgreSQL permits multiple NULLs in a unique index, preserving existing
-- invoices and backwards-compatible checkouts that omit Idempotency-Key.
CREATE UNIQUE INDEX uk_bill_checkout_key ON bill (checkout_key);
