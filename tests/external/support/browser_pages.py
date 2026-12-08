"""Page Objects for the verified Angular frontend.

Only Page Objects own selectors, navigation and Selenium waits. Business
assertions stay in the independently executable pytest cases.
"""

from __future__ import annotations

from urllib.parse import urlsplit

from selenium.common.exceptions import TimeoutException
from selenium.webdriver.common.by import By
from selenium.webdriver.remote.webdriver import WebDriver
from selenium.webdriver.remote.webelement import WebElement
from selenium.webdriver.support.ui import WebDriverWait

from tests.external.support.browser_diagnostics import capture_login_failure


class BasePage:
    def __init__(self, driver: WebDriver, base_url: str) -> None:
        self.driver = driver
        self.base_url = base_url
        self.wait = WebDriverWait(driver, 30)

    def open(self, path: str) -> None:
        if path not in {"/login", "/message", "/users", "/billing", "/reservation", "/floorplan"}:
            raise ValueError("Page route must be an allowlisted application path")
        self.driver.get(self.base_url + path)

    def wait_for_route(self, expected: str) -> None:
        self.wait.until(lambda d: urlsplit(d.current_url).path == expected)

    def current_route(self) -> str:
        return urlsplit(self.driver.current_url).path

    def token_present(self) -> bool:
        return bool(self.driver.execute_script("return !!localStorage.getItem('authToken')"))


class LoginPage(BasePage):
    def login(self, email: str, password: str) -> None:
        self.open("/login")
        email_input = self.wait.until(
            lambda d: (
                d.find_element(By.ID, "inputUsername")
                if d.find_element(By.ID, "inputUsername").is_displayed()
                else None
            )
        )
        if email_input is None:
            raise AssertionError("Login form email field is unavailable")
        email_input.send_keys(email)
        self.driver.find_element(By.ID, "password").send_keys(password)
        self.driver.find_element(By.CSS_SELECTOR, "button.btn-success").click()
        try:
            self.wait_for_route("/message")
            self.wait.until(
                lambda d: bool(d.execute_script("return !!localStorage.getItem('authToken')"))
            )
        except TimeoutException:
            raise AssertionError(
                "Angular form login failed: " + capture_login_failure(self.driver)
            ) from None


class NavigationBar(BasePage):
    def has_link(self, label: str) -> bool:
        return any(item.is_displayed() for item in self.driver.find_elements(By.LINK_TEXT, label))

    def wait_for_link(self, label: str) -> None:
        self.wait.until(lambda d: self.has_link(label))

    def logout(self) -> None:
        self.driver.find_element(By.LINK_TEXT, "Logout").click()
        self.wait.until(
            lambda d: not bool(d.execute_script("return localStorage.getItem('authToken')"))
        )


class UsersPage(BasePage):
    def open_users(self) -> None:
        self.open("/users")

    def wait_for_email(self, email: str) -> None:
        self.wait.until(
            lambda d: any(
                email in row.text for row in d.find_elements(By.CSS_SELECTOR, "table tbody tr")
            )
        )

    def shows_admin_controls(self) -> bool:
        return any(
            element.text.strip() == "User:"
            for element in self.driver.find_elements(By.CSS_SELECTOR, ".card-header h5")
        )


class BillingPage(BasePage):
    def open_billing(self) -> None:
        self.open("/billing")
        self.wait.until(
            lambda d: any(
                heading.text.strip() == "Bills:"
                for heading in d.find_elements(By.CSS_SELECTOR, ".card-header h5")
            )
        )

    def rows(self) -> list[WebElement]:
        return self.driver.find_elements(By.CSS_SELECTOR, "table tbody tr")

    def wait_for_invoice(self, invoice: str) -> None:
        self.wait.until(lambda d: any(invoice in row.text for row in self.rows()))

    def wait_for_row_count(self, expected: int) -> None:
        self.wait.until(lambda d: len(self.rows()) == expected)

    def wait_for_total(self, expected: str) -> None:
        self.wait.until(
            lambda d: any(
                expected in row.text or expected.replace(".", ",") in row.text
                for row in self.rows()
            )
        )

    def open_checkout(self) -> CheckoutModal:
        self.driver.find_element(By.CSS_SELECTOR, ".card-header button.fa-plus").click()
        self.wait.until(
            lambda d: bool(d.find_elements(By.CSS_SELECTOR, "ngb-modal-window .modal-title"))
        )
        return CheckoutModal(self.driver, self.base_url)


class CheckoutModal(BasePage):
    _ROWS = "ngb-modal-window tbody tr"

    def _find_dish_row(self, dish_name: str) -> WebElement | None:
        return next(
            (
                row
                for row in self.driver.find_elements(By.CSS_SELECTOR, self._ROWS)
                if dish_name in row.text
            ),
            None,
        )

    def select_one(self, dish_name: str) -> None:
        row = self.wait.until(lambda d: self._find_dish_row(dish_name))
        if row is None:
            raise AssertionError("Checkout modal did not expose the requested dish")
        row.find_element(By.CSS_SELECTOR, "button.btn-success").click()
        self.wait.until(
            lambda d: (
                (current := self._find_dish_row(dish_name)) is not None
                and current.find_elements(By.CSS_SELECTOR, "td")[-1].text.strip() == "1"
            )
        )

    def checkout(self) -> None:
        self.driver.find_element(
            By.CSS_SELECTOR, "ngb-modal-window .modal-footer button.btn-success"
        ).click()
        self.wait.until(lambda d: not d.find_elements(By.CSS_SELECTOR, "ngb-modal-window"))
