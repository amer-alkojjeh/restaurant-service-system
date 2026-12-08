#!/usr/bin/env bash
# TFAS-001 Gate 2: disposable POSIX lifecycle controller.
set +x
set -euo pipefail
umask 077

ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)"
STATE_ROOT="$ROOT/.test-runs"
COMPOSE_FILE="$ROOT/infra/testing/compose.e2e.yml"
ACTION="${1:-}"
RUN_ID="${2:-}"
TOKEN=""
RUN_DIR=""
ENV_FILE=""
OWNER_FILE=""
MANIFEST_FILE=""
DB_NAME=""
VOLUME=""
NETWORK=""

fail() { printf 'TFAS safety refusal: %s\n' "$*" >&2; exit 1; }
need() { command -v "$1" >/dev/null 2>&1 || fail "missing required command: $1"; }

check_host() {
  need docker
  [[ -z "${DOCKER_HOST:-}" && -z "${DOCKER_CONTEXT:-}" ]] ||
    fail "Docker endpoint/context overrides forbidden"
  if compgen -e | grep -Eq '^TFAS_'; then fail "TFAS_* env overrides forbidden"; fi
  local context endpoint os
  context="$(docker context show 2>/dev/null)" || fail "cannot read Docker context"
  endpoint="$(docker context inspect "$context" --format '{{.Endpoints.docker.Host}}' 2>/dev/null)" ||
    fail "cannot inspect Docker endpoint"
  case "$endpoint" in unix://*|npipe://*) ;; *) fail "nonlocal Docker endpoint";; esac
  os="$(docker info --format '{{.OSType}}' 2>/dev/null)" || fail "Docker unavailable"
  [[ "$os" == "linux" ]] || fail "Linux container engine required"
  docker compose version >/dev/null 2>&1 || fail "Compose v2 required"
}

run_fields() {
  [[ "$RUN_ID" =~ ^tfas-[0-9a-f]{16}$ ]] || fail "invalid run ID"
  TOKEN="${RUN_ID#tfas-}"
  DB_NAME="tfas_$TOKEN"
  RUN_DIR="$STATE_ROOT/$RUN_ID"
  ENV_FILE="$RUN_DIR/stack.env"
  OWNER_FILE="$RUN_DIR/owner.id"
  MANIFEST_FILE="$RUN_DIR/manifest.json"
  VOLUME="${RUN_ID}_postgres_data"
  NETWORK="${RUN_ID}_default"
}

check_state() {
  run_fields
  [[ ! -L "$STATE_ROOT" && ! -L "$RUN_DIR" && ! -L "$ENV_FILE" && ! -L "$OWNER_FILE" && ! -L "$MANIFEST_FILE" ]] ||
    fail "run-state symlinks are forbidden"
  [[ -d "$RUN_DIR" && -f "$OWNER_FILE" && -f "$ENV_FILE" ]] ||
    fail "missing run identity/credential files"
  [[ "$(cat -- "$OWNER_FILE")" == "$RUN_ID" ]] || fail "owner marker mismatch"
  grep -Fqx "TFAS_RUN_ID=$RUN_ID" "$ENV_FILE" || fail "run ID mismatch"
  grep -Fqx "TFAS_DB_NAME=$DB_NAME" "$ENV_FILE" || fail "test DB name mismatch"
  grep -Fqx "TFAS_ADMIN_EMAIL=tfas-admin-$TOKEN@example.invalid" "$ENV_FILE" ||
    fail "admin identity mismatch"
}

compose() {
  docker compose --project-name "$RUN_ID" --file "$COMPOSE_FILE" --env-file "$ENV_FILE" "$@"
}

