> **Historical Gate 3 foundation reference (superseded for operational instructions).** The API, Selenium browser, infrastructure recovery and reproducibility workflows are now implemented on `deployment/production-readiness`. For current commands, prerequisites, Windows testing and debugging use the [WP-07 developer verification guide](test-framework-developer-verification.md). For the exact 79-obligation mapping, staged WP-08 cutover conditions and outstanding native Windows requirements use the [WP-08 cutover ledger](test-framework-cutover-ledger.md). The rest of this document remains a dated Gate 3 record, not today's execution guide.

# TFAS-001 — Python test framework developer guide (Gate 3)

**Stage:** Gate 3 foundation; API/business and browser test migration are **not implemented** yet.  
**Branch:** deployment/production-readiness  
**Architecture:** [TFAS-001](test-framework-architecture-specification.md) · [ADRs](test-framework-adrs.md) · [Assertion inventory](test-framework-parity-matrix.md)  
**Infrastructure:** [Disposable stack guide](../../infra/testing/README.md)

## 1. Ownership

| Source | Scope |
| --- | --- |
| tests/external/support/config.py | Reads and validates the Gate 2 run manifest, owner file and credentials, then delegates read-only live identity verification to the Gate 2 lifecycle controller |
| tests/external/support/api_client.py | Strictly localhost-only urllib transport, explicit expected HTTP status, no redirects/proxies, sanitized errors and JSON response helper |
| tests/external/support/data_factories.py | Test-only unique emails, SSNR values and table numbers |
| tests/external/conftest.py | pytest option --tfas-run-id and session-scoped, verified-run-dependent clients |
| tests/framework/ | Docker-free safety, client, configuration, architecture and synthetic-data self-tests |
| tests/external/api/ | Reserved for independent API business tests in WP-04 |
| tests/external/browser/ | Reserved for independent Selenium browser tests in WP-05 |
| requirements/external-test.in | Pin direct Python dependencies |
| requirements/external-test.lock | Linux CPython 3.12 hash-locked direct and transitive dependencies |
| requirements/external-test-windows.lock | Windows CPython 3.12 hash-locked direct and transitive dependencies (including Windows-only cffi/colorama) |
| pyproject.toml | pytest markers, strict discovery, Ruff and mypy configuration |

Production backend and frontend toolchains remain in their original Maven and npm files.

## 2. Install reproducibly on Linux

Requires **CPython 3.12** and an isolated Python virtual environment. From repository root:

~~~bash
python3.12 -m venv .venv
.venv/bin/python -m pip install --require-hashes --only-binary=:all: \
  -r requirements/external-test.lock
.venv/bin/python -m pytest tests/framework -v
.venv/bin/ruff check tests/external/support tests/external/conftest.py \
  tests/framework/test_api_client.py tests/framework/test_run_configuration.py \
  tests/framework/test_synthetic_data.py tests/framework/test_dependency_rules.py
.venv/bin/ruff format --check tests/external/support tests/external/conftest.py \
  tests/framework/test_api_client.py tests/framework/test_run_configuration.py \
  tests/framework/test_synthetic_data.py tests/framework/test_dependency_rules.py
.venv/bin/python -m mypy tests/external/support
~~~

These tests do not need a Docker daemon or the restaurant application.

## 3. Install reproducibly on Windows PowerShell

Requires **CPython 3.12** (registered as py -3.12), Docker Desktop only for later live-stack usage, and an isolated virtual environment:

~~~powershell
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install --require-hashes --only-binary=:all: -r requirements/external-test-windows.lock
.\.venv\Scripts\python.exe -m pytest tests/framework -v
.\.venv\Scripts\ruff.exe check tests/external/support tests/external/conftest.py tests/framework/test_api_client.py tests/framework/test_run_configuration.py tests/framework/test_synthetic_data.py tests/framework/test_dependency_rules.py
.\.venv\Scripts\ruff.exe format --check tests/external/support tests/external/conftest.py tests/framework/test_api_client.py tests/framework/test_run_configuration.py tests/framework/test_synthetic_data.py tests/framework/test_dependency_rules.py
.\.venv\Scripts\python.exe -m mypy tests/external/support
~~~

Do not use the normal application .env or the legacy CI-only Python smoke script for local tests.

## 4. Live test execution boundary (future WP-04/WP-05)

The Gate 2 controller generates a synthetic run ID and creates a test-only application. It stores run credentials in a private ignored directory and a **non-secret** manifest.json with the run identity and dynamically discovered loopback frontend/backend ports.

