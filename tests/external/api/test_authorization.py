"""API-07..11 and API-27..28: role boundaries and blocked JWT revocation."""

from __future__ import annotations

import pytest

from tests.external.support.api_client import ApiClient
from tests.external.support.business_fixtures import Waiter
from tests.external.support.data_factories import SyntheticDataFactory

pytestmark = pytest.mark.api


def test_permitted_roles(api_client: ApiClient, admin_token: str, waiter: Waiter) -> None:
    api_client.get("/api/v1/messages", token=waiter.token, expected_status=200)
    api_client.get("/api/v1/users", token=admin_token, expected_status=200)


@pytest.mark.parametrize(
    ("method", "path"),
    [
        ("GET", "/api/v1/users"),
        ("POST", "/api/v1/tables"),
    ],
)
def test_waiter_denials_proxy_and_direct(
    api_client: ApiClient,
    direct_backend_client: ApiClient,
    waiter: Waiter,
    synthetic_data: SyntheticDataFactory,
    method: str,
    path: str,
) -> None:
    body = (
        {"tableNum": synthetic_data.table_number(), "seatCount": 4, "active": True}
        if method == "POST"
        else None
    )
    for client in (api_client, direct_backend_client):
        client.request(method, path, body=body, token=waiter.token, expected_status=403)


def test_anonymous_table_create_rejected(
    api_client: ApiClient, synthetic_data: SyntheticDataFactory
) -> None:
    api_client.request(
        "POST",
        "/api/v1/tables",
        body={"tableNum": synthetic_data.table_number(), "seatCount": 4, "active": True},
        expected_status=401,
    )


def test_blocked_user_token_revocation(
    api_client: ApiClient, admin_token: str, waiter: Waiter
) -> None:
    api_client.get("/api/v1/messages", token=waiter.token, expected_status=200)
    result = api_client.request(
        "PUT",
        f"/api/v1/users/changeUserBlockedValue/{waiter.id}",
        token=admin_token,
        body={"blocked": True},
        expected_status=200,
    )
    assert result.json() == 1
    api_client.get("/api/v1/messages", token=waiter.token, expected_status=401)
    api_client.get("/api/v1/messages", token=admin_token, expected_status=200)
