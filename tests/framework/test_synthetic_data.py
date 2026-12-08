"""Synthetic test-data generator contract; no application or Docker dependency."""

from __future__ import annotations

import unittest

from tests.external.support.data_factories import SyntheticDataFactory

RUN = "tfas-0123456789abcdef"


class TestSyntheticDataFactory(unittest.TestCase):
    def setUp(self) -> None:
        self.factory = SyntheticDataFactory(RUN)

    def test_generated_emails_are_namespaced_and_unique(self) -> None:
        first = self.factory.email("waiter")
        second = self.factory.email("waiter")
        self.assertNotEqual(first, second)
        self.assertTrue(first.startswith("tfas-waiter-0123456789abcdef-"))
        self.assertTrue(first.endswith("@example.invalid"))

    def test_generated_ssnr_is_positive_ten_digits(self) -> None:
        value = self.factory.ssnr()
        self.assertGreaterEqual(value, 1_000_000_000)
        self.assertLessEqual(value, 9_999_999_999)

    def test_table_number_fits_java_integer(self) -> None:
        value = self.factory.table_number()
        self.assertGreaterEqual(value, 100_000_000)
        self.assertLess(value, 2_147_483_647)

    def test_invalid_run_identity_refused(self) -> None:
        with self.assertRaises(ValueError):
            SyntheticDataFactory("../developer-db")

    def test_invalid_role_refused(self) -> None:
        for role in ("", "user@example.invalid", "../sql", "UPPER"):
            with self.subTest(role=role), self.assertRaises(ValueError):
                self.factory.email(role)


if __name__ == "__main__":
    unittest.main()