# Check every project container, named volume, and network before a destructive command.
verify_resources() {
  local required="$1" cid svc own kind listed volume_own volume_kind
  listed="$(docker ps -aq --filter "label=com.docker.compose.project=$RUN_ID")" ||
    fail "cannot enumerate project containers"
  local count=0
  while IFS= read -r cid; do
    [[ -n "$cid" ]] || continue
    count=$((count + 1))
    own="$(docker inspect --format '{{index .Config.Labels "com.ameralkojjeh.tfas.run"}}' "$cid" 2>/dev/null)" ||
      fail "uninspectable project container"
    kind="$(docker inspect --format '{{index .Config.Labels "com.ameralkojjeh.tfas.kind"}}' "$cid" 2>/dev/null)" ||
      fail "uninspectable container kind"
    svc="$(docker inspect --format '{{index .Config.Labels "com.docker.compose.service"}}' "$cid" 2>/dev/null)" ||
      fail "uninspectable Compose service"
    [[ "$own" == "$RUN_ID" && "$kind" == "disposable-test" ]] ||
      fail "unowned project container"
    case "$svc" in postgres|backend|frontend) ;; *) fail "unexpected project service";; esac
  done <<<"$listed"
  if docker volume inspect "$VOLUME" >/dev/null 2>&1; then
    volume_own="$(docker volume inspect --format '{{index .Labels "com.ameralkojjeh.tfas.run"}}' "$VOLUME" 2>/dev/null)" ||
      fail "cannot inspect DB volume"
    volume_kind="$(docker volume inspect --format '{{index .Labels "com.ameralkojjeh.tfas.kind"}}' "$VOLUME" 2>/dev/null)" ||
      fail "cannot inspect DB volume kind"
    [[ "$volume_own" == "$RUN_ID" && "$volume_kind" == "disposable-volume" ]] ||
      fail "unowned DB volume"
  elif [[ "$required" == "full" ]]; then fail "database volume missing"; fi
  if docker network inspect "$NETWORK" >/dev/null 2>&1; then
    own="$(docker network inspect --format '{{index .Labels "com.ameralkojjeh.tfas.run"}}' "$NETWORK" 2>/dev/null)" ||
      fail "cannot inspect network"
    kind="$(docker network inspect --format '{{index .Labels "com.ameralkojjeh.tfas.kind"}}' "$NETWORK" 2>/dev/null)" ||
      fail "cannot inspect network kind"
    [[ "$own" == "$RUN_ID" && "$kind" == "disposable-network" ]] ||
      fail "unowned project network"
  elif [[ "$required" == "full" ]]; then fail "test network missing"; fi
  if [[ "$required" == "full" ]]; then
    [[ "$count" -eq 3 ]] || fail "expected exactly 3 test containers"
    for svc in postgres backend frontend; do
      own="$(compose ps -aq "$svc")" || fail "cannot inspect Compose service"
      [[ -n "$own" ]] || fail "missing service: $svc"
    done
  fi
}

verify_marker() {
  local marker
  marker="$(compose exec -T postgres psql -X -qAt -v ON_ERROR_STOP=1 -U tfas_owner \
    -d "$DB_NAME" -c 'SELECT run_id FROM public.tfas_environment_identity;' 2>/dev/null)" ||
      fail "missing/unreadable test DB marker"
  [[ "$marker" == "$RUN_ID" ]] || fail "test DB identity mismatch"
}

check_bindings() {
  local front back bind port
  front="$(compose port frontend 80)" || fail "frontend test port unavailable"
  back="$(compose port backend 8080)" || fail "backend test port unavailable"
  for bind in "$front" "$back"; do
    case "$bind" in 127.0.0.1:*) ;; *) fail "non-loopback service binding";; esac
    port="${bind#127.0.0.1:}"
    [[ "$port" =~ ^[0-9]+$ && "$port" -gt 0 && "$port" -lt 65536 ]] ||
      fail "invalid published loopback port"
  done
  FRONT_URL="http://$front"
  BACK_URL="http://$back"
}

wait_for_app() {
  need curl
  local tries=0 frontend_code api_code
  while [[ "$tries" -lt 90 ]]; do
    frontend_code="$(curl --silent --max-time 2 --output /dev/null --write-out '%{http_code}' \
      "$FRONT_URL/" || true)"
    api_code="$(curl --silent --max-time 2 --output /dev/null --write-out '%{http_code}' \
      "$FRONT_URL/api/v1/users" || true)"
    if [[ "$frontend_code" == "200" && "$api_code" == "401" ]]; then return 0; fi
    tries=$((tries + 1))
    sleep 2
  done
  fail "application proxy did not reach expected 200/401 readiness"
}

bootstrap_marker_and_administrator() {
  # Only after resources, name, ports and app readiness were verified.
  # Create marker AFTER Flyway (which baselines a nonempty existing schema).
  compose exec -T postgres psql -X -q -v ON_ERROR_STOP=1 -U tfas_owner -d "$DB_NAME" \
    -c "CREATE TABLE public.tfas_environment_identity (run_id text PRIMARY KEY);
        INSERT INTO public.tfas_environment_identity(run_id) VALUES ('$RUN_ID');" \
    >/dev/null 2>&1 || fail "cannot initialize disposable DB marker"
  verify_marker
  local password
  password="$(sed -n 's/^TFAS_ADMIN_PASSWORD=//p' "$ENV_FILE")"
  [[ "$password" =~ ^[0-9a-f]{64}$ ]] || fail "invalid generated admin credentials"
  # Use psql stdin: never expose the generated administrator password as
  # an argument to docker/psql in the host process list.
  printf '%s\n' "CREATE EXTENSION IF NOT EXISTS pgcrypto;
      INSERT INTO application_user(admin,blocked,email,password,first_name,last_name)
      VALUES (TRUE,FALSE,'tfas-admin-$TOKEN@example.invalid',
      crypt('$password',gen_salt('bf',10)),'TFAS','Administrator');" |
    compose exec -T postgres psql -X -q -v ON_ERROR_STOP=1 -U tfas_owner -d "$DB_NAME" \
    >/dev/null 2>&1 || fail "cannot provision disposable administrator"
}

write_manifest() {
  printf '{"schema_version":1,"kind":"disposable","run_id":"%s","project":"%s","frontend_url":"%s","backend_url":"%s"}\n' \
    "$RUN_ID" "$RUN_ID" "$FRONT_URL" "$BACK_URL" >"$MANIFEST_FILE"
  chmod 600 -- "$MANIFEST_FILE"
}

