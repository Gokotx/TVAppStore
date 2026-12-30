from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import official_discovery as discovery  # noqa: E402
import official_site_apps  # noqa: E402


class FakeResponse:
    def __init__(self, status_code: int = 200, text: str = "", headers: dict[str, str] | None = None, url: str = "") -> None:
        self.status_code = status_code
        self.text = text
        self.headers = headers or {}
        self.url = url


class FakePageClient:
    def __init__(self, pages: dict[str, str], status: dict[str, int] | None = None) -> None:
        self.pages = pages
        self.status = status or {}
        self.requested: list[str] = []

    def get(self, url: str, headers: dict[str, str] | None = None, timeout: float | None = None) -> FakeResponse:
        self.requested.append(url)
        if url in self.pages:
            return FakeResponse(self.status.get(url, 200), self.pages[url], {"last-modified": "Mon, 01 Dec 2026 10:00:00 GMT"}, url)
        return FakeResponse(self.status.get(url, 404), "", {}, url)

    def head(self, url: str, timeout: float | None = None) -> FakeResponse:
        return FakeResponse(200, "", {}, url)


def make_meta(package: str = "com.example.tv", **overrides):
    base = {
        "packageName": package,
        "minSdk": 24,
        "targetSdk": 34,
        "abis": ["arm64-v8a"],
        "permissions": ["android.permission.INTERNET"],
        "features": [["android.software.leanback", True], ["android.hardware.touchscreen", False]],
        "categories": ["android.intent.category.LEANBACK_LAUNCHER"],
        "hasBanner": True,
        "applicationLabel": "Example TV",
        "versionName": "2.0.0",
        "versionCode": 20,
        "sizeBytes": 123456,
    }
    base.update(overrides)
    return base


COMPANY = {
    "id": "example",
    "name": "Example Corp",
    "officialDomains": ["example.com"],
    "allowedAssetDomains": ["example.com", "cdn.example.com"],
    "entryPages": ["https://example.com/"],
    "includeUrlPatterns": [r"\.apk(?:$|[?#])"],
    "excludeUrlPatterns": [r"phone"],
    "defaultCategories": ["video-player"],
    "tags": ["example", "android-tv"],
    "developer": "Example Corp",
}

SETTINGS = {
    "maxDepth": 1,
    "maxPagesPerCompany": 5,
    "maxApkUrlsPerCompany": 20,
    "followPathPatterns": [r"(?i)(download|android|tv|app)"],
}

ENTRY_HTML = """
<html><head><title>Example downloads</title></head><body>
  <a href="/download/android">Android TV download</a>
  <a href="/about">About</a>
</body></html>
"""

DOWNLOAD_HTML = """
<html><head>
  <title>Example TV - Download</title>
  <meta property="og:title" content="Example TV">
  <meta property="og:description" content="Example TV lets you watch videos on your television.">
  <meta property="og:image" content="https://example.com/banner.png">
  <link rel="icon" href="https://example.com/icon.png">
</head><body>
  <h1>Example TV</h1>
  <p>Example TV is the official television player with a remote-friendly interface and local media support.</p>
  <a href="/files/example-tv-arm64.apk">ARM64 APK</a>
  <a href="/files/example-tv-arm.apk">ARM APK</a>
  <a href="/files/example-tv-phone.apk">Phone APK</a>
  <a href="https://cdn.example.com/tv/example-tv-x86.apk">x86 APK</a>
  <a href="https://evil.example.net/tv/example-tv.apk">Mirror</a>
  <a href="/download/android/deep">Deeper page</a>
  <img src="https://example.com/shot1.png">
  <img src="https://example.com/shot2.png">
</body></html>
"""

DEEP_HTML = """<html><body><a href="/files/deep.apk">deep</a></body></html>"""


