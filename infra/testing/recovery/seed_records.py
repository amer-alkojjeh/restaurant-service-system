"""Create source records for infrastructure recovery via REST only.

This executable is NOT a pytest case and never invokes Docker or SQL. The
disposable-stack controller verifies its target before any HTTP mutation.
Output contains synthetic identifiers only, never JWTs or credentials.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

from tests.external.support.api_client import ApiClient
from tests.external.support.config import load_live_run
from tests.external.support.data_factories import SyntheticDataFactory

_ROOT = Path(__file__).resolve().parents[3]
_RUN_ID = re.compile(r"tfas-[0-9a-f]{16}\Z")


def seed(run_id: str) -> str:
    """Return one pipe-delimited tuple of strictly synthetic record identifiers."""

    if not _RUN_ID.fullmatch(run_id):
        raise ValueError("Invalid disposable recovery run ID")
    config = load_live_run(_ROOT, run_id)
    # Optional platform business dependencies load only after identity validation.
    from tests.external.support.business_fixtures import (
        authenticate,
        create_booking,
        create_checkout,
        create_dish,
        create_tables,
        record_id,
        register_waiter,
    )

    client = ApiClient(config.frontend_url)
    admin = authenticate(client, config.admin_email, config.admin_password)
    factory = SyntheticDataFactory(run_id)
    waiter = register_waiter(client, admin, factory)
    dish = create_dish(client, admin)
    tables = create_tables(client, admin, factory)
    booking = create_booking(client, waiter, tables)
    checkout = create_checkout(client, waiter, booking, dish)
    return f"{waiter.email}|{record_id(dish)}|{booking.id}|{checkout.invoice}"


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python -m infra.testing.recovery.seed_records <run-id>")
    try:
        output = seed(sys.argv[1])
    except Exception:
        # Never echo HTTP bodies, tokens, credentials or sensitive exception args.
        raise SystemExit("Recovery REST seed refused or failed") from None
    print(output)


if __name__ == "__main__":
    main()
