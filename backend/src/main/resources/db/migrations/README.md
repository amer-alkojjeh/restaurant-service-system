# Database migrations

This directory is the configured Flyway migration location.

No executable schema-creation baseline is currently present. The former
`V0__clear_schema.sql` script was archived under `../legacy/` because it
drops every table in the current schema and is unsafe for application startup.

Do not deploy this application against a new, empty database yet. Production
startup currently expects an existing schema and uses Hibernate validation.
Before enabling fresh-database provisioning, add and review a complete,
forward-only schema baseline migration.

Existing non-empty databases without Flyway history are baselined at version
0. Subsequent migrations must start at version 1. Before applying data
constraints, audit existing records for nulls and duplicates and provide an
explicit remediation plan.
