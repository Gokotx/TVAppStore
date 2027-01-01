from __future__ import annotations

import struct
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import httpx  # noqa: E402

import media as m  # noqa: E402


def png(w: int, h: int) -> bytes:
    return b"\x89PNG\r\n\x1a\n" + struct.pack(">I", 13) + b"IHDR" + struct.pack(">II", w, h) + b"\x08\x06\x00\x00\x00" + b"\x00" * 8


RAW = "https://raw.githubusercontent.com/owner/repo/main/"


def make_client(files: dict[str, tuple[int, int]]) -> httpx.Client:
    def handler(request: httpx.Request) -> httpx.Response:
        url = str(request.url)
        if url in files:
            w, h = files[url]
            return httpx.Response(200, content=png(w, h))
        return httpx.Response(404)

    return httpx.Client(transport=httpx.MockTransport(handler))


class TestUrlHelpers(unittest.TestCase):
    def test_is_avatar_url(self) -> None:
        self.assertTrue(m.is_avatar_url("https://github.com/mytv-android.png?size=256"))
        self.assertTrue(m.is_avatar_url("https://github.com/foo.png"))
        self.assertFalse(m.is_avatar_url("https://raw.githubusercontent.com/foo/bar/main/icon.png"))
        self.assertFalse(m.is_avatar_url(None))

    def test_resolve_repo_url(self) -> None:
        self.assertEqual(m.resolve_repo_url("./screenshots/tv.png", "owner/repo", "main"), RAW + "screenshots/tv.png")
        self.assertEqual(m.resolve_repo_url("img/a%20b.jpg", "o/r", "dev"), "https://raw.githubusercontent.com/o/r/dev/img/a%20b.jpg")
        self.assertEqual(m.resolve_repo_url("https://github.com/o/r/blob/dev/shots/1.png", "o/r", "main"), "https://raw.githubusercontent.com/o/r/dev/shots/1.png")
        self.assertEqual(m.resolve_repo_url("https://example.com/x.png", "o/r", "main"), "https://example.com/x.png")
        self.assertIsNone(m.resolve_repo_url("data:image/png;base64,AAA", "o/r", "main"))
        self.assertIsNone(m.resolve_repo_url("../outside.png", "o/r", "main"))

    def test_readme_image_urls_markdown_html_relative_in_order(self) -> None:
        readme = (
            "# App\n"
            "![badge](https://img.shields.io/badge/a-b-red.svg)\n"
            '<p><img src="./img/banner.png" width="100%"/></p>\n'
            "<picture><source srcset='screenshots/a.webp 1x, screenshots/b.webp 2x'><img src='screenshots/a.webp'></picture>\n"
            "![shot](https://github.com/owner/repo/blob/main/shots/c.png)\n"
        )
        urls = m.readme_image_urls(readme, "owner/repo", "main")
        self.assertEqual(
            urls,
            [
                "https://img.shields.io/badge/a-b-red.svg",
                RAW + "img/banner.png",
                RAW + "screenshots/a.webp",
                RAW + "shots/c.png",
            ],
        )

    def test_is_preview_candidate(self) -> None:
        self.assertFalse(m.is_preview_candidate("https://img.shields.io/badge/x-y-red.svg"))
        self.assertFalse(m.is_preview_candidate("https://raw.githubusercontent.com/o/r/main/logo.svg"))
        self.assertFalse(m.is_preview_candidate("https://api.star-history.com/chart?repos=x"))
        self.assertFalse(m.is_preview_candidate("https://raw.githubusercontent.com/o/r/main/README.md"))
        self.assertTrue(m.is_preview_candidate(RAW + "screenshots/tv.png"))

    def test_tree_image_candidates(self) -> None:
        tree = [
            "screenshots/tv.png",
            "screenshots/phone.png",
            "img/banner.png",
            "img/logo.png",
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
            "app/src/main/res/drawable/tv_bg.png",
            "docs/preview/1.jpg",
            "node_modules/x/screenshot.png",
            "Fastlane/metadata/android/en-US/images/featureGraphic.png",
        ]
        banners, shots, icons = m.tree_image_candidates(tree, "owner/repo", "main")
        self.assertEqual(banners, [RAW + "img/banner.png"])
        self.assertIn(RAW + "screenshots/tv.png", shots)
        self.assertIn(RAW + "screenshots/phone.png", shots)
        self.assertIn(RAW + "docs/preview/1.jpg", shots)
        self.assertNotIn(RAW + "img/logo.png", shots)
        self.assertNotIn(RAW + "app/src/main/res/drawable/tv_bg.png", shots)
        self.assertNotIn(RAW + "node_modules/x/screenshot.png", shots)
        self.assertEqual(icons[0], RAW + "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png")
        self.assertIn(RAW + "img/logo.png", icons)

    def test_icon_candidates_allow_dir_tokens_build_and_github_paths(self) -> None:
        tree = [
            "smartyoutubetv/src/main/res/mipmap-nodpi/ic_launcher_main.png",
            "build/icon.png",
            ".github/assets/icon.png",
            "build/generated/icon.png",
            "vendor/third_party/icon.png",
            "app/src/main/res/mipmap-xhdpi/quiettv_launcher.png",
        ]
        _banners, _shots, icons = m.tree_image_candidates(tree, "owner/repo", "main")
        self.assertIn(RAW + "smartyoutubetv/src/main/res/mipmap-nodpi/ic_launcher_main.png", icons)
        self.assertIn(RAW + "build/icon.png", icons)
        self.assertIn(RAW + ".github/assets/icon.png", icons)
        self.assertIn(RAW + "app/src/main/res/mipmap-xhdpi/quiettv_launcher.png", icons)
        self.assertNotIn(RAW + "build/generated/icon.png", icons)
        self.assertNotIn(RAW + "vendor/third_party/icon.png", icons)


