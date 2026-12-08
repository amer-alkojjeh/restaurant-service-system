"""API-01..06: authentication, browser Origin and JWT identity checks."""

from __future__ import annotations

import pytest

from tests.external.support.api_client import ApiClient
from tests.external.support.business_fixtures import Waiter, compact_jwt, jwt_subject
from tests.external.support.config import TestRunConfig

pytestmark = pytest.mark.api

_AUTH = "/api/v1/authentication"


def test_wrong_password(api_client: ApiClient, tfas_run: TestRunConfig) -> None:
    api_client.request(
        "POST",
        _AUTH,
        body={"email": tfas_run.admin_email, "password": "intentionally-wrong-password"},
        expected_status=401,
    )


def test_same_origin_login(api_client: ApiClient, tfas_run: TestRunConfig) -> None:
    response = api_client.request(
        "POST",
        _AUTH,
        body={"email": tfas_run.admin_email, "password": tfas_run.admin_password},
        headers={"Origin": tfas_run.frontend_url},
        expected_status=200,
    )
    assert compact_jwt(response.text()).count(".") == 2


def test_untrusted_origin_rejected(api_client: ApiClient, tfas_run: TestRunConfig) -> None:
    api_client.request(
        "POST",
        _AUTH,
        body={"email": tfas_run.admin_email, "password": tfas_run.admin_password},
        headers={"Origin": "https://untrusted.example.invalid"},
        expected_status=403,
    )


def test_admin_and_waiter_login(
    api_client: ApiClient, tfas_run: TestRunConfig, waiter: Waiter
) -> None:
    administrator = api_client.request(
        "POST",
        _AUTH,
        body={"email": tfas_run.admin_email, "password": tfas_run.admin_password},
        expected_status=200,
    )
    assert compact_jwt(administrator.text()).count(".") == 2
    assert compact_jwt(waiter.token).count(".") == 2


def test_login_token_subjects(
    admin_token: str, tfas_run: TestRunConfig, waiter: Waiter
) -> None:
    assert jwt_subject(admin_token) == tfas_run.admin_email
    assert jwt_subject(waiter.token) == waiter.email
