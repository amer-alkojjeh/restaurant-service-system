# External API behavior tests (WP-04)

This directory is intentionally empty of executable business tests until Gate 4.
Future tests MUST use `api_client`, `direct_backend_client` and per-test fixtures;
no direct SQL, subprocess, Docker or imports from browser test modules.

Each test must run by pytest node ID and retain its mapped assertion coverage in
[Gate 1 matrix](../../../docs/architecture/test-framework-parity-matrix.md).
