"""Gate 3 configuration contract checks; no Docker daemon or application needed."""

from __future__ import annotations

import json
import os
import pathlib
import tempfile
import unittest
from unittest.mock import patch

from tests.external.support.config import (
    DisposableConfigurationError,
    load_run_config,
    verify_live_run,
)

RUN_ID = "tfas-0123456789abcdef"
TOKEN = RUN_ID.removeprefix("tfas-")


class TestRunConfiguration(unittest.TestCase):
    def setUp(self) -> None:
        self.directory = tempfile.TemporaryDirectory(prefix="tfas-config-")
        self.addCleanup(self.directory.cleanup)
        self.root = pathlib.Path(self.directory.name)
        self.run_dir = self.root / ".test-runs" / RUN_ID
        self.run_dir.mkdir(parents=True)
        self.owner = self.run_dir / "owner.id"
        self.owner.write_text(RUN_ID + "\n", encoding="utf-8")
        self.manifest = self.run_dir / "manifest.json"
        self.data = {
            "schema_version": 1,
            "kind": "disposable",
            "run_id": RUN_ID,
            "project": RUN_ID,
            "frontend_url": "http://127.0.0.1:41234",
            "backend_url": "http://127.0.0.1:41235",
        }
        self.write_manifest()
        self.creds = self.run_dir / "stack.env"
        self.credentials = {
            "TFAS_RUN_ID": RUN_ID,
            "TFAS_DB_NAME": f"tfas_{TOKEN}",
            "TFAS_DB_PASSWORD": "a" * 64,
            "TFAS_JWT_SECRET": "b" * 64,
            "TFAS_ADMIN_EMAIL": f"tfas-admin-{TOKEN}@example.invalid",
            "TFAS_ADMIN_PASSWORD": "c" * 64,
        }
        self.write_credentials()

    def write_manifest(self) -> None:
        self.manifest.write_text(json.dumps(self.data), encoding="utf-8")

    def write_credentials(self) -> None:
        self.creds.write_text(
            "".join(f"{key}={value}\n" for key, value in self.credentials.items()),
            encoding="utf-8",
        )
        if os.name != "nt":
            self.creds.chmod(0o600)

    def test_valid_config_is_immutable_and_secrets_redacted(self) -> None:
        config = load_run_config(self.root, RUN_ID)
        self.assertEqual(config.frontend_url, self.data["frontend_url"])
        self.assertEqual(config.backend_url, self.data["backend_url"])
        self.assertEqual(config.admin_password, "c" * 64)
        self.assertNotIn("c" * 64, repr(config))

    def test_invalid_run_id_rejected_before_path_access(self) -> None:
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, "../restaurant_db")

    def test_symlink_run_state_refused(self) -> None:
        link = self.root / ".test-runs" / "tfas-0000000000000000"
        try:
            link.symlink_to(self.run_dir, target_is_directory=True)
        except (OSError, NotImplementedError):
            self.skipTest("Symlinks not available to the test account")
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, link.name)

    def test_mismatched_owner_refused(self) -> None:
        self.owner.write_text("tfas-0000000000000000", encoding="utf-8")
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_remote_url_refused(self) -> None:
        self.data["frontend_url"] = "https://example.invalid"
        self.write_manifest()
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_nonloopback_url_refused(self) -> None:
        self.data["frontend_url"] = "http://0.0.0.0:41234"
        self.write_manifest()
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_urls_cannot_share_port(self) -> None:
        self.data["backend_url"] = self.data["frontend_url"]
        self.write_manifest()
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_manifest_owner_mismatch_refused(self) -> None:
        self.data["project"] = "other-project"
        self.write_manifest()
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_unknown_manifest_field_refused(self) -> None:
        self.data["unknown"] = "unverified"
        self.write_manifest()
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_missing_secret_refused(self) -> None:
        self.credentials.pop("TFAS_ADMIN_PASSWORD")
        self.write_credentials()
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_duplicate_environment_key_refused(self) -> None:
        with self.creds.open("a", encoding="utf-8") as file:
            file.write(f"TFAS_DB_NAME=tfas_{TOKEN}\n")
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_wrong_database_identity_refused(self) -> None:
        self.credentials["TFAS_DB_NAME"] = "restaurant_db"
        self.write_credentials()
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    def test_unprotected_secret_permissions_refused_on_posix(self) -> None:
        if os.name == "nt":
            self.skipTest("POSIX permission bits do not apply on Windows")
        self.creds.chmod(0o644)
        with self.assertRaises(DisposableConfigurationError):
            load_run_config(self.root, RUN_ID)

    @patch("tests.external.support.config.subprocess.run")
    def test_live_status_refusal_never_leaks_secrets(self, execute: object) -> None:
        from unittest.mock import Mock

        self.assertIsNotNone(execute)
        fake = Mock(returncode=1, stderr="password=VERY-SECRET", stdout="")
        execute.return_value = fake  # type: ignore[attr-defined]
        config = load_run_config(self.root, RUN_ID)
        with self.assertRaises(DisposableConfigurationError) as found:
            verify_live_run(config)
        self.assertNotIn("VERY-SECRET", str(found.exception))
        self.assertNotIn(config.admin_password, str(found.exception))

    @patch("tests.external.support.config.subprocess.run")
    def test_live_status_uses_controller_not_docker_commands(self, execute: object) -> None:
        from unittest.mock import Mock

        self.assertIsNotNone(execute)
        execute.return_value = Mock(returncode=0)  # type: ignore[attr-defined]
        config = load_run_config(self.root, RUN_ID)
        verify_live_run(config)
        args = execute.call_args.args[0]  # type: ignore[attr-defined]
        self.assertEqual(args[-2:], ["status", RUN_ID])
        self.assertNotIn("docker", args)
        self.assertFalse(any("password" in str(arg).lower() for arg in args))


if __name__ == "__main__":
    unittest.main()
