"""API-15..18: multi-table reservations, conflict and preservation."""

from __future__ import annotations

import pytest

from tests.external.support.api_client import ApiClient
from tests.external.support.business_fixtures import Booking, Waiter

pytestmark = pytest.mark.api


def test_multitable_reservation(booking: Booking) -> None:
    assert booking.id > 0
    assert booking.request["numberOfGuests"] == 6
    assert len(booking.request["restaurantTables"]) == 2
    assert len(booking.response["restaurantTables"]) == 2


def test_reservation_collision(
    api_client: ApiClient, waiter: Waiter, booking: Booking
) -> None:
    api_client.request(
        "POST",
        "/api/v1/reservations",
        body={**booking.request, "guestName": "TFAS conflicting reservation"},
        token=waiter.token,
        expected_status=422,
    )


def test_reserved_table_cannot_deactivate(
    api_client: ApiClient, admin_token: str, waiter: Waiter, booking: Booking
) -> None:
    api_client.request(
        "PATCH",
        "/api/v1/tables",
        body={"id": booking.tables[0]["id"], "active": False},
        token=admin_token,
        expected_status=409,
    )
    preserved = api_client.get(
        f"/api/v1/reservations/{booking.id}",
        token=waiter.token,
        expected_status=200,
    ).json()
    assert isinstance(preserved, dict)
    assert preserved["id"] == booking.id
    assert len(preserved["restaurantTables"]) == 2
