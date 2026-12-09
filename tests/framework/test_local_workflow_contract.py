"""Docker-free checks for the same selected pytest paths in local and CI runners."""

from __future__ import annotations

import os
import pathlib
import subprocess
import unittest

_ROOT = pathlib.Path(__file__).resolve().parents[2]
_VALID_RUN = "tfas-0123456789abcdef"


class DeveloperWorkflowContractTests(unittest.TestCase):
    def _invoke(self, *arguments: str) -> subprocess.CompletedProcess[str]:
        if os.name == "nt":
            command = [
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-File",
                str(_ROOT / "scripts" / "tfas-run.ps1"),
                *arguments,
            ]
        else:
            command = ["bash", str(_ROOT / "scripts" / "tfas-run.sh"), *arguments]
        return subprocess.run(command, capture_output=True, text=True, timeout=20)

    def test_invalid_run_id_rejected_without_docker(self) -> None:
        result = self._invoke("all", "../../production")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("TFAS runner refusal", result.stdout + result.stderr)

    def test_invalid_single_node_rejected_before_resource_access(self) -> None:
        result = self._invoke("single", _VALID_RUN, "../test_dangerous.py::test_delete")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("TFAS runner refusal", result.stdout + result.stderr)

    def test_posix_and_windows_use_exact_suite_files(self) -> None:
        posix = (_ROOT / "scripts" / "tfas-run.sh").read_text(encoding="utf-8")
        windows = (_ROOT / "scripts" / "tfas-run.ps1").read_text(encoding="utf-8")
        for content in (posix, windows):
            self.assertIn("tests/external/api", content)
            self.assertIn("tests/external/browser", content)
            self.assertIn("test-recovery.", content)
            self.assertIn("--tfas-run-id", content)
            self.assertIn("--tfas-browser-mode", content)
            self.assertIn("--confcutdir=tests/external", content)
            self.assertNotIn("docker compose", content)

    def test_ci_never_overrides_protected_disposable_environment(self) -> None:
        workflow = (
            _ROOT / ".github" / "workflows" / "tfas-gate7-repeatability.yml"
        ).read_text(encoding="utf-8")
        self.assertNotIn("TFAS_TRIAL", workflow)
        self.assertIn("REPEATABILITY_TRIAL", workflow)

    def test_windows_recovery_command_passes_full_compose_array(self) -> None:
        source = (_ROOT / "scripts" / "test-recovery.ps1").read_text(encoding="utf-8")
        self.assertIn("InvokeCompose -Parts @(", source)
        self.assertNotIn("InvokeCompose @(", source)


if __name__ == "__main__":
    unittest.main()
