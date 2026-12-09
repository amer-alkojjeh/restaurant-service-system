#!/usr/bin/env bash
# WP-08 / AC-15: prove a new API and browser test can be added independently.
# Temporary probes are removed on exit; runner and existing tests are hashed.
set +x
set -euo pipefail
umask 077

ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd -P)"
RUN_ID="${1:-}"
fail() { printf 'TFAS extension exercise refusal: %s\n' "$*" >&2; exit 2; }
[[ "$RUN_ID" =~ ^tfas-[0-9a-f]{16}$ ]] || fail 'invalid disposable run ID'

cd -- "$ROOT"
bash scripts/test-e2e.sh status "$RUN_ID" >/dev/null ||
  fail 'Gate 2 refused the disposable target'

API_PROBE="tests/external/api/test_wp08_api_extension_probe.py"
UI_PROBE="tests/external/browser/test_wp08_browser_extension_probe.py"
[[ ! -e "$API_PROBE" && ! -e "$UI_PROBE" ]] ||
  fail 'extension probe path already exists; refusing overwrite'

runner_before="$(sha256sum scripts/tfas-run.sh scripts/tfas-run.ps1)"
unrelated_before="$(sha256sum \
  tests/external/api/test_authentication.py \
  tests/external/browser/test_login.py \
  tests/external/support/business_fixtures.py)"
cleanup() {
  rm -f -- "$API_PROBE" "$UI_PROBE"
}
trap cleanup EXIT

cat > "$API_PROBE" <<'PY'
"""Temporary WP-08 AC-15 API extension exercise."""

from __future__ import annotations

import pytest
from tests.external.support.api_client import ApiClient

pytestmark = pytest.mark.api


def test_extension_probe(api_client: ApiClient, admin_token: str) -> None:
    response = api_client.get("/api/v1/users", token=admin_token, expected_status=200)
    assert response.status == 200
PY

cat > "$UI_PROBE" <<'PY'
"""Temporary WP-08 AC-15 browser extension exercise."""

from __future__ import annotations

import pytest
from selenium.webdriver.remote.webdriver import WebDriver
from tests.external.support.browser_pages import NavigationBar
from tests.external.support.config import TestRunConfig

pytestmark = pytest.mark.browser


def test_extension_probe(admin_browser: WebDriver, tfas_run: TestRunConfig) -> None:
    navigation = NavigationBar(admin_browser, tfas_run.frontend_url)
    navigation.wait_for_link("Users")
    assert navigation.has_link("Users")
PY

python3 -m ruff check "$API_PROBE" "$UI_PROBE"
python3 -m ruff format --check "$API_PROBE" "$UI_PROBE"
if ! collection_output="$(python3 -m pytest --collect-only -q "$API_PROBE" "$UI_PROBE" 2>&1)"; then
  printf '%s\n' "$collection_output"
  fail 'temporary extension probes could not be collected'
fi
printf '%s\n' "$collection_output"
grep -q '2 tests collected' <<< "$collection_output" ||
  fail 'expected exactly two temporary extension probes'

bash scripts/tfas-run.sh single "$RUN_ID" \
  tests/external/api/test_wp08_api_extension_probe.py::test_extension_probe headless
bash scripts/tfas-run.sh single "$RUN_ID" \
  tests/external/browser/test_wp08_browser_extension_probe.py::test_extension_probe headless

runner_after="$(sha256sum scripts/tfas-run.sh scripts/tfas-run.ps1)"
unrelated_after="$(sha256sum \
  tests/external/api/test_authentication.py \
  tests/external/browser/test_login.py \
  tests/external/support/business_fixtures.py)"
[[ "$runner_before" == "$runner_after" ]] ||
  fail 'runner changed during the extension exercise'
[[ "$unrelated_before" == "$unrelated_after" ]] ||
  fail 'an existing unrelated test/support file changed during the extension exercise'

cleanup
trap - EXIT
git diff --quiet -- scripts/tfas-run.sh scripts/tfas-run.ps1 \
  tests/external/api tests/external/browser tests/external/support ||
  fail 'extension exercise left changes in the runner or test sources'
[[ -z "$(git status --porcelain --untracked-files=all)" ]] ||
  fail 'extension exercise left untracked or modified files'
bash scripts/test-e2e.sh status "$RUN_ID" >/dev/null ||
  fail 'disposable stack identity changed during extension exercise'
printf 'PASS WP-08 AC-15: independent API and browser extensions; runner and unrelated tests unchanged\n'
