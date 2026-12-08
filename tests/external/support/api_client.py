"""Minimal, test-only HTTP transport for the running Nginx/Spring API.

No requests are sent until the caller supplies an explicitly validated local
test origin. The client never follows redirects or environment proxy settings,
and error messages omit credentials, request bodies and response bodies.
"""

from __future__ import annotations

import json
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from typing import Any
from urllib.parse import urlsplit

from tests.external.support.config import _loopback_url


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args: Any, **kwargs: Any) -> None:
        """Treat 3xx as an observable result; never follow an external Location."""

        return None


@dataclass(frozen=True, slots=True)
class ApiResponse:
    status: int
    body: bytes = field(repr=False)
    headers: dict[str, str] = field(repr=False)

    def json(self) -> object:
        try:
            return json.loads(self.body.decode("utf-8"))
        except (ValueError, UnicodeError):
            raise ValueError("API response is not valid UTF-8 JSON") from None

    def text(self) -> str:
        return self.body.decode("utf-8")


class ApiClient:
    def __init__(self, base_url: str, *, timeout: float = 20.0) -> None:
        self.base_url = _loopback_url(base_url)
        if not 0 < timeout <= 120:
            raise ValueError("API timeout must be a positive, bounded number")
        self.timeout = timeout
        self._opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), _NoRedirect())

    def request(
        self,
        method: str,
        path: str,
        *,
        body: dict[str, object] | None = None,
        token: str | None = None,
        headers: dict[str, str] | None = None,
        expected_status: int | None = None,
    ) -> ApiResponse:
        if not path.startswith("/") or path.startswith("//") or "\\" in path:
            raise ValueError("API paths must be relative to the verified test origin")
        parsed = urlsplit(path)
        if parsed.scheme or parsed.netloc or parsed.fragment or not parsed.path.startswith("/"):
            raise ValueError("API path is not a valid local path")
        method = method.upper()
        if method not in {"GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"}:
            raise ValueError("Unsupported API HTTP method")

        supplied_headers = dict(headers or {})
        if any(
            name.lower() in {"host", "authorization", "proxy-authorization"}
            for name in supplied_headers
        ):
            raise ValueError("Use the explicit token parameter for authorization")
        if token is not None:
            supplied_headers["Authorization"] = "Bearer " + token
        payload = None
        if body is not None:
            payload = json.dumps(body).encode("utf-8")
            supplied_headers["Content-Type"] = "application/json"

        request = urllib.request.Request(
            self.base_url + path,
            data=payload,
            method=method,
            headers=supplied_headers,
        )
        try:
            with self._opener.open(request, timeout=self.timeout) as handle:
                response = ApiResponse(
                    status=handle.status,
                    body=handle.read(),
                    headers=dict(handle.headers.items()),
                )
        except urllib.error.HTTPError as error:
            response = ApiResponse(
                status=error.code,
                body=error.read(),
                headers=dict(error.headers.items()),
            )
        except (urllib.error.URLError, TimeoutError, OSError):
            raise RuntimeError(
                f"{method} {parsed.path}: request could not reach verified disposable API"
            ) from None

        if expected_status is not None and response.status != expected_status:
            raise AssertionError(
                f"{method} {parsed.path}: expected HTTP {expected_status}, "
                f"received HTTP {response.status}"
            )
        return response

    def get(
        self,
        path: str,
        *,
        token: str | None = None,
        expected_status: int | None = None,
    ) -> ApiResponse:
        return self.request("GET", path, token=token, expected_status=expected_status)
