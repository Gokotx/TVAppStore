from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import metadata_refresh as mr  # noqa: E402
import collect_recommendation_data as crd  # noqa: E402
from collect_recommendation_data import update_recommendation_data  # noqa: E402
from expand_github_catalog import map_category  # noqa: E402
from refresh_catalog import task_refresh_app  # noqa: E402


def _app(**overrides: object) -> dict:
    app = {
        "id": "demo",
        "packageName": "com.example.tv",
        "name": "演示电视",
        "nameEn": "Demo TV",
        "summary": "旧中文简介",
        "summaryEn": "Old English summary",
        "description": "旧中文描述内容，来自真实的中文来源，用于验证语言保留逻辑。",
        "descriptionEn": "Old English description copy from an earlier real source.",
        "developer": "oldowner",
        "website": "https://old.example/",
        "repository": "https://github.com/oldowner/demo-tv",
        "license": "GPL-3.0",
        "versionName": "1.0",
        "categories": [{
            "id": "browser",
            "confidence": 0.85,
            "isPrimary": True,
            "source": "rule",
        }],
        "tags": ["old-tag"],
        "permissions": ["android.permission.INTERNET"],
        "pinyin": "yanshidianshi",
        "pinyinInitials": "ysds",
        "popularity": {
            "stars": 1,
            "forks": 1,
            "watchers": 1,
            "openIssues": 1,
            "downloads": 100,
        },
        "media": {
            "icon": "https://raw.githubusercontent.com/oldowner/demo-tv/main/icon.png",
            "tile": "https://raw.githubusercontent.com/oldowner/demo-tv/main/tile.png",
            "banner": "https://raw.githubusercontent.com/oldowner/demo-tv/main/tile.png",
            "hero": "https://raw.githubusercontent.com/oldowner/demo-tv/main/tile.png",
            "screenshots": [{
                "url": "https://raw.githubusercontent.com/oldowner/demo-tv/main/shot1.png",
                "source": "https://raw.githubusercontent.com/oldowner/demo-tv/main/shot1.png",
                "width": 1280,
                "height": 720,
            }],
        },
        "sources": [{
            "type": "github",
            "sourceId": "oldowner/demo-tv",
            "repoFullName": "oldowner/demo-tv",
            "url": "https://github.com/oldowner/demo-tv",
            "trustLevel": "verified_repo",
        }],
        "releases": [{
            "versionName": "1.0",
            "publishedAt": "2026-12-20T10:00:00Z",
            "assets": [{
                "url": "https://github.com/oldowner/demo-tv/releases/download/v1/app.apk",
                "fileName": "app.apk",
                "sourceType": "github_release",
            }],
        }],
    }
    app.update(overrides)
    return app


class TestRepoMetadataRefresh(unittest.TestCase):
    def test_repo_response_updates_fields_preserving_chinese_summary_and_downloads(self) -> None:
        app = _app()
        repo_data = {
            "name": "demo-tv-renamed",
            "description": "Fresh English summary from the repository",
            "homepage": "https://demo.example/",
            "html_url": "https://github.com/newowner/demo-tv",
            "license": {"spdx_id": "MIT"},
            "topics": ["android-tv", "streaming", "android-tv"],
            "owner": {"login": "newowner"},
            "stargazers_count": 42,
            "forks_count": 7,
            "subscribers_count": 3,
            "open_issues_count": 5,
        }
        changed = mr.apply_repo_metadata(
            app,
            repo_data,
            previous_repo_name="demo-tv",
            previous_repo_description="Old repo description",
        )
        self.assertTrue(changed)
        self.assertEqual(app["name"], "演示电视")
        self.assertEqual(app["nameEn"], "demo tv renamed")
        self.assertEqual(app["summary"], "旧中文简介")
        self.assertEqual(app["summaryEn"], "Fresh English summary from the repository")
        self.assertEqual(app["developer"], "newowner")
        self.assertEqual(app["website"], "https://demo.example/")
        self.assertEqual(app["repository"], "https://github.com/newowner/demo-tv")
        self.assertEqual(app["license"], "MIT")
        self.assertEqual(app["tags"], ["android-tv", "streaming"])
        expected_cat = map_category(app["name"], app["summary"], app["tags"])
        self.assertEqual(app["categories"][0]["id"], expected_cat)
        self.assertEqual(app["categories"][0]["source"], "rule")
        self.assertEqual(app["popularity"], {
            "stars": 42,
            "forks": 7,
            "watchers": 3,
            "openIssues": 5,
            "downloads": 100,
        })

        # Applying the same upstream data again is a no-op.
        unchanged = mr.apply_repo_metadata(
            app,
            repo_data,
            previous_repo_name="demo-tv-renamed",
            previous_repo_description="Fresh English summary from the repository",
        )
        self.assertFalse(unchanged)

    def test_manual_categories_are_preserved(self) -> None:
        manual = [{
            "id": "streaming",
            "confidence": 0.9,
            "isPrimary": True,
            "source": "manual",
        }]
        app = _app(categories=manual)
        mr.apply_repo_metadata(
            app,
            {
                "description": "Video browser and player for Android TV devices",
                "topics": ["browser", "video-player"],
                "stargazers_count": 9,
            },
        )
        self.assertEqual(app["categories"], manual)
        self.assertEqual(app["popularity"]["stars"], 9)
        self.assertEqual(app["popularity"]["downloads"], 100)

    def test_missing_upstream_values_do_not_erase_existing_fields(self) -> None:
        app = _app()
        before = {
            key: app[key]
            for key in ("name", "summary", "description", "developer", "website", "repository", "license", "tags")
        }
        changed = mr.apply_repo_metadata(app, {"description": "", "license": None})
        self.assertFalse(changed)
        for key, value in before.items():
            self.assertEqual(app[key], value)


