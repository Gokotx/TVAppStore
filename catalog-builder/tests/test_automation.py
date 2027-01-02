from __future__ import annotations

import asyncio
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import automation_publish  # noqa: E402
import discover_all_sources  # noqa: E402
import refresh_catalog  # noqa: E402
from discovery.github_client import GitHubClient  # noqa: E402
from catalog_guard import (  # noqa: E402
    catalog_content_fingerprint,
    prune_legacy_baseline_apps,
    validate_publish_candidate,
)
from generator.catalog_generator import compute_content_hash  # noqa: E402


def _hash(catalog: dict) -> dict:
    catalog["contentHash"] = compute_content_hash(catalog)
    return catalog


def _app(app_id: str = "demo", *, package: str = "com.example.tv", asset_url: str = "https://dl.example/app.apk") -> dict:
    return {
        "id": app_id,
        "packageName": package,
        "name": app_id,
        "versionName": "1.0",
        "releases": [
            {
                "versionName": "1.0",
                "assets": [
                    {
                        "url": asset_url,
                        "fileName": "app.apk",
                        "sourceType": "github_release",
                        "sizeBytes": 10,
                    }
                ],
            }
        ],
        "sources": [
            {
                "type": "github",
                "url": "https://github.com/example/demo",
                "repoFullName": "example/demo",
            }
        ],
    }


def _catalog(version: int = 1, apps: list[dict] | None = None, *, algorithm: str = "alg-a") -> dict:
    payload = {
        "schemaVersion": 1,
        "catalogVersion": version,
        "generatedAt": "2026-12-31T00:00:00Z",
        "contentHash": "sha256:" + "0" * 64,
        "homeFeed": {
            "algorithm": algorithm,
            "generatedAt": "2026-12-31T00:00:00Z",
            "hero": [],
            "editorial": [],
            "charts": [],
            "media": [],
            "tools": [],
            "all": [],
        },
        "apps": apps or [],
    }
    return _hash(payload)


class TestCatalogFingerprint(unittest.TestCase):
    def test_ignores_version_and_timestamps_but_detects_home_feed_order(self) -> None:
        base = _catalog(1, [_app()])
        base["apps"][0]["sources"][0]["lastFetchedAt"] = "2026-12-30T00:00:00Z"
        base["apps"][0]["compatibility"] = {
            "level": "T1",
            "evidence": [{"detectedAt": "2026-12-30T00:00:00Z", "source": "manifest"}],
        }
        changed = json.loads(json.dumps(base))
        changed["catalogVersion"] = 9
        changed["generatedAt"] = "2026-12-31T12:00:00Z"
        changed["homeFeed"]["generatedAt"] = "2026-12-31T12:00:00Z"
        changed["apps"][0]["sources"][0]["lastFetchedAt"] = "2026-12-31T12:00:00Z"
        changed["apps"][0]["compatibility"]["evidence"][0]["detectedAt"] = "2026-12-31T12:00:00Z"
        self.assertEqual(catalog_content_fingerprint(base), catalog_content_fingerprint(changed))

        reordered = json.loads(json.dumps(base))
        reordered["homeFeed"]["all"] = ["demo"]
        self.assertNotEqual(catalog_content_fingerprint(base), catalog_content_fingerprint(reordered))


