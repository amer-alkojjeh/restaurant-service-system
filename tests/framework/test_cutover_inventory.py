"""WP-08 source-to-implementation traceability and cutover safety contracts."""

from __future__ import annotations

import ast
import pathlib
import re
import runpy
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
FROZEN = ROOT / "docs" / "architecture" / "test-framework-parity-matrix.md"
LEDGER = ROOT / "docs" / "architecture" / "test-framework-cutover-ledger.md"
RECORD = re.compile(r"^\|\s*((?:API|UI|ENV|REC|GATE)-\d{2})\s*\|")
EXPECTED_COUNTS = {"API": 28, "UI": 19, "ENV": 13, "REC": 8, "GATE": 11}


def extract_inventory(text: str, *, is_ledger: bool) -> dict[str, str]:
    result: dict[str, str] = {}
    for line in text.splitlines():
        matched = RECORD.match(line)
        if not matched:
            continue
        key = matched.group(1)
        if key in result:
            raise AssertionError(f"Duplicate frozen obligation {key}")
        columns = [column.strip() for column in line.split("|")[1:-1]]
        if len(columns) != (5 if is_ledger else 4):
            raise AssertionError(f"Malformed source-to-owner record {key}")
        result[key] = columns[3].strip("`") if is_ledger else columns[3]
    return result


class CutoverInventoryContractTests(unittest.TestCase):
    def setUp(self) -> None:
        self.frozen = extract_inventory(FROZEN.read_text(encoding="utf-8"), is_ledger=False)
        self.ledger = extract_inventory(LEDGER.read_text(encoding="utf-8"), is_ledger=True)

    def test_exact_frozen_obligation_ids_and_counts(self) -> None:
        self.assertEqual(self.frozen.keys(), self.ledger.keys())
        for prefix, total in EXPECTED_COUNTS.items():
            items = [key for key in self.frozen if key.startswith(prefix + "-")]
            self.assertEqual(len(items), total, prefix)
            self.assertEqual(
                set(items),
                {f"{prefix}-{index:02d}" for index in range(1, total + 1)},
            )
        self.assertEqual(len(self.ledger), 79)

    def test_all_successor_paths_and_named_implementations_exist(self) -> None:
        for record_id, reference in self.ledger.items():
            with self.subTest(obligation=record_id):
                parts = reference.split("::")
                self.assertLessEqual(len(parts), 2)
                path = ROOT / parts[0]
                self.assertTrue(path.is_file(), f"Missing owner for {record_id}: {path}")
                if len(parts) == 1:
                    continue
                self.assertEqual(path.suffix, ".py")
                tree = ast.parse(path.read_text(encoding="utf-8"), filename=str(path))
                if "." in parts[1]:
                    class_name, method_name = parts[1].split(".", 1)
                    self.assertTrue(
                        any(
                            isinstance(node, ast.ClassDef)
                            and node.name == class_name
                            and any(
                                isinstance(child, (ast.FunctionDef, ast.AsyncFunctionDef))
                                and child.name == method_name
                                for child in node.body
                            )
                            for node in tree.body
                        ),
                        f"Method does not exist: {reference}",
                    )
                else:
                    self.assertTrue(
                        any(
                            isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef))
                            and node.name == parts[1]
                            for node in tree.body
                        ),
                        f"Callable does not exist: {reference}",
                    )

    def test_behavioral_rows_resolve_to_cases_or_named_support_contracts(self) -> None:
        for record_id, reference in self.ledger.items():
            if record_id.startswith("API-") or (
                record_id.startswith("UI-") and record_id not in {"UI-18", "UI-19"}
            ):
                self.assertIn("::test_", reference, record_id)
                self.assertTrue(reference.startswith("tests/external/"), record_id)

    def test_legacy_is_retained_and_manual_win_gate_remains_open(self) -> None:
        for name in (
            "scripts/ci/disposable_full_stack_smoke.py",
            "scripts/ci/disposable_browser_smoke.py",
            ".github/workflows/production-readiness-ci.yml",
        ):
            self.assertTrue((ROOT / name).is_file())
        old = (ROOT / "scripts" / "ci" / "disposable_full_stack_smoke.py").read_text(
            encoding="utf-8"
        )
        self.assertIn("GITHUB_ACTIONS", old)
        self.assertIn("CI_DISPOSABLE_STACK", old)
        workflow = (ROOT / ".github" / "workflows" / "production-readiness-ci.yml").read_text(
            encoding="utf-8"
        )
        self.assertIn("scripts/ci/disposable_full_stack_smoke.py", workflow)
        ledger = LEDGER.read_text(encoding="utf-8")
        self.assertIn("[ ] **Native Windows Docker Desktop**", ledger)
        self.assertIn("[ ] Owner approval to retire legacy", ledger)

    def test_backend_dockerfile_retries_only_the_dependency_prefetch_layer(self) -> None:
        dockerfile = (ROOT / "backend" / "Dockerfile").read_text(encoding="utf-8")
        self.assertIn("-U dependency:go-offline", dockerfile)
        self.assertIn('while [ "$attempt" -le 4 ]', dockerfile)
        self.assertIn("delay=$((attempt * 15))", dockerfile)
        self.assertIn("COPY src ./src", dockerfile)
        self.assertIn("clean package -DskipTests", dockerfile)

    def test_gate8_uses_only_two_pinned_github_committer_exceptions(self) -> None:
        audit = runpy.run_path(str(ROOT / "scripts" / "ci" / "audit_test_branch.py"))
        allowed = audit["allowed_committer"]
        owner = audit["EXPECTED_OWNER"]
        github = audit["GITHUB_COMMITTER"]
        pinned = audit["VERIFIED_GITHUB_README_COMMITS"]
        self.assertEqual(len(pinned), 2)
        self.assertEqual(
            set(pinned),
            {
                "cb9b1af62471974b8aa7b49e029518aa3d6403a7",
                "91e6161885fe643f5976b11a0b967c7456761769",
            },
        )
        self.assertTrue(allowed("0" * 40, owner, owner, "Ordinary commit"))
        for sha, subject in pinned.items():
            with self.subTest(commit=sha):
                self.assertTrue(allowed(sha, owner, github, subject))
                self.assertFalse(allowed("0" * 40, owner, github, subject))
                self.assertFalse(allowed(sha, ("Unknown", "unknown@example.org"), github, subject))
                self.assertFalse(allowed(sha, owner, ("GitHub", "wrong@example.org"), subject))
                self.assertFalse(allowed(sha, owner, github, subject + " amended"))

    def test_deploy_workflows_remain_manual_only(self) -> None:
        for name in (
            "master_restaurant-backend.yml",
            "azure-static-web-apps-jolly-coast-0df939010.yml",
        ):
            source = (ROOT / ".github" / "workflows" / name).read_text(encoding="utf-8")
            self.assertRegex(source, r"(?m)^on:\s*\n\s+workflow_dispatch:\s*$")
            self.assertNotRegex(source, r"(?m)^\s+(push|pull_request):")

    def test_malformed_and_duplicate_records_fail_closed(self) -> None:
        with self.assertRaises(AssertionError):
            extract_inventory(
                "| API-01 | a | b | `test.py::test_a` | status |\n"
                "| API-01 | a | b | `test.py::test_b` | status |",
                is_ledger=True,
            )
        with self.assertRaises(AssertionError):
            extract_inventory("| REC-01 | a | b | missing |", is_ledger=True)


if __name__ == "__main__":
    unittest.main()
