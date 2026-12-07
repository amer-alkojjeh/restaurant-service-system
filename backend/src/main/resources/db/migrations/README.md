# Database migrations

This directory contains the Flyway-managed PostgreSQL schema.

- `V1__initial_schema.sql`: creates tables, keys, and indexes for a new empty database.
- `V2__enforce_invoice_number_integrity.sql`: checks existing invoice numbers and applies the NOT NULL and uniqueness rules without deleting data.
- The legacy destructive `V0__clear_schema.sql` is archived outside the migration directory and must never be executed against a persistent database.

## Fresh database

Run Flyway against an empty PostgreSQL database with migration location `classpath:db/migrations`. Flyway applies V1 followed by V2. Application startup uses Hibernate `ddl-auto: validate`, not schema generation.

## Existing database

**Before upgrading:** take a verified PostgreSQL backup and inspect the existing schema, Flyway history, and invoice records. Do not initialize a new empty database over an existing production volume.

With `baseline-on-migrate: true` and `baseline-version: 1`, a non-empty legacy schema with no Flyway history is marked at version 1. Flyway then applies V2, preserving existing records. This presumes that the legacy schema is structurally compatible with V1; verify this with a schema comparison and Hibernate validation.

V2 stops with an explicit error if existing bills have NULL or duplicate invoice IDs. Resolve these records through an approved data correction before retrying. Do not silently deduplicate invoices.

If a database already has a Flyway history, review its migration versions before applying this new sequence; do not overwrite or repair history automatically.

## Deployment verification

Verify fresh-schema migration, the upgrade path on a copy of the real database, idempotent subsequent startup, and persistence across container restarts. The CI migration test validates only a disposable PostgreSQL instance; it is **not** evidence that an unknown live database can be upgraded without review.