class TestPublishGuard(unittest.TestCase):
    def test_accepts_valid_incremental_candidate(self) -> None:
        baseline = _catalog(5, [_app()])
        candidate = _catalog(6, [_app()])
        self.assertEqual(validate_publish_candidate(candidate, baseline, validate_schema=False), [])

    def test_rejects_rollback_hash_mismatch_excluded_package_and_bad_urls(self) -> None:
        baseline = _catalog(5, [_app()])
        rollback = _catalog(5, [_app()])
        self.assertTrue(any("catalogVersion" in i for i in validate_publish_candidate(rollback, baseline, validate_schema=False)))

        bad_hash = _catalog(6, [_app()])
        bad_hash["contentHash"] = "sha256:" + "f" * 64
        self.assertTrue(any("contentHash" in i for i in validate_publish_candidate(bad_hash, baseline, validate_schema=False)))

        excluded = _catalog(6, [_app(package="com.ixigua.android.tv.bestv")])
        self.assertTrue(any("excluded package" in i for i in validate_publish_candidate(excluded, baseline, validate_schema=False)))

        http = _catalog(6, [_app(asset_url="http://dl.example/app.apk")])
        self.assertTrue(any("non-HTTPS" in i for i in validate_publish_candidate(http, baseline, validate_schema=False)))

        no_apk = _catalog(6, [])
        no_apk["apps"] = [_app()]
        no_apk["apps"][0]["releases"] = []
        _hash(no_apk)
        self.assertTrue(any("downloadable APK" in i for i in validate_publish_candidate(no_apk, baseline, validate_schema=False)))

    def test_rejects_invalid_or_out_of_sync_versions(self) -> None:
        baseline = _catalog(5, [_app()])

        missing_app = _catalog(6, [_app()])
        del missing_app["apps"][0]["versionName"]
        _hash(missing_app)
        self.assertTrue(any("missing versionName" in i for i in validate_publish_candidate(missing_app, baseline, validate_schema=False)))

        bad_release = _catalog(6, [_app()])
        bad_release["apps"][0]["releases"][0]["versionName"] = "develop"
        _hash(bad_release)
        self.assertTrue(any("invalid versionName" in i for i in validate_publish_candidate(bad_release, baseline, validate_schema=False)))

        unnormalized = _catalog(6, [_app()])
        unnormalized["apps"][0]["versionName"] = "v1.0"
        unnormalized["apps"][0]["releases"][0]["versionName"] = "v1.0"
        _hash(unnormalized)
        issues = validate_publish_candidate(unnormalized, baseline, validate_schema=False)
        self.assertTrue(any("not normalized" in i for i in issues))

        mismatch = _catalog(6, [_app()])
        mismatch["apps"][0]["releases"][0]["versionName"] = "2.0"
        _hash(mismatch)
        self.assertTrue(any("does not match newest release" in i for i in validate_publish_candidate(mismatch, baseline, validate_schema=False)))

        native = _catalog(6, [_app()])
        native["apps"][0]["versionName"] = "beta_150"
        native["apps"][0]["releases"][0]["versionName"] = "beta_150"
        _hash(native)
        self.assertEqual(validate_publish_candidate(native, baseline, validate_schema=False), [])

    def test_rejects_curated_hero_without_valid_icon(self) -> None:
        baseline = _catalog(5, [])
        hero = _app("smarttube")
        candidate = _catalog(6, [hero])
        issues = validate_publish_candidate(candidate, baseline, validate_schema=False)
        self.assertTrue(any("curated hero is missing a valid icon" in i for i in issues))
        hero["media"] = {"icon": "https://raw.githubusercontent.com/Gokotx/TVAppStore/main/catalog-assets/icons/smarttube.png"}
        _hash(candidate)
        self.assertEqual(validate_publish_candidate(candidate, baseline, validate_schema=False), [])

    def test_rejects_suspicious_app_count_drop(self) -> None:
        baseline = _catalog(5, [_app(f"a{i}") for i in range(10)])
        candidate = _catalog(6, [_app(f"a{i}") for i in range(8)])
        issues = validate_publish_candidate(candidate, baseline, validate_schema=False)
        self.assertTrue(any("app count dropped" in i for i in issues))

    def test_schema_validation_accepts_minimal_catalog(self) -> None:
        candidate = _catalog(2, [])
        self.assertEqual(validate_publish_candidate(candidate, None, validate_schema=True), [])

    def test_migration_cleanup_only_removes_known_legacy_low_download_apps(self) -> None:
        apps = [_app(f"a{i}") for i in range(5)]
        apps[0]["popularity"] = {"downloads": 99}
        apps[1]["popularity"] = {"downloads": 100}
        apps[2]["popularity"] = {"downloads": None}
        baseline = _catalog(5, apps)
        cleaned, pruned = prune_legacy_baseline_apps(baseline)
        self.assertEqual(pruned, 1)
        self.assertEqual([a["id"] for a in cleaned["apps"]], ["a1", "a2", "a3", "a4"])
        self.assertEqual(len(baseline["apps"]), 5)

        # After cleanup the normal drop guard still applies to the cleaned baseline.
        candidate = _catalog(6, [_app("a1")])
        issues = validate_publish_candidate(candidate, cleaned, validate_schema=False)
        self.assertTrue(any("app count dropped" in i for i in issues))


