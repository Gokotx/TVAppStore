from __future__ import annotations

import copy
import sys
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import official_site_apps  # noqa: E402
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402


class FakeResponse:
    def __init__(self, status_code: int = 200, text: str = "", headers: dict[str, str] | None = None, url: str = "") -> None:
        self.status_code = status_code
        self.text = text
        self.headers = headers or {}
        self.url = url


class FakeClient:
    def __init__(self, page_url: str, page_html: str, last_modified: str = "Mon, 01 Dec 2026 10:00:00 GMT") -> None:
        self.page_url = page_url
        self.page_html = page_html
        self.last_modified = last_modified
        self.requested: list[str] = []

    def get(self, url: str, headers: dict[str, str] | None = None, timeout: float | None = None) -> FakeResponse:
        self.requested.append(url)
        if url == self.page_url:
            return FakeResponse(200, self.page_html, {"last-modified": self.last_modified}, url)
        return FakeResponse(404, "", {}, url)

    def head(self, url: str, timeout: float | None = None) -> FakeResponse:
        return FakeResponse(200, "", {"last-modified": self.last_modified}, url)


PAGE_URL = "https://example.com/tv"
PAGE_HTML = """
<html><body>
  <a href="https://example.com/tv/app-arm.apk">ARM</a>
  <a href="/tv/app-arm64.apk">ARM64</a>
  <a href="https://example.com/tv/app-phone.apk">Phone</a>
</body></html>
"""


def make_meta(url: str = "", **overrides):
    base = {
        "packageName": "com.example.tv",
        "minSdk": 24,
        "targetSdk": 34,
        "abis": ["arm64-v8a"],
        "permissions": ["android.permission.INTERNET"],
        "features": [["android.software.leanback", True], ["android.hardware.touchscreen", False]],
        "categories": ["android.intent.category.LEANBACK_LAUNCHER"],
        "hasBanner": True,
        "versionName": "2.0.0",
        "versionCode": 20,
        "sizeBytes": 123456,
    }
    base.update(overrides)
    return base


def make_site(**overrides):
    site = {
        "id": "example-tv",
        "packageName": "com.example.tv",
        "name": "Example TV",
        "summary": "Example summary",
        "description": "Example description",
        "developer": "Example",
        "website": PAGE_URL,
        "categories": ["video-player"],
        "tags": ["android-tv", "example"],
        "pinyin": "example tv",
        "pinyinInitials": "etv",
        "pageUrl": PAGE_URL,
        "apkInclude": [r"example\.com/tv/app-.*\.apk"],
        "apkExclude": [r"phone"],
        "media": {
            "icon": "https://example.com/icon.png",
            "banner": "https://example.com/banner.png",
            "hero": "https://example.com/banner.png",
            "screenshots": ["https://example.com/shot1.png", "https://example.com/shot2.png"],
        },
    }
    site.update(overrides)
    return site


def fake_image_size(client, url: str):
    if "icon" in url:
        return (512, 512)
    if "banner" in url:
        return (1200, 630)
    if "shot" in url:
        return (1920, 1080)
    return None


