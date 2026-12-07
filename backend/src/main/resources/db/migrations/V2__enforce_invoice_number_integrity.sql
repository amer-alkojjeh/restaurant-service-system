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
