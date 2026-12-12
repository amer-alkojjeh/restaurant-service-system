#!/usr/bin/env python3
"""Exercise the actual Nginx -> Spring Boot -> PostgreSQL stack in disposable CI only.

The script is intentionally bound to localhost and requires two CI-specific
environment guards. It is not a production or live-staging data seeder.
No credentials, JWTs, request bodies, or invoice PDFs are printed.
"""
import base64
import datetime as dt
import json
import os
import secrets
import subprocess
import time
import urllib.error
import urllib.request
import uuid
from zoneinfo import ZoneInfo


BASE_URL = "http://127.0.0.1:4200"
COMPOSE = ["docker", "compose", "--env-file", ".env.example"]
DB_USER = "restaurant_app"
DB_NAME = "restaurant_db"
RESTORE_DB = "ci_staging_restore"
ADMIN_EMAIL = "ci-smoke-admin@example.invalid"
WAITER_EMAIL = "ci-smoke-waiter@example.invalid"


def require_disposable_ci() -> None:
    if os.getenv("GITHUB_ACTIONS") != "true" or os.getenv("CI_DISPOSABLE_STACK") != "1":
        raise RuntimeError("This test may only run in the authorized disposable CI stack.")


def compose_exec(args: list[str], input_text: str | None = None) -> str:
    result = subprocess.run(
        COMPOSE + ["exec", "-T", "postgres"] + args,
        input=input_text,
        text=True,
        capture_output=True,
        timeout=120,
        check=False,
    )
    if result.returncode:
        # Never echo SQL input: it can contain the randomized test passwords.
        raise RuntimeError("Disposable database operation failed: " + args[0])
    return result.stdout.strip()


def sql(query: str, db_name: str = DB_NAME) -> str:
    return compose_exec(
        ["psql", "-X", "-qAt", "-v", "ON_ERROR_STOP=1",
         "-U", DB_USER, "-d", db_name],
        input_text=query,
    )


def http(
    method: str,
    path: str,
    status: int,
    body: dict | None = None,
    token: str | None = None,
    headers: dict | None = None,
) -> bytes:
    request_headers = dict(headers or {})
    if token is not None:
        request_headers["Authorization"] = "Bearer " + token
    data = None
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        request_headers["Content-Type"] = "application/json"

    request = urllib.request.Request(
        BASE_URL + path, data=data, method=method, headers=request_headers
    )
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            actual_status = response.status
            result = response.read()
    except urllib.error.HTTPError as error:
        actual_status = error.code
        result = error.read()

    if actual_status != status:
        raise AssertionError(
            f"{method} {path}: expected HTTP {status}, received HTTP {actual_status}"
        )
    return result


def observe_http_status(
    method: str, path: str, token: str,
    body: dict | None = None, base_url: str = BASE_URL
) -> int:
    headers = {"Authorization": "Bearer " + token}
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body).encode("utf-8")
    request = urllib.request.Request(
        base_url + path, data=data, method=method, headers=headers
    )
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            response.read()
            return response.status
    except urllib.error.HTTPError as error:
        error.read()
        return error.code


def json_response(raw: bytes) -> dict | list:
    return json.loads(raw.decode("utf-8"))


def wait_for_stack() -> None:
    for _ in range(60):
        try:
            http("GET", "/", 200)
            http("GET", "/api/v1/users", 401)
            return
        except (OSError, AssertionError, TimeoutError):
            time.sleep(2)
    raise RuntimeError("Disposable stack was not ready through Nginx.")


def seed_users() -> tuple[str, str]:
    # Separate random passwords, never persisted to the repository or logs.
    admin_password = secrets.token_urlsafe(24)
    waiter_password = secrets.token_urlsafe(24)
    statement = f"""
    CREATE EXTENSION IF NOT EXISTS pgcrypto;
    INSERT INTO application_user(admin, blocked, email, password, first_name, last_name)
    VALUES
      (TRUE, FALSE, '{ADMIN_EMAIL}', crypt('{admin_password}', gen_salt('bf', 10)),
       'CI', 'Administrator'),
      (FALSE, FALSE, '{WAITER_EMAIL}', crypt('{waiter_password}', gen_salt('bf', 10)),
       'CI', 'Waiter');
    """
    sql(statement)
    return admin_password, waiter_password


def login(email: str, password: str) -> str:
    token = http("POST", "/api/v1/authentication", 200,
                 body={"email": email, "password": password}).decode("utf-8").strip()
    if token.count(".") != 2:
        raise AssertionError("Authentication did not return a signed compact JWT.")
    return token


