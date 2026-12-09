#!/usr/bin/env bash
# TFAS-001 Gate 7: one local/CI test entrypoint against an already verified stack.
# The separate Gate 2 controller alone owns start/stop/recover and credentials.
set +x
set -euo pipefail
umask 077

ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)"
ACTION="${1:-}"
RUN_ID="${2:-}"
NODE_ID=""
MODE="headless"

fail() { printf 'TFAS runner refusal: %s\n' "$*" >&2; exit 2; }
usage() {
  fail 'Usage: tfas-run.sh {api|browser|recovery|all} <run-id> [headless|headed] | single <run-id> <pytest-node-id> [headless|headed]'
}

[[ "$#" -ge 2 && "$#" -le 4 ]] || usage
[[ "$RUN_ID" =~ ^tfas-[0-9a-f]{16}$ ]] || fail 'invalid disposable run ID'
case "$ACTION" in
  api|recovery)
    [[ "$#" -eq 2 ]] || usage ;;
  browser|all)
    [[ "$#" -le 3 ]] || usage
    MODE="${3:-headless}" ;;
  single)
    [[ "$#" -ge 3 ]] || usage
    NODE_ID="$3"
    MODE="${4:-headless}"
    node_pattern='^tests/external/(api|browser)/test_[a-z0-9_]+\.py::test_[a-z0-9_]+(\[[A-Za-z0-9_./-]+\])?$'
    [[ "$NODE_ID" =~ $node_pattern ]] ||
      fail 'only an allowlisted external pytest function node ID can run' ;;
  *) usage ;;
esac
[[ "$MODE" == "headed" || "$MODE" == "headless" ]] ||
  fail 'browser mode must be headed or headless'

cd -- "$ROOT"
# Revalidate run ownership, DB marker and loopback bindings before any test.
bash scripts/test-e2e.sh status "$RUN_ID" >/dev/null ||
  fail 'disposable stack verification refused target'
command -v python3 >/dev/null 2>&1 || fail 'Python 3.12 executable is missing'

# On Windows the IANA database must come from the hash-locked tzdata package.
python3 -c 'from zoneinfo import ZoneInfo; ZoneInfo("Europe/Vienna")' >/dev/null 2>&1 ||
  fail 'Europe/Vienna IANA timezone unavailable; install pinned test dependencies'

mkdir -p test-results
REPORT="test-results/tfas-${RUN_ID}-${ACTION}.xml"

case "$ACTION" in
  api)
    python3 -m pytest tests/external/api -v --confcutdir=tests/external \
      --tfas-run-id "$RUN_ID" --junitxml="$REPORT" ;;
  browser)
    python3 -m pytest tests/external/browser -v --confcutdir=tests/external \
      --tfas-run-id "$RUN_ID" --tfas-browser-mode "$MODE" --junitxml="$REPORT" ;;
  single)
    python3 -m pytest "$NODE_ID" -vv --confcutdir=tests/external \
      --tfas-run-id "$RUN_ID" --tfas-browser-mode "$MODE" --junitxml="$REPORT" ;;
  recovery)
    bash scripts/test-recovery.sh run "$RUN_ID" ;;
  all)
    python3 -m pytest tests/external/api tests/external/browser -v --confcutdir=tests/external \
      --tfas-run-id "$RUN_ID" --tfas-browser-mode "$MODE" --junitxml="$REPORT"
    # This runs only after every external API/browser test has passed.
    bash scripts/test-recovery.sh run "$RUN_ID" ;;
esac

bash scripts/test-e2e.sh status "$RUN_ID" >/dev/null ||
  fail 'disposable stack lost verified identity during test execution'
printf 'PASS TFAS local/CI %s on owned disposable run %s\n' "$ACTION" "$RUN_ID"
