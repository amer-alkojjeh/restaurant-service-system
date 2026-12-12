"""Cross-platform IANA timezone contract used by external business fixtures."""

from __future__ import annotations

import datetime as dt
import unittest
from zoneinfo import ZoneInfo


class ViennaTimezoneContractTests(unittest.TestCase):
    def test_timezone_has_real_winter_and_summer_offsets(self) -> None:
        vienna = ZoneInfo("Europe/Vienna")
        winter = dt.datetime(2027, 1, 15, 12, 0, tzinfo=vienna)
        summer = dt.datetime(2027, 7, 15, 12, 0, tzinfo=vienna)
        self.assertEqual(winter.utcoffset(), dt.timedelta(hours=1))
        self.assertEqual(summer.utcoffset(), dt.timedelta(hours=2))


if __name__ == "__main__":
    unittest.main()
