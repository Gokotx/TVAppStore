from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from generator.catalog_generator import build_catalog, compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from catalog_guard import prune_legacy_baseline_apps  # noqa: E402
from home_feed import (  # noqa: E402
    ALGORITHM,
    CHARTS_LIMIT,
    EDITORIAL_LIMIT,
    SHELF_FIELDS,
    apply_home_feed,
    apply_hero_icon_overrides,
    build_home_feed,
    curated_hero_ids,
    has_downloadable_apk,
    has_recommendable_apk,
    load_hero_app_selectors,
    load_hero_icon_overrides,
    resolve_hero_apps,
)
from storage.models import (  # noqa: E402
    ApkAsset,
    AppEntry,
    AssetSourceType,
    Catalog,
    CategoryAssignment,
    PopularityInfo,
    ReleaseInfo,
)


def _now_ms() -> int:
    from datetime import datetime, timezone

    return int(datetime(2026, 12, 29, 12, 0, 0, tzinfo=timezone.utc).timestamp() * 1000)


NOW_MS = _now_ms()
DAY_MS = 24 * 60 * 60 * 1000

MEDIA_CATEGORIES = [
    "media-center",
    "video-player",
    "streaming",
    "iptv",
    "games",
    "music",
]
TOOL_CATEGORIES = ["launcher", "browser", "file-manager", "system-tools"]


def _app(
    app_id: str,
    category: str,
    stars: int,
    *,
    downloads: int | None = None,
    forks: int | None = None,
    updated_at: str | None = "2026-12-20T00:00:00Z",
    tags: list[str] | None = None,
    featured: bool = False,
    rich: bool = True,
    description: str | None = None,
) -> dict:
    if forks is None:
        forks = stars // 10
    return {
        "id": app_id,
        "packageName": f"pkg.{app_id}",
        "name": app_id,
        "summary": f"Summary for {app_id}",
        "description": description if description is not None else f"A complete description for {app_id} " * 3,
        "developer": f"dev-{app_id}",
        "website": f"https://example.com/{app_id}",
        "repository": f"https://github.com/example/{app_id}",
        "license": "MIT" if rich else None,
        "categories": [
            {"id": category, "confidence": 0.9, "isPrimary": True, "source": "rule"}
        ],
        "tags": tags or [],
        "popularity": {"stars": stars, "forks": forks, "downloads": downloads},
        "releases": [
            {
                "versionName": "1.0",
                "assets": [
                    {
                        "url": f"https://example.com/{app_id}.apk",
                        "fileName": f"{app_id}.apk",
                        "sourceType": "github_release",
                    }
                ],
            }
        ],
        "media": {
            "icon": f"https://example.com/{app_id}.png" if rich else None,
            "screenshots": [{"url": f"https://example.com/{app_id}-1.png"}] if rich else [],
        },
        "featured": featured,
        "reviewStatus": "approved",
        "updatedAt": updated_at,
    }


def _ids(feed: dict, shelf: str) -> list[str]:
    return list(feed[shelf])


