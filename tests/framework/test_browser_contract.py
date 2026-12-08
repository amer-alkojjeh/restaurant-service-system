"""Docker-free tests of browser mode and sanitized failure diagnostics."""

from __future__ import annotations

import unittest
from unittest.mock import MagicMock, patch

from tests.external.support.browser_diagnostics import capture_login_failure
from tests.external.support.browser_factory import create_browser


class BrowserContractTest(unittest.TestCase):
    def test_invalid_mode_never_launches_browser(self) -> None:
        with patch("tests.external.support.browser_factory.webdriver.Chrome") as chrome:
            with self.assertRaises(ValueError):
                create_browser("unknown")
            chrome.assert_not_called()

    def test_browser_modes_share_configuration_and_teardown_contract(self) -> None:
        for mode in ("headed", "headless"):
            with self.subTest(mode=mode):
                with patch("tests.external.support.browser_factory.webdriver.Chrome") as chrome:
                    returned = create_browser(mode)
                    self.assertIs(returned, chrome.return_value)
                    chrome.return_value.set_page_load_timeout.assert_called_once_with(30)
                    options = chrome.call_args.kwargs["options"]
                    self.assertEqual("--headless=new" in options.arguments, mode == "headless")
                    self.assertIn("--window-size=1440,1000", options.arguments)

    def test_login_diagnostics_never_expose_request_or_browser_secrets(self) -> None:
        driver = MagicMock()
        driver.current_url = (
            "http://127.0.0.1:4567/login?email=private@example.invalid&token=secret"
        )
        driver.find_elements.return_value = [MagicMock(text="private@example.invalid")]
        driver.execute_script.side_effect = [
            "secret-from-local-storage",
            [{"status": 403, "duration": 12, "name": "private@example.invalid"}],
        ]
        driver.get_log.return_value = [
            {"level": "SEVERE", "message": "CORS error: private@example.invalid secret"}
        ]
        result = capture_login_failure(driver)
        for value in ("private@example.invalid", "secret", "token=", "CORS error"):
            self.assertNotIn(value, result)
        self.assertIn("alert_count=1", result)
        self.assertIn("'status': 403", result)
        self.assertIn("severe_console_categories=['cors']", result)


if __name__ == "__main__":
    unittest.main()
