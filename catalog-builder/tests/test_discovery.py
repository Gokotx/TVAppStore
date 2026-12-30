from __future__ import annotations

import sys
import unittest
from pathlib import Path

import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import discover_all_sources as d  # noqa: E402


def _repo_item(full_name: str, stars: int = 50, pushed_at: str = "2026-12-20T00:00:00Z") -> dict:
    owner, name = full_name.split("/", 1)
    return {
        "full_name": full_name,
        "name": name,
        "owner": {"login": owner},
        "description": "Android TV app",
        "html_url": f"https://github.com/{full_name}",
        "default_branch": "main",
        "stargazers_count": stars,
        "forks_count": 1,
        "license": None,
        "pushed_at": pushed_at,
        "updated_at": pushed_at,
        "language": "Kotlin",
        "topics": [],
        "fork": False,
        "archived": False,
    }


class TestDiscoveryHelpers(unittest.TestCase):
    def test_has_tv_hint_recognises_chinese_and_topics(self) -> None:
        self.assertTrue(d.has_tv_hint({"name": "myDV", "description": "保持深呼吸！", "topics": ["android-tv-app"]}))
        self.assertTrue(d.has_tv_hint({"name": "x", "description": "电视直播软件", "topics": []}))
        self.assertTrue(d.has_tv_hint({"name": "x", "description": "", "topics": ["android-tv"]}))
        self.assertFalse(d.has_tv_hint({"name": "myHotpot", "description": "火锅火锅一锅煮！", "topics": ["material-3-expressive"]}))
        self.assertFalse(d.has_tv_hint({"name": "sidebar", "description": "A docs sidebar", "topics": []}))

    def test_owner_sibling_filter(self) -> None:
        base = {"full_name": "o/r", "updated_at": "2026-12-01T00:00:00Z", "stargazers_count": 150}
        self.assertTrue(d._is_owner_sibling({**base, "name": "myDV", "description": "保持深呼吸！", "topics": ["android-tv-app"]}))
        # A popular sibling with no English keyword is still kept (e.g. myHotpot / myLauncher).
        self.assertTrue(d._is_owner_sibling({**base, "name": "myHotpot", "description": "火锅", "topics": [], "stargazers_count": 154}))
        self.assertFalse(d._is_owner_sibling({**base, "name": "tiny", "description": "whatever", "topics": [], "stargazers_count": 3}))
        self.assertFalse(d._is_owner_sibling({**base, "name": "myDV", "description": "tv", "topics": [], "stargazers_count": 0}))
        self.assertTrue(d._is_owner_sibling({**base, "name": "myDV", "description": "player", "topics": ["android-tv"], "stargazers_count": 1}))
        self.assertTrue(d._is_owner_sibling({**base, "name": "myDV", "description": "tv", "topics": [], "stargazers_count": 49}))
        self.assertTrue(d._is_owner_sibling({**base, "name": "plain", "description": "whatever", "topics": [], "stargazers_count": 10}))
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
        high_signal = " ".join(cfg.get("high_signal_queries") or [])
        self.assertIn("LEANBACK_LAUNCHER", high_signal)
        self.assertIn("android.software.leanback", high_signal)
        self.assertNotIn("android", cfg["topics"])

    def test_search_scopes_freshness_and_follows_deep_pages(self) -> None:
        seen_queries: list[tuple[str, int]] = []

        def handler(request: httpx.Request) -> httpx.Response:
            q = request.url.params.get("q", "")
            page = int(request.url.params.get("page", "1"))
            seen_queries.append((q, page))
            pages = {
                1: [_repo_item("o/a"), _repo_item("o/a2")],
                2: [_repo_item("o/b"), _repo_item("o/b2")],
                3: [_repo_item("o/c")],
            }
            return httpx.Response(200, json={"total_count": 5, "items": pages.get(page, [])})

        client = httpx.Client(transport=httpx.MockTransport(handler))
        candidates = d.discover_github_candidates(
            client,
            ["android tv"],
            [],
            per_page=2,
            max_pages=3,
            search_interval=0.0,
            expand_owners=False,
        )
        self.assertEqual({c["repoFullName"] for c in candidates}, {"o/a", "o/a2", "o/b", "o/b2", "o/c"})
        self.assertEqual([p for _, p in seen_queries], [1, 2, 3])
        self.assertIn("archived:false", seen_queries[0][0])
        self.assertIn("pushed:>", seen_queries[0][0])
        self.assertIn("in:name,description", seen_queries[0][0])

    def test_discovery_keeps_repos_regardless_of_stars(self) -> None:
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={
                    "total_count": 3,
                    "items": [
                        _repo_item("o/ok", stars=50),
                        _repo_item("o/low", stars=49),
                        _repo_item("o/zero", stars=0),
                    ],
                },
            )

        client = httpx.Client(transport=httpx.MockTransport(handler))
        candidates = d.discover_github_candidates(
            client,
            ["android tv"],
            [],
            per_page=10,
            max_pages=1,
            search_interval=0.0,
            expand_owners=False,
        )
        self.assertEqual([c["repoFullName"] for c in candidates], ["o/ok", "o/low", "o/zero"])
        self.assertFalse(hasattr(d, "MIN_GITHUB_STARS"))

    def test_broad_query_is_split_by_stars_to_reach_mid_tail_projects(self) -> None:
        queries: list[str] = []

        def handler(request: httpx.Request) -> httpx.Response:
            q = request.url.params.get("q", "")
            queries.append(q)
            if "stars:" not in q:
                return httpx.Response(200, json={"total_count": 1500, "items": [_repo_item("top/only", stars=99999)]})
            if "stars:500..999" in q:
                return httpx.Response(200, json={"total_count": 1, "items": [_repo_item("TT-csk/childhood-arcade", stars=502)]})
            return httpx.Response(200, json={"total_count": 0, "items": []})

        client = httpx.Client(transport=httpx.MockTransport(handler))
        candidates = d.discover_github_candidates(
            client,
            ["android tv"],
            [],
            per_page=10,
            max_pages=10,
            search_interval=0.0,
            expand_owners=False,
        )
        self.assertEqual([c["repoFullName"] for c in candidates], ["TT-csk/childhood-arcade"])
        self.assertTrue(any("stars:500..999" in q for q in queries))
        self.assertTrue(all("archived:false" in q and "pushed:>" in q for q in queries))