class TestHomeFeed(unittest.TestCase):
    def test_empty_catalog_produces_empty_feed(self) -> None:
        feed = build_home_feed([], NOW_MS)
        self.assertEqual(feed["algorithm"], ALGORITHM)
        for shelf in SHELF_FIELDS:
            self.assertEqual(feed[shelf], [])

    def test_shelves_use_distinct_apps_and_cover_all_categories(self) -> None:
        categories = MEDIA_CATEGORIES + TOOL_CATEGORIES
        catalog: list[dict] = []
        for ci, category in enumerate(categories):
            for k in range(6):
                catalog.append(
                    _app(
                        f"{category}-{k}",
                        category,
                        stars=5000 - ci * 300 - k * 100,
                        forks=(5000 - ci * 300 - k * 100) // 20,
                        tags=["android-tv"] if (ci + k) % 2 == 0 else [],
                        rich=(ci + k) % 4 != 0,
                        featured=ci == 0 and k == 0,
                    )
                )
        feed = build_home_feed(catalog, NOW_MS)

        self.assertEqual(_ids(feed, "hero"), ["media-center-0"])
        self.assertEqual(len(feed["editorial"]), EDITORIAL_LIMIT)
        self.assertEqual(len(feed["charts"]), CHARTS_LIMIT)
        self.assertTrue(feed["media"])
        self.assertTrue(feed["tools"])
        self.assertEqual({a["id"] for a in catalog}, set(feed["all"]))

        earlier = feed["hero"] + feed["editorial"] + feed["charts"] + feed["media"] + feed["tools"]
        self.assertEqual(len(earlier), len(set(earlier)))

        by_id = {a["id"]: a for a in catalog}
        editorial_categories = [by_id[app_id]["categories"][0]["id"] for app_id in feed["editorial"]]
        self.assertEqual(len(editorial_categories), len(set(editorial_categories)))

        chart_stars = [by_id[app_id]["popularity"]["stars"] for app_id in feed["charts"]]
        self.assertEqual(chart_stars, sorted(chart_stars, reverse=True))
        self.assertTrue(
            set(feed["charts"]).isdisjoint(set(feed["hero"]) | set(feed["editorial"]))
        )

        for app_id in feed["media"]:
            self.assertIn(by_id[app_id]["categories"][0]["id"], MEDIA_CATEGORIES)
        for app_id in feed["tools"]:
            self.assertIn(by_id[app_id]["categories"][0]["id"], TOOL_CATEGORIES)

    def test_tools_shelf_interleaves_categories(self) -> None:
        catalog: list[dict] = []
        n = 0
        for category in MEDIA_CATEGORIES:
            for k in range(4):
                catalog.append(
                    _app(f"{category}-{k}", category, 100_000 - n * 100, forks=1000 - n)
                )
                n += 1
        for ci, category in enumerate(TOOL_CATEGORIES):
            for k in range(4):
                catalog.append(
                    _app(f"{category}-{k}", category, 2000 - ci * 100 - k * 10, forks=50 - k)
                )
        feed = build_home_feed(catalog, NOW_MS)
        self.assertEqual(len(feed["tools"]), 16)
        for round_idx in range(4):
            chunk = feed["tools"][round_idx * 4 : round_idx * 4 + 4]
            categories = {app_id.rsplit("-", 1)[0] for app_id in chunk}
            self.assertEqual(len(categories), 4)

    def test_media_shelf_prefers_fresh_complete_tv_apps(self) -> None:
        catalog: list[dict] = []
        filler_categories = [
            "launcher",
            "browser",
            "file-manager",
            "system-tools",
            "games",
            "streaming",
            "media-center",
            "video-player",
        ]
        n = 0
        for category in filler_categories:
            for k in range(2):
                catalog.append(
                    _app(
                        f"{category}-{k}",
                        category,
                        stars=100_000 - n * 1000,
                        forks=1000 - n,
                        tags=["android-tv"],
                    )
                )
                n += 1
        catalog.append(
            _app(
                "stale-star-heavy",
                "iptv",
                stars=1000,
                forks=0,
                updated_at="2024-01-01T00:00:00Z",
                rich=False,
            )
        )
        catalog.append(
            _app(
                "fresh-complete",
                "iptv",
                stars=500,
                forks=0,
                updated_at="2026-12-28T00:00:00Z",
                tags=["android-tv"],
            )
        )
        feed = build_home_feed(catalog, NOW_MS)
        media = feed["media"]
        self.assertIn("fresh-complete", media)
        self.assertIn("stale-star-heavy", media)
        self.assertLess(media.index("fresh-complete"), media.index("stale-star-heavy"))

    def test_charts_rank_downloads_above_when_stars_equal(self) -> None:
        catalog = [_app("hero", "media-center", 100_000, featured=True)]
        for category in MEDIA_CATEGORIES:
            catalog.append(_app(f"filler-{category}", category, 90_000, forks=1000))
        catalog.append(
            _app(
                "dl-high",
                "launcher",
                100,
                downloads=500_000,
                forks=0,
                updated_at="2025-01-01T00:00:00Z",
            )
        )
        catalog.append(
            _app(
                "dl-low",
                "launcher",
                100,
                downloads=10,
                forks=0,
                updated_at="2025-01-01T00:00:00Z",
            )
        )
        feed = build_home_feed(catalog, NOW_MS)
        self.assertEqual(feed["charts"], ["dl-high", "dl-low"])

    def test_daily_rotation_is_stable_within_day(self) -> None:
        catalog = [_app(f"app-{i}", "system-tools", 500, forks=50) for i in range(1, 25)]
        morning = build_home_feed(catalog, NOW_MS - 6 * 60 * 60 * 1000)
        evening = build_home_feed(catalog, NOW_MS + 6 * 60 * 60 * 1000)
        next_day = build_home_feed(catalog, NOW_MS + DAY_MS)
        self.assertEqual(morning["all"], evening["all"])
        self.assertNotEqual(morning["all"], next_day["all"])
        self.assertEqual(build_home_feed(catalog, NOW_MS)["all"], build_home_feed(catalog, NOW_MS)["all"])

    def test_hero_falls_back_to_ranked_candidates_when_no_featured(self) -> None:
        catalog = [
            _app(f"app-{i}", TOOL_CATEGORIES[i % len(TOOL_CATEGORIES)], i * 100)
            for i in range(1, 11)
        ]
        feed = build_home_feed(catalog, NOW_MS)
        self.assertEqual(len(feed["hero"]), 3)
        self.assertTrue(
            set(feed["hero"]).isdisjoint(set(feed["editorial"]) | set(feed["charts"]))
        )

    def test_default_hero_config_contains_curated_apps(self) -> None:
        self.assertEqual(
            load_hero_app_selectors(),
            [
                "hgtv",
                "halo-tv",
                "aerial-tv",
                "mydv",
                "mydouyin",
                "childhood-arcade",
                "hongguotv",
                "hongguo-tv-releases",
                "smarttube",
            ],
        )

    def test_hero_selectors_resolve_id_package_name_and_skip_unknown_or_ambiguous(self) -> None:
        apps = [
            {"id": "halo-tv", "packageName": "app.halotv.launcher", "name": "HaloTV", "nameEn": "Halo TV"},
            {"id": "aerial-tv", "packageName": "app.orchard.tv", "name": "aerial tv", "nameEn": "Aerial TV"},
            {
                "id": "childhood-arcade",
                "packageName": "com.example.childhood",
                "name": "童年游戏厅",
                "nameEn": "Childhood Arcade",
            },
            {"id": "same-a", "packageName": "pkg.a", "name": "Same Name", "nameEn": "Same Name"},
            {"id": "same-b", "packageName": "pkg.b", "name": "Same Name", "nameEn": "Same Name"},
        ]
        resolved = resolve_hero_apps(
            apps,
            [
                "Halo TV",
                "app.orchard.tv",
                "童年游戏厅",
                "missing-app",
                "halo-tv",
                "Same Name",
                "aerial-tv",
            ],
        )
        self.assertEqual(
            [app["id"] for app in resolved],
            ["halo-tv", "aerial-tv", "childhood-arcade"],
        )

    def test_curated_hero_is_ranked_by_weighted_score_not_config_or_featured_order(self) -> None:
        high = _app(
            "curated-high",
            "media-center",
            90_000,
            downloads=900_000,
            forks=9_000,
            updated_at="2026-12-28T00:00:00Z",
            tags=["android-tv"],
        )
        low = _app(
            "curated-low",
            "video-player",
            500,
            downloads=1_000,
            forks=20,
            updated_at="2024-01-01T00:00:00Z",
            tags=[],
            rich=False,
        )
        legacy = _app(
            "legacy-featured",
            "streaming",
            100_000,
            downloads=1_000_000,
            forks=10_000,
            featured=True,
        )
        feed = build_home_feed(
            [low, high, legacy],
            NOW_MS,
            hero_selectors=["curated-low", "curated-high"],
        )
        self.assertEqual(feed["hero"], ["curated-high", "curated-low"])
        self.assertNotIn("legacy-featured", feed["hero"])
        # Hero must not rotate with the daily jitter used by other shelves.
        next_day = build_home_feed(
            [low, high, legacy],
            NOW_MS + DAY_MS,
            hero_selectors=["curated-low", "curated-high"],
        )
        self.assertEqual(next_day["hero"], feed["hero"])

    def test_curated_hero_falls_back_when_no_selector_resolves(self) -> None:
        featured = _app("legacy-featured", "streaming", 1000, featured=True)
        plain = _app("plain", "launcher", 2000)
        feed = build_home_feed([featured, plain], NOW_MS, hero_selectors=["missing-app"])
        self.assertEqual(feed["hero"], ["legacy-featured"])

    def test_apply_home_feed_syncs_featured_flags_to_curated_hero(self) -> None:
        high = _app("curated-high", "media-center", 90_000, downloads=900_000)
        low = _app("curated-low", "video-player", 500, downloads=1_000)
        legacy = _app("legacy-featured", "streaming", 100_000, featured=True)
        catalog = {"catalogVersion": 2, "apps": [high, low, legacy]}
        apply_home_feed(
            catalog,
            NOW_MS,
            hero_selectors=["curated-low", "curated-high"],
        )
        by_id = {app["id"]: app for app in catalog["apps"]}
        self.assertEqual(catalog["homeFeed"]["hero"], ["curated-high", "curated-low"])
        self.assertTrue(by_id["curated-high"]["featured"])
        self.assertTrue(by_id["curated-low"]["featured"])
        self.assertFalse(by_id["legacy-featured"]["featured"])

    def test_curated_hero_icons_fill_verified_local_assets(self) -> None:
        overrides = load_hero_icon_overrides()
        for app_id in ("mydv", "hongguo-tv-releases"):
            self.assertTrue(
                overrides.get(app_id, "").endswith(f"catalog-assets/icons/{app_id}.png"),
                overrides.get(app_id),
            )
        apps = [
            _app("mydv", "media-center", 500, rich=False),
            _app("ordinary", "media-center", 500, rich=False),
        ]
        applied = apply_hero_icon_overrides(apps, ["mydv"], overrides)
        self.assertEqual(applied, ["mydv"])
        self.assertEqual(apps[0]["media"]["icon"], overrides["mydv"])
        self.assertIsNone(apps[1]["media"]["icon"])

    def test_apply_home_feed_backfills_hero_icon_override(self) -> None:
        app = _app("mydv", "media-center", 500, rich=False)
        catalog = {"catalogVersion": 2, "apps": [app]}
        apply_home_feed(catalog, NOW_MS, hero_selectors=["mydv"])
        self.assertTrue(
            app["media"]["icon"].endswith("/catalog-assets/icons/mydv.png"),
            app["media"]["icon"],
        )

    def test_curated_hero_apps_are_exempt_from_legacy_download_pruning(self) -> None:
        apps = [
            {"id": "smarttube", "popularity": {"downloads": 50}},
            {"id": "ordinary-low", "popularity": {"downloads": 50}},
        ]
        self.assertEqual(curated_hero_ids(apps), ["smarttube"])
        cleaned, pruned = prune_legacy_baseline_apps({"apps": apps})
        self.assertEqual(pruned, 1)
        self.assertEqual([app["id"] for app in cleaned["apps"]], ["smarttube"])

    def test_missing_and_unknown_metadata_does_not_crash(self) -> None:
        catalog = [
            {
                "id": "bare",
                "categories": [],
                "popularity": {"stars": None, "downloads": None},
                "releases": [{"assets": [{"url": "https://example.com/bare.apk"}]}],
            },
            {"id": "bare", "releases": [{"assets": [{"url": "https://example.com/bare.apk"}]}]},
        ]
        feed = build_home_feed(catalog, NOW_MS)
        self.assertEqual(feed["all"], ["bare"])
        self.assertEqual(feed["hero"], ["bare"])
        for shelf in SHELF_FIELDS:
            self.assertTrue(set(feed[shelf]).issubset({"bare"}))

    def test_feed_validates_against_schema(self) -> None:
        catalog = {
            "schemaVersion": 1,
            "catalogVersion": 1,
            "generatedAt": "2026-12-29T12:00:00Z",
            "contentHash": "sha256:" + "0" * 64,
            "apps": [],
        }
        apply_home_feed(catalog, NOW_MS)
        catalog["contentHash"] = compute_content_hash(catalog)
        validator = CatalogValidator()
        validator.validate(catalog)

        broken = dict(catalog)
        broken["homeFeed"] = {"hero": []}
        self.assertTrue(validator.iter_errors(broken))

        unknown_field = dict(catalog)
        unknown_field["homeFeed"] = {**catalog["homeFeed"], "unexpected": []}
        self.assertTrue(validator.iter_errors(unknown_field))

    def test_catalog_generator_includes_home_feed(self) -> None:
        app = AppEntry(
            id="example-tv-app",
            package_name="com.example.tvapp",
            name="Example TV App",
            name_en="Example TV App",
            categories=[CategoryAssignment(id="video-player", confidence=0.9, is_primary=True)],
            popularity=PopularityInfo(stars=10, downloads=200),
            featured=True,
            releases=[
                ReleaseInfo(
                    version_name="1.0",
                    assets=[
                        ApkAsset(
                            url="https://example.com/example-tv-app.apk",
                            file_name="example-tv-app.apk",
                            source_type=AssetSourceType.GITHUB_RELEASE,
                        )
                    ],
                )
            ],
        )
        built = build_catalog([app], catalog_version=7)
        self.assertIsNotNone(built.home_feed)
        payload = built.model_dump(mode="json", by_alias=True)
        self.assertEqual(payload["homeFeed"]["hero"], ["example-tv-app"])
        self.assertEqual(payload["homeFeed"]["all"], ["example-tv-app"])
        CatalogValidator().validate(payload)
        # Round-trips through the Pydantic Catalog model.
        Catalog.model_validate(payload)

    def test_apps_without_downloadable_apk_are_filtered_out(self) -> None:
        valid = _app("valid", "streaming", 100, featured=True)
        no_assets = {"id": "no-assets", "categories": [], "releases": [{"versionName": "1.0"}]}
        no_releases = {"id": "no-releases", "categories": [], "releases": []}
        blank_url = {"id": "blank-url", "categories": [], "releases": [{"assets": [{"url": "   "}]}]}
        self.assertTrue(has_downloadable_apk(valid))
        for app in (no_assets, no_releases, blank_url):
            self.assertFalse(has_downloadable_apk(app))

        feed = build_home_feed([valid, no_assets, no_releases, blank_url], NOW_MS)
        self.assertEqual(feed["all"], ["valid"])
        self.assertEqual(feed["hero"], ["valid"])

        catalog = {
            "catalogVersion": 2,
            "generatedAt": "2026-12-29T12:00:00Z",
            "contentHash": "sha256:" + "0" * 64,
            "apps": [valid, no_assets, no_releases, blank_url],
        }
        apply_home_feed(catalog, NOW_MS)
        self.assertEqual([a["id"] for a in catalog["apps"]], ["valid"])
        self.assertEqual(catalog["homeFeed"]["all"], ["valid"])

        built = build_catalog([
            AppEntry(
                id="has-apk",
                package_name="com.example.hasapk",
                name="Has APK",
                releases=[
                    ReleaseInfo(
                        version_name="1.0",
                        assets=[
                            ApkAsset(
                                url="https://example.com/has-apk.apk",
                                file_name="has-apk.apk",
                                source_type=AssetSourceType.GITHUB_RELEASE,
                            )
                        ],
                    )
                ],
            ),
            AppEntry(id="no-apk", package_name="com.example.noapk", name="No APK"),
        ])
        self.assertEqual([a.id for a in built.apps], ["has-apk"])

    def test_legacy_abi_apps_stay_in_catalog_but_not_home_feed(self) -> None:
        modern = {
            "id": "modern",
            "categories": [{"id": "video-player", "isPrimary": True}],
            "releases": [
                {
                    "versionName": "1.0",
                    "assets": [
                        {
                            "url": "https://example.com/modern.apk",
                            "abis": ["arm64-v8a"],
                            "targetSdk": 34,
                            "sourceType": "github_release",
                        }
                    ],
                }
            ],
        }
        legacy_abi = {
            "id": "legacy-abi",
            "categories": [{"id": "video-player", "isPrimary": True}],
            "releases": [
                {
                    "versionName": "1.0",
                    "assets": [
                        {
                            "url": "https://example.com/legacy.apk",
                            "abis": ["armeabi-v7a"],
                            "targetSdk": 26,
                            "sourceType": "official_website",
                        }
                    ],
                }
            ],
        }
        legacy_sdk = {
            "id": "legacy-sdk",
            "categories": [{"id": "video-player", "isPrimary": True}],
            "releases": [
                {
                    "versionName": "1.0",
                    "assets": [
                        {
                            "url": "https://example.com/oldsdk.apk",
                            "abis": [],
                            "targetSdk": 19,
                            "sourceType": "official_website",
                        }
                    ],
                }
            ],
        }
        self.assertTrue(has_recommendable_apk(modern))
        self.assertFalse(has_recommendable_apk(legacy_abi))
        self.assertFalse(has_recommendable_apk(legacy_sdk))
        feed = build_home_feed([modern, legacy_abi, legacy_sdk], NOW_MS)
        self.assertEqual(feed["all"], ["modern"])
        self.assertEqual(feed["hero"], ["modern"])

        catalog = {
            "catalogVersion": 2,
            "generatedAt": "2026-12-29T12:00:00Z",
            "contentHash": "sha256:" + "0" * 64,
            "apps": [modern, legacy_abi, legacy_sdk],
        }
        apply_home_feed(catalog, NOW_MS)
        self.assertEqual([a["id"] for a in catalog["apps"]], ["modern", "legacy-abi", "legacy-sdk"])
        self.assertEqual(catalog["homeFeed"]["all"], ["modern"])

    def test_apply_home_feed_only_references_catalog_app_ids(self) -> None:
        catalog = {
            "catalogVersion": 2,
            "generatedAt": "2026-12-29T12:00:00Z",
            "contentHash": "sha256:" + "0" * 64,
            "apps": [
                _app("one", "streaming", 10, featured=True),
                _app("two", "launcher", 8),
            ],
        }
        apply_home_feed(catalog, NOW_MS)
        known = {"one", "two"}
        for shelf in SHELF_FIELDS:
            self.assertTrue(set(catalog["homeFeed"][shelf]).issubset(known))


if __name__ == "__main__":
    unittest.main()
