"""Static dependency-boundary guards for TFAS-001 external Python tests.

These checks are run without Docker or a database and apply automatically
when new API/browser test files are added in later work packages.
"""

from __future__ import annotations

import ast
import pathlib
import tomllib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
EXTERNAL = ROOT / "tests" / "external"
SUPPORT = EXTERNAL / "support"
TEST_DIRS = (EXTERNAL / "api", EXTERNAL / "browser")
_FORBIDDEN_TEST_IMPORTS = {
    "docker",
    "psycopg",
    "psycopg2",
    "asyncpg",
    "sqlite3",
    "sqlalchemy",
    "subprocess",
    "psutil",
}
_FORBIDDEN_SUPPORT_IMPORTS = {"docker", "psycopg", "psycopg2", "sqlalchemy", "asyncpg"}


def _imports(tree: ast.AST) -> list[str]:
    found = []
    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            found.extend(alias.name for alias in node.names)
        elif isinstance(node, ast.ImportFrom):
            found.append(node.module or "")
    return found


def _scan(path: pathlib.Path) -> ast.Module:
    return ast.parse(path.read_text(encoding="utf-8"), filename=str(path))


class TestExternalDependencyRules(unittest.TestCase):
    def test_feature_test_directories_exist(self) -> None:
        for folder in TEST_DIRS:
            self.assertTrue(folder.is_dir(), f"Missing future test ownership directory: {folder}")

    def test_external_business_tests_have_no_direct_database_or_docker_imports(self) -> None:
        violations = []
        for directory in TEST_DIRS:
            for path in directory.rglob("test_*.py"):
                tree = _scan(path)
                imports = _imports(tree)
                for module in imports:
                    if module.split(".", 1)[0] in _FORBIDDEN_TEST_IMPORTS:
                        violations.append(f"{path}: forbidden infrastructure import {module}")
                for node in ast.walk(tree):
                    if isinstance(node, ast.Call) and isinstance(node.func, ast.Attribute):
                        owner = node.func.value
                        if (
                            isinstance(owner, ast.Name)
                            and owner.id in {"os", "subprocess"}
                            and node.func.attr in {"system", "popen", "Popen", "run", "call"}
                        ):
                            violations.append(f"{path}: direct process execution")
        self.assertEqual(violations, [])

    def test_api_and_browser_tests_never_import_each_other_or_test_cases(self) -> None:
        violations = []
        for directory in TEST_DIRS:
            for path in directory.rglob("test_*.py"):
                for module in _imports(_scan(path)):
                    if (
                        ".test_" in module
                        or module.endswith("test_")
                        or module.startswith("tests.external.api")
                        or module.startswith("tests.external.browser")
                    ):
                        violations.append(f"{path}: importing another test module: {module}")
        self.assertEqual(violations, [])

    def test_shared_support_does_not_depend_on_test_cases_or_database_drivers(self) -> None:
        violations = []
        for path in SUPPORT.rglob("*.py"):
            for module in _imports(_scan(path)):
                if (
                    module.split(".", 1)[0] in _FORBIDDEN_SUPPORT_IMPORTS
                    or module.startswith("tests.external.api")
                    or module.startswith("tests.external.browser")
                    or ".test_" in module
                ):
                    violations.append(f"{path}: forbidden support dependency: {module}")
        self.assertEqual(violations, [])

    def test_only_configuration_adapter_may_invoke_a_process(self) -> None:
        violations = []
        for path in SUPPORT.rglob("*.py"):
            if path.name == "config.py":
                continue
            if any(name.split(".", 1)[0] == "subprocess" for name in _imports(_scan(path))):
                violations.append(f"{path}: subprocess belongs only to live-run validation")
        self.assertEqual(violations, [])

    def test_marker_configuration_and_locked_runner_contract_exist(self) -> None:
        config = tomllib.loads((ROOT / "pyproject.toml").read_text(encoding="utf-8"))
        options = config["tool"]["pytest"]["ini_options"]
        registered = options["markers"]
        for marker in ("api", "browser", "smoke", "framework"):
            self.assertTrue(any(x.startswith(marker + ":") for x in registered))
        self.assertIn("--strict-markers", options["addopts"])
        self.assertIn("--strict-config", options["addopts"])

    def test_generated_credentials_are_excluded_from_git(self) -> None:
        ignored = (ROOT / ".gitignore").read_text(encoding="utf-8")
        self.assertIn("/.test-runs/", ignored)


if __name__ == "__main__":
    unittest.main()
