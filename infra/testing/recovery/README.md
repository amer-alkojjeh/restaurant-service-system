# TFAS-001 — Independent PostgreSQL persistence and recovery (WP-06)

This directory owns recovery verification, **separate from Python API pytest
and Selenium browser tests**. It preserves frozen recovery obligations
REC-01 through REC-08 in the architecture traceability matrix.

The original CI-only full-stack smoke and persistence test remain unchanged
until WP-08 establishes an approved cutover.

## Infrastructure contract

- Launch **only** a Gate 2 controller-created disposable run. A status check
  must validate local Docker, matching project/container/volume/network labels,
  the database identity marker, loopback HTTP bindings, manifest and private
  synthetic credentials before any mutation.
- Create a synthetic probe and **recreate only the PostgreSQL service** with
  Compose (up --force-recreate --no-deps postgres). Assert container identity
  changed and the persisted probe still exists in the same labeled volume.
- Use seed_records.py solely as an HTTP-based **support seeder** for unique
  waiter, catalog, reservation and invoice records. It imports no API test
  case or Selenium Page Object. It prints only synthetic identifiers.
- Check the source database's six frozen counts
  admin | waiter | dish | reservation | PDF-bearing invoice | purchases
  against 1|1|1|1|1|2; reject non-decimal invoice IDs.
- Use pg_dump -Fc **inside the isolated PostgreSQL container**, restore
  with pg_restore --exit-on-error --no-owner into a **new uniquely generated
  temporary database**, and compare its restored marker and six counts.
- Never restore onto the application database, remove an unverified database,
  reuse a developer Compose file, touch Azure or run generic Docker pruning.
  On an interrupted recovery, use Gate 2's identity-scoped controller for
  cleanup of the entire disposable stack.
- On success, the runner removes the temporary archive/restore DB after
  rechecking identity. On error, Gate 2 scoped stack teardown removes the
  owned volume; do not bypass the guardrails.

## Local usage

After scripts/test-e2e.sh start or scripts/test-e2e.ps1 start, use the exact
generated run ID (the ID below is an example, not a standing environment).

### POSIX/Linux

~~~bash
bash scripts/test-recovery.sh run tfas-0123456789abcdef
bash scripts/test-e2e.sh status tfas-0123456789abcdef
bash scripts/test-e2e.sh stop tfas-0123456789abcdef
~~~

### Windows PowerShell (Docker Desktop Linux containers)

~~~powershell
.\scripts\test-recovery.ps1 run tfas-0123456789abcdef
.\scripts\test-e2e.ps1 status tfas-0123456789abcdef
.\scripts\test-e2e.ps1 stop tfas-0123456789abcdef
~~~

Python 3.12, local Docker and the Gate 2 lifecycle prerequisites are required.
The Windows version is provided and fake-Docker safety-tested; a real native
Windows Docker Desktop live execution remains a WP-07 gate.

## CI / traceability

The Gate 6 recovery workflow runs static source checks and fake-Docker
negative tests on Linux and Windows, then executes the POSIX runner against
a fresh isolated Ubuntu stack. It publishes only bounded PASS evidence; no
credentials, JWTs, SQL records or invoice/PDF bytes.

| Frozen obligation | New owner |
| --- | --- |
| REC-01 | Runner validates decimal invoice identifier before SQL |
| REC-02, REC-03 | Source six-count SQL against generated REST data |
| REC-04 | PostgreSQL custom-format dump inside owned container |
| REC-05 | Separate unique named DB with exit-on-error restore |
| REC-06 | Restored ownership marker and six-count comparison |
| REC-07 | Isolated run-scoped persistence probe |
| REC-08 | Owned PostgreSQL container recreation; persistent probe |

The recovery action does not import or invoke pytest business test cases.
