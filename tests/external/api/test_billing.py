"""API-19..26: checkout retries, persisted invoices and PDF signature."""

from __future__ import annotations

import base64

import pytest

from tests.external.support.api_client import ApiClient
from tests.external.support.business_fixtures import Checkout, Waiter, json_object, json_records

pytestmark = pytest.mark.api


def test_idempotent_checkout(api_client: ApiClient, waiter: Waiter, checkout: Checkout) -> None:
    assert len(checkout.purchases) == 2
    assert all(str(item["invoiceId"]) == checkout.invoice for item in checkout.purchases)
    repeat = json_records(
        api_client.request(
            "POST",
            "/api/v1/bills",
            body=checkout.request,
            token=waiter.token,
            headers={"Idempotency-Key": checkout.key},
            expected_status=200,
        )
    )
    assert repeat == checkout.purchases


def test_idempotency_payload_conflict(
    api_client: ApiClient, waiter: Waiter, checkout: Checkout
) -> None:
    api_client.request(
        "POST",
        "/api/v1/bills",
        body={**checkout.request, "dishes": checkout.request["dishes"][:1]},
        token=waiter.token,
        headers={"Idempotency-Key": checkout.key},
        expected_status=409,
    )


def test_invoice_pdf_and_total(
    api_client: ApiClient, waiter: Waiter, checkout: Checkout
) -> None:
    bill = json_object(
        api_client.get(
            f"/api/v1/bills/{checkout.invoice}",
            token=waiter.token,
            expected_status=200,
        )
    )
    encoded = bill.get("pdf")
    assert isinstance(encoded, str), "Invoice response lacks base64 PDF"
    pdf = base64.b64decode(encoded, validate=True)
    assert pdf.startswith(b"%PDF-") and len(pdf) > 100
    assert abs(float(bill["totalCost"]) - 25.0) <= 0.001


def test_invoice_list_uniqueness(
    api_client: ApiClient, admin_token: str, checkout: Checkout
) -> None:
    invoices = json_records(
        api_client.get("/api/v1/bills", token=admin_token, expected_status=200)
    )
    assert sum(str(item.get("invoiceId")) == checkout.invoice for item in invoices) == 1
