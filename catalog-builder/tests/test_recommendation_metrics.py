from __future__ import annotations

import json
import sys
import tempfile
import unittest
from datetime import datetime, timezone
from pathlib import Path

import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from collect_recommendation_data import fetch_repo_readmes, update_recommendation_data  # noqa: E402
from home_feed import build_home_feed  # noqa: E402
from recommendation_metrics import (  # noqa: E402
    analyze_content,
    compute_download_growth,
    load_recommendation_metrics,
    record_download_snapshot,
    save_recommendation_metrics,
)

NOW_MS = int(datetime(2026, 12, 29, 12, 0, 0, tzinfo=timezone.utc).timestamp() * 1000)
DAY_MS = 24 * 60 * 60 * 1000


def _iso(ms: int) -> str:
    return datetime.fromtimestamp(ms / 1000, tz=timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _modern_app(app_id: str, **overrides: object) -> dict:
    app = {
        "id": app_id,
        "packageName": f"pkg.{app_id}",
        "name": app_id,
        "summary": f"Summary for {app_id}",
        "description": f"A complete description for {app_id} " * 3,
        "categories": [{"id": "video-player", "isPrimary": True}],
        "popularity": {"stars": 100, "downloads": 1000, "forks": 10},
        "releases": [
            {
                "versionName": "1.0",
                "versionCode": 1,
                "changelog": None,
                "assets": [
                    {
                        "url": f"https://example.com/{app_id}.apk",
                        "fileName": f"{app_id}.apk",
                        "sourceType": "github_release",
                        "abis": ["arm64-v8a"],
                        "minSdk": 24,
                        "targetSdk": 34,
                        "sha256": "a" * 64,
                    }
                ],
            }
        ],
        "permissions": ["android.permission.INTERNET"],
        "updatedAt": "2026-12-20T00:00:00Z",
        "featured": False,
    }
    app.update(overrides)
    return app


class TestRecommendationMetrics(unittest.TestCase):
    def test_growth_requires_real_baseline_snapshot(self) -> None:
        self.assertEqual(compute_download_growth({"a": 1500}, [], NOW_MS), {})
        # A snapshot taken minutes ago is too fresh to be a growth baseline.
        fresh = [{"takenAt": _iso(NOW_MS - 60_000), "downloads": {"a": 1000}}]
        self.assertEqual(compute_download_growth({"a": 1500}, fresh, NOW_MS), {})
        week_ago = [{"takenAt": _iso(NOW_MS - 7 * DAY_MS), "downloads": {"a": 1000, "b": 500}}]
        growth = compute_download_growth({"a": 1500, "b": 400, "new": 50}, week_ago, NOW_MS)
        self.assertEqual(growth["a"]["delta"], 500)
        self.assertEqual(growth["a"]["windowDays"], 7)
        self.assertEqual(growth["b"]["delta"], -100)
        self.assertEqual(growth["new"]["baseline"], 0)
        self.assertEqual(growth["new"]["delta"], 50)

    def test_record_snapshot_is_atomic_and_replaces_within_an_hour(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            snap_path = Path(tmp) / "snapshots.json"
            catalog = {"apps": [{"id": "a", "popularity": {"downloads": 100}}, {"id": "x", "popularity": {}}]}
            first = record_download_snapshot(catalog, snap_path, NOW_MS - 2 * DAY_MS)
            self.assertEqual(first["snapshotCount"], 1)
            catalog["apps"][0]["popularity"]["downloads"] = 160
            second = record_download_snapshot(catalog, snap_path, NOW_MS)
            self.assertGreaterEqual(second["snapshotCount"], 1)
            data = json.loads(snap_path.read_text(encoding="utf-8"))
            # Unavailable downloads stay absent (not zero).
            self.assertEqual(data["snapshots"][-1]["downloads"], {"a": 160})
            self.assertEqual(second["growth"]["a"]["delta"], 60)

    def test_analyze_content_extracts_real_readme_and_release_signals(self) -> None:
        app = _modern_app(
            "rich",
            name="测试电视",
            releases=[
                {
                    "versionName": "1.0",
                    "changelog": "Fix UI ![shot](https://example.com/release-1.png)",
                    "assets": [],
                }
            ],
        )
        en = "# App\n![Badge](https://img.shields.io/badge/x-y-blue)\n![Shot](https://example.com/en-1.png)"
        zh = "# 应用\n![截图](https://example.com/zh-1.png)"
        content = analyze_content(app, en, zh, "2026-12-29T12:00:00Z")
        self.assertTrue(content["readmeFound"])
        self.assertTrue(content["readmeZhFound"])
        self.assertTrue(content["hasChineseCopy"])
        self.assertTrue(content["changelogPresent"])
        self.assertEqual(content["readmeScreenshots"], 2)
        self.assertEqual(content["releaseScreenshots"], 1)
        self.assertGreater(content["readmeChars"], 40)

    def test_metrics_roundtrip_and_cache(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "metrics.json"
            metrics = load_recommendation_metrics(path)
            self.assertEqual(metrics["content"], {})
            save_recommendation_metrics(
                {"version": 1, "updatedAt": _iso(NOW_MS), "repoBranches": {"a/b": "main"}, "content": {"x": {"readmeFound": True}}, "downloadGrowth": {}},
                path,
            )
            loaded = load_recommendation_metrics(path)
            self.assertEqual(loaded["repoBranches"], {"a/b": "main"})
            self.assertTrue(loaded["content"]["x"]["readmeFound"])

    def test_readme_fetch_uses_raw_urls_with_bounded_probes(self) -> None:
        requested: list[str] = []

        def handler(request: httpx.Request) -> httpx.Response:
            requested.append(str(request.url))
            if request.url.path.endswith("/README.md"):
                return httpx.Response(200, text="# Demo\nA complete english readme paragraph for this TV app.")
            if request.url.path.endswith("/README.zh.md"):
                return httpx.Response(200, text="# 演示\n这是一个用于电视应用的完整中文说明文档，支持遥控器操作。")
            return httpx.Response(404)

        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            result = fetch_repo_readmes(client, "owner/demo", ("main", "master"))
        self.assertTrue(result["en"])
        self.assertTrue(result["zh"])
        self.assertEqual(result["branch"], "main")
        self.assertTrue(all("raw.githubusercontent.com" in url for url in requested))
        self.assertTrue(all("/main/" in url for url in requested))
        self.assertLessEqual(len(requested), 4)

    def test_growth_metric_changes_recommendation_order(self) -> None:
        base = _modern_app("alpha")
        rising = _modern_app("zeta")
        fillers = [_modern_app("hero", featured=True)] + [
            _modern_app(f"filler-{i}", popularity={"stars": 10_000_000, "downloads": 9_000_000, "forks": 90_000})
            for i in range(6)
        ]
        metrics = {
            "downloadGrowth": {
                "alpha": {"baseline": 1000, "current": 1000, "delta": 0, "windowDays": 7},
                "zeta": {"baseline": 1000, "current": 4000, "delta": 3000, "windowDays": 7},
            },
            "content": {},
        }
        without = build_home_feed([base, rising, *fillers], NOW_MS)
        with_metrics = build_home_feed([base, rising, *fillers], NOW_MS, metrics)
        self.assertEqual(without["charts"], ["alpha", "zeta"])  # tie-break by app id
        self.assertEqual(with_metrics["charts"], ["zeta", "alpha"])
        # Chart ties on stars/downloads/forks/recency; growth decides explicitly.
        flipped = {"downloadGrowth": {"alpha": {"delta": 5000}, "zeta": {"delta": 10}}, "content": {}}
        feed = build_home_feed([base, rising, *fillers], NOW_MS, flipped)
        self.assertEqual(feed["charts"], ["alpha", "zeta"])

    def test_content_metric_breaks_content_tie(self) -> None:
        plain = _modern_app("plan", summary="plain", description="plain description")
        rich = _modern_app("rich", summary="中文电视应用", name="电视应用")
        metrics = {
            "downloadGrowth": {},
            "content": {
                "plain": {"readmeFound": False, "hasChineseCopy": False, "readmeScreenshots": 0, "releaseScreenshots": 0, "changelogPresent": False, "readmeChars": 0},
                "rich": {"readmeFound": True, "hasChineseCopy": True, "readmeScreenshots": 3, "releaseScreenshots": 1, "changelogPresent": True, "readmeChars": 2000},
            },
        }
        without = build_home_feed([plain, rich], NOW_MS)
        with_metrics = build_home_feed([plain, rich], NOW_MS, metrics)
        # Without C metrics the order is just daily rotation; content must place
        # the app with real README/release material first.
        self.assertEqual(set(without["all"]), {"plan", "rich"})
        self.assertEqual(with_metrics["all"], ["rich", "plan"])

    def test_update_recommendation_data_collects_local_and_github_apps(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            metrics_path = Path(tmp) / "metrics.json"
            snap_path = Path(tmp) / "snapshots.json"
            catalog = {
                "apps": [
                    _modern_app(
                        "gh-app",
                        repository="https://github.com/owner/demo",
                        sources=[{"type": "github", "repoFullName": "owner/demo"}],
                    ),
                    _modern_app("official-app", repository=None, sources=[{"type": "official_website", "trustLevel": "official"}]),
                ]
            }
            result = update_recommendation_data(
                catalog,
                metrics_path=metrics_path,
                snapshots_path=snap_path,
                workers=2,
                fetch_readmes=False,
                now_ms=NOW_MS,
            )
            metrics = result["metrics"]
            self.assertEqual(result["snapshot"]["snapshotCount"], 1)
            self.assertIn("official-app", metrics["content"])
            self.assertTrue(metrics["content"]["official-app"]["hasChineseCopy"] is False)
            saved = load_recommendation_metrics(metrics_path)
            self.assertEqual(set(saved["content"]), {"gh-app", "official-app"})


if __name__ == "__main__":
    unittest.main()