class TestReadmeMediaPermissionsRefresh(unittest.TestCase):
    def test_readme_descriptions_refresh_only_available_language(self) -> None:
        app = _app(description="旧中文描述内容，来自真实的中文来源，用于验证语言保留逻辑。", descriptionEn="Old English description copy.")
        english_readme = (
            "Fresh English README introduction for the Android TV application with real features.\n\n"
            "It supports playback, subtitles and remote control navigation on television devices."
        )
        self.assertTrue(mr.apply_readme_descriptions(app, english_readme, None))
        self.assertIn("旧中文描述", app["description"])
        self.assertIn("Fresh English README introduction", app["descriptionEn"])
        self.assertFalse(mr.contains_cjk(app["descriptionEn"]))

        snapshot = (app["description"], app["descriptionEn"])
        self.assertFalse(mr.apply_readme_descriptions(app, None, None))
        self.assertEqual((app["description"], app["descriptionEn"]), snapshot)

        chinese_readme = (
            "这是一款真实的安卓电视应用介绍，支持遥控器操作、视频播放以及中文字幕显示。\n\n"
            "更多内容可以在项目主页查看。"
        )
        self.assertTrue(mr.apply_readme_descriptions(app, None, chinese_readme))
        self.assertIn("这是一款真实的安卓电视应用介绍", app["description"])
        self.assertIn("Fresh English README introduction", app["descriptionEn"])

    def test_media_merge_keeps_existing_values_when_fresh_is_empty(self) -> None:
        app = _app()
        old_media = dict(app["media"])
        self.assertFalse(mr.merge_media_into_app(app, {
            "icon": None,
            "tile": None,
            "banner": None,
            "hero": None,
            "screenshots": [],
        }))
        self.assertEqual(app["media"], old_media)

        changed = mr.merge_media_into_app(app, {
            "icon": "https://raw.githubusercontent.com/oldowner/demo-tv/main/icon2.png",
            "tile": None,
            "banner": None,
            "hero": None,
            "screenshots": [
                {"url": "https://raw.githubusercontent.com/oldowner/demo-tv/main/shot2.png"},
                {"url": "https://raw.githubusercontent.com/oldowner/demo-tv/main/shot1.png"},
            ],
        })
        self.assertTrue(changed)
        self.assertTrue(app["media"]["icon"].endswith("icon2.png"))
        self.assertTrue(app["media"]["tile"].endswith("tile.png"))
        self.assertEqual(
            [shot["url"].rsplit("/", 1)[-1] for shot in app["media"]["screenshots"]],
            ["shot2.png", "shot1.png"],
        )

    def test_permissions_update_from_latest_apk_and_preserve_on_failure(self) -> None:
        app = _app(releases=[
            {
                "versionName": "1.0",
                "publishedAt": "2026-12-20T10:00:00Z",
                "assets": [{
                    "url": "https://github.com/oldowner/demo-tv/releases/download/v1/app.apk",
                    "sourceType": "github_release",
                }],
            },
            {
                "versionName": "2.0",
                "publishedAt": "2026-12-25T10:00:00Z",
                "assets": [{
                    "url": "https://github.com/oldowner/demo-tv/releases/download/v2/app-v2.apk",
                    "sourceType": "github_release",
                }],
            },
        ])
        with mock.patch.object(mr, "read_remote_apk_metadata", return_value={
            "packageName": "com.example.tv",
            "permissions": [
                "android.permission.INTERNET",
                "android.permission.WAKE_LOCK",
                "android.permission.INTERNET",
            ],
        }) as probe:
            result = mr.refresh_permissions_for_app(None, app)  # type: ignore[arg-type]
        self.assertTrue(result["ok"])
        self.assertTrue(result["changed"])
        self.assertTrue(result["assetUrl"].endswith("app-v2.apk"))
        self.assertEqual(app["permissions"], [
            "android.permission.INTERNET",
            "android.permission.WAKE_LOCK",
        ])
        probe.assert_called_once()

        before = list(app["permissions"])
        with mock.patch.object(mr, "read_remote_apk_metadata", return_value=None):
            failed = mr.refresh_permissions_for_app(None, app)  # type: ignore[arg-type]
        self.assertFalse(failed["ok"])
        self.assertEqual(app["permissions"], before)

        with mock.patch.object(mr, "read_remote_apk_metadata", return_value={
            "packageName": "com.other.phone",
            "permissions": ["android.permission.CAMERA"],
        }):
            mismatch = mr.refresh_permissions_for_app(None, app)  # type: ignore[arg-type]
        self.assertFalse(mismatch["ok"])
        self.assertEqual(app["permissions"], before)

    def test_content_refresh_uses_previous_state_to_skip_unchanged_media(self) -> None:
        app = _app()
        readme = (
            "Fresh English README introduction for the Android TV application with real features.\n\n"
            "![preview](https://raw.githubusercontent.com/oldowner/demo-tv/main/shot1.png)\n"
        )
        readmes = {"en": readme, "zh": None, "branch": "main"}
        fresh_media = {
            "icon": "https://raw.githubusercontent.com/oldowner/demo-tv/main/icon.png",
            "tile": "https://raw.githubusercontent.com/oldowner/demo-tv/main/tile.png",
            "banner": "https://raw.githubusercontent.com/oldowner/demo-tv/main/tile.png",
            "hero": "https://raw.githubusercontent.com/oldowner/demo-tv/main/tile.png",
            "screenshots": [{
                "url": "https://raw.githubusercontent.com/oldowner/demo-tv/main/shot1.png",
                "width": 1280,
                "height": 720,
            }],
        }
        with mock.patch.object(mr, "fetch_repo_readmes", return_value=readmes), \
                mock.patch.object(mr, "find_media", return_value=fresh_media) as find_media:
            first = mr.refresh_app_metadata_content(
                None,  # type: ignore[arg-type]
                app,
                "oldowner/demo-tv",
                "main",
                check_permissions=False,
                previous_content_state=None,
                pushed_at="2026-12-28T14:00:00Z",
                now="2026-12-29T00:00:00Z",
            )
        self.assertTrue(first["contentChecked"])
        self.assertTrue(first["mediaRefreshed"])
        self.assertEqual(find_media.call_count, 1)
        content_state = first["stateUpdates"]["contentState"]
        self.assertTrue(content_state["checked"])
        self.assertTrue(content_state["mediaChecked"])
        self.assertIn("Fresh English README introduction", app["descriptionEn"])

        with mock.patch.object(mr, "fetch_repo_readmes", return_value=readmes), \
                mock.patch.object(mr, "find_media", side_effect=AssertionError("should skip media")):
            second = mr.refresh_app_metadata_content(
                None,  # type: ignore[arg-type]
                app,
                "oldowner/demo-tv",
                "main",
                check_permissions=False,
                previous_content_state=content_state,
                pushed_at="2026-12-28T14:00:00Z",
                now="2026-12-29T01:00:00Z",
            )
        self.assertTrue(second["contentChecked"])
        self.assertFalse(second["mediaRefreshed"])

    def test_empty_fetch_preserves_existing_description(self) -> None:
        app = _app()
        snapshot = (app["description"], app["descriptionEn"])
        previous = {
            "checked": True,
            "pushedAt": "2026-12-28T14:00:00Z",
            "branch": "main",
            "mediaChecked": True,
            "mediaBranch": "main",
            "readmeMediaUrls": [],
        }
        with mock.patch.object(mr, "fetch_repo_readmes", return_value={"en": None, "zh": None, "branch": None}), \
                mock.patch.object(mr, "find_media", side_effect=AssertionError("should skip media")):
            result = mr.refresh_app_metadata_content(
                None,  # type: ignore[arg-type]
                app,
                "oldowner/demo-tv",
                "main",
                check_permissions=False,
                previous_content_state=previous,
                pushed_at="2026-12-28T14:00:00Z",
                now="2026-12-29T01:00:00Z",
            )
        self.assertEqual((app["description"], app["descriptionEn"]), snapshot)
        self.assertTrue(result["contentChecked"])