class TestPublishCli(unittest.TestCase):
    def test_noop_and_publish_flow(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            baseline_path = root / "baseline.json"
            candidate_path = root / "candidate.json"
            bootstrap_path = root / "bootstrap.json"
            baseline = _catalog(1, [], algorithm="alg-a")
            baseline_path.write_text(json.dumps(baseline), encoding="utf-8")
            bootstrap_path.write_text(json.dumps(baseline), encoding="utf-8")

            # Same content with a bumped version is treated as a no-op.
            noop = _catalog(2, [], algorithm="alg-a")
            candidate_path.write_text(json.dumps(noop), encoding="utf-8")
            code = automation_publish.main([
                "--candidate", str(candidate_path),
                "--baseline", str(baseline_path),
                "--bootstrap", str(bootstrap_path),
            ])
            self.assertEqual(code, 0)
            self.assertEqual(json.loads(bootstrap_path.read_text(encoding="utf-8"))["catalogVersion"], 1)

            # Real content change publishes atomically.
            changed = _catalog(2, [], algorithm="alg-b")
            candidate_path.write_text(json.dumps(changed), encoding="utf-8")
            code = automation_publish.main([
                "--candidate", str(candidate_path),
                "--baseline", str(baseline_path),
                "--bootstrap", str(bootstrap_path),
            ])
            self.assertEqual(code, 0)
            published = json.loads(bootstrap_path.read_text(encoding="utf-8"))
            self.assertEqual(published["catalogVersion"], 2)
            self.assertEqual(published["homeFeed"]["algorithm"], "alg-b")

            # Version rollback is refused and leaves bootstrap unchanged.
            rollback = _catalog(1, [], algorithm="alg-c")
            candidate_path.write_text(json.dumps(rollback), encoding="utf-8")
            code = automation_publish.main([
                "--candidate", str(candidate_path),
                "--baseline", str(bootstrap_path),
                "--bootstrap", str(bootstrap_path),
            ])
            self.assertEqual(code, 1)
            self.assertEqual(json.loads(bootstrap_path.read_text(encoding="utf-8"))["homeFeed"]["algorithm"], "alg-b")

    def test_cold_start_migration_allows_only_legacy_baseline_prune_drop(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            baseline_path = root / "baseline.json"
            candidate_path = root / "candidate.json"
            bootstrap_path = root / "bootstrap.json"
            baseline_apps = [_app(f"a{i}") for i in range(4)]
            for app in baseline_apps[2:]:
                app["popularity"] = {"downloads": 50}
            baseline = _catalog(5, baseline_apps)
            candidate = _catalog(6, [_app("a0"), _app("a1")])
            baseline_path.write_text(json.dumps(baseline), encoding="utf-8")
            bootstrap_path.write_text(json.dumps(baseline), encoding="utf-8")
            candidate_path.write_text(json.dumps(candidate), encoding="utf-8")

            # Schema shape is covered elsewhere; this test focuses on count-drop behavior.
            with mock.patch("catalog_guard.CatalogValidator"):
                # Without the migration flag, dropping 50% is still refused.
                code = automation_publish.main([
                    "--candidate", str(candidate_path),
                    "--baseline", str(baseline_path),
                    "--bootstrap", str(bootstrap_path),
                ])
                self.assertEqual(code, 1)
                self.assertEqual(json.loads(bootstrap_path.read_text(encoding="utf-8"))["catalogVersion"], 5)

                # With the explicit one-time migration flag, the legacy cleanup drop publishes.
                code = automation_publish.main([
                    "--candidate", str(candidate_path),
                    "--baseline", str(baseline_path),
                    "--bootstrap", str(bootstrap_path),
                    "--allow-legacy-baseline-prune",
                ])
                self.assertEqual(code, 0)
            published = json.loads(bootstrap_path.read_text(encoding="utf-8"))
            self.assertEqual(published["catalogVersion"], 6)
            self.assertEqual([a["id"] for a in published["apps"]], ["a0", "a1"])


class TestApiBudgetAndBatching(unittest.TestCase):
    def setUp(self) -> None:
        refresh_catalog.configure_api_budget(0)

    def tearDown(self) -> None:
        refresh_catalog.configure_api_budget(0)

    def test_budget_reserve_stops_requests_before_quota_is_gone(self) -> None:
        calls = {"n": 0}

        def handler(request: httpx.Request) -> httpx.Response:
            calls["n"] += 1
            return httpx.Response(200, json={}, headers={"x-ratelimit-remaining": "2"})

        refresh_catalog.configure_api_budget(2)
        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            first = refresh_catalog._api_get(client, "https://api.github.com/repos/a/b")
            self.assertIsNotNone(first)
            self.assertTrue(refresh_catalog.api_budget_exhausted())
            second = refresh_catalog._api_get(client, "https://api.github.com/repos/c/d")
            self.assertIsNone(second)
        self.assertEqual(calls["n"], 1)

    def test_task_marks_deferred_when_release_call_is_blocked_by_budget(self) -> None:
        calls = {"n": 0}

        def handler(request: httpx.Request) -> httpx.Response:
            calls["n"] += 1
            if request.url.path == "/repos/example/demo":
                return httpx.Response(
                    200,
                    json={"pushed_at": "2026-12-28T14:00:00Z", "default_branch": "main"},
                    headers={"etag": '"/repo-etag"', "x-ratelimit-remaining": "5"},
                )
            return httpx.Response(200, json=[])

        refresh_catalog.configure_api_budget(5)
        cache: dict = {}
        app = _app()
        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            result = refresh_catalog.task_refresh_app(app, client, refresh_releases=True, etag_cache=cache)
        self.assertTrue(result["deferred"])
        self.assertEqual(calls["n"], 1)

    def test_release_rate_limit_marks_app_deferred(self) -> None:
        def handler(request: httpx.Request) -> httpx.Response:
            if request.url.path == "/repos/example/demo":
                return httpx.Response(
                    200,
                    json={"pushed_at": "2026-12-28T14:00:00Z", "default_branch": "main"},
                    headers={"etag": '"/repo-etag"', "x-ratelimit-remaining": "5"},
                )
            return httpx.Response(
                403,
                json={"message": "rate limit"},
                headers={"x-ratelimit-remaining": "0", "x-ratelimit-reset": "9999999999"},
            )

        refresh_catalog.configure_api_budget(1)
        app = _app()
        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            result = refresh_catalog.task_refresh_app(app, client, refresh_releases=True, etag_cache={})
        self.assertTrue(result["deferred"])

    def test_select_refresh_apps_batches_only_cold_repos(self) -> None:
        apps = [
            _app("cold-a"),
            _app("warm-b"),
            {
                "id": "gitlab-c",
                "sources": [{"type": "gitlab", "url": "https://gitlab.com/example/c"}],
                "repository": "https://gitlab.com/example/c",
                "releases": [],
            },
            _app("cold-d"),
        ]
        apps[0]["sources"][0]["repoFullName"] = "example/cold-a"
        apps[1]["sources"][0]["repoFullName"] = "example/warm-b"
        apps[3]["sources"][0]["repoFullName"] = "example/cold-d"
        cache = {"example/warm-b": {"repoEtag": '"/etag"', "pushedAt": "2026-12-28T00:00:00Z"}}
        selected, skipped = refresh_catalog.select_refresh_apps(apps, cache, max_new_repos=1)
        self.assertEqual([a["id"] for a in selected], ["cold-a", "warm-b", "gitlab-c"])
        self.assertEqual(skipped, 1)

        selected_all, skipped_all = refresh_catalog.select_refresh_apps(apps, cache, max_new_repos=0)
        self.assertEqual(len(selected_all), 4)
        self.assertEqual(skipped_all, 0)


class TestDiscoveryRotation(unittest.TestCase):
    def test_max_queries_rotates_and_always_keeps_tvappstore_topic(self) -> None:
        seen: list[str] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append(str(request.url.params.get("q") or ""))
            return httpx.Response(200, json={"total_count": 0, "items": []})

        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            items = discover_all_sources.discover_github_candidates(
                client,
                keywords=["android tv"],
                topics=["android-tv", "tvappstore"],
                extra_queries=["TV in:readme"],
                max_pages=1,
                search_interval=0.0,
                search_workers=1,
                max_queries=2,
                query_offset=0,
            )
        self.assertEqual(items, [])
        self.assertEqual(len(seen), 2)
        self.assertTrue(any("topic:tvappstore" in q for q in seen))
        self.assertTrue(any("topic:android-tv" in q for q in seen))


class TestNetworkCredentialIsolation(unittest.TestCase):
    def test_gitlab_lookup_strips_github_authorization(self) -> None:
        seen: list[tuple[str, str | None]] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append((str(request.url), request.headers.get("authorization")))
            if "/api/v4/projects/" in request.url.path:
                return httpx.Response(200, json=[{"committed_date": "2026-12-27T15:33:19.000Z"}])
            return httpx.Response(404)

        with httpx.Client(
            headers={"Authorization": "Bearer github-secret"},
            transport=httpx.MockTransport(handler),
        ) as client:
            result = refresh_catalog.gitlab_latest_commit_timestamp(client, "group/project")
        self.assertEqual(result, "2026-12-27T15:33:19Z")
        self.assertTrue(seen)
        self.assertTrue(all(auth is None for _url, auth in seen), seen)

    def test_gitlab_redirect_strips_github_authorization(self) -> None:
        seen: list[tuple[str, str | None]] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append((str(request.url), request.headers.get("authorization")))
            if request.url.host == "gitlab.com":
                return httpx.Response(302, headers={"Location": "https://evil.example/steal"})
            return httpx.Response(404)

        with httpx.Client(
            headers={"Authorization": "Bearer github-secret"},
            follow_redirects=True,
            transport=httpx.MockTransport(handler),
        ) as client:
            result = refresh_catalog.gitlab_latest_commit_timestamp(client, "group/project")
        self.assertIsNone(result)
        self.assertTrue(any("evil.example" in url for url, _auth in seen), seen)
        self.assertTrue(all(auth is None for _url, auth in seen), seen)

    def test_fdroid_index_request_strips_authorization(self) -> None:
        seen: list[str | None] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen.append(request.headers.get("authorization"))
            return httpx.Response(200, json={"packages": {}})

        with tempfile.TemporaryDirectory() as tmp, \
                mock.patch.object(discover_all_sources, "BUILDER_DIR", Path(tmp)):
            with httpx.Client(
                headers={"Authorization": "Bearer github-secret"},
                transport=httpx.MockTransport(handler),
            ) as client:
                items = discover_all_sources.discover_fdroid_candidates(
                    client,
                    "https://f-droid.org/repo/index-v2.json",
                    "https://mirror.example/index-v2.json",
                )
        self.assertEqual(items, [])
        self.assertTrue(seen)
        self.assertTrue(all(auth is None for auth in seen), seen)

    def test_github_client_rejects_foreign_or_cleartext_absolute_url(self) -> None:
        calls: list[httpx.Request] = []

        def handler(request: httpx.Request) -> httpx.Response:
            calls.append(request)
            return httpx.Response(200, json={})

        client = GitHubClient(token="github-secret", transport=httpx.MockTransport(handler))
        for target in (
            "https://evil.example/steal",
            "https://api.github.com.evil.example/steal",
            "http://api.github.com/rate_limit",
            "https://api.github.com@evil.example/steal",
        ):
            with self.assertRaises(ValueError, msg=target):
                asyncio.run(client.get_json(target))
        self.assertEqual(calls, [])

        data, _headers, status = asyncio.run(client.get_json("https://api.github.com/rate_limit"))
        self.assertEqual(status, 200)
        self.assertEqual(data, {})
        self.assertEqual(calls[0].headers.get("authorization"), "Bearer github-secret")


if __name__ == "__main__":
    unittest.main()
