"""UI-05..11: persisted invoice and actual Angular checkout modal."""

from __future__ import annotations

from typing import Any

import pytest
from selenium.webdriver.remote.webdriver import WebDriver

from tests.external.support.browser_pages import BillingPage
from tests.external.support.business_fixtures import Checkout
from tests.external.support.config import TestRunConfig

pytestmark = pytest.mark.browser


def test_preexisting_invoice_visible(
    admin_browser: WebDriver, tfas_run: TestRunConfig, checkout: Checkout
) -> None:
    page = BillingPage(admin_browser, tfas_run.frontend_url)
    page.open_billing()
    page.wait_for_invoice(checkout.invoice)


def test_checkout_modal(
    admin_browser: WebDriver,
    tfas_run: TestRunConfig,
    checkout: Checkout,
    dish: dict[str, Any],
) -> None:
    page = BillingPage(admin_browser, tfas_run.frontend_url)
    page.open_billing()
    page.wait_for_invoice(checkout.invoice)
    previous_count = len(page.rows())

    modal = page.open_checkout()
    modal.select_one(str(dish["name"]))
    modal.checkout()
    page.wait_for_row_count(previous_count + 1)
    page.wait_for_total("12.50")
