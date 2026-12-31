from __future__ import annotations

import io
import json
import struct
import sys
import threading
import unittest
import zipfile
from unittest import mock
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from apk_remote import read_remote_apk_metadata  # noqa: E402
from expand_github_catalog import fetch_github_releases  # noqa: E402
from refresh_catalog import (  # noqa: E402
    apply_variant_metadata,
    assets_needing_variant_metadata,
    build_release_assets,
    filter_assets_by_package,
    github_repo_from_app,
    gitlab_latest_commit_timestamp,
    gitlab_project_from_app,
    match_live_release,
    normalize_timestamp,
    release_version_name,
    task_refresh_app,
)
from version_utils import (
    clean_version_name,
    latest_release_version_name,
    normalize_catalog_versions,
    normalize_version_name,
    packages_match,
    release_version_name as shared_release_version_name,
)

NO_ENTRY = 0xFFFFFFFF
TYPE_STRING = 0x03
TYPE_INT_DEC = 0x10


def _string_pool(strings: list[str]) -> bytes:
    data = b""
    offsets = []
    for s in strings:
        raw = s.encode("utf-8")
        offsets.append(len(data))
        data += bytes([len(raw), len(raw)]) + raw + b"\x00"
    header_size = 28
    strings_start = header_size + 4 * len(strings)
    size = strings_start + len(data)
    head = struct.pack("<HHIIIIII", 0x0001, header_size, size, len(strings), 0, 0x100, strings_start, 0)
    return head + struct.pack(f"<{len(strings)}I", *offsets) + data


def _start(index: dict[str, int], tag: str, attrs: list[tuple[str, int, int]]) -> bytes:
    body = struct.pack("<IIHHHHHH", NO_ENTRY, index[tag], 20, 20, len(attrs), 0, 0, 0)
    for name, data_type, data in attrs:
        raw = data if data_type == TYPE_STRING else NO_ENTRY
        body += struct.pack("<IIIHBBI", NO_ENTRY, index[name], raw, 8, 0, data_type, data)
    return struct.pack("<HHIII", 0x0102, 16, 16 + len(body), 1, NO_ENTRY) + body


def _end(index: dict[str, int], tag: str) -> bytes:
    return struct.pack("<HHIIIII", 0x0103, 16, 24, 1, NO_ENTRY, NO_ENTRY, index[tag])


def build_axml_with_sdk(min_sdk: int, target_sdk: int, package: str = "com.example.tv") -> bytes:
    strings = ["manifest", "package", package, "uses-sdk", "minSdkVersion", "targetSdkVersion"]
    index = {s: i for i, s in enumerate(strings)}
    chunks = _string_pool(strings)
    chunks += _start(index, "manifest", [("package", TYPE_STRING, index[package])])
    chunks += _start(
        index,
        "uses-sdk",
        [
            ("minSdkVersion", TYPE_INT_DEC, min_sdk),
            ("targetSdkVersion", TYPE_INT_DEC, target_sdk),
        ],
    )
    chunks += _end(index, "uses-sdk")
    chunks += _end(index, "manifest")
    return struct.pack("<HHI", 0x0003, 8, 8 + len(chunks)) + chunks


def build_apk(min_sdk: int = 24, target_sdk: int = 34, abis: tuple[str, ...] = ("arm64-v8a",)) -> bytes:
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("AndroidManifest.xml", build_axml_with_sdk(min_sdk, target_sdk))
        zf.writestr("classes.dex", b"dex\n")
        for abi in abis:
            zf.writestr(f"lib/{abi}/libnative.so", b"\x7fELF" + b"\x00" * 64)
    return buf.getvalue()