After WP-04/WP-05 add business tests, a developer will use:

~~~bash
bash scripts/test-e2e.sh start
# Copy the generated run ID: tfas-<16 hex>.
.venv/bin/python -m pytest tests/external/api -v --tfas-run-id tfas-<actual-id>
bash scripts/test-e2e.sh stop tfas-<actual-id>
~~~

Windows has equivalent scripts/test-e2e.ps1 start/status/stop commands and pytest selection.

**Current Gate 3 scope:** No API or browser business test files have been added. Those commands are an interface contract, not evidence that the full E2E suite currently runs.

The pytest fixtures MUST refuse requests when the run ID is absent, invalid, not locally owned, inconsistent with the manifest, not mapped to loopback URLs, or when the Gate 2 controller's live read-only status verification fails. Callers cannot override API hosts or port numbers.

## 5. Using the shared HTTP client (WP-04 implementation contract)

~~~python
from tests.external.support.api_client import ApiClient

# client is injected by the verified pytest fixture, not constructed with an
# arbitrary external URL.
def example_case(api_client: ApiClient) -> None:
    response = api_client.get("/api/v1/users", expected_status=401)
    assert response.status == 401
~~~

This is an illustration of a future test, **not an existing executable file**.

The client defaults to a 20-second request timeout, does not use environment proxy settings, never follows redirects and only sends requests to a verified 127.0.0.1 HTTP origin. For POST/PUT/PATCH JSON request bodies, use the body mapping; authentication uses the explicit token parameter. Error messages must not print credentials, JWTs, request/response bodies or invoice PDF content.

## 6. Updating pinned Python dependencies

Only change tool versions with a reviewed purpose; Selenium 4.38.0 is intentionally preserved for behavioral parity pending later upgrade evaluation.

1. Edit requirements/external-test.in to the intended direct version(s).
2. On CPython 3.12, install pip-tools==7.7.0 in a separate tooling environment on both Linux and Windows.
3. Recompile the same hashed lock:
   ~~~bash
   pip-compile --generate-hashes --allow-unsafe --no-emit-index-url \
     --output-file requirements/external-test.lock requirements/external-test.in
   ~~~
4. On Windows CPython 3.12, generate requirements/external-test-windows.lock using the **same pip-compile flags** and input file; separately verify both locks with pip --require-hashes --only-binary=:all:. The Windows lock must include platform-only dependencies such as cffi and colorama.
5. Execute all Docker-free framework self-tests, Ruff, mypy and the existing four production-readiness jobs.
6. Review the diff, update this guide if versions/tooling behavior changed, and commit both requirements files together.

The platform locks are **not** to be regenerated ad hoc in every CI run: CI installs the reviewed committed lock. A new locked version may add or remove a transitive package; the complete diff must be reviewed.

## 7. Architectural quality boundary

The Gate 3 CI workflow checks all newly introduced support modules and the new architecture/HTTP/config/data framework tests using Ruff and mypy as specified. It runs the whole tests/framework suite, including Gate 2 safety tests, on Windows and Linux. Older Gate 2 harness code is not yet included in the incremental Ruff/type-check scope; adding it requires formatting review without compromising the accepted safety baseline.

When business test files are added in later gates, tests/framework/test_dependency_rules.py automatically scans them for prohibited cross-suite imports and direct database/Docker process dependencies.

## 8. Failure handling

- **Missing run ID:** Provide --tfas-run-id exactly as printed by scripts/test-e2e.* start.
- **Invalid manifest/credentials:** Do not edit the manifest or credential file manually. Inspect the isolated run, stop safely via the controller, and create a fresh run.
- **Controller status refusal:** Investigate the owned Compose project and database identity; never bypass the verifier by setting GITHUB_ACTIONS or pointing pytest at a general developer environment.
- **Dependency mismatch:** Install with the exact committed lock; if a platform lacks a compatible wheel, treat it as a Gate 3 defect and update the reviewed locking strategy.
- **Framework test failure:** Run the individual unittest/pytest node ID locally, then rerun the same locked quality checks used in CI.

## 9. Acceptance boundary

WP-03 acceptance requires hash-locked installation on both OS runners, complete Docker-free framework self-tests, Ruff/mypy quality gates, published JUnit reports and unchanged original four CI gates. Developer-machine Docker Desktop runtime verification is a separate WP-07 acceptance obligation.

The new external framework does not replace scripts/ci/disposable_full_stack_smoke.py, scripts/ci/disposable_browser_smoke.py or their current CI job before WP-04 through WP-08 migration/parity gates.
