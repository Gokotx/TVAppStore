from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from download_stats import (  # noqa: E402
    MIN_DOWNLOADS,
    app_below_min_downloads,
    app_download_total,
    apply_asset_download_counts,
    apply_download_total,
    meets_min_downloads,
    normalize_download_count,
)


class TestDownloadStats(unittest.TestCase):
    def test_min_downloads_threshold_helpers(self) -> None:
        self.assertEqual(MIN_DOWNLOADS, 100)
        self.assertFalse(meets_min_downloads(99))
        self.assertTrue(meets_min_downloads(100))
        self.assertTrue(meets_min_downloads(101))
        self.assertFalse(meets_min_downloads(None))
        self.assertFalse(meets_min_downloads(True))
        self.assertFalse(meets_min_downloads("100"))
        self.assertFalse(meets_min_downloads(100.5))
        self.assertTrue(app_below_min_downloads({"popularity": {"downloads": 0}}))
        self.assertTrue(app_below_min_downloads({"popularity": {"downloads": 99}}))
        self.assertFalse(app_below_min_downloads({"popularity": {"downloads": 100}}))
        # Unknown counts (e.g. F-Droid-only apps) are not treated as zero.
        self.assertFalse(app_below_min_downloads({"popularity": {"downloads": None}}))
        self.assertFalse(app_below_min_downloads({"popularity": {}}))
        self.assertFalse(app_below_min_downloads({}))

    def test_normalize_rejects_missing_and_malformed_values(self) -> None:
        self.assertEqual(normalize_download_count(0), 0)
        self.assertEqual(normalize_download_count(1234), 1234)
        self.assertIsNone(normalize_download_count(None))
        self.assertIsNone(normalize_download_count(-1))
        self.assertIsNone(normalize_download_count(True))
        self.assertIsNone(normalize_download_count("42"))
        self.assertIsNone(normalize_download_count(1.5))

    def test_app_total_sums_github_assets_and_ignores_other_sources(self) -> None:
        releases = [
            {
                "assets": [
                    {"sourceType": "github_release", "downloadCount": 10},
                    {"sourceType": "github_release", "downloadCount": 5},
                    {"sourceType": "github_release", "downloadCount": None},
                    {"sourceType": "fdroid", "downloadCount": 999},
                ]
            },
            {"assets": [{"sourceType": "github_release", "downloadCount": 7}]},
        ]
        self.assertEqual(app_download_total(releases), 22)

    def test_app_total_is_none_when_no_asset_has_a_known_count(self) -> None:
        self.assertIsNone(app_download_total([]))
        self.assertIsNone(app_download_total([{"assets": [{"sourceType": "fdroid"}]}]))
        self.assertIsNone(app_download_total([{"assets": [{"sourceType": "github_release", "downloadCount": None}]}]))

    def test_zero_counts_are_real_data_not_missing(self) -> None:
        app = {"releases": [{"assets": [{"sourceType": "github_release", "downloadCount": 0}]}]}
        self.assertEqual(apply_download_total(app), 0)
        self.assertEqual(app["popularity"]["downloads"], 0)

    def test_apply_download_total_sets_none_for_unsupported_app(self) -> None:
        app = {"popularity": {"stars": 10, "downloads": 123}, "releases": [{"assets": [{"sourceType": "fdroid"}]}]}
        self.assertIsNone(apply_download_total(app))
        self.assertIsNone(app["popularity"]["downloads"])
        self.assertEqual(app["popularity"]["stars"], 10)

    def test_apply_asset_counts_matches_url_then_filename_and_skips_fdroid(self) -> None:
        live = [
            {
                "html_url": "https://github.com/o/r/releases/tag/v2",
                "tag_name": "v2",
                "assets": [
                    {"name": "renamed.apk", "browser_download_url": "https://dl/a.apk", "download_count": 11},
                    {"name": "b.apk", "browser_download_url": "https://other/b.apk", "download_count": 22},
                    {"name": "bad.apk", "browser_download_url": "https://dl/bad.apk", "download_count": -3},
                ],
            },
            {
                "html_url": "https://github.com/o/r/releases/tag/v1",
                "tag_name": "v1",
                "assets": [
                    {"name": "b.apk", "browser_download_url": "https://dl/v1-b.apk", "download_count": 99},
                ],
            },
        ]
        app = {
            "releases": [
                {
                    "releaseUrl": "https://github.com/o/r/releases/tag/v2",
                    "assets": [
                        {"url": "https://dl/a.apk", "fileName": "old-a.apk", "sourceType": "github_release"},
                        {"url": "https://dl/old-b.apk", "fileName": "b.apk", "sourceType": "github_release"},
                        {"url": "https://dl/bad.apk", "fileName": "bad.apk", "sourceType": "github_release", "downloadCount": 5},
                        {"url": "https://f-droid.org/x.apk", "fileName": "b.apk", "sourceType": "fdroid"},
                    ]
                }
            ]
        }
        updated = apply_asset_download_counts(app, live)
        assets = app["releases"][0]["assets"]
        self.assertEqual(updated, 3)
        self.assertEqual(assets[0]["downloadCount"], 11)
        self.assertEqual(assets[1]["downloadCount"], 22)
        self.assertIsNone(assets[2]["downloadCount"])
        self.assertNotIn("downloadCount", assets[3])


if __name__ == "__main__":
    unittest.main()
