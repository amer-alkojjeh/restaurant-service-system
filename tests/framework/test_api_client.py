"""Gate 3 HTTP transport tests against a local in-process fake API only."""

from __future__ import annotations

import json
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from tests.external.support.api_client import ApiClient


class _FakeApi(BaseHTTPRequestHandler):
    def log_message(self, format: str, *args: object) -> None:
        # Never log Authorization headers or request bodies.
        return

    def do_GET(self) -> None:
        if self.path == "/redirect":
            self.send_response(302)
            self.send_header("Location", "https://untrusted.example.invalid/steal")
            self.end_headers()
        elif self.path == "/forbidden":
            self.send_response(403)
            self.end_headers()
            self.wfile.write(b'{"error":"forbidden"}')
        elif self.path == "/invalid-json":
            self.send_response(200)
            self.end_headers()
            self.wfile.write(b"not-json")
        else:
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(json.dumps({"path": self.path}).encode("utf-8"))

    def do_POST(self) -> None:
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length)
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(
            json.dumps(
                {
                    "path": self.path,
                    "origin": self.headers.get("Origin", ""),
                    "authenticated": self.headers.get("Authorization") == "Bearer local-fake-token",
                    "body": json.loads(raw),
                }
            ).encode("utf-8")
        )


class TestApiTransport(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), _FakeApi)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()
        cls.base_url = f"http://127.0.0.1:{cls.server.server_address[1]}"

    @classmethod
    def tearDownClass(cls) -> None:
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=3)

    def test_request_status_body_and_json(self) -> None:
        response = ApiClient(self.base_url).get("/test?x=1", expected_status=200)
        self.assertEqual(response.status, 200)
        self.assertEqual(response.json(), {"path": "/test?x=1"})

    def test_403_remains_observable_without_redirect(self) -> None:
        response = ApiClient(self.base_url).get("/forbidden", expected_status=403)
        self.assertEqual(response.json(), {"error": "forbidden"})

    def test_remote_redirect_is_not_followed(self) -> None:
        response = ApiClient(self.base_url).get("/redirect", expected_status=302)
        self.assertEqual(response.status, 302)
        self.assertIn("untrusted.example.invalid", response.headers.get("Location", ""))

    def test_http_request_preserves_origin_and_token(self) -> None:
        response = ApiClient(self.base_url).request(
            "POST",
            "/api/v1/authentication",
            body={"email": "tfas-user@example.invalid"},
            headers={"Origin": self.base_url},
            token="local-fake-token",
            expected_status=200,
        )
        self.assertEqual(
            response.json(),
            {
                "path": "/api/v1/authentication",
                "origin": self.base_url,
                "authenticated": True,
                "body": {"email": "tfas-user@example.invalid"},
            },
        )

    def test_status_failure_does_not_echo_secret_body_or_token(self) -> None:
        with self.assertRaises(AssertionError) as found:
            ApiClient(self.base_url).request(
                "POST",
                "/wrong",
                body={"password": "do-not-print-this-password"},
                token="private-do-not-print",
                expected_status=403,
            )
        failure = str(found.exception)
        self.assertIn("expected HTTP 403, received HTTP 200", failure)
        self.assertNotIn("do-not-print", failure)

    def test_response_body_never_appears_in_repr(self) -> None:
        response = ApiClient(self.base_url).get("/forbidden")
        self.assertNotIn("forbidden", repr(response))

    def test_invalid_json_is_reported_without_body(self) -> None:
        response = ApiClient(self.base_url).get("/invalid-json")
        with self.assertRaisesRegex(ValueError, "not valid UTF-8 JSON"):
            response.json()

    def test_refuses_remote_or_wildcard_base(self) -> None:
        for target in ("https://example.invalid", "http://0.0.0.0:1234", "http://localhost:1234"):
            with self.subTest(target=target), self.assertRaises(ValueError):
                ApiClient(target)

    def test_refuses_absolute_and_network_paths(self) -> None:
        client = ApiClient(self.base_url)
        for path in ("//example.invalid/steal", "https://example.invalid", "\\\\untrusted", "foo"):
            with self.subTest(path=path), self.assertRaises(ValueError):
                client.get(path)

    def test_refuses_raw_authorization_header(self) -> None:
        with self.assertRaisesRegex(ValueError, "explicit token"):
            ApiClient(self.base_url).request("GET", "/", headers={"Authorization": "secret"})

    def test_bounded_timeout(self) -> None:
        for value in (0, -1, 121):
            with self.subTest(value=value), self.assertRaises(ValueError):
                ApiClient(self.base_url, timeout=value)


if __name__ == "__main__":
    unittest.main()