class _RangeHandler(BaseHTTPRequestHandler):
    payload = b""
    range_requests = 0

    def do_HEAD(self) -> None:  # noqa: N802
        self.send_response(200)
        self.send_header("Content-Length", str(len(self.payload)))
        self.end_headers()

    def do_GET(self) -> None:  # noqa: N802
        header = self.headers.get("Range")
        if header and header.startswith("bytes="):
            start_s, end_s = header[len("bytes="):].split("-", 1)
            start = int(start_s)
            end = min(int(end_s), len(self.payload) - 1)
            chunk = self.payload[start : end + 1]
            type(self).range_requests += 1
            self.send_response(206)
            self.send_header("Content-Range", f"bytes {start}-{end}/{len(self.payload)}")
            self.send_header("Content-Length", str(len(chunk)))
            self.end_headers()
            self.wfile.write(chunk)
        else:
            self.send_response(200)
            self.send_header("Content-Length", str(len(self.payload)))
            self.end_headers()
            self.wfile.write(self.payload)

    def log_message(self, *args: object) -> None:
        pass


class TestRemoteApkMetadata(unittest.TestCase):
    def test_redirect_target_must_stay_on_allowed_domain(self) -> None:
        from apk_remote import _domain_allowed  # noqa: PLC0415

        self.assertTrue(_domain_allowed("https://dl.strem.io/a.apk", ["strem.io"]))
        self.assertTrue(_domain_allowed("https://raw.githubusercontent.com/a.apk", ["github.com", "raw.githubusercontent.com"]))
        self.assertFalse(_domain_allowed("https://mirror.university.edu/a.apk", ["kodi.tv", "mirrors.kodi.tv"]))
        self.assertTrue(_domain_allowed("https://mirror.university.edu/a.apk", None))

    def test_reads_sdk_and_abis_with_range_requests_only(self) -> None:
        _RangeHandler.payload = build_apk(min_sdk=24, target_sdk=34, abis=("arm64-v8a", "armeabi-v7a"))
        _RangeHandler.range_requests = 0
        server = ThreadingHTTPServer(("127.0.0.1", 0), _RangeHandler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            url = f"http://127.0.0.1:{server.server_address[1]}/app.apk"
            with httpx.Client(trust_env=False, timeout=10.0) as client:
                meta = read_remote_apk_metadata(url, client)
            self.assertEqual(meta, {"minSdk": 24, "targetSdk": 34, "abis": ["arm64-v8a", "armeabi-v7a"]})
            self.assertGreaterEqual(_RangeHandler.range_requests, 2)
        finally:
            server.shutdown()
            server.server_close()

    def test_unknown_abis_are_empty_and_not_guessed(self) -> None:
        _RangeHandler.payload = build_apk(min_sdk=21, target_sdk=28, abis=())
        server = ThreadingHTTPServer(("127.0.0.1", 0), _RangeHandler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            url = f"http://127.0.0.1:{server.server_address[1]}/app.apk"
            with httpx.Client(trust_env=False, timeout=10.0) as client:
                meta = read_remote_apk_metadata(url, client)
            self.assertEqual(meta, {"minSdk": 21, "targetSdk": 28, "abis": []})
        finally:
            server.shutdown()
            server.server_close()

    def test_include_manifest_returns_declarations_via_range_requests(self) -> None:
        _RangeHandler.payload = build_apk(min_sdk=26, target_sdk=35, abis=("arm64-v8a",))
        _RangeHandler.range_requests = 0
        server = ThreadingHTTPServer(("127.0.0.1", 0), _RangeHandler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            url = f"http://127.0.0.1:{server.server_address[1]}/app.apk"
            with httpx.Client(trust_env=False, timeout=10.0) as client:
                meta = read_remote_apk_metadata(url, client, include_manifest=True)
            self.assertEqual(meta["packageName"], "com.example.tv")
            self.assertEqual(meta["minSdk"], 26)
            self.assertEqual(meta["targetSdk"], 35)
            self.assertEqual(meta["abis"], ["arm64-v8a"])
            self.assertEqual(meta["permissions"], [])
            self.assertEqual(meta["features"], [])
            self.assertEqual(meta["categories"], [])
            self.assertFalse(meta["hasBanner"])
            self.assertGreaterEqual(_RangeHandler.range_requests, 2)
        finally:
            server.shutdown()
            server.server_close()


def _app(**overrides: object) -> dict:
    app = {
        "id": "demo",
        "repository": "https://github.com/example/demo",
        "updatedAt": None,
        "sources": [{"type": "github", "sourceId": "example/demo", "repoFullName": "example/demo", "url": "https://github.com/example/demo"}],
        "releases": [],
    }
    app.update(overrides)
    return app


class TestRefreshCatalogHelpers(unittest.TestCase):
    def test_fetch_github_releases_sorts_newest_first_and_limits_to_ten(self) -> None:
        seen_params: list[dict[str, str]] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen_params.append(dict(request.url.params))
            items = []
            for day in range(1, 13):
                items.append({
                    "tag_name": f"v{day}",
                    "html_url": f"https://github.com/example/demo/releases/tag/v{day}",
                    "published_at": f"2026-12-{day:02d}T00:00:00Z",
                    "draft": False,
                    "assets": [
                        {"name": f"app-{day}.apk", "browser_download_url": f"https://dl/app-{day}.apk", "size": day, "download_count": day}
                    ],
                })
            items.append({
                "tag_name": "v13-draft",
                "html_url": "https://github.com/example/demo/releases/tag/v13-draft",
                "published_at": "2026-12-13T00:00:00Z",
                "draft": True,
                "assets": [{"name": "app-13.apk", "browser_download_url": "https://dl/app-13.apk", "size": 13}],
            })
            return httpx.Response(200, json=items)

        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            releases = fetch_github_releases(client, "example/demo")
        self.assertEqual(seen_params[0].get("per_page"), "30")
        self.assertEqual(len(releases), 10)
        self.assertEqual([r["versionName"] for r in releases], [str(day) for day in range(12, 2, -1)])
        self.assertEqual(releases[0]["publishedAt"], "2026-12-12T00:00:00Z")

    def test_github_repo_resolution_prefers_github_source_then_repository(self) -> None:
        self.assertEqual(github_repo_from_app(_app()), "example/demo")
        no_source = _app(
            sources=[{"type": "fdroid", "sourceId": "x", "url": "https://f-droid.org/packages/x/", "repoFullName": None}],
            repository="https://github.com/owner/repo.git",
        )
        self.assertEqual(github_repo_from_app(no_source), "owner/repo")
        website_only = _app(sources=[], repository=None, website="https://github.com/site/app/tree/main")
        self.assertEqual(github_repo_from_app(website_only), "site/app")

    def test_gitlab_project_resolution(self) -> None:
        app = _app(repository="https://gitlab.com/proninyaroslav/libretorrent", sources=[])
        self.assertIsNone(github_repo_from_app(app))
        self.assertEqual(gitlab_project_from_app(app), "proninyaroslav/libretorrent")

    def test_normalize_timestamp_converts_offsets_to_utc(self) -> None:
        self.assertEqual(normalize_timestamp("2026-12-27T18:33:19+03:00"), "2026-12-27T15:33:19Z")
        self.assertEqual(normalize_timestamp("2026-12-27T15:33:19Z"), "2026-12-27T15:33:19Z")
        self.assertIsNone(normalize_timestamp(None))
        self.assertIsNone(normalize_timestamp("not-a-date"))

    def test_build_release_assets_keeps_all_apk_variants_and_existing_metadata(self) -> None:
        live = {
            "tag_name": "v1",
            "html_url": "https://github.com/example/demo/releases/tag/v1",
            "published_at": "2026-12-01T00:00:00Z",
            "assets": [
                {"name": "app-arm64-v8a.apk", "browser_download_url": "https://dl/app-arm64-v8a.apk", "size": 10, "digest": "sha256:" + "a" * 64, "download_count": 120},
                {"name": "app-armeabi-v7a.apk", "browser_download_url": "https://dl/app-armeabi-v7a.apk", "size": 11, "download_count": 0},
                {"name": "app-universal.apk", "browser_download_url": "https://dl/app-universal.apk", "size": 12},
                {"name": "app.apks", "browser_download_url": "https://dl/app.apks", "size": 13},
                {"name": "checksums.txt", "browser_download_url": "https://dl/checksums.txt", "size": 14},
            ],
        }
        old = [
            {
                "url": "https://dl/app-arm64-v8a.apk",
                "fileName": "app-arm64-v8a.apk",
                "abis": ["arm64-v8a"],
                "minSdk": 24,
                "targetSdk": 34,
                "sha256": "old",
                "sourceType": "github_release",
            }
        ]
        assets = build_release_assets(live, old)
        self.assertEqual([a["fileName"] for a in assets], ["app-arm64-v8a.apk", "app-armeabi-v7a.apk", "app-universal.apk"])
        self.assertEqual(assets[0]["minSdk"], 24)
        self.assertEqual(assets[0]["targetSdk"], 34)
        self.assertEqual(assets[0]["sha256"], "a" * 64)
        self.assertEqual(assets[1]["abis"], ["armeabi-v7a"])
        self.assertIsNone(assets[1]["minSdk"])
        self.assertEqual(assets[2]["abis"], ["universal"])
        self.assertEqual(assets[0]["downloadCount"], 120)
        self.assertEqual(assets[1]["downloadCount"], 0)
        self.assertIsNone(assets[2]["downloadCount"])

    def test_version_display_strips_non_version_labels(self) -> None:
        self.assertEqual(clean_version_name("android-tv-v0.7.40"), "0.7.40")
        self.assertEqual(clean_version_name("release-v1.8.1"), "1.8.1")
        self.assertEqual(clean_version_name("tv-1.0.0.apk"), "1.0.0")
        self.assertEqual(clean_version_name("5.0-662"), "5.0-662")
        self.assertEqual(clean_version_name("2026.12.27-1047"), "2026.12.27-1047")
        self.assertEqual(clean_version_name("1.3.5+0"), "1.3.5+0")
        self.assertEqual(clean_version_name("develop"), None)
        self.assertEqual(clean_version_name("12.0.0~beta104-lite"), "12.0.0-beta104-lite")
        self.assertTrue(packages_match("app.halotv.launcher", "app.halotv.launcher.lite"))
        self.assertTrue(packages_match("com.raulshma.jellyplay.tv", "com.raulshma.jellyplay.tv.beta"))
        self.assertFalse(packages_match("app.halotv.launcher", "app.halotv.assistant"))
        self.assertFalse(packages_match("org.mz.mzdkplayer", "org.mz.mzdkplayer.phone"))
        self.assertFalse(packages_match("com.onefilm.android.tv", "com.onefilm.android.tv.mobile"))
        self.assertFalse(packages_match("co.tbrkr.herald", "co.tbrkr.herald.remote"))
        self.assertFalse(packages_match("io.yash.meetube.tv", "io.yash.meetube.tv.meetune"))
        self.assertFalse(packages_match("com.knikt.apllauncher", "com.knikt.apllauncher.homebutton"))

    def test_shared_release_version_prefers_manifest_and_highest_version_code(self) -> None:
        metas = [
            {"versionName": "beta_146", "versionCode": 146},
            {"versionName": "beta_150", "versionCode": 150},
            {"versionName": "develop", "versionCode": 999},
        ]
        self.assertEqual(shared_release_version_name("beta", metas), "beta_150")
        self.assertEqual(shared_release_version_name("android-tv-v0.7.40", []), "0.7.40")
        self.assertIsNone(shared_release_version_name("nightly", []))
        self.assertEqual(normalize_version_name("beta_150"), "beta_150")
        self.assertEqual(normalize_version_name("v6.0-halo"), "6.0-halo")
        self.assertIsNone(normalize_version_name("stable"))

    def test_normalize_catalog_versions_cleans_releases_and_syncs_app_version(self) -> None:
        catalog = {
            "apps": [
                {
                    "id": "a",
                    "versionName": "old",
                    "releases": [
                        {"versionName": "v2.0", "publishedAt": "2026-12-01T00:00:00Z"},
                        {"versionName": "beta_150", "publishedAt": "2026-12-20T00:00:00Z"},
                    ],
                }
            ]
        }
        self.assertTrue(normalize_catalog_versions(catalog))
        app = catalog["apps"][0]
        self.assertEqual([r["versionName"] for r in app["releases"]], ["2.0", "beta_150"])
        self.assertEqual(app["versionName"], "beta_150")
        self.assertEqual(latest_release_version_name(app), "beta_150")
        self.assertFalse(normalize_catalog_versions(catalog))

    def test_filter_assets_by_package_drops_other_package_assets(self) -> None:
        assets = [
            {"url": "https://dl/assistant.apk", "fileName": "HaloTV-Mobile-Assistant-4.0.apk", "sourceType": "github_release"},
            {"url": "https://dl/tv.apk", "fileName": "HaloTV-6.0-standard.apk", "sourceType": "github_release"},
        ]
        metas = {
            "https://dl/assistant.apk": {"packageName": "app.halotv.assistant", "versionName": "4.0"},
            "https://dl/tv.apk": {
                "packageName": "app.halotv.launcher",
                "versionName": "6.0",
                "minSdk": 21,
                "targetSdk": 34,
                "abis": ["arm64-v8a"],
            },
        }
        with mock.patch(
            "refresh_catalog.read_remote_apk_metadata",
            side_effect=lambda url, client, include_manifest=False: metas.get(url),
        ):
            kept, probed = filter_assets_by_package(assets, "app.halotv.launcher", object())
        self.assertEqual([a["fileName"] for a in kept], ["HaloTV-6.0-standard.apk"])
        self.assertEqual(kept[0]["minSdk"], 21)
        self.assertEqual(release_version_name("v6.0-halo", probed), "6.0")

    def test_refresh_app_skips_release_from_another_package(self) -> None:
        def handler(request: httpx.Request) -> httpx.Response:
            if request.url.path == "/repos/example/demo":
                return httpx.Response(200, json={"pushed_at": "2026-12-31T08:00:00Z"})
            if request.url.path == "/repos/example/demo/releases":
                return httpx.Response(
                    200,
                    json=[
                        {
                            "tag_name": "assistant-v4.0",
                            "html_url": "https://github.com/example/demo/releases/tag/assistant-v4.0",
                            "published_at": "2026-12-31T07:50:40Z",
                            "assets": [{"name": "assistant.apk", "browser_download_url": "https://dl/assistant.apk", "size": 10, "download_count": 220}],
                        },
                        {
                            "tag_name": "v6.0-halo",
                            "html_url": "https://github.com/example/demo/releases/tag/v6.0-halo",
                            "published_at": "2026-12-31T07:35:19Z",
                            "assets": [
                                {"name": "tv.apk", "browser_download_url": "https://dl/tv.apk", "size": 12, "download_count": 30},
                                {"name": "tv-lite.apk", "browser_download_url": "https://dl/tv-lite.apk", "size": 9, "download_count": 20},
                            ],
                        },
                    ],
                )
            return httpx.Response(404)

        metas = {
            "https://dl/assistant.apk": {"packageName": "app.halotv.assistant", "versionName": "4.0"},
            "https://dl/tv.apk": {"packageName": "app.halotv.launcher", "versionName": "6.0"},
            "https://dl/tv-lite.apk": {"packageName": "app.halotv.launcher.lite", "versionName": "6.0"},
        }
        app = _app(packageName="app.halotv.launcher", versionName="5.4")
        with httpx.Client(transport=httpx.MockTransport(handler)) as client, mock.patch(
            "refresh_catalog.read_remote_apk_metadata",
            side_effect=lambda url, c, include_manifest=False: metas.get(url),
        ):
            result = task_refresh_app(app, client, refresh_releases=True, manifest_client=object())
        self.assertIsNone(result["error"])
        self.assertEqual([r["versionName"] for r in app["releases"]], ["6.0"])
        self.assertEqual([a["fileName"] for a in app["releases"][0]["assets"]], ["tv.apk", "tv-lite.apk"])
        self.assertEqual(app["popularity"]["downloads"], 50)
        self.assertEqual(app["versionName"], "6.0")
        self.assertEqual(app["updatedAt"], "2026-12-31T07:35:19Z")

    def test_match_live_release_by_url_or_tag(self) -> None:
        live = [
            {"html_url": "https://github.com/example/demo/releases/tag/v2", "tag_name": "v2", "assets": []},
            {"html_url": "https://github.com/example/demo/releases/tag/v1", "tag_name": "v1", "assets": []},
        ]
        self.assertEqual(match_live_release({"releaseUrl": "https://github.com/example/demo/releases/tag/v1"}, live)["tag_name"], "v1")
        self.assertEqual(match_live_release({"releaseUrl": None}, live), None)

    def test_variant_metadata_only_applied_when_known(self) -> None:
        asset = {"minSdk": None, "targetSdk": None, "abis": ["arm64-v8a"]}
        self.assertFalse(apply_variant_metadata(asset, None))
        self.assertFalse(apply_variant_metadata(asset, {}))
        self.assertEqual(asset["minSdk"], None)
        self.assertTrue(apply_variant_metadata(asset, {"minSdk": 24, "targetSdk": 28, "abis": ["armeabi-v7a"]}))
        self.assertEqual(asset, {"minSdk": 24, "targetSdk": 28, "abis": ["armeabi-v7a"]})

    def test_assets_needing_metadata_skips_complete_and_fdroid(self) -> None:
        apps = [
            {
                "releases": [
                    {
                        "assets": [
                            {"url": "https://dl/a.apk", "sourceType": "github_release", "minSdk": 24, "targetSdk": 34},
                            {"url": "https://dl/b.apk", "sourceType": "github_release", "minSdk": 24, "targetSdk": None},
                            {"url": "https://dl/c.apk", "sourceType": "fdroid", "minSdk": None, "targetSdk": None},
                            {"url": "https://dl/b.apk", "sourceType": "github_release", "minSdk": None, "targetSdk": None},
                        ]
                    }
                ]
            }
        ]
        pending = assets_needing_variant_metadata(apps)
        self.assertEqual([a["url"] for a in pending], ["https://dl/b.apk"])

    def test_gitlab_timestamp_uses_api_then_atom_fallback(self) -> None:
        def handler(request: httpx.Request) -> httpx.Response:
            if "/api/v4/" in str(request.url):
                return httpx.Response(401, json={"message": "401 Unauthorized"})
            if str(request.url).endswith("/-/commits/master.atom"):
                return httpx.Response(
                    200,
                    text="<feed><entry><id>x</id><updated>2026-12-27T18:33:19+03:00</updated></entry></feed>",
                )
            return httpx.Response(404)

        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            self.assertEqual(gitlab_latest_commit_timestamp(client, "proninyaroslav/libretorrent"), "2026-12-27T15:33:19Z")

        def api_handler(request: httpx.Request) -> httpx.Response:
            if "/api/v4/" in str(request.url):
                return httpx.Response(200, json=[{"committed_date": "2026-12-27T18:33:19+03:00"}])
            return httpx.Response(500)

        with httpx.Client(transport=httpx.MockTransport(api_handler)) as client:
            self.assertEqual(gitlab_latest_commit_timestamp(client, "proninyaroslav/libretorrent"), "2026-12-27T15:33:19Z")

    def test_task_refresh_app_uses_latest_release_time_adds_new_releases_and_downloads(self) -> None:
        def handler(request: httpx.Request) -> httpx.Response:
            path = request.url.path
            if path == "/repos/example/demo":
                return httpx.Response(200, json={"pushed_at": "2026-12-28T14:00:00Z", "updated_at": "2026-12-28T14:00:00Z"})
            if path == "/repos/example/demo/releases":
                return httpx.Response(
                    200,
                    json=[
                        {
                            "tag_name": "v3",
                            "html_url": "https://github.com/example/demo/releases/tag/v3",
                            "published_at": "2026-12-20T10:00:00Z",
                            "prerelease": False,
                            "assets": [
                                {"name": "demo-universal.apk", "browser_download_url": "https://dl/demo-universal.apk", "size": 6, "download_count": 10},
                            ],
                        },
                        {
                            "tag_name": "v2",
                            "html_url": "https://github.com/example/demo/releases/tag/v2",
                            "published_at": "2026-12-19T23:24:42Z",
                            "assets": [
                                {"name": "demo-arm64-v8a.apk", "browser_download_url": "https://dl/demo-arm64-v8a.apk", "size": 5, "download_count": 120},
                                {"name": "demo-armeabi-v7a.apk", "browser_download_url": "https://dl/demo-armeabi-v7a.apk", "size": 4, "download_count": 30},
                            ],
                        },
                        {
                            "tag_name": "v1",
                            "html_url": "https://github.com/example/demo/releases/tag/v1",
                            "published_at": "2026-12-10T08:00:00Z",
                            "assets": [
                                {"name": "demo-old.apk", "browser_download_url": "https://dl/demo-old.apk", "size": 3, "download_count": 5},
                            ],
                        },
                    ],
                )
            return httpx.Response(404)

        app = _app(
            updatedAt="2026-12-28T14:00:00Z",
            releases=[
                {
                    "versionName": "2.0",
                    "releaseUrl": "https://github.com/example/demo/releases/tag/v2",
                    "publishedAt": "2026-12-19T23:24:42Z",
                    "assets": [
                        {"url": "https://dl/demo-arm64-v8a.apk", "fileName": "demo-arm64-v8a.apk", "abis": ["arm64-v8a"], "sourceType": "github_release"}
                    ],
                }
            ],
        )
        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            result = task_refresh_app(app, client, refresh_releases=True)
        self.assertIsNone(result["error"])
        self.assertTrue(result["updated"])
        # Latest release publish time, never repo pushed_at or fetch time.
        self.assertEqual(app["updatedAt"], "2026-12-20T10:00:00Z")
        self.assertEqual(result["releases"], 1)
        self.assertEqual(result["addedReleases"], 1)
        # v1 is older than the newest known release and must not be backfilled.
        self.assertEqual([r["versionName"] for r in app["releases"]], ["3", "2.0"])
        # The app-level version records the newest release during refresh.
        self.assertEqual(app["versionName"], "3")
        self.assertEqual(app["releases"][0]["publishedAt"], "2026-12-20T10:00:00Z")
        self.assertEqual(len(app["releases"][0]["assets"]), 1)
        self.assertEqual([a["downloadCount"] for a in app["releases"][1]["assets"]], [120, 30])
        self.assertEqual(app["popularity"]["downloads"], 160)

    def test_conditional_requests_reuse_etag_cache_without_quota(self) -> None:
        calls = {"repo": 0, "releases": 0}

        def handler(request: httpx.Request) -> httpx.Response:
            path = request.url.path
            if path == "/repos/example/demo":
                calls["repo"] += 1
                if request.headers.get("if-none-match") == '"/repo-etag"':
                    return httpx.Response(304)
                return httpx.Response(
                    200,
                    json={"pushed_at": "2026-12-28T14:00:00Z", "default_branch": "trunk"},
                    headers={"etag": '"/repo-etag"'},
                )
            if path == "/repos/example/demo/releases":
                calls["releases"] += 1
                if request.headers.get("if-none-match") == '"/releases-etag"':
                    return httpx.Response(304)
                return httpx.Response(
                    200,
                    json=[
                        {
                            "tag_name": "v1",
                            "html_url": "https://github.com/example/demo/releases/tag/v1",
                            "published_at": "2026-12-20T10:00:00Z",
                            "assets": [
                                {"name": "demo.apk", "browser_download_url": "https://dl/demo.apk", "size": 5, "download_count": 10}
                            ],
                        }
                    ],
                    headers={"etag": '"/releases-etag"'},
                )
            return httpx.Response(404)

        cache: dict = {}
        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            first_app = _app()
            first = task_refresh_app(first_app, client, refresh_releases=True, etag_cache=cache)
            self.assertIsNone(first["error"])
            self.assertEqual(first["defaultBranch"], "trunk")
            self.assertFalse(first["notModified"])
            self.assertEqual(len(first_app["releases"]), 1)
            self.assertEqual(cache["example/demo"]["defaultBranch"], "trunk")
            self.assertEqual(calls, {"repo": 1, "releases": 1})

            second_app = _app(updatedAt="2026-12-20T10:00:00Z", releases=first_app["releases"])
            second = task_refresh_app(second_app, client, refresh_releases=True, etag_cache=cache)
            self.assertIsNone(second["error"])
            self.assertTrue(second["notModified"])
            self.assertEqual(second["defaultBranch"], "trunk")
            self.assertEqual(second["releases"], 0)
            self.assertEqual(second["addedReleases"], 0)
            self.assertEqual(second_app["updatedAt"], "2026-12-20T10:00:00Z")
            self.assertEqual(calls, {"repo": 2, "releases": 2})


if __name__ == "__main__":
    unittest.main()
