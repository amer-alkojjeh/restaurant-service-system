#!/usr/bin/env bash
# TFAS-001 Gate 6: independent PostgreSQL persistence and restore verifier.
# This script MUST NEVER be pointed at the ordinary or production Compose stack.
set +x
set -euo pipefail
umask 077

ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)"
ACTION="${1:-}"
RUN_ID="${2:-}"

fail() { printf 'TFAS recovery refusal: %s\n' "$*" >&2; exit 1; }
[[ "$ACTION" == "run" && "$#" -eq 2 ]] || fail 'Usage: scripts/test-recovery.sh run <generated-run-id>'
[[ "$RUN_ID" =~ ^tfas-[0-9a-f]{16}$ ]] || fail 'invalid disposable run ID'

TOKEN="${RUN_ID#tfas-}"
DB_NAME="tfas_$TOKEN"
ENV_FILE="$ROOT/.test-runs/$RUN_ID/stack.env"
COMPOSE_FILE="$ROOT/infra/testing/compose.e2e.yml"

# Reuse the controller's checks: local Docker, owned container/volume/network,
# DB marker, protected manifest and loopback endpoints before each mutation.
verify() {
  bash "$ROOT/scripts/test-e2e.sh" status "$RUN_ID" >/dev/null ||
    fail 'verified disposable run status was refused'
}

compose() {
  docker compose --project-name "$RUN_ID" --file "$COMPOSE_FILE" \
    --env-file "$ENV_FILE" "$@"
}

sql() {
  local database="$1" statement="$2"
  printf '%s\n' "$statement" |
    compose exec -T postgres psql -X -qAt -v ON_ERROR_STOP=1 -U tfas_owner -d "$database"
}

verify
command -v python3 >/dev/null 2>&1 || fail 'Python 3 required for REST-based source seeding'
command -v od >/dev/null 2>&1 || fail 'od required for unique recovery identity'
NONCE="$(od -An -N6 -tx1 /dev/urandom | tr -d '[:space:]')"
[[ "$NONCE" =~ ^[0-9a-f]{12}$ ]] || fail 'invalid recovery nonce'
PROBE_ID="tfas-probe-$NONCE"
RESTORE_DB="tfas_restore_${TOKEN}_${NONCE}"
DUMP_PATH="/tmp/tfas-recovery-${TOKEN}-${NONCE}.dump"

# REC-07: disposable-only SQL persistence probe; no real user data.
sql "$DB_NAME" "CREATE TABLE IF NOT EXISTS public.tfas_recovery_probe (
    run_id text NOT NULL,
    probe_id text PRIMARY KEY
  );
  INSERT INTO public.tfas_recovery_probe(run_id, probe_id)
  VALUES ('$RUN_ID', '$PROBE_ID');" >/dev/null ||
  fail 'cannot create disposable persistence probe'
before="$(compose ps -q postgres)" || fail 'cannot identify original disposable PostgreSQL container'
[[ -n "$before" ]] || fail 'original PostgreSQL container is missing'

# REC-08: recreate ONLY the verified project PostgreSQL service, reusing its
# owned named volume. Frontend/backend containers and ports are untouched.
verify
compose up --detach --force-recreate --no-deps postgres >/dev/null ||
  fail 'verified PostgreSQL service recreation failed'
after="$(compose ps -q postgres)" || fail 'cannot identify recreated PostgreSQL container'
[[ -n "$after" && "$after" != "$before" ]] ||
  fail 'PostgreSQL container identity did not change'
ready=0
for attempt in $(seq 1 30); do
  if compose exec -T postgres pg_isready -U tfas_owner -d "$DB_NAME" >/dev/null 2>&1; then
    ready=1
    break
  fi
  sleep 2
done
[[ "$ready" -eq 1 ]] || fail 'recreated PostgreSQL container did not become ready'
verify
probe_count="$(sql "$DB_NAME" "SELECT COUNT(*) FROM public.tfas_recovery_probe
  WHERE run_id='$RUN_ID' AND probe_id='$PROBE_ID';")" ||
  fail 'persistence probe is unreadable'
[[ "$probe_count" == "1" ]] || fail 'persistence probe was not retained'
printf 'PASS REC-07/08: persistence probe survives owned PostgreSQL container recreation\n'

