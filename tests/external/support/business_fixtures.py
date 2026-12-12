"""Disposable application fixtures for independent external REST acceptance tests.

These helpers operate solely through published HTTP endpoints. They own no
database, Docker or browser lifecycle; all identities are generated per test.
"""

from __future__ import annotations

import base64
import datetime as dt
import json
import secrets
import uuid
from dataclasses import dataclass, field
from typing import Any
from zoneinfo import ZoneInfo

from tests.external.support.api_client import ApiClient, ApiResponse
from tests.external.support.data_factories import SyntheticDataFactory

_VIENNA = ZoneInfo("Europe/Vienna")


@dataclass(frozen=True, slots=True)
class Waiter:
    id: int
    email: str
    password: str = field(repr=False)
    token: str = field(repr=False)


@dataclass(frozen=True, slots=True)
class Booking:
    id: int
    tables: tuple[dict[str, Any], dict[str, Any]]
    request: dict[str, Any] = field(repr=False)
    response: dict[str, Any] = field(repr=False)


@dataclass(frozen=True, slots=True)
class Checkout:
    invoice: str
    key: str
    purchases: list[dict[str, Any]] = field(repr=False)
    request: dict[str, Any] = field(repr=False)


def json_object(response: ApiResponse) -> dict[str, Any]:
    value = response.json()
    if not isinstance(value, dict):
        raise AssertionError("Expected a JSON object from the disposable API")
    return value


def json_records(response: ApiResponse) -> list[dict[str, Any]]:
    value = response.json()
    if not isinstance(value, list) or not all(isinstance(item, dict) for item in value):
        raise AssertionError("Expected a JSON array of records from the disposable API")
    return value


def record_id(record: dict[str, Any], *, field_name: str = "id") -> int:
    value = record.get(field_name)
    if type(value) is not int or value <= 0:
        raise AssertionError("Disposable API returned a missing or invalid record identity")
    return value


def compact_jwt(raw: str) -> str:
    token = raw.strip()
    if len(token.split(".")) != 3 or not all(token.split(".")):
        raise AssertionError("Authentication did not return a compact three-part JWT")
    return token


def jwt_subject(token: str) -> str:
    try:
        parts = compact_jwt(token).split(".")
        encoded = parts[1] + "=" * (-len(parts[1]) % 4)
        value = json.loads(base64.urlsafe_b64decode(encoded))
    except (ValueError, UnicodeError, json.JSONDecodeError):
        raise AssertionError("JWT payload is not readable JSON") from None
    if not isinstance(value, dict):
        raise AssertionError("JWT does not contain a string subject")
    subject = value.get("sub")
    if not isinstance(subject, str):
        raise AssertionError("JWT does not contain a string subject")
    return subject


def authenticate(client: ApiClient, email: str, password: str) -> str:
    result = client.request(
        "POST",
        "/api/v1/authentication",
        body={"email": email, "password": password},
        expected_status=200,
    )
    return compact_jwt(result.text())


def register_waiter(client: ApiClient, administrator: str, factory: SyntheticDataFactory) -> Waiter:
    email = factory.email("waiter")
    password = secrets.token_urlsafe(24)
    client.request(
        "POST",
        "/api/v1/users",
        token=administrator,
        body={
            "email": email,
            "password": password,
            "firstName": "TFAS",
            "lastName": "Waiter",
            "ssnr": factory.ssnr(),
            "admin": False,
            "blocked": False,
        },
        expected_status=201,
    )
    records = json_records(client.get("/api/v1/users", token=administrator, expected_status=200))
    matches = [item for item in records if item.get("email") == email]
    if len(matches) != 1:
        raise AssertionError("Registered waiter identity is missing or ambiguous")
    return Waiter(
        id=record_id(matches[0]),
        email=email,
        password=password,
        token=authenticate(client, email, password),
    )


def create_dish(client: ApiClient, administrator: str) -> dict[str, Any]:
    record = json_object(
        client.request(
            "POST",
            "/api/v1/dishes",
            token=administrator,
            body={
                "name": f"TFAS meal {secrets.token_hex(6)}",
                "price": 1250,
                "category": "FOOD",
            },
            expected_status=201,
        )
    )
    record_id(record)
    return record


def create_tables(
    client: ApiClient, administrator: str, factory: SyntheticDataFactory
) -> tuple[dict[str, Any], dict[str, Any]]:
    numbers = (factory.table_number(), factory.table_number())
    while numbers[0] == numbers[1]:
        numbers = (numbers[0], factory.table_number())
    tables: list[dict[str, Any]] = []
    for number in numbers:
        item = json_object(
            client.request(
                "POST",
                "/api/v1/tables",
                token=administrator,
                body={
                    "tableNum": number,
                    "seatCount": 4,
                    "active": True,
                    "posDescription": "TFAS disposable test",
                    "centerCoordinates": {"x": 1.0, "y": 2.0},
                },
                expected_status=200,
            )
        )
        record_id(item)
        tables.append(item)
    return tables[0], tables[1]


def create_booking(
    client: ApiClient,
    waiter: Waiter,
    tables: tuple[dict[str, Any], dict[str, Any]],
) -> Booking:
    begins = (dt.datetime.now(_VIENNA) + dt.timedelta(days=30)).replace(
        hour=18, minute=0, second=0, microsecond=0, tzinfo=None
    )
    ends = begins + dt.timedelta(hours=2)
    request: dict[str, Any] = {
        "guestName": f"TFAS reservation {secrets.token_hex(6)}",
        "numberOfGuests": 6,
        "contactInformation": "disposable-test-only",
        "startDateTime": begins.isoformat(timespec="seconds"),
        "endDateTime": ends.isoformat(timespec="seconds"),
        "restaurantTables": [{"id": record_id(table)} for table in tables],
    }
    response = json_object(
        client.request(
            "POST",
            "/api/v1/reservations",
            token=waiter.token,
            body=request,
            expected_status=201,
        )
    )
    return Booking(record_id(response), tables, request, response)


def create_checkout(
    client: ApiClient,
    waiter: Waiter,
    booking: Booking,
    dish: dict[str, Any],
) -> Checkout:
    invoice_key = str(uuid.uuid4())
    request: dict[str, Any] = {
        "paidAt": dt.datetime.now(_VIENNA).replace(tzinfo=None).isoformat(timespec="seconds"),
        "dishes": [{"id": record_id(dish)}, {"id": record_id(dish)}],
        "servedTables": str(booking.tables[0]["tableNum"]),
        "reservationStartedAt": booking.request["startDateTime"],
    }
    purchases = json_records(
        client.request(
            "POST",
            "/api/v1/bills",
            token=waiter.token,
            body=request,
            headers={"Idempotency-Key": invoice_key},
            expected_status=200,
        )
    )
    if not purchases or not str(purchases[0].get("invoiceId", "")).isdecimal():
        raise AssertionError("Checkout returned no decimal invoice identifier")
    return Checkout(
        invoice=str(purchases[0]["invoiceId"]),
        key=invoice_key,
        purchases=purchases,
        request=request,
    )