verify_manifest() {
  [[ -f "$MANIFEST_FILE" && ! -L "$MANIFEST_FILE" ]] ||
    fail "disposable run manifest missing"
  grep -Fq "\"run_id\":\"$RUN_ID\"" "$MANIFEST_FILE" ||
    fail "run manifest identity mismatch"
  grep -Fq "\"frontend_url\":\"$FRONT_URL\"" "$MANIFEST_FILE" ||
    fail "run manifest frontend mismatch"
  grep -Fq "\"backend_url\":\"$BACK_URL\"" "$MANIFEST_FILE" ||
    fail "run manifest backend mismatch"
}

make_start() {
  [[ -z "$RUN_ID" ]] || fail "start generates its own run ID"
  check_host
  need od
  [[ ! -L "$STATE_ROOT" ]] || fail "state root is a symlink"
  mkdir -p -- "$STATE_ROOT"
  chmod 700 -- "$STATE_ROOT"
  local hex db_password jwt_secret admin_password
  hex="$(od -An -N8 -tx1 /dev/urandom | tr -d '[:space:]')"
  [[ "$hex" =~ ^[0-9a-f]{16}$ ]] || fail "random run ID generation failed"
  RUN_ID="tfas-$hex"
  run_fields
  mkdir -- "$RUN_DIR" || fail "run directory already exists"
  chmod 700 -- "$RUN_DIR"
  db_password="$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')"
  jwt_secret="$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')"
  admin_password="$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')"
  [[ "$db_password" =~ ^[0-9a-f]{64}$ && "$jwt_secret" =~ ^[0-9a-f]{64}$ &&
     "$admin_password" =~ ^[0-9a-f]{64}$ ]] || fail "credential generation failed"
  printf '%s\n' "$RUN_ID" >"$OWNER_FILE"
  printf 'TFAS_RUN_ID=%s\nTFAS_DB_NAME=%s\nTFAS_DB_PASSWORD=%s\nTFAS_JWT_SECRET=%s\nTFAS_ADMIN_EMAIL=%s\nTFAS_ADMIN_PASSWORD=%s\n' \
    "$RUN_ID" "$DB_NAME" "$db_password" "$jwt_secret" \
    "tfas-admin-$TOKEN@example.invalid" "$admin_password" >"$ENV_FILE"
  chmod 600 -- "$ENV_FILE" "$OWNER_FILE"
  unset db_password jwt_secret admin_password
  check_state
  [[ -z "$(docker ps -aq --filter "label=com.docker.compose.project=$RUN_ID")" ]] ||
    fail "run already has project containers"
  if docker volume inspect "$VOLUME" >/dev/null 2>&1; then fail "run volume already exists"; fi
  if docker network inspect "$NETWORK" >/dev/null 2>&1; then fail "run network already exists"; fi
  printf 'Run ID: %s\nIf startup fails, use: scripts/test-e2e.sh recover %s\n' "$RUN_ID" "$RUN_ID"
  compose up --detach --build || fail "Compose startup failed; use verified recovery"
  verify_resources full
  check_bindings
  wait_for_app
  bootstrap_marker_and_administrator
  write_manifest
  printf 'READY %s\nFrontend: %s\nBackend: %s\n' "$RUN_ID" "$FRONT_URL" "$BACK_URL"
  printf 'Credentials remain in protected local state; never commit them.\n'
}

status_run() {
  check_state
  check_host
  verify_resources full
  verify_marker
  check_bindings
  verify_manifest
  printf 'READY %s\nFrontend: %s\nBackend: %s\n' "$RUN_ID" "$FRONT_URL" "$BACK_URL"
}

clear_state() {
  rm -f -- "$ENV_FILE" "$OWNER_FILE" "$MANIFEST_FILE"
  rmdir -- "$RUN_DIR" || fail "run state includes unexpected files; inspect manually"
}

stop_run() {
  local mode="$1"
  check_state
  check_host
  if [[ "$mode" == "stop" ]]; then
    verify_resources full
    verify_marker
    check_bindings
    verify_manifest
  else
    verify_resources partial
  fi
  # The -p project is derived from a validated run identity. No --remove-orphans.
  compose down --volumes || fail "scoped Compose cleanup failed"
  [[ -z "$(docker ps -aq --filter "label=com.docker.compose.project=$RUN_ID")" ]] ||
    fail "project containers remain after cleanup"
  if docker volume inspect "$VOLUME" >/dev/null 2>&1; then fail "test volume remains"; fi
  if docker network inspect "$NETWORK" >/dev/null 2>&1; then fail "test network remains"; fi
  clear_state
  printf 'Removed verified disposable run: %s\n' "$RUN_ID"
}

case "$ACTION" in
  start) make_start ;;
  status) status_run ;;
  stop) stop_run stop ;;
  recover) stop_run recover ;;
  *) printf 'Usage: %s start | status <run-id> | stop <run-id> | recover <run-id>\n' "$0" >&2; exit 2 ;;
esac
