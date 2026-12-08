"""Function-scoped real browser sessions, always against verified disposable stacks."""

from __future__ import annotations

from collections.abc import Iterator

import pytest
from selenium.webdriver.remote.webdriver import WebDriver

from tests.external.support.browser_factory import create_browser
from tests.external.support.browser_pages import LoginPage
from tests.external.support.business_fixtures import Waiter
from tests.external.support.config import TestRunConfig


@pytest.fixture
def browser(request: pytest.FixtureRequest, tfas_run: TestRunConfig) -> Iterator[WebDriver]:
    # The tfas_run fixture verifies disposable identity before Chrome is started.
    mode = str(request.config.getoption("--tfas-browser-mode"))
    driver = create_browser(mode)
    try:
        yield driver
    finally:
        driver.quit()


@pytest.fixture
def admin_browser(browser: WebDriver, tfas_run: TestRunConfig) -> WebDriver:
    LoginPage(browser, tfas_run.frontend_url).login(
        tfas_run.admin_email, tfas_run.admin_password
    )
    return browser


@pytest.fixture
def waiter_browser(
    browser: WebDriver, tfas_run: TestRunConfig, waiter: Waiter
) -> WebDriver:
    LoginPage(browser, tfas_run.frontend_url).login(waiter.email, waiter.password)
    return browser
