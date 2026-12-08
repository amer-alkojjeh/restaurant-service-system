"""One Selenium/Chrome factory for both developer and CI execution."""

from __future__ import annotations

from selenium import webdriver
from selenium.webdriver.chrome.options import Options
from selenium.webdriver.remote.webdriver import WebDriver


def create_browser(mode: str) -> WebDriver:
    """Return a real Chrome session, with no synthetic login or token injection."""

    if mode not in {"headless", "headed"}:
        raise ValueError("Browser mode must be headed or headless")
    options = Options()
    if mode == "headless":
        options.add_argument("--headless=new")
        options.add_argument("--no-sandbox")
        options.add_argument("--disable-dev-shm-usage")
    options.add_argument("--window-size=1440,1000")
    options.add_argument("--disable-extensions")
    options.add_argument("--no-first-run")
    options.set_capability("goog:loggingPrefs", {"browser": "ALL"})
    driver = webdriver.Chrome(options=options)
    driver.set_page_load_timeout(30)
    return driver