# The infrastructure test invokes a support seeder, never an API test case.
# All waiter/dish/reservation/billing writes are through public REST endpoints.
seed="$(cd "$ROOT" && python3 -m infra.testing.recovery.seed_records "$RUN_ID")" ||
  fail 'REST source-data provisioning failed'
[[ "$seed" != *$'\n'* ]] || fail 'invalid recovery seed output'
IFS='|' read -r waiter_email dish_id reservation_id invoice extra <<< "$seed"
[[ -z "${extra:-}" &&
   "$waiter_email" =~ ^tfas-waiter-${TOKEN}-[0-9a-f]{12}@example\.invalid$ &&
   "$dish_id" =~ ^[0-9]{1,19}$ && "$reservation_id" =~ ^[0-9]{1,19}$ &&
   "$invoice" =~ ^[0-9]{1,19}$ ]] ||
  fail 'invalid synthetic recovery source identifiers'

# REC-01..03: exactly the six original counts before snapshotting.
COUNTS_SQL="SELECT
 (SELECT COUNT(*) FROM application_user WHERE email='tfas-admin-$TOKEN@example.invalid'),
 (SELECT COUNT(*) FROM application_user WHERE email='$waiter_email'),
 (SELECT COUNT(*) FROM dish WHERE id=$dish_id),
 (SELECT COUNT(*) FROM reservation WHERE id=$reservation_id),
 (SELECT COUNT(*) FROM bill WHERE invoice_id=$invoice AND OCTET_LENGTH(pdf)>100),
 (SELECT COUNT(*) FROM purchase WHERE invoice_id=$invoice);"
verify
original="$(sql "$DB_NAME" "$COUNTS_SQL")" || fail 'source records cannot be inspected'
[[ "$original" == "1|1|1|1|1|2" ]] ||
  fail 'source record counts violate frozen recovery parity'
printf 'PASS REC-01/03: decimal invoice and six source record counts\n'

# REC-04..06: archive inside owned PostgreSQL container, create a uniquely
# named restore DB, and compare the same six counts, never overwriting source.
exists="$(sql "$DB_NAME" "SELECT COUNT(*) FROM pg_database WHERE datname='$RESTORE_DB';")" ||
  fail 'cannot verify restore database absence'
[[ "$exists" == "0" ]] || fail 'a recovery database with this identity already exists'
verify
compose exec -T postgres pg_dump -U tfas_owner -Fc -f "$DUMP_PATH" "$DB_NAME" >/dev/null ||
  fail 'pg_dump archive creation failed'
verify
exists="$(sql "$DB_NAME" "SELECT COUNT(*) FROM pg_database WHERE datname='$RESTORE_DB';")" ||
  fail 'cannot reverify restore database absence'
[[ "$exists" == "0" ]] || fail 'restore target is no longer absent'
compose exec -T postgres createdb -U tfas_owner "$RESTORE_DB" >/dev/null ||
  fail 'cannot create a separate disposable restore database'
compose exec -T postgres pg_restore --exit-on-error --no-owner \
  -U tfas_owner -d "$RESTORE_DB" "$DUMP_PATH" >/dev/null ||
  fail 'pg_restore into separate database failed'
verify
restored_marker="$(sql "$RESTORE_DB" 'SELECT run_id FROM public.tfas_environment_identity;')" ||
  fail 'restored disposable database identity is missing'
[[ "$restored_marker" == "$RUN_ID" ]] ||
  fail 'restored disposable database identity mismatch'
restored="$(sql "$RESTORE_DB" "$COUNTS_SQL")" ||
  fail 'restored records cannot be inspected'
[[ "$restored" == "$original" && "$restored" == "1|1|1|1|1|2" ]] ||
  fail 'restored record counts differ from source'
printf 'PASS REC-04/06: pg_dump and separate pg_restore preserve six record counts\n'

# Cleanup is limited to this verified container and uniquely generated
# restore DB/dump path; the app database and named volume are never deleted.
verify
[[ "$(sql "$RESTORE_DB" 'SELECT run_id FROM public.tfas_environment_identity;')" == "$RUN_ID" ]] ||
  fail 'restore identity lost before scoped cleanup'
compose exec -T postgres dropdb -U tfas_owner "$RESTORE_DB" >/dev/null ||
  fail 'cannot drop verified temporary restore database'
compose exec -T postgres rm -f -- "$DUMP_PATH" >/dev/null ||
  fail 'cannot remove verified temporary archive'
printf 'PASS TFAS Gate 6: independent disposable database recovery verification\n'
