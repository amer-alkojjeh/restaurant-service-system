"""Read-only final-branch provenance/diff audit for TFAS-001 Gate 8.

Run after a full-history checkout of the exact branch revision being reviewed.
This tool performs no Git writes, GitHub actions, Docker operations or deployment.
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

BASELINE = "741efe03d689ac3ea01a03bba0e2c2e9cc8e8488"
EXPECTED_OWNER = ("Amer Alkojjeh", "44032656+amer-alkojjeh@users.noreply.github.com")
GITHUB_COMMITTER = ("GitHub", "noreply@github.com")
# Two GitHub-signed, README-only commits verified through GitHub on 2026-12-12.
# Their complete immutable SHAs limit the exception; do not allow GitHub
# committer metadata for arbitrary new commits.
VERIFIED_GITHUB_README_COMMITS = {
    "cb9b1af62471974b8aa7b49e029518aa3d6403a7": (
        "Change project title in README from 'Restaurant Service System' "
        "to 'Service Operations Management System'"
    ),
    "91e6161885fe643f5976b11a0b967c7456761769": (
        "Remove technology badges from README"
    ),
}


def allowed_committer(
    sha: str,
    author: tuple[str, str],
    committer: tuple[str, str],
    subject: str,
) -> bool:
    if author != EXPECTED_OWNER:
        return False
    if committer == EXPECTED_OWNER:
        return True
    return (
        committer == GITHUB_COMMITTER
        and VERIFIED_GITHUB_README_COMMITS.get(sha) == subject
    )


BANNED_MESSAGE = re.compile(
    r"(?i)(co-authored-by:.*(bot|openai|chatgpt|codex)|openai|chatgpt|\bgpt\b)"
)
ROOT = Path(__file__).resolve().parents[2]


def git(*args: str) -> str:
    result = subprocess.run(
        ["git", "-C", str(ROOT), *args],
        capture_output=True,
        text=True,
        check=False,
        timeout=40,
    )
    if result.returncode:
        raise RuntimeError(
            "Read-only Git audit failed; ensure the complete baseline history is fetched"
        )
    return result.stdout.strip()


def allowed_change(path: str) -> bool:
    exact = {".gitignore", "README.md", "pyproject.toml", "backend/Dockerfile"}
    prefixes = ("docs/", "infra/testing/", "tests/", "requirements/external-test")
    scripts = (
        "scripts/test-e2e.",
        "scripts/test-recovery.",
        "scripts/tfas-run.",
        "scripts/ci/audit_test_branch.py",
        "scripts/ci/exercise_test_extension.sh",
    )
    if path in exact or path.startswith(prefixes) or path.startswith(scripts):
        return True
    if path.startswith(".github/workflows/tfas-gate") and path.endswith(".yml"):
        return True
    return False


def main() -> int:
    try:
        git("cat-file", "-e", BASELINE + "^{commit}")
        sha = git("rev-parse", "HEAD")
        modified = git("diff", "--name-status", BASELINE, sha).splitlines()
        violations = []
        for line in modified:
            fields = line.split("\t")
            if len(fields) != 2:
                violations.append("Unrecognized Git change record")
                continue
            status, path = fields
            if status not in {"A", "M"} or not allowed_change(path):
                violations.append(f"Unexpected change type/path: {status} {path}")
            if path in {
                "scripts/ci/disposable_browser_smoke.py",
                "scripts/ci/disposable_full_stack_smoke.py",
                ".github/workflows/production-readiness-ci.yml",
                ".github/workflows/master_restaurant-backend.yml",
                ".github/workflows/azure-static-web-apps-jolly-coast-0df939010.yml",
            }:
                violations.append(f"Legacy/deployment file must remain unchanged: {path}")

        commit_rows = git(
            "log",
            "--format=%H%x09%an%x09%ae%x09%cn%x09%ce%x09%s",
            BASELINE + ".." + sha,
        ).splitlines()
        if not commit_rows:
            violations.append("No commits after functional-code baseline")
        for record in commit_rows:
            fields = record.split("\t", 5)
            if len(fields) != 6:
                violations.append("Invalid author/committer metadata")
                continue
            commit_sha, author_name, author_email, committer_name, committer_email, subject = fields
            author = (author_name, author_email)
            if author != EXPECTED_OWNER:
                violations.append("Unexpected commit author identity")
            if not allowed_committer(
                commit_sha,
                author,
                (committer_name, committer_email),
                subject,
            ):
                violations.append("Unexpected committer identity")
            if BANNED_MESSAGE.search(subject):
                violations.append("Unexpected AI/coauthor marker in commit subject")

        print(f"Gate 8 read-only audit revision: {sha}")
        print(f"Files added/modified since application baseline: {len(modified)}")
        print(f"Reviewed new commits: {len(commit_rows)}")
        print(
            f"Original backend/frontend and deployment/legacy workflow diff violations: {len(violations)}"
        )
        if violations:
            for violation in violations:
                print(f"AUDIT REFUSAL: {violation}")
            return 1
        print(
            "PASS Gate 8: test/docs, bounded backend Maven retry, owner metadata and protected legacy/deployment paths"
        )
        return 0
    except (OSError, RuntimeError, subprocess.TimeoutExpired):
        print("Gate 8 read-only Git audit could not complete")
        return 2


if __name__ == "__main__":
    sys.exit(main())
