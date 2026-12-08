"""Gate 6 Docker-free negative safety tests for the infrastructure recovery path.

A fake Docker executable records every attempted operation. These tests are
never authorized to touch a real Docker daemon or application database.
"""

from __future__ import annotations

import json
import os
import pathlib
import shutil
import stat
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from tests.framework.test_environment_safety import FAKE_DOCKER, RUN, TOKEN

ROOT = pathlib.Path(__file__).resolve().parents[2]


class RecoverySafetyContractTests(unittest.TestCase):
    def setUp(self) -> None:
        temp = tempfile.TemporaryDirectory(prefix="tfas-gate6-")
        self.addCleanup(temp.cleanup)
        self.root = pathlib.Path(temp.name)
        scripts = self.root / "scripts"
        scripts.mkdir()
        (self.root / "infra" / "testing").mkdir(parents=True)
        for name in ("test-e2e.sh", "test-e2e.ps1", "test-recovery.sh", "test-recovery.ps1"):
            shutil.copyfile(ROOT / "scripts" / name, scripts / name)
        shutil.copyfile(
            ROOT / "infra" / "testing" / "compose.e2e.yml",
            self.root / "infra" / "testing" / "compose.e2e.yml",
        )
        self.run_dir = self.root / ".test-runs" / RUN
        self.run_dir.mkdir(parents=True)
        (self.run_dir / "owner.id").write_text(RUN + "\n", encoding="utf-8")
        (self.run_dir / "stack.env").write_text(
            f"TFAS_RUN_ID={RUN}\nTFAS_DB_NAME=tfas_{TOKEN}\n"
            f"TFAS_ADMIN_EMAIL=tfas-admin-{TOKEN}@example.invalid\n"
            "TFAS_DB_PASSWORD=fixture-only\n"
            "TFAS_JWT_SECRET=fixture-only\n"
            "TFAS_ADMIN_PASSWORD=fixture-only\n",
            encoding="utf-8",
        )
        (self.run_dir / "manifest.json").write_text(
            json.dumps(
                {
                    "schema_version": 1,
                    "kind": "disposable",
                    "run_id": RUN,
                    "project": RUN,
                    "frontend_url": "http://127.0.0.1:42123",
                    "backend_url": "http://127.0.0.1:42124",
                },
                separators=(",", ":"),
            )
            + "\n",
            encoding="utf-8",
        )
        self.fake_dir = self.root / "fake-bin"
        self.fake_dir.mkdir()
        fake_script = self.fake_dir / "fake_docker.py"
        fake_script.write_text(FAKE_DOCKER, encoding="utf-8")
        if os.name == "nt":
            (self.fake_dir / "docker.cmd").write_text(
                '@echo off\r\npython "%~dp0fake_docker.py" %*\r\nexit /b %errorlevel%\r\n',
                encoding="ascii",
            )
        else:
            shim = self.fake_dir / "docker"
            shutil.copyfile(fake_script, shim)
            shim.chmod(shim.stat().st_mode | stat.S_IXUSR)
        self.log = self.root / "docker-log.txt"
        self.env = os.environ.copy()
        for key in list(self.env):
            if key.startswith("TFAS_") or key in ("DOCKER_HOST", "DOCKER_CONTEXT"):
                self.env.pop(key)
        self.env.update(
            {
                "PATH": str(self.fake_dir) + os.pathsep + os.environ.get("PATH", ""),
                "FAKE_TFAS_MODE": "healthy",
                "FAKE_TFAS_RUN": RUN,
                "FAKE_TFAS_LOG": str(self.log),
                "FAKE_TFAS_STOPPED": str(self.root / "stopped.txt"),
            }
        )

    def attempt(self, run_id: str = RUN, **changes: str) -> subprocess.CompletedProcess[str]:
        env = self.env.copy()
        env.update(changes)
        if os.name == "nt":
            command = [
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-File",
                str(self.root / "scripts" / "test-recovery.ps1"),
                "run",
                run_id,
            ]
        else:
            command = ["bash", str(self.root / "scripts" / "test-recovery.sh"), "run", run_id]
        return subprocess.run(command, env=env, capture_output=True, text=True, timeout=40)

    def assert_no_recovery_mutation(self, result: subprocess.CompletedProcess[str]) -> None:
        self.assertNotEqual(result.returncode, 0)
        if self.log.exists():
            commands = self.log.read_text(encoding="utf-8")
            for forbidden in (
                "--force-recreate",
                "pg_dump",
                "pg_restore",
                "createdb",
                "dropdb",
                "tfas_recovery_probe",
            ):
                self.assertNotIn(forbidden, commands)
        self.assertFalse((self.root / "stopped.txt").exists())

    def test_bad_run_id_is_rejected_before_docker(self) -> None:
        self.assert_no_recovery_mutation(self.attempt("../../restaurant_db"))
        self.assertFalse(self.log.exists())

    def test_missing_manifest_is_rejected_before_write(self) -> None:
        (self.run_dir / "manifest.json").unlink()
        self.assert_no_recovery_mutation(self.attempt())

    def test_wrong_owner_refused(self) -> None:
        (self.run_dir / "owner.id").write_text("tfas-0000000000000000\n", encoding="utf-8")
        self.assert_no_recovery_mutation(self.attempt())

    def test_remote_docker_refused(self) -> None:
        self.assert_no_recovery_mutation(self.attempt(FAKE_TFAS_MODE="remote"))

    def test_unowned_volume_refused(self) -> None:
        self.assert_no_recovery_mutation(self.attempt(FAKE_TFAS_MODE="bad-volume"))

    def test_wrong_database_marker_refused(self) -> None:
        self.assert_no_recovery_mutation(self.attempt(FAKE_TFAS_MODE="wrong-marker"))

    def test_overridden_docker_host_refused(self) -> None:
        self.assert_no_recovery_mutation(self.attempt(DOCKER_HOST="tcp://untrusted.invalid:2375"))

    def test_rest_seeder_rejects_non_disposable_identity_before_io(self) -> None:
        from infra.testing.recovery.seed_records import seed

        with patch("infra.testing.recovery.seed_records.load_live_run") as live:
            with self.assertRaises(ValueError):
                seed("restaurant_db")
            live.assert_not_called()


if __name__ == "__main__":
    unittest.main()
