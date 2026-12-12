"""External pytest fixtures, scoped to a verified disposable environment.

The Gate 2 controller owns lifecycle and administrator bootstrap. Each test
creates its business records via REST and never relies on other test cases.
"""

from __future__ import annotations

from pathlib import Path
from typing import Any

import pytest

from tests.external.support.api_client import ApiClient
from tests.external.support.business_fixtures import (
    Booking,
    Checkout,
    Waiter,
    authenticate,
    create_booking,
    create_checkout,
    create_dish,
    create_tables,
    register_waiter,
)
from tests.external.support.config import TestRunConfig, load_live_run
from tests.external.support.data_factories import SyntheticDataFactory

_REPOSITORY_ROOT = Path(__file__).resolve().parents[2]


@pytest.fixture(scope="session")
def tfas_run(request: pytest.FixtureRequest) -> TestRunConfig:
    supplied = request.config.getoption("--tfas-run-id")
    if not supplied:
        raise pytest.UsageError(
            "External tests require --tfas-run-id from a verified disposable environment"
        )
    return load_live_run(_REPOSITORY_ROOT, str(supplied))


@pytest.fixture(scope="session")
def api_client(tfas_run: TestRunConfig) -> ApiClient:
    return ApiClient(tfas_run.frontend_url)


@pytest.fixture(scope="session")
def direct_backend_client(tfas_run: TestRunConfig) -> ApiClient:
    return ApiClient(tfas_run.backend_url)


@pytest.fixture
def synthetic_data(tfas_run: TestRunConfig) -> SyntheticDataFactory:
    return SyntheticDataFactory(tfas_run.run_id)


@pytest.fixture(scope="session")
def admin_token(api_client: ApiClient, tfas_run: TestRunConfig) -> str:
    return authenticate(api_client, tfas_run.admin_email, tfas_run.admin_password)


@pytest.fixture
def waiter(api_client: ApiClient, admin_token: str, synthetic_data: SyntheticDataFactory) -> Waiter:
    return register_waiter(api_client, admin_token, synthetic_data)


@pytest.fixture
def dish(api_client: ApiClient, admin_token: str) -> dict[str, Any]:
    return create_dish(api_client, admin_token)


@pytest.fixture
def table_pair(
    api_client: ApiClient, admin_token: str, synthetic_data: SyntheticDataFactory
) -> tuple[dict[str, Any], dict[str, Any]]:
    return create_tables(api_client, admin_token, synthetic_data)


@pytest.fixture
def booking(
    api_client: ApiClient,
    waiter: Waiter,
    table_pair: tuple[dict[str, Any], dict[str, Any]],
) -> Booking:
    return create_booking(api_client, waiter, table_pair)


@pytest.fixture
def checkout(
    api_client: ApiClient,
    waiter: Waiter,
    booking: Booking,
    dish: dict[str, Any],
) -> Checkout:
    return create_checkout(api_client, waiter, booking, dish)
