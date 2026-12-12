# TFAS-001 — WP-07 Developer Reproducibility and CI Parity

**Scope:** isolated local execution, exact-source CI parity, repeatability, diagnostics,
Windows compatibility and test evidence. This is **not** permission to merge,
deploy, point tests at staging/production, rewrite Git history or remove the
legacy full-stack smoke.

**Branch:** `deployment/production-readiness`  
**Architecture:** [TFAS-001](test-framework-architecture-specification.md)  
**Recovery contract:** [Gate 6](../../infra/testing/recovery/README.md)  
**Tracking:** [Issue #1](https://github.com/amer-alkojjeh/restaurant-service-system/issues/1)

## 1. Supported execution model

The Gate 2 controller alone starts, validates, stops or safely recovers each
isolated Docker Compose project. The Gate 7 wrapper does **not** start arbitrary
Docker stacks or load credentials into command-line arguments. It always calls
the approved controller's `status` action before running any test or recovery.

| Operation | POSIX wrapper | Windows PowerShell wrapper |
| --- | --- | --- |
| API only | `bash scripts/tfas-run.sh api RUN_ID` | `.\scripts\tfas-run.ps1 api RUN_ID` |
| Browser only | `bash scripts/tfas-run.sh browser RUN_ID headless` | `.\scripts\tfas-run.ps1 browser RUN_ID -BrowserMode headless` |
| Visible Chrome | `bash scripts/tfas-run.sh browser RUN_ID headed` | `.\scripts\tfas-run.ps1 browser RUN_ID -BrowserMode headed` |
| Recovery only | `bash scripts/tfas-run.sh recovery RUN_ID` | `.\scripts\tfas-run.ps1 recovery RUN_ID` |
| Complete suite | `bash scripts/tfas-run.sh all RUN_ID headless` | `.\scripts\tfas-run.ps1 all RUN_ID -BrowserMode headless` |
| Single test | `bash scripts/tfas-run.sh single RUN_ID tests/external/api/test_authentication.py::test_wrong_password` | `.\scripts\tfas-run.ps1 single RUN_ID tests/external/api/test_authentication.py::test_wrong_password` |

`RUN_ID` always means a *newly generated exact* value printed by
`scripts/test-e2e.* start`. Do not type `RUN_ID` literally or substitute an
arbitrary local/remote hostname, directory or database name.

`all` runs the **same discovered pytest API and browser files** as the
individual wrappers, then runs the infrastructure-owned PostgreSQL recovery
checks after those tests pass. No API/browser pytest code manages Docker or SQL.
The wrapper preserves the stack for repeated IDE/debug sessions and only the
Gate 2 `stop` action removes owned resources.

## 2. Windows prerequisites (not yet a claim of live acceptance)

- Windows 10/11 with Docker Desktop **in Linux containers mode**, a **local**
  selected Docker context, Docker Compose v2 and Google Chrome.
- CPython **3.12** with the Windows hash-locked dependencies:
  `python -m pip install --require-hashes --only-binary=:all: -r requirements/external-test-windows.lock`.
- The Windows dependency lock now includes `tzdata==2026.6` with its exact
  verified PyPI wheel hash. CPython `zoneinfo.ZoneInfo("Europe/Vienna")` must
  load and distinguish winter UTC+01:00 and summer UTC+02:00.
- To use a virtual environment, create and activate a Python 3.12 environment
  before invoking `python` or the PowerShell test wrapper. Ensure the test
  wrapper resolves the same interpreter as the one that installed dependencies.

Local Windows PowerShell example:

~~~powershell
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --disable-pip-version-check --require-hashes --only-binary=:all: -r requirements/external-test-windows.lock
python -c "from zoneinfo import ZoneInfo; print(ZoneInfo('Europe/Vienna'))"
.\scripts\test-e2e.ps1 start
# Copy the generated run ID from the output, then:
.\scripts\tfas-run.ps1 all tfas-0123456789abcdef -BrowserMode headless
.\scripts\tfas-run.ps1 single tfas-0123456789abcdef tests/external/browser/test_login.py::test_admin_login -BrowserMode headed
.\scripts\test-e2e.ps1 stop tfas-0123456789abcdef
~~~

The displayed ID is an *illustration* and cannot identify an existing stack.
Use the actual ID from the same `start` invocation throughout. If startup
fails after printing its ID, use `test-e2e.ps1 recover` with that ID; never
remove volumes manually.

**Important acceptance distinction:** Windows syntax, Python dependencies,
time-zone behavior and fake-Docker safety may be verified by GitHub-hosted
Windows runners; they are **not** evidence that the actual Windows workstation
has run Docker Desktop, Chrome in visible mode, or PostgreSQL recovery. Those
are deliberately pending until real environment evidence exists.

## 3. POSIX/Linux prerequisites

Local Docker Engine/Compose v2 with Linux containers, Python 3.12, Chrome and
Bash. Install `requirements/external-test.lock` with `--require-hashes`.
A typical local session:

~~~bash
python3 -m pip install --disable-pip-version-check --require-hashes --only-binary=:all: -r requirements/external-test.lock
bash scripts/test-e2e.sh start
# Use the exact newly printed ID:
bash scripts/tfas-run.sh all tfas-0123456789abcdef headless
bash scripts/tfas-run.sh browser tfas-0123456789abcdef headed
bash scripts/test-e2e.sh stop tfas-0123456789abcdef
~~~

## 4. Debugging one test in an IDE

Configure the IDE to use the **same Python 3.12 environment**, the repository
root as the working directory, and the `pytest` test runner.

**Example node ID:** `tests/external/browser/test_login.py::test_admin_login`

**Arguments:** `--tfas-run-id tfas-0123456789abcdef --tfas-browser-mode headed -vv`

Use an *actual* verified run ID. Start and keep the disposable stack running
outside the IDE first. Both PyCharm and VS Code Python debugging can execute
the test node directly without invoking any other API/browser test function.
The browser fixture launches visible Chrome for the selected test and closes
that session in a `finally` block. The sanitized login-failure diagnostics
contain no JWTs, passwords, raw console messages or personal data.

Confirm the generated JUnit report in `test-results/`. Run `status` after
the debugger exits, then `stop` when finished. Do not retain a stack for
production work, reuse it as a long-lived staging database or bypass a safety
refusal.

## 5. Continuous integration and three-run acceptance

The GitHub Actions workflow
[`tfas-gate7-repeatability.yml`](../../.github/workflows/tfas-gate7-repeatability.yml)
verifies POSIX/Windows command refusal, PowerShell syntax and the seasonal
timezone contract before it schedules **three independent Ubuntu jobs**.

Each trial:
1. Checks out the same commit, installs the same hash-locked Linux Python
   requirements and records Python, Docker, Compose and Chrome versions.
2. Starts a new, owner-labeled isolated Docker stack, discovers its random
   loopback ports and proves database identity.
3. Runs `bash scripts/tfas-run.sh all "$run_id" headless`, exactly the local
   entrypoint. This includes all independent API tests, all Selenium cases
   and the PostgreSQL persistence, backup and separate restore.
4. Verifies a JUnit report containing at least 25 passing API/browser cases
   with zero failures, errors or skips; checks the run identity again.
5. Removes only its own verified disposable stack and uploads non-sensitive
   result metadata/JUnit evidence.

This proves **three fresh Linux full-suite executions**, not three Windows
workstation executions or concurrent stacks on one shared Docker host. GitHub
matrix jobs use isolated runners. The Gate 2 isolated-stack concurrency
verification is a separate earlier acceptance gate.

## 6. WP-07 evidence checklist

- [x] Three clean Gate 7 complete-suite Ubuntu runs at revision `fb57721`,
  each with 25/25 API/browser cases and sanitized JUnit evidence:
  [GitHub Actions 48322749331](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749331).
- [x] Separate Gate 6 live PostgreSQL persistence and dump/restore acceptance:
  [GitHub Actions 48322749437](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749437).
- [x] Gate 8 individually selected all 25 API/browser cases, passed the reversed
  suite, and executed temporary API and browser extension tests through the
  local CLI; it verified cleanup and unchanged runner/unrelated-test hashes:
  [GitHub Actions 48322749487](https://github.com/amer-alkojjeh/restaurant-service-system/actions/runs/48322749487).
- [x] Gates 2–5, Gate 3 quality checks and the original production-readiness
  workflow are green at the same revision; see the [WP-08 cutover ledger](test-framework-cutover-ledger.md).
- [ ] A **real local Windows Docker Desktop** run starts, verifies, executes
  API, browser and recovery tests, and stops without touching unrelated data.
- [ ] A **real visible Chrome debugging session** is observed on that workstation
  for one selected browser test; no dependency on another test.
- [ ] Repeatability and version details are recorded with exact commit SHA,
  run IDs and pass/fail results. The native Windows evidence must not be
  inferred from an Ubuntu CI job or PowerShell source parsing.

When all items are evidenced, WP-07 can be signed off. WP-08 remains a
separate cutover/legacy-retirement decision.
