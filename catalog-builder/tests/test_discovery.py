from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import discover_all_sources as d  # noqa: E402


class TestDiscoveryHelpers(unittest.TestCase):
    def test_has_tv_hint_recognises_chinese_and_topics(self) -> None:
        self.assertTrue(d.has_tv_hint({"name": "myDV", "description": "保持深呼吸！", "topics": ["android-tv-app"]}))
        self.assertTrue(d.has_tv_hint({"name": "x", "description": "电视直播软件", "topics": []}))
        self.assertTrue(d.has_tv_hint({"name": "x", "description": "", "topics": ["android-tv"]}))
        self.assertFalse(d.has_tv_hint({"name": "myHotpot", "description": "火锅火锅一锅煮！", "topics": ["material-3-expressive"]}))
        self.assertFalse(d.has_tv_hint({"name": "sidebar", "description": "A docs sidebar", "topics": []}))

    def test_owner_sibling_filter(self) -> None:
        base = {"full_name": "o/r", "updated_at": "2026-12-01T00:00:00Z", "stargazers_count": 50}
        self.assertTrue(d._is_owner_sibling({**base, "name": "myDV", "description": "保持深呼吸！", "topics": ["android-tv-app"]}))
        # A popular sibling with no English keyword is still kept (e.g. myHotpot / myLauncher).
        self.assertTrue(d._is_owner_sibling({**base, "name": "myHotpot", "description": "火锅", "topics": [], "stargazers_count": 154}))
        self.assertFalse(d._is_owner_sibling({**base, "name": "tiny", "description": "whatever", "topics": [], "stargazers_count": 3}))
        self.assertFalse(d._is_owner_sibling({**base, "name": "myDV", "description": "tv", "topics": [], "fork": True}))
        self.assertFalse(d._is_owner_sibling({**base, "name": "myDV", "description": "tv", "topics": [], "archived": True}))
        self.assertFalse(d._is_owner_sibling({**base, "name": "old", "description": "tv", "topics": [], "updated_at": "2019-01-01T00:00:00Z"}))

    def test_candidate_from_repo_keeps_topics_and_language(self) -> None:
        item = {
            "full_name": "mytv-android/myDV",
            "name": "myDV",
            "description": "保持深呼吸！",
            "html_url": "https://github.com/mytv-android/myDV",
            "default_branch": "main",
            "stargazers_count": 2417,
            "forks_count": 113,
            "license": None,
            "updated_at": "2026-12-26T01:49:25Z",
            "language": None,
            "topics": ["android-tv-app", "video"],
            "fork": False,
        }
        cand = d.candidate_from_repo(item)
        self.assertEqual(cand["repoFullName"], "mytv-android/myDV")
        self.assertEqual(cand["topics"], ["android-tv-app", "video"])
        self.assertEqual(cand["stars"], 2417)

    def test_configured_queries_cover_chinese_and_android_tv_app_topic(self) -> None:
        cfg = d.load_yaml(d.CONFIG_DIR / "keywords.yaml")
        self.assertIn("android-tv-app", cfg["topics"])
        self.assertIn("fire-tv", cfg["topics"])
        extra = " ".join(cfg.get("extra_queries") or [])
        self.assertIn("电视直播", extra)
        self.assertIn("机顶盒", extra)
        self.assertIn("TV版", extra)
        self.assertIn("fire tv", cfg["keywords"])
