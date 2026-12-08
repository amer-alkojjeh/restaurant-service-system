"""UI-01..03: actual login form, browser token presence and admin navigation."""

from __future__ import annotations

import pytest
from selenium.webdriver.remote.webdriver import WebDriver

from tests.external.support.browser_pages import LoginPage, NavigationBar
from tests.external.support.config import TestRunConfig

pytestmark = pytest.mark.browser


def test_admin_login(browser: WebDriver, tfas_run: TestRunConfig) -> None:
    login = LoginPage(browser, tfas_run.frontend_url)
    login.login(tfas_run.admin_email, tfas_run.admin_password)
    assert login.current_route() == "/message"
    assert login.token_present()
    navigation = NavigationBar(browser, tfas_run.frontend_url)
    navigation.wait_for_link("Users")
    assert navigation.has_link("Users")
