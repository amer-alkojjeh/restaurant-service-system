"""Sanitized browser failure evidence: never expose token, email or page contents.

The captured fields are deliberately allowlisted. Raw console messages, alert
text, query strings, localStorage values and response bodies are not emitted.
"""

from __future__ import annotations

from typing import Any
from urllib.parse import urlsplit

from selenium.webdriver.remote.webdriver import WebDriver

_KNOWN_ROUTES = frozenset(
    {"/", "/login", "/message", "/billing", "/users", "/reservation", "/floorplan", "/dish"}
)


def _error_classification(message: str) -> str:
    lower = message.lower()
    if "cors" in lower:
        return "cors"
    if "network" in lower or "net::" in lower:
        return "network"
    if "http" in lower or "403" in lower or "401" in lower:
        return "http"
    if "typeerror" in lower or "referenceerror" in lower:
        return "script"
    return "other"


def capture_login_failure(driver: WebDriver) -> str:
    """Return bounded, non-sensitive failure evidence for a login timeout."""

    try:
        path = urlsplit(driver.current_url).path
        route = path if path in _KNOWN_ROUTES else "[other-route]"
    except Exception:
        route = "[unknown-route]"

    try:
        token_present = bool(
            driver.execute_script("return !!window.localStorage.getItem('authToken')")
        )
    except Exception:
        token_present = False

    try:
        alert_count = len(driver.find_elements("css selector", "[role='alert']"))
    except Exception:
        alert_count = -1

    try:
        resources: Any = driver.execute_script(
            "return performance.getEntriesByType('resource')"
            ".filter(e => e.name.includes('/api/v1/authentication'))"
            ".slice(-5).map(e => ({status: e.responseStatus,"
            "duration: Math.round(e.duration)}));"
        )
        summary = []
        if isinstance(resources, list):
            for entry in resources[:5]:
                if isinstance(entry, dict):
                    status = entry.get("status")
                    duration = entry.get("duration")
                    if type(status) not in (int, float):
                        status = None
                    if type(duration) not in (int, float):
                        duration = None
                    summary.append({"status": status, "duration_ms": duration})
    except Exception:
        summary = []

    try:
        log_reader = getattr(driver, "get_log", None)
        logs = log_reader("browser") if callable(log_reader) else []
        severe_kinds = [
            _error_classification(str(item.get("message", "")))
            for item in logs
            if isinstance(item, dict) and item.get("level") == "SEVERE"
        ][-5:]
    except Exception:
        severe_kinds = []

    return (
        f"route={route!r}; token_present={token_present}; "
        f"alert_count={alert_count}; auth_resources={summary!r}; "
        f"severe_console_categories={severe_kinds!r}"
    )