def validate_read_only_restore(reservation_id: int, dish_id: int,
                               invoice: str, expected_purchases: int) -> None:
    if not invoice.isdecimal():
        raise AssertionError("The checkout response did not contain a decimal invoice ID.")

    statement = f"""
    SELECT
      (SELECT COUNT(*) FROM application_user WHERE email='{ADMIN_EMAIL}'),
      (SELECT COUNT(*) FROM application_user WHERE email='{WAITER_EMAIL}'),
      (SELECT COUNT(*) FROM dish WHERE id={dish_id}),
      (SELECT COUNT(*) FROM reservation WHERE id={reservation_id}),
      (SELECT COUNT(*) FROM bill
          WHERE invoice_id={invoice} AND OCTET_LENGTH(pdf) > 100),
      (SELECT COUNT(*) FROM purchase WHERE invoice_id={invoice});
    """
    original = sql(statement)
    expected = f"1|1|1|1|1|{expected_purchases}"
    if original != expected:
        raise AssertionError("Source database integrity check failed after checkout.")

    # The backup and restore run entirely within this disposable PostgreSQL
    # container. Never overwrite or restore into the application database.
    compose_exec(["pg_dump", "-U", DB_USER, "-Fc",
                  "-f", "/tmp/ci-staging-restore.dump", DB_NAME])
    compose_exec(["createdb", "-U", DB_USER, RESTORE_DB])
    compose_exec(["pg_restore", "--exit-on-error", "--no-owner",
                  "-U", DB_USER, "-d", RESTORE_DB,
                  "/tmp/ci-staging-restore.dump"])
    restored = sql(statement, RESTORE_DB)
    if restored != expected:
        raise AssertionError("Restored database failed integrity checks.")
    print("PASS backup/restore: users, dish, booking, purchases and PDF preserved")