class TestOfficialSiteHelpers(unittest.TestCase):
    def test_extract_script_urls_resolves_relative(self) -> None:
        urls = official_site_apps.extract_script_urls(
            '<script src="/assets/app.js"></script><script src="https://cdn.example.com/b.js"></script>',
            "https://example.com/download/",
        )
        self.assertEqual(urls, ["https://example.com/assets/app.js", "https://cdn.example.com/b.js"])

    def test_extract_apk_urls_resolves_relative_and_filters(self) -> None:
        html = PAGE_HTML + '<a href="//cdn.example.com/tv/app-x86.apk?x=1&amp;y=2">x86</a>'
        urls = official_site_apps.extract_apk_urls(
            html,
            PAGE_URL,
            [r"example\.com/tv/app-.*\.apk"],
            [r"phone"],
        )
        self.assertEqual(urls, [
            "https://example.com/tv/app-arm.apk",
            "https://example.com/tv/app-arm64.apk",
            "https://cdn.example.com/tv/app-x86.apk?x=1&y=2",
        ])

    def test_select_version_group_picks_newest(self) -> None:
        urls = [
            "https://dl.example.com/android/v1.9.0-androidTV/a-armeabi-v7a.apk",
            "https://dl.example.com/android/v1.9.0-androidTV/a-arm64-v8a.apk",
            "https://dl.example.com/android/v1.10.4-androidTV/a-armeabi-v7a.apk",
            "https://dl.example.com/android/v1.10.4-androidTV/a-arm64-v8a.apk",
        ]
        chosen = official_site_apps.select_version_group(urls, r"dl\.example\.com/android/(v[0-9.]+-androidTV)/")
        self.assertEqual(len(chosen), 2)
        self.assertTrue(all("v1.10.4-androidTV" in url for url in chosen))

    def test_compatibility_from_apk_evidence(self) -> None:
        tv = official_site_apps.tv_manifest_evidence({
            "categories": ["android.intent.category.LEANBACK_LAUNCHER"],
            "features": [["android.software.leanback", True], ["android.hardware.touchscreen", False], ["android.hardware.type.television", True]],
            "hasBanner": True,
        })
        compat = official_site_apps.build_compatibility(tv, "https://example.com/app.apk", "2026-12-30T00:00:00Z")
        self.assertEqual(compat["level"], "T1")
        self.assertEqual(compat["score"], 96)
        codes = {item["code"] for item in compat["evidence"]}
        self.assertTrue({"LEANBACK_LAUNCHER", "FEATURE_LEANBACK", "TOUCHSCREEN_NOT_REQUIRED", "HAS_TV_BANNER", "FEATURE_TELEVISION"} <= codes)
        self.assertTrue(all(item["method"] == "apk_analysis" for item in compat["evidence"]))
        self.assertEqual(compat["unknownEvidence"][0]["code"], "RUNTIME_UNVERIFIED")


