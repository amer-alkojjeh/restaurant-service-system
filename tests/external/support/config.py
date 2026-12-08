"""Read the *owned* disposable test-run configuration without touching application data.

The Gate 2 controller owns Docker/database identity. This module first checks
the local run files, and verify_live_run() subsequently asks that controller
for a read-only status check before an external pytest fixture is provided.
No arbitrary target URLs, staging environments or developer secrets are used.
"""

from __future__ import annotations

import json
import os
import re
import stat
import subprocess
from dataclasses import dataclass, field
from typing import ClassVar
from pathlib import Path
from urllib.parse import urlsplit

_RUN_ID = re.compile(r"tfas-[0-9a-f]{16}\Z")
_HEX_SECRET = re.compile(r"[0-9a-f]{64}\Z")
_ENV_KEYS = frozenset(
    {
        "TFAS_RUN_ID",
        "TFAS_DB_NAME",
        "TFAS_DB_PASSWORD",
        "TFAS_JWT_SECRET",
        "TFAS_ADMIN_EMAIL",
        "TFAS_ADMIN_PASSWORD",
    }
)
_MANIFEST_KEYS = frozenset(
    {"schema_version", "kind", "run_id", "project", "frontend_url", "backend_url"}
)


class DisposableConfigurationError(ValueError):
    """Unverified or inconsistent disposable configuration; refuse all requests."""


@dataclass(frozen=True, slots=True)
class TestRunConfig:
    """Immutable verified metadata; administrator password never appears in repr."""

    __test__: ClassVar[bool] = False  # Configuration model, not a pytest test class.

    run_id: str
    root: Path = field(repr=False)
    frontend_url: str
    backend_url: str
    admin_email: str
    admin_password: str = field(repr=False)


def _require_plain_file(path: Path) -> None:
    if path.is_symlink() or not path.is_file():
        raise DisposableConfigurationError(
            "Required disposable configuration file is missing or unsafe"
        )


def _loopback_url(value: object) -> str:
    if not isinstance(value, str):
        raise DisposableConfigurationError("A disposable URL is not a string")
    try:
        parts = urlsplit(value)
        port = parts.port
    except ValueError:
        raise DisposableConfigurationError("Invalid disposable URL") from None
    if (
        parts.scheme != "http"
        or parts.hostname != "127.0.0.1"
        or port is None
        or not 1 <= port <= 65535
        or parts.netloc != f"127.0.0.1:{port}"
        or parts.username is not None
        or parts.password is not None
        or parts.path
        or parts.query
        or parts.fragment
    ):
        raise DisposableConfigurationError("Disposable URLs must be plain localhost HTTP origins")
    return value


def _load_environment(path: Path) -> dict[str, str]:
    _require_plain_file(path)
    if os.name != "nt" and stat.S_IMODE(path.stat().st_mode) & 0o077:
        raise DisposableConfigurationError("Disposable credentials are not owner-private")
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except (OSError, UnicodeError):
        raise DisposableConfigurationError("Cannot read protected disposable credentials") from None
    values: dict[str, str] = {}
    for line in lines:
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise DisposableConfigurationError("Malformed disposable environment")
        key, value = line.split("=", 1)
        if key not in _ENV_KEYS or key in values or not value:
            raise DisposableConfigurationError("Unexpected or duplicate disposable environment key")
        values[key] = value
    if values.keys() != _ENV_KEYS:
        raise DisposableConfigurationError("Disposable environment is incomplete")
    return values


def load_run_config(root: Path, run_id: str) -> TestRunConfig:
    """Validate local run files; does *not* substitute for live resource verification."""

    if not _RUN_ID.fullmatch(run_id):
        raise DisposableConfigurationError("Invalid disposable run ID")
    root = root.resolve(strict=True)
    state_root = root / ".test-runs"
    run_dir = state_root / run_id
    if state_root.is_symlink() or run_dir.is_symlink() or not run_dir.is_dir():
        raise DisposableConfigurationError("Disposable state directory is missing or unsafe")

    owner_file = run_dir / "owner.id"
    manifest_file = run_dir / "manifest.json"
    for path in (owner_file, manifest_file):
        _require_plain_file(path)
    try:
        owner = owner_file.read_text(encoding="utf-8").strip()
        manifest = json.loads(manifest_file.read_text(encoding="utf-8"))
    except (OSError, UnicodeError, ValueError):
        raise DisposableConfigurationError("Cannot read disposable identity") from None
    if owner != run_id or not isinstance(manifest, dict):
        raise DisposableConfigurationError("Disposable run identity mismatch")
    if manifest.keys() != _MANIFEST_KEYS:
        raise DisposableConfigurationError("Unexpected disposable manifest schema")
    if (
        type(manifest["schema_version"]) is not int
        or manifest["schema_version"] != 1
        or manifest["kind"] != "disposable"
        or manifest["run_id"] != run_id
        or manifest["project"] != run_id
    ):
        raise DisposableConfigurationError("Disposable manifest identity mismatch")

    frontend = _loopback_url(manifest["frontend_url"])
    backend = _loopback_url(manifest["backend_url"])
    if frontend == backend:
        raise DisposableConfigurationError("Frontend and direct-backend ports must be separate")

    values = _load_environment(run_dir / "stack.env")
    token = run_id.removeprefix("tfas-")
    expected_email = f"tfas-admin-{token}@example.invalid"
    if (
        values["TFAS_RUN_ID"] != run_id
        or values["TFAS_DB_NAME"] != f"tfas_{token}"
        or values["TFAS_ADMIN_EMAIL"] != expected_email
        or any(
            not _HEX_SECRET.fullmatch(values[key])
            for key in ("TFAS_DB_PASSWORD", "TFAS_JWT_SECRET", "TFAS_ADMIN_PASSWORD")
        )
    ):
        raise DisposableConfigurationError("Disposable credentials/identity mismatch")
    return TestRunConfig(
        run_id=run_id,
        root=root,
        frontend_url=frontend,
        backend_url=backend,
        admin_email=expected_email,
        admin_password=values["TFAS_ADMIN_PASSWORD"],
    )


def verify_live_run(config: TestRunConfig, *, timeout: float = 60.0) -> None:
    """Read-only Gate 2 controller status verification. Refuse on any failure."""

    script = config.root / "scripts"
    if os.name == "nt":
        command = [
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-ExecutionPolicy",
            "Bypass",
            "-File",
            str(script / "test-e2e.ps1"),
            "status",
            config.run_id,
        ]
    else:
        command = ["bash", str(script / "test-e2e.sh"), "status", config.run_id]
    try:
        outcome = subprocess.run(
            command, check=False, capture_output=True, text=True, timeout=timeout
        )
    except (OSError, subprocess.TimeoutExpired):
        raise DisposableConfigurationError(
            "Disposable runtime verification could not execute"
        ) from None
    if outcome.returncode:
        # Never echo controller diagnostics: environment variables or tokens may
        # appear in unexpected CLI errors.
        raise DisposableConfigurationError("Disposable runtime verification refused the target")


def load_live_run(root: Path, run_id: str) -> TestRunConfig:
    """Only this entrypoint should be used by live external-test fixtures."""

    config = load_run_config(root, run_id)
    verify_live_run(config)
    return config
