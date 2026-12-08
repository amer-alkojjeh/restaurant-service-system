"""WP-08 controlled failure injection: diagnostics are useful but redacted."""

from __future__ import annotations

import unittest
from unittest.mock import MagicMock, patch

from selenium.common.exceptions import TimeoutException

from tests.external.support.browser_pages import LoginPage


class FailureReportReviewTests(unittest.TestCase):
    def test_browser_login_timeout_produces_sanitized_evidence(self) -> None:
        driver = MagicMock()
        driver.current_url = (
            "http://127.0.0.1:48901/login?email=private@example.invalid&token=secret"
        )
        driver.find_elements.return_value = [MagicMock(text="private@example.invalid")]
        driver.execute_script.side_effect = [
            "secret-from-localStorage",
            [{"status": 403, "duration": 12, "name": "private@example.invalid"}],
        ]
        driver.get_log.return_value = [
            {"level": "SEVERE", "message": "CORS error private@example.invalid secret"}
        ]
        page = LoginPage(driver, "http://127.0.0.1:48901")
        page.wait = MagicMock()
        page.wait.until.return_value = MagicMock()
        with patch.object(
            page,
            "wait_for_route",
            side_effect=TimeoutException("credentials must never appear in reports"),
        ):
            with self.assertRaises(AssertionError) as found:
                page.login("private@example.invalid", "highly-secret-password")
        failure = str(found.exception)
        self.assertIn("Angular form login failed:", failure)
        self.assertIn("route='/login'", failure)
        self.assertIn("token_present=True", failure)
        self.assertIn("alert_count=1", failure)
        self.assertIn("'status': 403", failure)
        self.assertIn("'cors'", failure)
        for forbidden in (
            "private@example.invalid",
            "secret",
            "credentials must never appear",
            "token=",
            "highly-secret-password",
        ):
            self.assertNotIn(forbidden, failure)


if __name__ == "__main__":
    unittest.main()
