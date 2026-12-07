-- Upgrade existing, non-empty databases without deleting invoice history.
-- Review the reported data-quality errors before retrying this migration.

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM bill WHERE invoice_id IS NULL) THEN
        RAISE EXCEPTION 'Cannot enforce invoice_id NOT NULL: existing bills contain null invoice numbers';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM bill
        GROUP BY invoice_id
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Cannot enforce invoice number uniqueness: duplicate invoice numbers exist';
    END IF;
END
$$;

ALTER TABLE bill ALTER COLUMN invoice_id SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_index i
        JOIN pg_attribute a
          ON a.attrelid = i.indrelid
         AND a.attname = 'invoice_id'
        WHERE i.indrelid = 'bill'::regclass
          AND i.indisunique
          AND i.indnkeyatts = 1
          AND i.indkey[0] = a.attnum
    ) THEN
        ALTER TABLE bill
            ADD CONSTRAINT uk_bill_invoice_id UNIQUE (invoice_id);
    END IF;
END
$$;

-- Allocate invoice identifiers in PostgreSQL so concurrent checkouts cannot
-- collide and JavaScript clients never need to represent a 64-bit number.
CREATE SEQUENCE IF NOT EXISTS invoice_id_seq START WITH 1 INCREMENT BY 1;

DO $$
DECLARE
    maximum_invoice_id bigint;
    sequence_last_value bigint;
    sequence_was_called boolean;
    next_invoice_id bigint;
BEGIN
    SELECT COALESCE(MAX(invoice_id), 0)
      INTO maximum_invoice_id
      FROM bill;

    SELECT last_value, is_called
      INTO sequence_last_value, sequence_was_called
      FROM invoice_id_seq;

    next_invoice_id := GREATEST(
        maximum_invoice_id + 1,
        CASE WHEN sequence_was_called THEN sequence_last_value + 1 ELSE sequence_last_value END
    );

    PERFORM setval('invoice_id_seq', next_invoice_id, false);
END
$$;
