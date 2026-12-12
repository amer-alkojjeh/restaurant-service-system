"""Browser acceptance for the disposable CI Docker stack.

Called by disposable_full_stack_smoke.py after the API fixtures are ready.
Selenium drives the real compiled Angular app through Nginx. Credentials are
randomized upstream and never printed. This module has no standalone
production/staging entrypoint; it is deliberately not a generic test seeder.
"""
from urllib.parse import urlparse

from selenium import webdriver
from selenium.common.exceptions import TimeoutException
from selenium.webdriver.chrome.options import Options
from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import WebDriverWait


def _wait_for_url(wait, suffix: str) -> None:
    wait.until(lambda driver: urlparse(driver.current_url).path == suffix)


def _login(driver, wait, base_url: str, email: str, password: str) -> None:
    driver.get(base_url + "/login")
    wait.until(lambda d: d.find_element(By.ID, "inputUsername").is_displayed())
    driver.find_element(By.ID, "inputUsername").send_keys(email)
    driver.find_element(By.ID, "password").send_keys(password)
    driver.find_element(By.CSS_SELECTOR, "button.btn-success").click()
    try:
        _wait_for_url(wait, "/message")
    except TimeoutException as exc:
        # Keep diagnostics useful without printing credentials or JWT contents.
        route = urlparse(driver.current_url).path
        has_token = bool(driver.execute_script(
            "return window.localStorage.getItem('authToken')"
        ))
        alerts = [element.text[:250] for element in driver.find_elements(
            By.CSS_SELECTOR, "[role='alert']"
        )]
        resources = driver.execute_script(
            "return performance.getEntriesByType('resource')"
            ".filter(e => e.name.includes('/api/v1/authentication'))"
            ".map(e => ({status: e.responseStatus, duration: Math.round(e.duration)}));"
        )
        browser_errors = [
            entry.get("message", "")[:400]
            for entry in driver.get_log("browser")
            if entry.get("level") == "SEVERE"
        ][-5:]
        raise AssertionError(
            f"Angular login remained on route={route!r}; "
            f"token stored={has_token}; alerts={alerts!r}; "
            f"auth resource={resources!r}; "
            f"browser errors={browser_errors!r}"
        ) from exc
    wait.until(lambda d: d.execute_script(
        "return !!window.localStorage.getItem('authToken')"
    ))


def _has_navigation(driver, text: str) -> bool:
    return any(
        el.is_displayed()
        for el in driver.find_elements(By.LINK_TEXT, text)
    )


def _invoice_rows(driver):
    return driver.find_elements(By.CSS_SELECTOR, "table tbody tr")


def browser_acceptance(
    base_url: str,
    admin_email: str,
    admin_password: str,
    waiter_email: str,
    waiter_password: str,
    existing_invoice: str,
) -> None:
    options = Options()
    options.add_argument("--headless=new")
    options.add_argument("--no-sandbox")
    options.add_argument("--disable-dev-shm-usage")
    options.add_argument("--window-size=1440,1000")
    options.add_argument("--disable-extensions")
    options.add_argument("--no-first-run")
    options.set_capability("goog:loggingPrefs", {"browser": "ALL"})

    # The GitHub-hosted Ubuntu runner provides Chrome and a matching driver.
    # Do not bypass browser behavior with JavaScript-injected authentication.
    driver = webdriver.Chrome(options=options)
    wait = WebDriverWait(driver, 30)
    try:
        _login(driver, wait, base_url, admin_email, admin_password)
        wait.until(lambda d: _has_navigation(d, "Users"))
        print("PASS browser: administrator logged in via Angular form")

        driver.get(base_url + "/users")
        wait.until(lambda d: any(
            admin_email in row.text
            for row in _invoice_rows(d)
        ))
        print("PASS browser: administrator sees real user list")

        driver.get(base_url + "/billing")
        wait.until(lambda d: any(
            existing_invoice in row.text
            for row in _invoice_rows(d)
        ))
        prior_invoice_count = len(_invoice_rows(driver))
        print("PASS browser: Angular billing displays persisted API invoice")

        # Click through the actual modal: choose one catalogued meal and pay.
        driver.find_element(
            By.CSS_SELECTOR, ".card-header button.fa-plus"
        ).click()
        wait.until(lambda d: len(d.find_elements(
            By.CSS_SELECTOR, "ngb-modal-window .modal-title"
        )) > 0)
        dish_row = wait.until(lambda d: next(
            (row for row in d.find_elements(
                By.CSS_SELECTOR, "ngb-modal-window tbody tr"
            ) if "CI meal" in row.text),
            None
        ))
        dish_row.find_element(By.CSS_SELECTOR, "button.btn-success").click()
        wait.until(lambda d: dish_row.find_elements(
            By.CSS_SELECTOR, "td"
        )[-1].text.strip() == "1")
        driver.find_element(
            By.CSS_SELECTOR,
            "ngb-modal-window .modal-footer button.btn-success"
        ).click()
        wait.until(lambda d: not d.find_elements(
            By.CSS_SELECTOR, "ngb-modal-window"
        ))
        wait.until(lambda d: len(_invoice_rows(d)) == prior_invoice_count + 1)
        if not any(
            "12.50" in row.text or "12,50" in row.text
            for row in _invoice_rows(driver)
        ):
            raise AssertionError("Browser checkout did not show the catalog total.")
        print("PASS browser: Angular modal checkout creates visible invoice")

        # Logout must remove the browser token and the route guard must redirect.
        driver.find_element(By.LINK_TEXT, "Logout").click()
        wait.until(lambda d: not d.execute_script(
            "return window.localStorage.getItem('authToken')"
        ))
        driver.get(base_url + "/billing")
        _wait_for_url(wait, "/login")
        print("PASS browser: logout and protected navigation")

        _login(driver, wait, base_url, waiter_email, waiter_password)
        wait.until(lambda d: _has_navigation(d, "Billing"))
        if _has_navigation(driver, "Users"):
            raise AssertionError("Non-admin user sees the administrator navigation link.")
        driver.get(base_url + "/users")
        wait.until(lambda d: d.execute_script("return document.readyState") == "complete")
        if driver.find_elements(By.CSS_SELECTOR, ".card-header h5") and any(
            item.text.strip() == "User:"
            for item in driver.find_elements(By.CSS_SELECTOR, ".card-header h5")
        ):
            raise AssertionError("Non-admin route rendered administrator user controls.")
        driver.get(base_url + "/billing")
        wait.until(lambda d: len(_invoice_rows(d)) >= prior_invoice_count + 1)
        print("PASS browser: waiter permissions and permitted billing view")
    finally:
        driver.quit()
