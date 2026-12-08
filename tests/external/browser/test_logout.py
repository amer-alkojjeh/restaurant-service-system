"""UI-12..13: browser logout removes token and protects billing route."""

from __future__ import annotations

import pytest
from selenium.webdriver.remote.webdriver import WebDriver

from tests.external.support.browser_pages import LoginPage, NavigationBar
from tests.external.support.config import TestRunConfig

pytestmark = pytest.mark.browser


def test_logout_and_protected_route(
    admin_browser: WebDriver, tfas_run: TestRunConfig
) -> None:
    nav = NavigationBar(admin_browser, tfas_run.frontend_url)
    assert nav.token_present()
    nav.logout()
    assert not nav.token_present()
    page = LoginPage(admin_browser, tfas_run.frontend_url)
    page.open("/billing")
    page.wait_for_route("/login")
