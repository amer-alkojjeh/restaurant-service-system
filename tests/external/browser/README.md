# TFAS-001 — browser acceptance (WP-05)

The Selenium acceptance suite tests the **actual Angular interface** with
Chrome. Page Objects own selectors, navigation and explicit waits. Pytest
business cases own their assertions. Each case has a fresh browser session and
REST-created synthetic prerequisites; no API test case is called by a browser
test, and neither browser tests nor Page Objects touch SQL or Docker.

The run ID must come from the verified disposable Gate 2 controller. See
[`infra/testing/README.md`](../../../infra/testing/README.md) for start,
status, stop and scoped recovery. Never supply an arbitrary application URL
or run against the ordinary developer or production Compose project.

After starting a verified stack, use its printed run ID:

```bash
python -m pytest tests/external/browser -v --tfas-run-id tfas-0123456789abcdef
python -m pytest tests/external/browser/test_login.py::test_admin_login -vv --tfas-run-id tfas-0123456789abcdef --tfas-browser-mode headed
```

These example commands require an **actual** generated run ID; the example ID
is not a standing environment. Mode defaults to headless for CI; choose
`--tfas-browser-mode headed` on a developer workstation for visible Chrome.
Use identical test files and fixtures in either mode. A compatible installed
Chrome and driver (managed by Selenium Manager where supported) are required.

For login failures, browser diagnostics include only an allowlisted route,
boolean JWT-presence flag, alert count, authentication resource status/duration
and classified severe console events. No token, credentials, raw console text,
request body, raw alert text or unredacted screenshot is saved.

The original CI-only Selenium smoke remains active during the parallel WP-08
cutover. The independent database recovery gate and **three clean full-suite
Ubuntu CI runs** have passed. Native Windows Docker Desktop and real visible
Chrome debugger evidence remain open in WP-07; see the
[WP-08 parity ledger](../../../docs/architecture/test-framework-cutover-ledger.md).
Every browser case, including parametrized cases if introduced, can be
selected by the local/CI runner without editing unrelated test functions.