class TestBuildOfficialEntry(unittest.TestCase):
    def _build(self, metas: dict[str, dict], site: dict | None = None):
        client = FakeClient(PAGE_URL, PAGE_HTML)
        with mock.patch.object(official_site_apps, "check_image", side_effect=fake_image_size), \
                mock.patch.object(official_site_apps, "read_remote_apk_metadata", side_effect=lambda url, c, include_manifest=False, **kwargs: metas.get(url)):
            return official_site_apps.build_app_entry(
                site or make_site(),
                client,
                "2026-12-30T00:00:00Z",
                known_categories={"video-player"},
            )

    def test_build_entry_keeps_all_abi_variants_and_real_metadata(self) -> None:
        metas = {
            "https://example.com/tv/app-arm.apk": make_meta(versionCode=20, abis=["armeabi-v7a"], permissions=["android.permission.INTERNET", "android.permission.WAKE_LOCK"]),
            "https://example.com/tv/app-arm64.apk": make_meta(versionCode=21, abis=["arm64-v8a"], permissions=["android.permission.INTERNET", "android.permission.RECORD_AUDIO"]),
        }
        entry = self._build(metas)
        self.assertEqual(entry["id"], "example-tv")
        self.assertEqual(entry["sources"][0]["type"], "official_website")
        self.assertEqual(entry["sources"][0]["trustLevel"], "official")
        self.assertEqual(entry["permissions"], [
            "android.permission.INTERNET",
            "android.permission.WAKE_LOCK",
            "android.permission.RECORD_AUDIO",
        ])
        release = entry["releases"][0]
        self.assertEqual(release["versionName"], "2.0.0")
        # Per-ABI versionCodes differ, so the shared release versionCode stays unknown.
        self.assertIsNone(release["versionCode"])
        self.assertEqual([a["abis"] for a in release["assets"]], [["armeabi-v7a"], ["arm64-v8a"]])
        for asset in release["assets"]:
            self.assertEqual(asset["sourceType"], "official_website")
            self.assertEqual(asset["sizeBytes"], 123456)
            self.assertIsNone(asset["downloadCount"])
            self.assertIsNone(asset["sha256"])
            self.assertEqual(asset["minSdk"], 24)
            self.assertEqual(asset["targetSdk"], 34)
        self.assertEqual(entry["updatedAt"], "2026-12-01T10:00:00Z")
        self.assertEqual(release["publishedAt"], "2026-12-01T10:00:00Z")
        self.assertEqual(entry["popularity"]["downloads"], None)
        self.assertEqual(entry["compatibility"]["level"], "T1")
        self.assertEqual(entry["media"]["icon"], "https://example.com/icon.png")
        self.assertEqual(entry["media"]["banner"], "https://example.com/banner.png")
        self.assertEqual(len(entry["media"]["screenshots"]), 2)
        self.assertEqual(entry["media"]["screenshots"][0]["width"], 1920)

        catalog = {
            "schemaVersion": 1,
            "catalogVersion": 1,
            "generatedAt": "2026-12-30T00:00:00Z",
            "contentHash": "sha256:" + "0" * 64,
            "categories": [{"id": "video-player", "name": "视频播放", "nameEn": "Video Player", "order": 10}],
            "apps": [entry],
        }
        catalog["contentHash"] = compute_content_hash(catalog)
        CatalogValidator().validate(catalog)

    def test_rejects_wrong_package_and_missing_tv_launcher(self) -> None:
        metas = {
            "https://example.com/tv/app-arm.apk": make_meta(packageName="com.wrong.pkg"),
            "https://example.com/tv/app-arm64.apk": make_meta(categories=[]),
        }
        with self.assertRaises(official_site_apps.OfficialSiteError):
            self._build(metas)

    def test_merge_adds_replaces_same_source_and_skips_other_source(self) -> None:
        metas = {
            "https://example.com/tv/app-arm.apk": make_meta(versionCode=20, abis=["armeabi-v7a"]),
            "https://example.com/tv/app-arm64.apk": make_meta(versionCode=21, abis=["arm64-v8a"]),
        }
        entry = self._build(metas)
        replace_entry = copy.deepcopy(entry)
        replace_entry["id"] = "existing-same"
        replace_entry["packageName"] = "com.existing.same"
        conflict_entry = copy.deepcopy(entry)
        conflict_entry["id"] = "existing-other"
        conflict_entry["packageName"] = "com.existing.other"

        catalog = {
            "apps": [
                {
                    "id": "existing-same",
                    "packageName": "com.existing.same",
                    "sources": [{"type": "official_website", "url": PAGE_URL + "/", "sourceId": "example.com"}],
                    "stale": True,
                },
                {
                    "id": "existing-other",
                    "packageName": "com.existing.other",
                    "sources": [{"type": "github", "url": "https://github.com/a/b", "sourceId": "a/b"}],
                },
                {"id": "keep-me", "packageName": "com.keep.me", "sources": []},
            ]
        }
        stats = official_site_apps.merge_official_entries(catalog, [entry, replace_entry, conflict_entry])
        self.assertEqual(stats["added"], ["example-tv"])
        self.assertEqual(stats["replaced"], ["existing-same"])
        self.assertEqual(len(stats["skipped"]), 1)
        self.assertIn("existing-other", stats["skipped"][0])
        by_pkg = {a["packageName"]: a for a in catalog["apps"]}
        self.assertEqual(by_pkg["com.existing.same"]["id"], "existing-same")
        self.assertNotIn("stale", by_pkg["com.existing.same"])
        self.assertEqual(by_pkg["com.existing.other"]["id"], "existing-other")
        self.assertEqual(len(catalog["apps"]), 4)


    def test_merge_unchanged_ignores_fetch_timestamps(self) -> None:
        metas = {
            "https://example.com/tv/app-arm.apk": make_meta(versionCode=20, abis=["armeabi-v7a"]),
            "https://example.com/tv/app-arm64.apk": make_meta(versionCode=21, abis=["arm64-v8a"]),
        }
        entry = self._build(metas)
        catalog = {"apps": [copy.deepcopy(entry)]}
        later = copy.deepcopy(entry)
        later["sources"][0]["lastFetchedAt"] = "2030-01-01T00:00:00Z"
        later["compatibility"]["evidence"][0]["detectedAt"] = "2030-01-01T00:00:00Z"
        stats = official_site_apps.merge_official_entries(catalog, [later])
        self.assertEqual(stats["unchanged"], ["example-tv"])
        self.assertEqual(stats["replaced"], [])
        self.assertEqual(catalog["apps"][0]["sources"][0]["lastFetchedAt"], "2026-12-30T00:00:00Z")

    def test_disallowed_apk_domain_is_rejected(self) -> None:
        html = '<html><body><a href="https://evil.example.net/tv/app-arm.apk">x</a></body></html>'
        client = FakeClient(PAGE_URL, html)
        site = make_site(allowedAssetDomains=["example.com"], fallbackApkUrls=[])
        with mock.patch.object(official_site_apps, "check_image", side_effect=fake_image_size), \
                mock.patch.object(official_site_apps, "read_remote_apk_metadata", side_effect=lambda url, c, include_manifest=False, **kwargs: make_meta()):
            with self.assertRaises(official_site_apps.OfficialSiteError):
                official_site_apps.build_app_entry(site, client, "2026-12-30T00:00:00Z", known_categories={"video-player"})

    def test_disallowed_media_domain_is_dropped(self) -> None:
        client = FakeClient(PAGE_URL, PAGE_HTML)
        with mock.patch.object(official_site_apps, "check_image", side_effect=fake_image_size):
            media = official_site_apps.build_media(
                {"icon": "https://evil.example.net/icon.png", "banner": "https://evil.example.net/banner.png", "screenshots": ["https://example.com/shot1.png"]},
                client,
                allowed_domains=["example.com"],
            )
        self.assertIsNone(media["icon"])
        self.assertEqual(media["banner"], "https://example.com/shot1.png")
        self.assertEqual(media["hero"], "https://example.com/shot1.png")
        self.assertEqual(len(media["screenshots"]), 1)


