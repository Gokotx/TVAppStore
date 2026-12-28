from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import bilingual as b  # noqa: E402


class TestBilingualHelpers(unittest.TestCase):
    def test_contains_cjk(self) -> None:
        self.assertTrue(b.contains_cjk("中文"))
        self.assertFalse(b.contains_cjk("English"))
        self.assertFalse(b.contains_cjk(""))
        self.assertFalse(b.contains_cjk(None))

    def test_fdroid_text_uses_exact_language_keys_only(self) -> None:
        self.assertEqual(
            b.fdroid_text({"zh-CN": "中文", "en-US": "English", "de-DE": "Deutsch"}),
            ("中文", "English"),
        )
        self.assertEqual(b.fdroid_text({"de-DE": "Deutsch", "en-GB": "English"}), ("English", "English"))
        self.assertEqual(b.fdroid_text({"de-DE": "Deutsch"}), ("Deutsch", None))
        self.assertEqual(b.fdroid_text({"zh-CN": "只有中文"}), ("只有中文", None))
        # CJK in the English slot is never accepted as English copy.
        self.assertEqual(b.fdroid_text({"en-US": "中文错误", "zh-Hans": "中文"}), ("中文", None))
        self.assertEqual(b.fdroid_text(None, "fallback"), ("fallback", None))

    def test_resolve_fields(self) -> None:
        self.assertEqual(b.resolve_fields("", "English", "fb"), ("English", "English"))
        self.assertEqual(b.resolve_fields("中文", "English", "fb"), ("中文", "English"))
        self.assertEqual(b.resolve_fields("中文", "", "fb"), ("中文", None))
        self.assertEqual(b.resolve_fields("", "", "fb"), ("fb", "fb"))
        self.assertEqual(b.resolve_fields("", "英文里混中文", "fb"), ("英文里混中文", None))

    def test_english_companion(self) -> None:
        self.assertEqual(b.english_companion("CastBay", "CastBay"), "CastBay")
        self.assertEqual(b.english_companion("映湾投屏 CastBay", "CastBay"), "CastBay")
        self.assertIsNone(b.english_companion("映湾投屏 CastBay", None))
        self.assertEqual(b.english_companion("OnlyEnglish", None), "OnlyEnglish")

    def test_apply_bilingual_sources_fdroid_castbay_style(self) -> None:
        app = {
            "name": "CastBay 映湾投屏",
            "nameEn": "CastBay 映湾投屏",
            "summary": "中文摘要",
            "description": "中文描述",
        }
        meta = {
            "name": {"en-US": "CastBay", "zh-CN": "映湾投屏 CastBay", "de-DE": "CastBay DE"},
            "summary": {"en-US": "AirPlay receiver", "zh-CN": "投屏接收器"},
            "description": {"en-US": "<p>English description text here</p>", "zh-CN": "<p>中文描述文本</p>"},
        }
        b.apply_bilingual_sources(app, fd_meta=meta)
        self.assertEqual(app["name"], "CastBay 映湾投屏")
        self.assertEqual(app["nameEn"], "CastBay")
        self.assertEqual(app["summary"], "中文摘要")
        self.assertEqual(app["summaryEn"], "AirPlay receiver")
        self.assertEqual(app["description"], "中文描述")
        self.assertEqual(app["descriptionEn"], "English description text here")

    def test_apply_bilingual_sources_github_readmes(self) -> None:
        app = {
            "name": "MyApp",
            "nameEn": "MyApp",
            "summary": "An open source TV app",
            "description": "Old English desc " * 5,
        }
        b.apply_bilingual_sources(
            app,
            zh_readme="这是一个面向安卓电视的开源应用，支持遥控器操作、直播与本地播放。",
            en_readme="MyApp is an open-source app for Android TV with remote support and local playback.",
        )
        self.assertEqual(app["name"], "MyApp")
        self.assertEqual(app["nameEn"], "MyApp")
        self.assertEqual(app["summary"], "An open source TV app")
        self.assertEqual(app["summaryEn"], "An open source TV app")
        self.assertTrue(app["description"].startswith("这是一个"))
        self.assertTrue(app["descriptionEn"].startswith("MyApp is an open-source"))

    def test_apply_bilingual_sources_keeps_missing_language_null(self) -> None:
        app = {"name": "新应用", "nameEn": "", "summary": "中文简介", "description": ""}
        b.apply_bilingual_sources(app, en_readme="A brand new application for Android TV devices with many features.")
        self.assertEqual(app["name"], "新应用")
        self.assertIsNone(app["nameEn"])
        self.assertEqual(app["summary"], "中文简介")
        # No English summary source, so the English README's first paragraph is used.
        self.assertEqual(app["summaryEn"], "A brand new application for Android TV devices with many features.")
        self.assertTrue(app["description"].startswith("A brand new"))
        self.assertEqual(app["descriptionEn"], app["description"])

        # Chinese README only: nothing English to fill summaryEn/descriptionEn with.
        app_zh = {"name": "应用", "nameEn": None, "summary": "中文简介", "description": ""}
        b.apply_bilingual_sources(
            app_zh, zh_readme="这是一个只提供中文说明的电视应用，支持直播与本地播放。\n\n第二段。"
        )
        self.assertEqual(app_zh["summary"], "中文简介")
        self.assertIsNone(app_zh["summaryEn"])
        self.assertIsNone(app_zh["descriptionEn"])
        self.assertTrue(app_zh["description"].startswith("这是一个"))

    def test_intro_summary(self) -> None:
        intro = "**A calm home screen for Android TV.**\n\nA home screen modeled on Apple TV, with no ads."
        self.assertEqual(b.intro_summary(intro), "A calm home screen for Android TV.")
        self.assertEqual(b.intro_summary("这是一个中文段落，不应该被当作英文摘要使用。"), "")
        self.assertEqual(b.intro_summary(""), "")
        long_text = "word " * 60
        shortened = b.intro_summary(long_text, max_chars=50)
        self.assertLessEqual(len(shortened), 50)
        self.assertTrue(shortened.endswith("…"))
        self.assertNotIn(" …", shortened)

    def test_extract_readme_intro_skips_link_definitions(self) -> None:
        readme = (
            "# Animeko\n\n"
            "[dmhy]: http://www.dmhy.org/\n"
            "[Bangumi]: http://bangumi.tv\n\n"
            "Animeko is a cross-platform anime tracker and player for Android TV and desktop.\n"
        )
        intro = b.extract_readme_intro(readme)
        self.assertTrue(intro.startswith("Animeko is a cross-platform"), intro)
        self.assertNotIn("dmhy", intro)

    def test_fetch_github_readme_texts_tree_mode_skips_missing_branch(self) -> None:
        import httpx

        raw_calls: list[str] = []

        def handler(request: httpx.Request) -> httpx.Response:
            path = request.url.path
            if path.endswith("/git/trees/main"):
                return httpx.Response(404, json={"message": "Not Found"})
            if path.endswith("/git/trees/master"):
                return httpx.Response(
                    200,
                    json={
                        "tree": [
                            {"path": "README.zh.md", "type": "blob"},
                            {"path": "README.md", "type": "blob"},
                            {"path": "src", "type": "tree"},
                        ]
                    },
                )
            if path.endswith("/master/README.zh.md"):
                raw_calls.append("zh")
                return httpx.Response(
                    200,
                    text="这是一个中文说明文档，介绍应用的功能和使用方法，包含直播、本地播放与节目单管理，并支持自定义源。",
                )
            if path.endswith("/master/README.md"):
                raw_calls.append("en")
                return httpx.Response(200, text="A short English introduction that describes this application for Android TV devices.")
            raw_calls.append("unexpected:" + path)
            return httpx.Response(404)

        transport = httpx.MockTransport(handler)
        with httpx.Client(transport=transport) as client, httpx.Client(transport=transport) as api_client:
            result = b.fetch_github_readme_texts(client, "owner/repo", timeout=2.0, api_client=api_client)
        self.assertEqual(result["branch"], "master")
        self.assertTrue(result["en"])
        self.assertTrue(result["zh"])
        self.assertEqual(raw_calls, ["zh", "en"])

    def test_github_readme_intros_rejects_wrong_language(self) -> None:
        zh, en = b.github_readme_intros(
            "# X\n\nMyApp is a great application for Android TV with remote control support and more.", None
        )
        self.assertEqual(zh, "")
        self.assertTrue(en.startswith("MyApp is"))

        zh, en = b.github_readme_intros(None, "# 标题\n\n这是一个安卓电视应用，支持遥控器操作和直播播放。")
        self.assertTrue(zh.startswith("这是一个"))
        self.assertEqual(en, "")

        zh, en = b.github_readme_intros(
            "# T\n\nAn English README with one 中文 mention and plenty of other English words here.", None
        )
        self.assertEqual(zh, "")
        self.assertTrue(en)

        # README.md written in Chinese is treated as the Chinese candidate.
        zh, en = b.github_readme_intros(
            "# 标题\n\n这是一个中文编写的安卓电视播放器，支持直播和本地视频播放功能。", None
        )
        self.assertTrue(zh)
        self.assertEqual(en, "")


if __name__ == "__main__":
    unittest.main()
