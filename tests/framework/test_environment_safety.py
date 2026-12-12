"""TFAS-001 Gate 2: fail-closed safety tests using a FAKE Docker CLI.

These tests never invoke the real Docker daemon. An isolated temporary repo
contains copied lifecycle scripts, synthetically owned state and a fake docker
command that records attempted operations. A separate live isolated-Compose
validation is still required before Gate 2 is accepted.
"""
import json
import os
import pathlib
import shutil
import stat
import subprocess
import sys
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
RUN = "tfas-0123456789abcdef"
TOKEN = RUN.removeprefix("tfas-")

FAKE_DOCKER = r'''#!/usr/bin/env python3
import os, pathlib, sys
args = sys.argv[1:]
mode = os.environ.get("FAKE_TFAS_MODE", "healthy")
run = os.environ["FAKE_TFAS_RUN"]
log = pathlib.Path(os.environ["FAKE_TFAS_LOG"])
stopped = pathlib.Path(os.environ["FAKE_TFAS_STOPPED"])
with log.open("a", encoding="utf-8") as file:
    file.write(" ".join(args) + "\n")
def done(value="", code=0):
    if value: print(value)
    sys.exit(code)
if args[:2] == ["context", "show"]: done("default")
if args[:2] == ["context", "inspect"]:
    done("ssh://untrusted.invalid" if mode == "remote" else "unix:///var/run/docker.sock")
if args[:2] == ["info", "--format"]: done("linux")
if args[:2] == ["compose", "version"]: done("Docker Compose version v2")
if args[:2] == ["ps", "-aq"]:
    if stopped.exists(): done()
    done("\n".join(["c-postgres", "c-backend", "c-frontend"]))
if args[:1] == ["inspect"]:
    cid = args[-1]
    service = {"c-postgres": "postgres", "c-backend": "backend", "c-frontend": "frontend"}.get(cid)
    if not service: done(code=1)
    if "com.docker.compose.service" in args[2]: done(service)
    if "com.ameralkojjeh.tfas.kind" in args[2]: done("disposable-test")
    if "com.ameralkojjeh.tfas.run" in args[2]:
        done("tfas-0000000000000000" if mode == "bad-container" else run)
    done(code=1)
if args[:2] == ["volume", "inspect"] or args[:2] == ["network", "inspect"]:
    if stopped.exists(): done(code=1)
    kind = args[0]
    if "--format" not in args: done()
    template = args[args.index("--format") + 1]
    if "com.ameralkojjeh.tfas.kind" in template:
        done("disposable-volume" if kind == "volume" else "disposable-network")
    if "com.ameralkojjeh.tfas.run" in template:
        mismatch = (kind == "volume" and mode == "bad-volume") or (
            kind == "network" and mode == "bad-network")
        done("tfas-0000000000000000" if mismatch else run)
    done(code=1)
if args[:1] == ["compose"]:
    if "--project-name" not in args or args[args.index("--project-name") + 1] != run:
        done(code=2)
    if "--file" not in args or not args[args.index("--file") + 1].endswith("compose.e2e.yml"):
        done(code=2)
    if "ps" in args:
        if stopped.exists(): done()
        service = args[-1]
        done({"postgres": "c-postgres", "backend": "c-backend",
              "frontend": "c-frontend"}.get(service, ""))
    if "port" in args:
        if mode == "bad-port": done("0.0.0.0:42123")
        done("127.0.0.1:42123" if args[-2] == "frontend" else "127.0.0.1:42124")
    if "exec" in args:
        if mode == "missing-marker": done(code=2)
        if mode == "wrong-marker": done("tfas-0000000000000000")
        done(run)
    if "down" in args:
        stopped.write_text("stopped", encoding="utf-8")
        done()
    if "up" in args: done()
    done(code=2)
done(code=2)
'''

class DisposableEnvironmentGuardTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="tfas-safety-")
        self.addCleanup(self.temp.cleanup)
        self.root = pathlib.Path(self.temp.name)
        scripts = self.root / "scripts"
        scripts.mkdir()
        (self.root / "infra" / "testing").mkdir(parents=True)
        for suffix in ("sh", "ps1"):
            shutil.copyfile(ROOT / "scripts" / f"test-e2e.{suffix}", scripts / f"test-e2e.{suffix}")
        (self.root / "infra" / "testing" / "compose.e2e.yml").write_text(
            (ROOT / "infra" / "testing" / "compose.e2e.yml").read_text(encoding="utf-8"),
            encoding="utf-8",
        )
        self.run_dir = self.root / ".test-runs" / RUN
        self.run_dir.mkdir(parents=True)
        (self.run_dir / "owner.id").write_text(RUN + "\n", encoding="utf-8")
        (self.run_dir / "stack.env").write_text(
            f"TFAS_RUN_ID={RUN}\nTFAS_DB_NAME=tfas_{TOKEN}\n"
            f"TFAS_ADMIN_EMAIL=tfas-admin-{TOKEN}@example.invalid\n"
            "TFAS_DB_PASSWORD=example-only-no-real-secret\n"
            "TFAS_JWT_SECRET=example-only-no-real-secret\n"
            "TFAS_ADMIN_PASSWORD=example-only-no-real-secret\n", encoding="utf-8",
        )
        (self.run_dir / "manifest.json").write_text(json.dumps({
            "schema_version": 1,
            "kind": "disposable",
            "run_id": RUN,
            "project": RUN,
            "frontend_url": "http://127.0.0.1:42123",
            "backend_url": "http://127.0.0.1:42124",
        }, separators=(",", ":")) + "\n", encoding="utf-8")
        self.fake_dir = self.root / "fake-bin"
        self.fake_dir.mkdir()
        fake_script = self.fake_dir / "fake_docker.py"
        fake_script.write_text(FAKE_DOCKER, encoding="utf-8")
        if os.name == "nt":
            shutil.copyfile(ROOT / "tests" / "framework" / "fake_docker_windows.ps1",
                            scripts / "fake_docker_windows.ps1")
            (self.fake_dir / "docker.cmd").write_text(
                '@echo off\r\npython "%~dp0fake_docker.py" %*\r\nexit /b %errorlevel%\r\n',
                encoding="ascii",
            )
        else:
            shim = self.fake_dir / "docker"
            shutil.copyfile(fake_script, shim)
            shim.chmod(shim.stat().st_mode | stat.S_IXUSR)
        self.log = self.root / "docker-log.txt"
        self.stopped = self.root / "stopped.txt"
        self.env = os.environ.copy()
        for key in list(self.env):
            if key.startswith("TFAS_") or key in ("DOCKER_HOST", "DOCKER_CONTEXT"):
                self.env.pop(key)
        self.env.update({
            "PATH": str(self.fake_dir) + os.pathsep + os.environ.get("PATH", ""),
            "FAKE_TFAS_MODE": "healthy",
            "FAKE_TFAS_RUN": RUN,
            "FAKE_TFAS_LOG": str(self.log),
            "FAKE_TFAS_STOPPED": str(self.stopped),
        })

    def run_lifecycle(self, action="stop", run_id=RUN, **changes):
        env = self.env.copy()
        env.update(changes)
        if os.name == "nt":
            command = ["powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy",
                       "Bypass", "-File", str(self.root / "scripts" / "fake_docker_windows.ps1"),
                       action, run_id]
        else:
            command = ["bash", str(self.root / "scripts" / "test-e2e.sh"), action, run_id]
        return subprocess.run(command, env=env, text=True, capture_output=True, timeout=30)

    def asserts_no_cleanup(self, response):
        self.assertNotEqual(response.returncode, 0, response.stdout)
        self.assertFalse(self.stopped.exists(), "A fake Docker cleanup was attempted")
        if self.log.exists():
            self.assertNotIn(" down ", " " + self.log.read_text(encoding="utf-8") + " ")

    def test_powershell_controller_does_not_shadow_native_docker(self):
        # PowerShell function names are case-insensitive; a helper named Docker
        # recursively captures calls intended for the docker executable.
        ps = (ROOT / "scripts" / "test-e2e.ps1").read_text(encoding="utf-8")
        self.assertNotRegex(ps, r"(?im)^\s*function\s+docker\s*[\(\{]")
        self.assertIn("function InvokeDockerCli(", ps)
        self.assertIn("& docker @Parts", ps)

    def test_bad_run_id_refused_before_docker(self):
        result = self.run_lifecycle(run_id="../../restaurant_db")
        self.asserts_no_cleanup(result)
        self.assertFalse(self.log.exists())

    def test_missing_manifest_refused(self):
        (self.run_dir / "owner.id").unlink()
        self.asserts_no_cleanup(self.run_lifecycle())
        self.assertFalse(self.log.exists())

    def test_missing_run_manifest_refused(self):
        (self.run_dir / "manifest.json").unlink()
        self.asserts_no_cleanup(self.run_lifecycle())

    def test_mismatched_run_manifest_refused(self):
        p = self.run_dir / "manifest.json"
        payload = json.loads(p.read_text(encoding="utf-8"))
        payload["run_id"] = "tfas-0000000000000000"
        p.write_text(json.dumps(payload, separators=(",", ":")), encoding="utf-8")
        self.asserts_no_cleanup(self.run_lifecycle())

    def test_mismatched_run_endpoint_refused(self):
        p = self.run_dir / "manifest.json"
        payload = json.loads(p.read_text(encoding="utf-8"))
        payload["frontend_url"] = "http://127.0.0.1:9000"
        p.write_text(json.dumps(payload, separators=(",", ":")), encoding="utf-8")
        self.asserts_no_cleanup(self.run_lifecycle())

    def test_owner_marker_mismatch_refused(self):
        (self.run_dir / "owner.id").write_text("tfas-0000000000000000\n", encoding="utf-8")
        self.asserts_no_cleanup(self.run_lifecycle())
        self.assertFalse(self.log.exists())

    def test_credentials_database_name_mismatch_refused(self):
        credentials = self.run_dir / "stack.env"
        credentials.write_text(credentials.read_text(encoding="utf-8").replace(
            f"TFAS_DB_NAME=tfas_{TOKEN}", "TFAS_DB_NAME=restaurant_db"),
            encoding="utf-8")
        self.asserts_no_cleanup(self.run_lifecycle())
        self.assertFalse(self.log.exists())

    def test_nonlocal_docker_context_refused(self):
        self.asserts_no_cleanup(self.run_lifecycle(FAKE_TFAS_MODE="remote"))

    def test_explicit_docker_host_refused(self):
        self.asserts_no_cleanup(self.run_lifecycle(DOCKER_HOST="tcp://untrusted.invalid:2375"))

    def test_unowned_container_refused(self):
        self.asserts_no_cleanup(self.run_lifecycle(FAKE_TFAS_MODE="bad-container"))

    def test_unowned_database_volume_refused(self):
        self.asserts_no_cleanup(self.run_lifecycle(FAKE_TFAS_MODE="bad-volume"))

    def test_unowned_network_refused(self):
        self.asserts_no_cleanup(self.run_lifecycle(FAKE_TFAS_MODE="bad-network"))

    def test_missing_db_identity_marker_refused_for_stop(self):
        self.asserts_no_cleanup(self.run_lifecycle(FAKE_TFAS_MODE="missing-marker"))

    def test_wrong_db_identity_marker_refused_for_stop(self):
        self.asserts_no_cleanup(self.run_lifecycle(FAKE_TFAS_MODE="wrong-marker"))

    def test_invalid_port_refused_in_status(self):
        self.asserts_no_cleanup(self.run_lifecycle(action="status", FAKE_TFAS_MODE="bad-port"))

    def test_verified_stop_scopes_cleanup_to_run_id(self):
        response = self.run_lifecycle()
        self.assertEqual(response.returncode, 0, response.stderr)
        self.assertTrue(self.stopped.exists(), "Valid disposable cleanup was not called")
        commands = self.log.read_text(encoding="utf-8")
        self.assertIn(f"--project-name {RUN}", commands)
        self.assertIn("down --volumes", commands)
        self.assertNotIn("--remove-orphans", commands)
        self.assertFalse(self.run_dir.exists())

    def test_recovery_after_incomplete_bootstrap_is_scoped(self):
        response = self.run_lifecycle(action="recover", FAKE_TFAS_MODE="missing-marker")
        self.assertEqual(response.returncode, 0, response.stderr)
        self.assertTrue(self.stopped.exists())
        self.assertFalse(self.run_dir.exists())

if __name__ == "__main__":
    unittest.main()
