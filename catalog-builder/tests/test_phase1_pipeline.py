from __future__ import annotations

import asyncio
import json
import tempfile
import unittest
from datetime import datetime, timezone
from pathlib import Path
from unittest.mock import patch

import httpx

from analyzer.android_project import qualify_project
from analyzer.apk_analyzer import analyze_apk
from analyzer.manifest_analyzer import analyze_manifest_xml
from analyzer.tv_compatibility import evaluate_tv_compatibility
from deduplication.deduplicator import deduplicate_apps
from discovery.fdroid_discovery import FDroidAdapter
from discovery.github_client import GitHubClient, GitHubRateLimitError
from discovery.github_search import GitHubSearchAdapter
from generator.catalog_generator import build_catalog, write_catalog_atomic
from metadata.category_classifier import CategoryClassifier
from metadata.readme_parser import parse_readme
from metadata.release_parser import parse_github_release
from scoring.compatibility_scorer import CompatibilityScorer
from storage.models import (
    ApkAsset,
    AppEntry,
    AssetSourceType,
    BlockingReason,
    CompatibilityLevel,
    ReleaseInfo,
    SourceRef,
    SourceType,
    TrustLevel,
)
from verification.apk_verifier import verify_against_trusted_sha256


class TestPhase1Pipeline(unittest.TestCase):
    def test_github_search_pagination_and_archive_filter(self) -> None:
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={
                    "total_count": 40,
                    "items": [
                        {
                            "id": 101,
                            "full_name": "org/tv-player",
                            "name": "tv-player",
                            "html_url": "https://github.com/org/tv-player",
                            "description": "Android TV video player",
                            "topics": ["android-tv"],
                            "stargazers_count": 500,
                            "archived": False,
                        },
                        {
                            "id": 102,
                            "full_name": "org/old-app",
                            "name": "old-app",
                            "html_url": "https://github.com/org/old-app",
                            "archived": True,
                        },
                        {
                            "id": 103,
                            "full_name": "org/tiny-app",
                            "name": "tiny-app",
                            "html_url": "https://github.com/org/tiny-app",
                            "description": "Android TV app with few stars",
                            "topics": ["android-tv"],
                            "stargazers_count": 49,
                            "archived": False,
                        },
                    ],
                },
            )

        client = GitHubClient(transport=httpx.MockTransport(handler))
        adapter = GitHubSearchAdapter(client, per_page=30)
        candidates, next_cursor = asyncio.run(adapter.discover("android tv"))
        self.assertEqual(len(candidates), 2)
        self.assertEqual([c.source_id for c in candidates], ["101", "103"])
        self.assertEqual(next_cursor, "2")

    def test_github_rate_limit_raises(self) -> None:
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                403,
                headers={"x-ratelimit-remaining": "0", "x-ratelimit-reset": "1700000000"},
                json={"message": "API rate limit exceeded"},
            )

        client = GitHubClient(transport=httpx.MockTransport(handler))
        with self.assertRaises(GitHubRateLimitError):
            asyncio.run(client.get_json("/search/repositories", params={"q": "tv"}))

    def test_fdroid_index_v2_parsing_preserves_official_sha256(self) -> None:
        sha = "a" * 64
        index_v2 = {
            "packages": {
                "org.example.iptv": {
                    "metadata": {
                        "name": {"en-US": "Example IPTV", "zh-CN": "示例 IPTV"},
                        "summary": {"en-US": "Live TV player"},
                        "categories": ["Multimedia"],
                        "license": "GPL-3.0-only",
                        "sourceCode": "https://github.com/org/example-iptv",
                    },
                    "versions": {
                        "v1": {
                            "file": {"name": "/org.example.iptv_10.apk", "sha256": sha, "size": 2048},
                            "manifest": {
                                "versionName": "1.0",
                                "versionCode": 10,
                                "usesSdk": {"minSdkVersion": 24, "targetSdkVersion": 34},
                                "nativecode": ["arm64-v8a"],
                            },
                        }
                    },
                }
            }
        }
        adapter = FDroidAdapter()
        cands = adapter.parse_index_v2(index_v2)
        self.assertEqual(len(cands), 1)
        self.assertEqual(cands[0].package_name, "org.example.iptv")
        self.assertEqual(cands[0].raw_metadata["name"], "示例 IPTV")
        self.assertEqual(cands[0].raw_metadata["latest_release"]["sha256"], sha)

    def test_qualification_distinguishes_app_library_and_server(self) -> None:
        app_res = qualify_project(
            name="MyTV",
            gradle_files={"app/build.gradle.kts": 'plugins { id("com.android.application") }\napplicationId = "com.example.mytv"'},
        )
        self.assertTrue(app_res.qualified)
        self.assertEqual(app_res.application_ids, ["com.example.mytv"])

        lib_res = qualify_project(
            name="MyLib",
            gradle_files={"build.gradle": "apply plugin: 'com.android.library'"},
        )
        self.assertFalse(lib_res.qualified)
        self.assertTrue(lib_res.is_library_only)

        srv_res = qualify_project(name="MediaServer", description="Self-hosted backend server in Go")
        self.assertFalse(srv_res.qualified)
        self.assertEqual(srv_res.status, "rejected")

    def test_readme_and_release_parsers(self) -> None:
        md = """
# Awesome TV Player
[![Build](https://img.shields.io/badge/build-passing-green.svg)](https://example.com)

An open-source video player built for Android TV with full D-pad remote control support.

![Screenshot](https://example.com/shots/home.png)
"""
        parsed = parse_readme(md)
        self.assertEqual(parsed.title, "Awesome TV Player")
        self.assertIn("android tv", parsed.tv_keywords_found)
        self.assertIn("d-pad", parsed.dpad_keywords_found)
        self.assertEqual(parsed.screenshots, ["https://example.com/shots/home.png"])

        rel = parse_github_release(
            {
                "tag_name": "v2.1.0",
                "assets": [
                    {
                        "name": "player-arm64-v8a.apk",
                        "size": 1024,
                        "browser_download_url": "https://github.com/org/app/releases/download/v2.1.0/player-arm64-v8a.apk",
                        "digest": "sha256:" + "b" * 64,
                    },
                    {
                        "name": "player.apks",
                        "size": 2048,
                        "browser_download_url": "https://github.com/org/app/releases/download/v2.1.0/player.apks",
                    },
                ],
            }
        )
        assert rel is not None
        self.assertEqual(rel.version_name, "2.1.0")
        self.assertEqual(rel.assets[0].abis, ["arm64-v8a"])
        self.assertEqual(rel.assets[0].sha256, "b" * 64)
        self.assertTrue(rel.assets[1].is_split_apk)

    def test_manifest_analyzer_and_compatibility_scorer(self) -> None:
        tv_manifest = """
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.tv">
  <uses-feature android:name="android.software.leanback" android:required="true" />
  <uses-feature android:name="android.hardware.touchscreen" android:required="false" />
  <application android:banner="@drawable/tv_banner">
    <activity android:name=".MainActivity">
      <intent-filter>
        <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
      </intent-filter>
    </activity>
  </application>
</manifest>
"""
        info = analyze_manifest_xml(tv_manifest)
        self.assertTrue(info.has_leanback_launcher)
        self.assertFalse(info.touchscreen_required)
        self.assertTrue(info.has_tv_banner)

        scorer = CompatibilityScorer()
        readme = parse_readme("Designed for Android TV with D-pad remote control.")
        report = evaluate_tv_compatibility(
            scorer=scorer, manifest=info, readme=readme, has_apk_asset=True, source_name="unit-test"
        )
        self.assertIn(report.level, (CompatibilityLevel.T1, CompatibilityLevel.T2))
        self.assertFalse(report.verified_on_device)

        # Blocking reason must force T5 even when score is high
        blocked = scorer.score(
            leanback_launcher=True,
            leanback_feature=True,
            dpad_evidence=True,
            tv_ui_evidence=True,
            no_required_touchscreen=True,
            hardware_compatible=True,
            apk_install_compatible=True,
            blocking_reasons=[BlockingReason(code="ABI_INCOMPATIBLE", message="No matching ABI")],
        )
        self.assertEqual(blocked.level, CompatibilityLevel.T5)

    def test_apk_analyzer_graceful_when_tools_missing(self) -> None:
        with patch("analyzer.apk_analyzer.detect_android_sdk_tools", return_value={"aapt2": None, "apkanalyzer": None, "apksigner": None}):
            res = analyze_apk("sample.apk")
            self.assertFalse(res.tools_available)
            self.assertIsNone(res.package_name)
            self.assertIn("aapt2", res.missing_tools)

    def test_classifier_deduplicator_and_catalog_generation(self) -> None:
        classifier = CategoryClassifier()
        cats = classifier.classify(name="Super IPTV Player", summary="Watch live m3u streams on TV")
        self.assertTrue(cats[0].is_primary)
        self.assertIn(cats[0].id, ("iptv", "video-player"))

        app_gh = AppEntry(
            id="app-gh",
            package_name="com.example.shared",
            name="Shared App",
            categories=cats,
            sources=[
                SourceRef(
                    type=SourceType.GITHUB,
                    source_id="10",
                    url="https://github.com/org/shared",
                    trust_level=TrustLevel.VERIFIED_REPO,
                    last_fetched_at=datetime(2026, 12, 28, tzinfo=timezone.utc),
                )
            ],
            releases=[
                ReleaseInfo(
                    version_name="1.0",
                    assets=[
                        ApkAsset(
                            url="https://example.com/app-gh.apk",
                            file_name="app-gh.apk",
                            source_type=AssetSourceType.GITHUB_RELEASE,
                        )
                    ],
                )
            ],
        )
        app_fd = AppEntry(
            id="app-fd",
            package_name="com.example.shared",
            name="Shared App",
            developer="Org Dev",
            sources=[
                SourceRef(
                    type=SourceType.FDROID,
                    source_id="com.example.shared",
                    url="https://f-droid.org/packages/com.example.shared/",
                    trust_level=TrustLevel.OFFICIAL,
                )
            ],
        )
        # Same display name but DIFFERENT packageName -> must NOT merge
        app_other = AppEntry(
            id="app-other",
            package_name="com.other.shared",
            name="Shared App",
            sources=[
                SourceRef(
                    type=SourceType.GITHUB,
                    source_id="20",
                    url="https://github.com/other/shared",
                    trust_level=TrustLevel.VERIFIED_REPO,
                )
            ],
        )
        deduped = deduplicate_apps([app_gh, app_fd, app_other])
        self.assertEqual(len(deduped), 2)
        merged = next(a for a in deduped if a.package_name == "com.example.shared")
        self.assertEqual(len(merged.sources), 2)
        self.assertEqual(merged.developer, "Org Dev")

        # T5 excluded by default when generating catalog.json
        t5_app = app_other.model_copy(
            update={"compatibility": CompatibilityScorer().score(blocking_reasons=[BlockingReason(code="BLOCKED", message="incompatible")])}
        )
        catalog = build_catalog([app_gh, app_fd, t5_app])
        self.assertEqual(len(catalog.apps), 1)
        with tempfile.TemporaryDirectory() as tmp:
            out = write_catalog_atomic(catalog, Path(tmp) / "catalog.json")
            self.assertTrue(out.exists())
            loaded = json.loads(out.read_text(encoding="utf-8"))
            self.assertEqual(loaded["schemaVersion"], 1)

            # Verify honest SHA-256 verification helper
            status, local_hash = verify_against_trusted_sha256(out, None)
            self.assertEqual(status, "unverified")
            status_ok, _ = verify_against_trusted_sha256(out, local_hash)
            self.assertEqual(status_ok, "verified")