> **Current execution:** Gates 2–6 and three Ubuntu CI full-suite repeatability runs have passed. Use the [WP-07 developer verification guide](../../docs/architecture/test-framework-developer-verification.md) for executable Windows/POSIX API, browser, recovery and local debugging commands. The Gate 2 checklist below records the original isolated-infrastructure design; native Windows Docker Desktop/visible Chrome acceptance is intentionally still open. See the [WP-08 cutover ledger](../../docs/architecture/test-framework-cutover-ledger.md) before any legacy removal.

# TFAS-001 — Disposable test stack (Gate 2)

**Status:** Gate 2 safety accepted; independent API, browser and recovery verification is implemented. WP-07 local/CI reproducibility is under verification. Native Windows Docker Desktop live acceptance remains open.

**Owner:** deployment/production-readiness. References: [TFAS-001](../../docs/architecture/test-framework-architecture-specification.md), [ADR-005 and ADR-006](../../docs/architecture/test-framework-adrs.md), and [Issue #1](https://github.com/amer-alkojjeh/restaurant-service-system/issues/1).

This environment is completely separate from the existing repository-root docker-compose.yml and .env. Do not combine Compose files or run the old CI-only Python smoke script locally.

## Included files and responsibilities

| File | Responsibility |
| --- | --- |
| compose.e2e.yml | Dedicated Angular/Nginx, Spring Boot, PostgreSQL stack; loopback random frontend/backend ports, internal-only Postgres, isolated volume/network |
| scripts/test-e2e.sh | POSIX/Linux/macOS host lifecycle controller |
| scripts/test-e2e.ps1 | Native Windows PowerShell lifecycle controller (Docker Desktop Linux containers) |
| tests/framework/test_environment_safety.py | Fake-Docker negative safety tests; no Docker daemon access |
| .github/workflows/tfas-gate2-safety.yml | Linux/Windows safety verification independent of the existing four-job workflow |

## Safety contract

1. **Generated ID:** start creates a unique run ID in the form tfas-<16 lowercase hex>; status/stop/recover require that exact ID.
2. **Private state and run manifest:** .test-runs/<run-id>/stack.env stores generated database, JWT and administrator credentials, owner.id records the identity, and manifest.json contains only the run ID/project and discovered loopback frontend/backend URLs. All three are excluded from Git. The POSIX controller restricts file modes; Windows applies user-only ACLs.
3. **No developer Compose:** controllers exclusively use infra/testing/compose.e2e.yml and --project-name <generated-id>. They never invoke the root Compose file.
4. **No remote Docker:** remote/nonlocal Docker context or DOCKER_HOST/DOCKER_CONTEXT/TFAS_* overrides cause refusal.
5. **Explicit ownership:** all project containers, the named test volume and default network must carry matching run and type labels before normal teardown.
6. **Database marker:** after Spring Boot starts and completes Flyway migrations, the test DB receives a table containing the verified run identity. Normal stop requires the marker to match.
7. **Recovery after partial start:** recover may remove incomplete resources only when all existing resources carry matching ownership labels, even if database marker setup failed.
8. **No broad prune:** controllers do not use docker system prune, the ordinary dev Compose configuration, generic down -v, or --remove-orphans.
9. **Bounded readiness:** require frontend root GET / to respond 200 and anonymous protected API GET /api/v1/users to respond 401 through Nginx.
10. **Initial administrator only:** bootstrap provisions one synthetic administrator after test DB identity verification. Its password is sent to psql through standard input rather than a Docker command argument. Regular business data and waiter setup belong to later pytest API fixtures.

## Local lifecycle and developer test execution

Prerequisites: local Docker Engine and Compose v2 with Linux containers. POSIX needs bash, curl and standard utilities. Native Windows needs Windows PowerShell and Docker Desktop in Linux container mode. Use Python 3.12 and the appropriate hash-locked test dependencies. See [WP-07 developer verification](../../docs/architecture/test-framework-developer-verification.md) for identical pytest paths in CI and local CLI, visible Chrome debugging and repeatability acceptance.

### Linux/macOS shell

~~~bash
bash scripts/test-e2e.sh start
bash scripts/test-e2e.sh status tfas-<printed-run-id>
bash scripts/test-e2e.sh stop tfas-<printed-run-id>
~~~

### Windows PowerShell

~~~powershell
.\scripts\test-e2e.ps1 start
.\scripts\test-e2e.ps1 status tfas-<printed-run-id>
.\scripts\test-e2e.ps1 stop tfas-<printed-run-id>
~~~

Use the exact generated run ID printed by start; the angle-bracket placeholder is illustrative. The controller prints URLs but not credentials. The environment remains running for iterative local debugging until explicitly stopped.

If startup fails, the controller prints the run ID before attempting Compose. After inspecting the failure, use recover <run-id> to remove only owned partial resources. If recovery refuses, do not bypass the safeguards or manually remove unidentified volumes.

## Verifying safety without Docker

These tests use a fake docker executable in an isolated temporary directory and never operate the real Docker daemon:

~~~bash
bash -n scripts/test-e2e.sh
python3 -m unittest discover -s tests/framework -p test_environment_safety.py -v
~~~

Equivalent native PowerShell safety checks run on Windows in the dedicated CI workflow. Fake-Docker tests are not proof that real Docker builds, Windows Docker Desktop or actual PostgreSQL bootstrap succeed.

## Gate 2 acceptance evidence

- [ ] Linux Bash parser and fake-Docker safety cases pass.
- [ ] Windows PowerShell fake-Docker safety cases pass.
- [ ] Compose configuration validates using synthetic run credentials.
- [ ] Real disposable Ubuntu CI stack starts, runs Flyway migrations, creates synthetic admin and responds 200/401.
- [ ] Real status, marker verification and scoped stop succeed.
- [ ] Incomplete startup demonstrates safe recover.
- [ ] Two concurrent disposable stacks use distinct identities, volumes and published ports.
- [ ] Original four CI jobs still pass; root Compose and legacy CI smoke scripts stay unchanged.

**Do not disable the current GITHUB_ACTIONS guard on the legacy Python smoke.** Its retirement requires WP-08 parity and cutover authorization.

## Current executable test wrappers

With a verified run ID already created by the Gate 2 controller, run the common
API/browser/recovery suite with `bash scripts/tfas-run.sh all <run-id> headless`
or `.\\scripts\\tfas-run.ps1 all <run-id> -BrowserMode headless` on native
Windows. Pass `headed` to select visible Chrome for local debugging. The
full command forms, interpreter requirements and safety constraints are in the
[WP-07 developer guide](../../docs/architecture/test-framework-developer-verification.md).