class TestFindMedia(unittest.TestCase):
    def test_readme_html_relative_images_become_previews_and_icon_comes_from_tree(self) -> None:
        files = {
            RAW + "screenshots/tv.png": (1920, 1080),
            RAW + "screenshots/phone.png": (1080, 2400),
            RAW + "img/home.jpg": (1280, 720),
            RAW + "img/banner.png": (1280, 720),
            RAW + "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png": (192, 192),
        }
        readme = (
            '<img src="./screenshots/tv.png" width="100%"/>\n'
            '<img src="img/banner.png" width="100%"/>\n'
            '<img src="img/home.jpg"/>\n'
            "![phone](screenshots/phone.png)\n"
            "![badge](https://img.shields.io/badge/x-y-red.svg)\n"
        )
        tree = [
            "screenshots/tv.png", "screenshots/phone.png", "img/home.jpg", "img/banner.png",
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
        ]
        with make_client(files) as client:
            result = m.find_media(client, "owner/repo", "main", readme, "com.example", {}, tree_paths=tree)
        self.assertEqual(result["icon"], RAW + "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png")
        self.assertEqual(result["banner"], RAW + "img/banner.png")
        self.assertEqual(result["tile"], RAW + "img/banner.png")
        self.assertEqual(result["hero"], RAW + "img/banner.png")
        self.assertEqual([s["url"] for s in result["screenshots"]], [RAW + "screenshots/tv.png", RAW + "img/home.jpg"])
        self.assertEqual(result["screenshots"][0]["width"], 1920)

    def test_missing_icon_is_none_and_never_avatar(self) -> None:
        files = {RAW + "screenshots/tv.png": (1920, 1080)}
        with make_client(files) as client:
            result = m.find_media(
                client, "owner/repo", "main", "![tv](screenshots/tv.png)", "com.example",
                {"com.example": {"icon": "https://github.com/owner.png?size=256"}}, tree_paths=["screenshots/tv.png"],
            )
        self.assertIsNone(result["icon"])
        for value in (result["icon"], result["tile"], result["banner"], result["hero"]):
            self.assertFalse(m.is_avatar_url(value))
        self.assertEqual(result["banner"], RAW + "screenshots/tv.png")

    def test_tv_previews_rank_before_phone_and_desktop(self) -> None:
        self.assertEqual(m.device_rank("https://raw.test/main/img/tv/home.png"), 0)
        self.assertEqual(m.device_rank("https://raw.test/main/screenshots/1.png"), 1)
        self.assertEqual(m.device_rank("https://raw.test/main/img/phone/other/Screenshot_1.png"), 2)
        self.assertEqual(m.device_rank("https://raw.test/main/.readme/images/features/pc-home.png"), 2)
        tree = ["img/phone/1.png", "img/pad/2.png", "screenshots/a.png", "img/tv/3.png", "assets/images/default_wallpaper.jpg"]
        files = {
            RAW + "img/phone/1.png": (1920, 1080),
            RAW + "img/pad/2.png": (1920, 1080),
            RAW + "screenshots/a.png": (1920, 1080),
            RAW + "img/tv/3.png": (1920, 1080),
            RAW + "assets/images/default_wallpaper.jpg": (1920, 1080),
        }
        with make_client(files) as client:
            result = m.find_media(client, "owner/repo", "main", "", "com.example", {}, tree_paths=tree)
        self.assertEqual(
            [s["url"] for s in result["screenshots"]],
            [RAW + "img/tv/3.png", RAW + "screenshots/a.png", RAW + "img/pad/2.png", RAW + "img/phone/1.png"],
        )

    def test_icon_candidates_prefer_main_and_android_resources(self) -> None:
        tree = [
            "smartyoutubetv/src/beta/res/mipmap-nodpi/ic_launcher_main.png",
            "smartyoutubetv/src/main/res/mipmap-nodpi/ic_launcher_main.png",
            "phone-web/public/assets/quiettv-assistant-launcher.png",
            "app/src/main/res/drawable-nodpi/quiettv_launcher.png",
        ]
        _banners, _shots, icons = m.tree_image_candidates(tree, "owner/repo", "main")
        self.assertEqual(
            icons[0],
            RAW + "smartyoutubetv/src/main/res/mipmap-nodpi/ic_launcher_main.png",
        )
        self.assertLess(
            icons.index(RAW + "app/src/main/res/drawable-nodpi/quiettv_launcher.png"),
            icons.index(RAW + "phone-web/public/assets/quiettv-assistant-launcher.png"),
        )

    def test_no_artwork_stays_empty(self) -> None:
        with make_client({}) as client:
            result = m.find_media(client, "owner/repo", "main", "no images here", "com.example", {}, tree_paths=[])
        self.assertEqual(result, {"icon": None, "tile": None, "banner": None, "hero": None, "screenshots": []})

    def test_icon_probe_reaches_past_first_five_non_square_candidates(self) -> None:
        tree = [f"icon/ic_launcher_{i:02d}.png" for i in range(1, 7)]
        files = {RAW + f"icon/ic_launcher_{i:02d}.png": (480, 270) for i in range(1, 6)}
        files[RAW + "icon/ic_launcher_06.png"] = (192, 192)
        with make_client(files) as client:
            result = m.find_media(client, "owner/repo", "main", "", "com.example", {}, tree_paths=tree)
        self.assertEqual(result["icon"], RAW + "icon/ic_launcher_06.png")