class TestDiscovery(unittest.TestCase):
    def _run(self, pages=None, metas=None, company=None, curated=None, settings=None):
        pages = pages or {
            "https://example.com/": ENTRY_HTML,
            "https://example.com/download/android": DOWNLOAD_HTML,
            "https://example.com/download/android/deep": DEEP_HTML,
        }
        metas = metas or {
            "https://example.com/files/example-tv-arm64.apk": make_meta(versionCode=21, abis=["arm64-v8a"]),
            "https://example.com/files/example-tv-arm.apk": make_meta(versionCode=21, abis=["armeabi-v7a"]),
            "https://cdn.example.com/tv/example-tv-x86.apk": make_meta(versionCode=21, abis=["x86"]),
            "https://example.com/files/example-tv-phone.apk": make_meta(versionCode=21, categories=[]),
        }
        client = FakePageClient(pages)
        patches = [
            mock.patch.object(official_site_apps, "read_remote_apk_metadata", side_effect=lambda url, c, include_manifest=False, **kwargs: metas.get(url)),
        ]
        for p in patches:
            p.start()
        try:
            result = discovery.discover_company(
                client,
                company or COMPANY,
                settings=settings or SETTINGS,
                curated_by_pkg=curated or {},
                known_categories={"video-player", "streaming", "other"},
                keyword_map={"video-player": ["player", "video"], "streaming": ["stream"]},
                state=None,
                log=lambda _msg: None,
            )
            return result, client
        finally:
            for p in patches:
                p.stop()

    def test_bounded_crawl_extracts_ready_candidate_and_media(self) -> None:
        result, client = self._run()
        self.assertIn("https://example.com/", client.requested)
        self.assertIn("https://example.com/download/android", client.requested)
        self.assertNotIn("https://example.com/download/android/deep", client.requested)
        self.assertNotIn("https://example.com/about", client.requested)
        self.assertEqual(len(result["candidates"]), 1)
        cand = result["candidates"][0]
        self.assertEqual(cand["status"], "ready")
        self.assertEqual(cand["packageName"], "com.example.tv")
        self.assertEqual(cand["assetCount"], 3)
        site = cand["siteConfig"]
        self.assertEqual(site["name"], "Example TV")
        self.assertEqual(site["summary"], "Example TV lets you watch videos on your television.")
        self.assertTrue(site["description"].startswith("Example TV is the official television player"))
        self.assertEqual(site["categories"], ["video-player"])
        self.assertEqual(site["developer"], "Example Corp")
        self.assertEqual(site["media"]["icon"], "https://example.com/icon.png")
        self.assertEqual(site["media"]["banner"], "https://example.com/banner.png")
        self.assertEqual(site["media"]["screenshots"], ["https://example.com/shot1.png", "https://example.com/shot2.png"])
        self.assertEqual(site["allowedAssetDomains"], ["example.com", "cdn.example.com"])
        self.assertTrue(site["autoDiscovered"])
        # disallowed asset domain and phone APK are rejected, not silently accepted.
        self.assertTrue(any("asset domain not allowed" in r for r in result["rejections"]))
        self.assertFalse(any("example-tv-phone.apk" in url for url in cand["apkUrls"]))

    def test_apk_without_leanback_is_rejected(self) -> None:
        pages = {"https://example.com/": "<html><body><a href='/files/example-tv-phone.apk'>apk</a></body></html>"}
        result, _ = self._run(pages=pages, company=dict(COMPANY, excludeUrlPatterns=[]))
        self.assertEqual(result["candidates"], [])
        self.assertTrue(any("missing LEANBACK_LAUNCHER" in r for r in result["rejections"]))

    def test_script_bundle_apk_urls_are_scanned_with_allowlist(self) -> None:
        pages = {
            "https://example.com/": (
                '<html><head><script src="/assets/app.js"></script>'
                '<script src="https://evil.example.net/x.js"></script></head><body></body></html>'
            ),
            "https://example.com/assets/app.js": (
                'const a = "https://example.com/files/tv-from-js.apk";'
                'const b = "https://evil.example.net/tv.apk";'
                'const bad = "http://[broken/tv.apk";'
            ),
        }
        metas = {
            "https://example.com/files/tv-from-js.apk": make_meta(),
        }
        result, client = self._run(pages=pages, metas=metas)
        self.assertIn("https://example.com/assets/app.js", client.requested)
        self.assertNotIn("https://evil.example.net/x.js", client.requested)
        self.assertEqual(result["scriptsScanned"], 1)
        self.assertEqual(len(result["candidates"]), 1)
        self.assertEqual(
            result["candidates"][0]["apkUrls"],
            ["https://example.com/files/tv-from-js.apk"],
        )

    def test_television_feature_without_leanback_launcher_is_accepted(self) -> None:
        company = dict(COMPANY)
        company["excludeUrlPatterns"] = []
        pages = {
            "https://example.com/": (
                '<html><body><a href="https://example.com/files/tv.apk">TV</a></body></html>'
            ),
        }
        metas = {
            "https://example.com/files/tv.apk": make_meta(
                categories=[],
                features=[["android.hardware.type.television", True]],
                hasBanner=False,
            ),
        }
        result, _client = self._run(pages=pages, metas=metas, company=company)
        self.assertEqual(len(result["candidates"]), 1)
        self.assertEqual(result["candidates"][0]["packageName"], "com.example.tv")

    def test_non_apk_download_endpoint_from_script_is_followed(self) -> None:
        company = dict(COMPANY)
        company["excludeUrlPatterns"] = []
        company["downloadUrlPatterns"] = [r"example\.com/api/tv-download\?key=1"]
        company["includeUrlPatterns"] = [r"\.apk(?:$|[?#])", r"example\.com/api/tv-download\?key=1"]
        pages = {
            "https://example.com/": '<html><script src="/app.js"></script></html>',
            "https://example.com/app.js": 'const u = "https://example.com/api/tv-download?key=1";',
        }
        endpoint = "https://example.com/api/tv-download?key=1"
        metas = {endpoint: make_meta()}
        result, _client = self._run(pages=pages, metas=metas, company=company)
        self.assertEqual(len(result["candidates"]), 1)
        self.assertEqual(result["candidates"][0]["apkUrls"], [endpoint])

    def test_query_download_trigger_is_not_followed(self) -> None:
        pages = {
            "https://example.com/": (
                "<html><body><a href='/download?platform=windows&four=true'>Windows</a>"
                "<a href='/download/android'>Android TV</a></body></html>"
            ),
            "https://example.com/download/android": DOWNLOAD_HTML,
        }
        client = FakePageClient(pages)
        with mock.patch.object(official_site_apps, "read_remote_apk_metadata", side_effect=lambda *a, **k: make_meta()):
            discovery.discover_company(
                client,
                COMPANY,
                settings=SETTINGS,
                curated_by_pkg={},
                known_categories={"video-player"},
                keyword_map={"video-player": ["video"]},
                state=None,
                log=lambda _msg: None,
            )
        self.assertIn("https://example.com/download/android", client.requested)
        self.assertFalse(any("platform=windows" in url for url in client.requested))

    def test_category_keywords_are_loaded_from_yaml_dict(self) -> None:
        keywords = discovery._load_category_keywords()
        self.assertIn("video-player", keywords)
        self.assertIn("video", keywords["video-player"])
        self.assertIn("streaming", discovery._known_categories())

    def test_weak_page_metadata_needs_review_without_site_config(self) -> None:
        pages = {
            "https://example.com/": "<html><body><a href='/files/example-tv-arm64.apk'>apk</a></body></html>",
        }
        result, _ = self._run(pages=pages)
        cand = result["candidates"][0]
        self.assertEqual(cand["status"], "needs_review")
        self.assertIn("weak_summary", cand["reasons"])
        self.assertIsNone(cand["siteConfig"])

    def test_curated_override_wins_even_with_weak_page_metadata(self) -> None:
        curated_site = {
            "id": "curated-example",
            "packageName": "com.example.tv",
            "name": "Curated TV",
            "summary": "Curated summary",
            "description": "Curated description",
            "categories": ["video-player"],
            "tags": ["curated"],
            "pageUrl": "https://example.com/download/android",
            "apkInclude": [r"example\.com/files/example-tv-.*\.apk"],
            "allowedAssetDomains": ["example.com", "cdn.example.com"],
            "media": {},
        }
        pages = {"https://example.com/": "<html><body><a href='/files/example-tv-arm64.apk'>apk</a></body></html>"}
        result, _ = self._run(pages=pages, curated={"com.example.tv": curated_site})
        cand = result["candidates"][0]
        self.assertTrue(cand["curated"])
        self.assertEqual(cand["status"], "ready")
        self.assertEqual(cand["id"], "curated-example")
        self.assertEqual(cand["siteConfig"]["name"], "Curated TV")

    def test_max_pages_and_disallowed_entry_page(self) -> None:
        company = dict(COMPANY, entryPages=["https://example.com/", "https://not-official.net/"])
        result, _ = self._run(company=company)
        self.assertTrue(any("entry page not on official domain" in e for e in result["errors"]))
        self.assertEqual(result["pagesCrawled"], 2)

    def test_load_companies_and_candidates_and_report(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            config = Path(tmp) / "companies.yaml"
            config.write_text(
                "settings:\n  maxDepth: 1\ncompanies:\n  - id: a\n    name: A\n    entryPages: [https://a.example/]\n  - id: off\n    enabled: false\n",
                encoding="utf-8",
            )
            settings, companies = discovery.load_companies(config)
            self.assertEqual(settings["maxDepth"], 1)
            self.assertEqual([c["id"] for c in companies], ["a"])
            candidates = Path(tmp) / "candidates.json"
            candidates.write_text(
                '{"candidates": [{"status": "ready", "siteConfig": {"id": "app"}}, {"status": "needs_review"}]}',
                encoding="utf-8",
            )
            self.assertEqual(discovery.load_candidate_sites(candidates), [{"id": "app"}])
            report = official_site_apps.build_official_report_markdown({
                "generatedAt": "2026-12-30T00:00:00Z",
                "summary": {"attempted": 1, "added": 1, "replaced": 0, "unchanged": 0, "skipped": 0, "errors": 0},
                "items": [{"id": "a", "packageName": "com.a", "status": "added", "versionName": "1", "assets": 1}],
            })
            self.assertIn("Official website apps report", report)
            self.assertIn("| a | com.a | added |", report)


if __name__ == "__main__":
    unittest.main()
