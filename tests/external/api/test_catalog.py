"""API-12..14: administrator creates independent catalogue and table records."""

from __future__ import annotations

from typing import Any

import pytest

from tests.external.support.business_fixtures import record_id

pytestmark = pytest.mark.api


def test_dish_and_table_creation(
    dish: dict[str, Any],
    table_pair: tuple[dict[str, Any], dict[str, Any]],
) -> None:
    assert record_id(dish) > 0
    assert record_id(table_pair[0]) != record_id(table_pair[1])
    assert table_pair[0]["tableNum"] != table_pair[1]["tableNum"]