def main() -> None:
    require_disposable_ci()
    wait_for_stack()
    print("PASS live Nginx -> backend routing and anonymous access controls")

    admin_password, waiter_password = seed_users()
    http("POST", "/api/v1/authentication", 401,
         body={"email": ADMIN_EMAIL, "password": "intentionally-wrong-password"})

    # An actual browser supplies Origin even when Angular and /api share the
    # same public Nginx hostname. This caught a proxy Host-port regression
    # that authentication-only API tests without Origin could not detect.
    browser_login = http(
        "POST", "/api/v1/authentication", 200,
        body={"email": ADMIN_EMAIL, "password": admin_password},
        headers={"Origin": BASE_URL}
    )
    if browser_login.decode("utf-8").strip().count(".") != 2:
        raise AssertionError("Same-origin browser authentication did not return JWT.")
    http(
        "POST", "/api/v1/authentication", 403,
        body={"email": ADMIN_EMAIL, "password": admin_password},
        headers={"Origin": "https://untrusted.example.invalid"}
    )
    print("PASS same-origin browser login and cross-origin rejection")

    admin = login(ADMIN_EMAIL, admin_password)
    waiter = login(WAITER_EMAIL, waiter_password)

    # Diagnose signed-in identity before testing restrictions. Never print JWTs.
    def jwt_subject(token: str) -> str:
        encoded = token.split(".")[1]
        decoded = base64.urlsafe_b64decode(encoded + "=" * (-len(encoded) % 4))
        return json.loads(decoded.decode("utf-8"))["sub"]

    if jwt_subject(admin) != ADMIN_EMAIL or jwt_subject(waiter) != WAITER_EMAIL:
        raise AssertionError("Login tokens do not represent the requested identities.")

    http("GET", "/api/v1/messages", 200, token=waiter)
    print("PASS waiter authentication and permitted read route")
    http("GET", "/api/v1/users", 200, token=admin)
    role_status_issues = []
    for path, method, body in (
        ("/api/v1/users", "GET", None),
        ("/api/v1/tables", "POST",
         {"tableNum": 7791001, "seatCount": 4, "active": True}),
    ):
        proxied = observe_http_status(method, path, waiter, body=body)
        direct = observe_http_status(
            method, path, waiter, body=body,
            base_url="http://127.0.0.1:8080"
        )
        print(f"ROLE CHECK {method} {path}: proxied={proxied}, direct={direct}")
        if proxied != 403 or direct != 403:
            role_status_issues.append(
                f"{method} {path}: proxied {proxied}, direct {direct} (expected 403)"
            )
    http("POST", "/api/v1/tables", 401,
         body={"tableNum": 7791001, "seatCount": 4, "active": True})
    print("PASS authenticated and anonymous boundaries; role status audited")

    dish = json_response(http(
        "POST", "/api/v1/dishes", 201, token=admin,
        body={"name": "CI meal", "price": 1250, "category": "FOOD"}
    ))
    dish_id = int(dish["id"])
    tables = []
    for number in (7791001, 7791002):
        payload = {
            "tableNum": number, "seatCount": 4, "active": True,
            "posDescription": "CI smoke test",
            "centerCoordinates": {"x": 1.0, "y": 2.0},
        }
        created = json_response(
            http("POST", "/api/v1/tables", 200, body=payload, token=admin)
        )
        tables.append(created)
    if tables[0]["id"] == tables[1]["id"]:
        raise AssertionError("Two table creations returned the same identity.")
    print("PASS administrator creates catalogue dish and two independent tables")

    vienna = ZoneInfo("Europe/Vienna")
    begins = (dt.datetime.now(vienna) + dt.timedelta(days=30)).replace(
        hour=18, minute=0, second=0, microsecond=0
    ).replace(tzinfo=None)
    ends = begins + dt.timedelta(hours=2)
    reservation_body = {
        "guestName": "CI reservation",
        "numberOfGuests": 6,
        "contactInformation": "ci-only",
        "startDateTime": begins.isoformat(timespec="seconds"),
        "endDateTime": ends.isoformat(timespec="seconds"),
        "restaurantTables": [{"id": t["id"]} for t in tables],
    }
    reservation = json_response(
        http("POST", "/api/v1/reservations", 201, token=waiter,
             body=reservation_body)
    )
    reservation_id = int(reservation["id"])
    http("POST", "/api/v1/reservations", 422, token=waiter,
         body={**reservation_body, "guestName": "CI conflicting reservation"})
    http("PATCH", "/api/v1/tables", 409, token=admin,
         body={"id": tables[0]["id"], "active": False})
    preserved = json_response(http(
        "GET", f"/api/v1/reservations/{reservation_id}", 200, token=waiter
    ))
    if int(preserved["id"]) != reservation_id or len(preserved["restaurantTables"]) != 2:
        raise AssertionError("Conflict rejected, but original reservation was not preserved.")
    print("PASS multi-table booking, collision rejection, deactivation protection")

    checkout_key = str(uuid.uuid4())
    bill_body = {
        "paidAt": dt.datetime.now(vienna).replace(tzinfo=None).isoformat(timespec="seconds"),
        "dishes": [{"id": dish_id}, {"id": dish_id}],
        "servedTables": str(tables[0]["tableNum"]),
        "reservationStartedAt": begins.isoformat(timespec="seconds"),
    }
    first = json_response(http(
        "POST", "/api/v1/bills", 200, token=waiter, body=bill_body,
        headers={"Idempotency-Key": checkout_key}
    ))
    repeat = json_response(http(
        "POST", "/api/v1/bills", 200, token=waiter, body=bill_body,
        headers={"Idempotency-Key": checkout_key}
    ))
    if not isinstance(first, list) or len(first) != 2 or first != repeat:
        raise AssertionError("Checkout retry did not return the same two purchases.")
    invoice = str(first[0]["invoiceId"])
    if any(str(purchase["invoiceId"]) != invoice for purchase in first):
        raise AssertionError("Items in one checkout have inconsistent invoice IDs.")
    http("POST", "/api/v1/bills", 409, token=waiter,
         body={**bill_body, "dishes": [{"id": dish_id}]},
         headers={"Idempotency-Key": checkout_key})

    bill = json_response(http(
        "GET", f"/api/v1/bills/{invoice}", 200, token=waiter
    ))
    pdf_encoded = bill.get("pdf")
    if not isinstance(pdf_encoded, str):
        raise AssertionError("Invoice response did not contain a base64 PDF.")
    pdf = base64.b64decode(pdf_encoded, validate=True)
    if not pdf.startswith(b"%PDF-") or len(pdf) < 100:
        raise AssertionError("Stored invoice is not a valid PDF-file header.")
    if abs(float(bill["totalCost"]) - 25.0) > 0.001:
        raise AssertionError("Checkout total did not match persisted catalogue prices.")
    invoices = json_response(http("GET", "/api/v1/bills", 200, token=admin))
    if sum(str(item["invoiceId"]) == invoice for item in invoices) != 1:
        raise AssertionError("Expected exactly one invoice for the idempotent checkout.")
    print("PASS checkout, idempotent retries, mismatch 409, stored invoice and PDF")

    # Exercise the actual Angular login, navigation and checkout in Chrome.
    # This runs only after successful API setup and before blocking the waiter.
    from disposable_browser_smoke import browser_acceptance
    browser_acceptance(BASE_URL, ADMIN_EMAIL, admin_password,
                       WAITER_EMAIL, waiter_password, invoice)

    # A JWT issued before a waiter is blocked must become unusable immediately.
    sql(f"UPDATE application_user SET blocked=TRUE WHERE email='{WAITER_EMAIL}';")
    http("GET", "/api/v1/messages", 401, token=waiter)
    http("GET", "/api/v1/messages", 200, token=admin)
    print("PASS blocked-user JWT revocation")

    validate_read_only_restore(reservation_id, dish_id, invoice, 2)
    if role_status_issues:
        raise AssertionError("Authenticated role denial semantics: " +
                             "; ".join(role_status_issues))
    print("PASS disposable full-stack staging-readiness smoke")


if __name__ == "__main__":
    main()
