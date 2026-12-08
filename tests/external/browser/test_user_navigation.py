"""UI-04 and UI-14..17: real administrator/waiter browser permissions."""

from __future__ import annotations

import pytest
from selenium.webdriver.remote.webdriver import WebDriver

from tests.external.support.browser_pages import BillingPage, NavigationBar, UsersPage
from tests.external.support.business_fixtures import Checkout
from tests.external.support.config import TestRunConfig

pytestmark = pytest.mark.browser


def test_admin_user_list(admin_browser: WebDriver, tfas_run: TestRunConfig) -> None:
    page = UsersPage(admin_browser, tfas_run.frontend_url)
    page.open_users()
    page.wait_for_email(tfas_run.admin_email)


def test_waiter_navigation(waiter_browser: WebDriver, tfas_run: TestRunConfig) -> None:
    nav = NavigationBar(waiter_browser, tfas_run.frontend_url)
    nav.wait_for_link("Billing")
    assert nav.has_link("Billing")
    assert not nav.has_link("Users"), "Non-admin navigation exposed Users link"
    page = UsersPage(waiter_browser, tfas_run.frontend_url)
    page.open_users()
    page.wait.until(lambda d: d.execute_script("return document.readyState") == "complete")
    assert not page.shows_admin_controls(), "Waiter rendered administrator user controls"


def test_waiter_billing(
    waiter_browser: WebDriver, tfas_run: TestRunConfig, checkout: Checkout
) -> None:
    page = BillingPage(waiter_browser, tfas_run.frontend_url)
    page.open_billing()
    page.wait_for_invoice(checkout.invoice)
    assert len(page.rows()) >= 1
