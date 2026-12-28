from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import httpx  # noqa: E402

import permissions as p  # noqa: E402


def raw_url(repo: str, branch: str, path: str) -> str:
    return f"https://raw.githubusercontent.com/{repo}/{branch}/{path}"


class FakeRepo:
    """MockTransport handler serving raw files and a recursive git tree."""

    def __init__(self, files: dict[str, str]) -> None:
        self.files = files

    def __call__(self, request: httpx.Request) -> httpx.Response:
        host = request.url.host
        path = request.url.path.lstrip("/")
        if host == "raw.githubusercontent.com":
            # <repo>/<branch>/<file path>
            parts = path.split("/", 3)
            file_path = parts[3] if len(parts) == 4 else ""
            if file_path in self.files:
                return httpx.Response(200, text=self.files[file_path])
            return httpx.Response(404)
        if host == "api.github.com" and "/git/trees/" in path:
            return httpx.Response(
                200,
                json={"tree": [{"path": name, "type": "blob"} for name in self.files]},
            )
        return httpx.Response(404)


def collect(files: dict[str, str], manifest_path: str) -> list[str]:
    handler = FakeRepo(files)
    with httpx.Client(transport=httpx.MockTransport(handler)) as client, httpx.Client(
        transport=httpx.MockTransport(handler)
    ) as api_client:
        collector = p.PermissionCollector(client, api_client, "owner/repo", "main", raw_url)
        return collector.collect(manifest_path, files[manifest_path])


def manifest(*perms: str) -> str:
    body = "".join(f'<uses-permission android:name="{name}"/>' for name in perms)
    return f'<manifest xmlns:android="http://schemas.android.com/apk/res/android">{body}</manifest>'


class TestPermissionHelpers(unittest.TestCase):
    def test_permissions_in_dedupes_and_matches_sdk_suffix(self) -> None:
        text = (
            '<uses-permission android:name="android.permission.INTERNET"/>'
            '<uses-permission-sdk-23 android:name="android.permission.ACCESS_FINE_LOCATION" />'
            "<uses-permission android:name='android.permission.INTERNET'></uses-permission>"
        )
        self.assertEqual(
            p.permissions_in(text),
            ["android.permission.INTERNET", "android.permission.ACCESS_FINE_LOCATION"],
        )
        self.assertEqual(p.permissions_in(""), [])

    def test_split_manifest_path(self) -> None:
        self.assertEqual(p.split_manifest_path("app/src/tv/AndroidManifest.xml"), ("app", "tv"))
        self.assertEqual(p.split_manifest_path("tv/src/main/AndroidManifest.xml"), ("tv", "main"))
        self.assertEqual(p.split_manifest_path("AndroidManifest.xml"), ("", "root"))

    def test_parse_settings_modules(self) -> None:
        groovy = "include ':Core', ':Slim', ':Chunky'\nrootProject.name = 'x'"
        self.assertEqual(p.parse_settings_modules(groovy), ["Core", "Slim", "Chunky"])
        kts = 'include(":core:model")\ninclude(":tv:curtain")\nincludeBuild("build-logic")\n// include(":commented")'
        self.assertEqual(p.parse_settings_modules(kts), ["core/model", "tv/curtain"])

    def test_project_dependencies(self) -> None:
        modules = ["app/android", "app/shared", "app/shared/ui-episode", "core"]
        build = (
            'implementation(project(":core"))\n'
            'implementation(project(":does-not-exist"))\n'
            'implementation(projects.app.shared.uiEpisode)\n'
            'implementation("tvImplementation"(projects.app.shared))'
        )
        self.assertEqual(p.project_dependencies(build, modules), ["core", "does-not-exist", "app/shared/ui-episode", "app/shared"])

    def test_is_library_build(self) -> None:
        self.assertTrue(p.is_library_build('plugins { id("com.android.library") }'))
        self.assertTrue(p.is_library_build('plugins { `java-library` }'))
        self.assertFalse(p.is_library_build('plugins { id("com.android.application") }'))
        self.assertFalse(p.is_library_build("android { defaultConfig { applicationId = \"x\" } }"))
        self.assertFalse(p.is_library_build("plugins { id(\"some.unknown.plugin\") }"))


class TestPermissionCollector(unittest.TestCase):
    def test_flavor_manifest_inherits_module_main(self) -> None:
        files = {
            "app/src/tv/AndroidManifest.xml": manifest(),
            "app/src/main/AndroidManifest.xml": manifest("android.permission.INTERNET"),
        }
        self.assertEqual(collect(files, "app/src/tv/AndroidManifest.xml"), ["android.permission.INTERNET"])

    def test_main_manifest_is_not_changed_by_other_flavors(self) -> None:
        files = {
            "app/src/main/AndroidManifest.xml": manifest("android.permission.INTERNET"),
            "app/src/phone/AndroidManifest.xml": manifest("android.permission.CAMERA"),
        }
        self.assertEqual(collect(files, "app/src/main/AndroidManifest.xml"), ["android.permission.INTERNET"])

    def test_separate_tv_module_uses_project_dependencies_only(self) -> None:
        files = {
            "tv/src/main/AndroidManifest.xml": manifest(),
            "tv/build.gradle.kts": 'dependencies { implementation(project(":core")) }',
            "core/src/main/AndroidManifest.xml": manifest("android.permission.ACCESS_NETWORK_STATE"),
            "core/build.gradle.kts": 'plugins { id("com.android.library") }',
            "mobile/src/main/AndroidManifest.xml": manifest("android.permission.CAMERA"),
            "mobile/build.gradle.kts": 'plugins { id("com.android.application") }',
            "settings.gradle.kts": 'include(":tv")\ninclude(":core")\ninclude(":mobile")',
        }
        result = collect(files, "tv/src/main/AndroidManifest.xml")
        self.assertEqual(result, ["android.permission.ACCESS_NETWORK_STATE"])

    def test_library_fallback_when_dependencies_hidden_in_convention_plugin(self) -> None:
        files = {
            "tv/src/main/AndroidManifest.xml": manifest(),
            "tv/build.gradle.kts": 'plugins { id("app.tv.convention") }',
            "core/src/main/AndroidManifest.xml": manifest("android.permission.INTERNET"),
            "core/build.gradle.kts": 'plugins { id("com.android.library") }',
            "mobile/src/main/AndroidManifest.xml": manifest("android.permission.CAMERA"),
            "mobile/build.gradle.kts": 'plugins { id("com.android.application") }',
            "samples/demo/src/main/AndroidManifest.xml": manifest("android.permission.RECORD_AUDIO"),
            "samples/demo/build.gradle": "apply plugin: 'com.android.library'",
        }
        result = collect(files, "tv/src/main/AndroidManifest.xml")
        self.assertEqual(result, ["android.permission.INTERNET"])

    def test_genuinely_permissionless_app_stays_empty(self) -> None:
        files = {
            "app/src/main/AndroidManifest.xml": manifest(),
            "app/build.gradle.kts": 'plugins { id("com.android.application") }',
        }
        self.assertEqual(collect(files, "app/src/main/AndroidManifest.xml"), [])