class TestOfficialStateCache(unittest.TestCase):
    def test_apk_metadata_cache_reuses_matching_validator_and_reprobes_on_change(self) -> None:
        class HeadClient:
            def __init__(self) -> None:
                self.etag = "v1"

            def head(self, url: str, timeout: float | None = None) -> FakeResponse:
                return FakeResponse(200, "", {"etag": self.etag, "content-length": "123"}, url)

        state = official_site_apps.StateStore()
        client = HeadClient()
        calls: list[str] = []

        def fake_read(url: str, c, include_manifest: bool = False, **kwargs):
            calls.append(url)
            return make_meta()

        with mock.patch.object(official_site_apps, "read_remote_apk_metadata", side_effect=fake_read):
            first = official_site_apps.read_apk_metadata_cached(client, "https://example.com/app.apk", state)
            second = official_site_apps.read_apk_metadata_cached(client, "https://example.com/app.apk", state)
            self.assertEqual(len(calls), 1)
            client.etag = "v2"
            third = official_site_apps.read_apk_metadata_cached(client, "https://example.com/app.apk", state)
            self.assertEqual(len(calls), 2)
        self.assertEqual(first["packageName"], "com.example.tv")
        self.assertEqual(second["versionName"], "2.0.0")
        self.assertEqual(third["versionCode"], 20)

    def test_fetch_page_record_reuses_cached_record_on_304(self) -> None:
        class ConditionalClient:
            def __init__(self) -> None:
                self.calls = 0

            def get(self, url: str, headers: dict[str, str] | None = None, timeout: float | None = None) -> FakeResponse:
                self.calls += 1
                if headers and headers.get("If-None-Match") == "etag1":
                    return FakeResponse(304, "", {"etag": "etag1"}, url)
                return FakeResponse(200, PAGE_HTML, {"etag": "etag1", "last-modified": "Mon, 01 Dec 2026 10:00:00 GMT"}, url)

        state = official_site_apps.StateStore()
        client = ConditionalClient()
        first = official_site_apps.fetch_page_record(client, PAGE_URL, state=state)
        second = official_site_apps.fetch_page_record(client, PAGE_URL, state=state)
        self.assertFalse(first["cached"])
        self.assertTrue(second["cached"])
        self.assertEqual(first["apkUrls"], second["apkUrls"])
        self.assertEqual(second["httpLastModified"], "2026-12-01T10:00:00Z")
        self.assertEqual(client.calls, 2)


if __name__ == "__main__":
    unittest.main()