class TestRefreshPipelineIntegration(unittest.TestCase):
    def test_task_refresh_forces_one_repo_200_then_uses_304_and_content_state(self) -> None:
        calls = {"repo": 0, "if_none_match": []}

        def handler(request: httpx.Request) -> httpx.Response:
            if request.url.path == "/repos/oldowner/demo-tv":
                calls["repo"] += 1
                calls["if_none_match"].append(request.headers.get("if-none-match"))
                if request.headers.get("if-none-match") == '"repo-1"':
                    return httpx.Response(304)
                return httpx.Response(
                    200,
                    json={
                        "name": "demo-tv-renamed",
                        "description": "Fresh repository summary",
                        "default_branch": "trunk",
                        "pushed_at": "2026-12-28T14:00:00Z",
                        "html_url": "https://github.com/newowner/demo-tv",
                        "owner": {"login": "newowner"},
                        "stargazers_count": 99,
                        "forks_count": 11,
                        "subscribers_count": 4,
                        "open_issues_count": 2,
                        "license": {"spdx_id": "Apache-2.0"},
                        "topics": ["android-tv"],
                    },
                    headers={"etag": '"repo-1"'},
                )
            return httpx.Response(404)

        cache = {
            "oldowner/demo-tv": {
                "repoEtag": '"/old-repo-etag"',
                "pushedAt": "2026-01-01T00:00:00Z",
                "defaultBranch": "main",
            }
        }
        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            first_app = _app()
            first = task_refresh_app(
                first_app,
                client,
                refresh_releases=False,
                etag_cache=cache,
            )
            self.assertIsNone(first["error"])
            self.assertTrue(first["metadataChanged"])
            self.assertEqual(first["defaultBranch"], "trunk")
            self.assertTrue(first["needsContent"])
            self.assertTrue(first["needsPermissions"])
            # Old cache entries have no metadata state, so the first request must
            # be unconditional to fetch real repository metadata.
            self.assertEqual(calls["if_none_match"], [None])
            self.assertEqual(first_app["summaryEn"], "Fresh repository summary")
            self.assertEqual(first_app["developer"], "newowner")
            self.assertEqual(first_app["popularity"]["stars"], 99)
            self.assertEqual(cache["oldowner/demo-tv"]["metadataVersion"], mr.METADATA_REFRESH_VERSION)

            cache["oldowner/demo-tv"]["contentState"] = {
                "checked": True,
                "pushedAt": "2026-12-28T14:00:00Z",
                "branch": "trunk",
            }
            cache["oldowner/demo-tv"]["permissionsState"] = {
                "checked": True,
                "pushedAt": "2026-12-28T14:00:00Z",
                "assetUrl": first_app["releases"][0]["assets"][0]["url"],
            }
            second_app = _app(
                summaryEn="Fresh repository summary",
                developer="newowner",
                website=first_app["website"],
                repository=first_app["repository"],
                popularity=dict(first_app["popularity"]),
                tags=list(first_app["tags"]),
                categories=list(first_app["categories"]),
                nameEn=first_app["nameEn"],
            )
            second = task_refresh_app(
                second_app,
                client,
                refresh_releases=False,
                etag_cache=cache,
            )
        self.assertIsNone(second["error"])
        self.assertTrue(second["notModified"])
        self.assertFalse(second["metadataChanged"])
        self.assertFalse(second["needsContent"])
        self.assertFalse(second["needsPermissions"])
        self.assertEqual(calls["if_none_match"], [None, '"repo-1"'])
        self.assertEqual(calls["repo"], 2)

    def test_recommendation_reuses_prefetched_readme(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            metrics_path = Path(tmp) / "metrics.json"
            snapshots_path = Path(tmp) / "snapshots.json"
            catalog = {"apps": [_app()]}
            prefetched = {
                "demo": {
                    "en": "Fresh prefetched README introduction for the Android TV application with enough real text.",
                    "zh": None,
                    "branch": "main",
                }
            }
            with mock.patch.object(
                crd,
                "fetch_repo_readmes",
                side_effect=AssertionError("should not fetch README again"),
            ):
                result = update_recommendation_data(
                    catalog,
                    metrics_path=metrics_path,
                    snapshots_path=snapshots_path,
                    workers=1,
                    ttl_days=7,
                    prefetched_readmes=prefetched,
                )
            self.assertEqual(result["content"]["prefetched"], 1)
            self.assertEqual(result["content"]["fetched"], 0)
            self.assertTrue(result["metrics"]["content"]["demo"]["readmeFound"])
            self.assertEqual(result["metrics"]["repoBranches"]["oldowner/demo-tv"], "main")


if __name__ == "__main__":
    unittest.main()
