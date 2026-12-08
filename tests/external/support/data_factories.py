"""Synthetic IDs for independently runnable external test fixtures.

Factories generate test-only records without assuming any preseeded business
data. They do not perform HTTP requests or database operations.
"""

from __future__ import annotations

import re
import secrets
from dataclasses import dataclass

_RUN_ID = re.compile(r"tfas-[0-9a-f]{16}\Z")
_ROLE = re.compile(r"[a-z][a-z0-9-]{0,20}\Z")


@dataclass(frozen=True, slots=True)
class SyntheticDataFactory:
    run_id: str

    def __post_init__(self) -> None:
        if not _RUN_ID.fullmatch(self.run_id):
            raise ValueError("Synthetic test data requires a valid disposable run ID")

    def email(self, role: str = "waiter") -> str:
        if not _ROLE.fullmatch(role):
            raise ValueError("Invalid synthetic test data role")
        return (
            f"tfas-{role}-{self.run_id.removeprefix('tfas-')}-"
            f"{secrets.token_hex(6)}@example.invalid"
        )

    def ssnr(self) -> int:
        """Unique-in-practice positive 10-digit synthetic number (not a real identity)."""

        return 1_000_000_000 + secrets.randbelow(9_000_000_000)

    def table_number(self) -> int:
        """Fits Java's signed 32-bit integer range."""

        return 100_000_000 + secrets.randbelow(1_000_000_000)
