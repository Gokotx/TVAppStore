"""Refresh catalog timestamps and APK variant metadata from source repositories.

- updatedAt becomes the application's own repository last update time:
  GitHub repo pushed_at, or GitLab default-branch latest commit date. It is
  never the catalog fetch time and never the GitHub search metadata updated_at.
- Release APK lists are refreshed from the repository's live releases so
  architecture / Android-version variants are no longer truncated.
- Each GitHub APK's real minSdkVersion, targetSdkVersion and native ABIs are read
  from its manifest and lib/ entries with HTTP Range requests (no full download,
  no guessed values). Assets that cannot be inspected keep their existing values.

Run with GITHUB_TOKEN in the environment for the GitHub API. HTTPS_PROXY is
honoured automatically by httpx.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import json
import os
import re
import sys
import tempfile
import threading
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any
from urllib.parse import quote

import httpx

BUILDER_DIR = Path(__file__).resolve().parent
ROOT = BUILDER_DIR.parent
DEFAULT_CATALOG = BUILDER_DIR / "output" / "catalog.json"
DEFAULT_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"
DEFAULT_ETAG_CACHE = BUILDER_DIR / "output" / "github_etag_cache.json"

# GitHub API quota guard shared by all worker threads.
# Set when GitHub reports remaining=0 so queued workers fail fast instead of sleeping.
_RATE_LIMIT_LOCK = threading.Lock()
_RATE_LIMIT_UNTIL = 0.0
_RATE_REMAINING: int | None = None
_MIN_REMAINING = 0
_BUDGET_EXHAUSTED = False

sys.path.insert(0, str(BUILDER_DIR))
from catalog_guard import catalog_content_fingerprint  # noqa: E402
from apk_remote import read_remote_apk_metadata  # noqa: E402
from download_stats import (  # noqa: E402
    MIN_DOWNLOADS,
    app_below_min_downloads,
    apply_download_total,
    normalize_download_count,
)
from fetch_real_catalog import detect_abis, parse_digest  # noqa: E402
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from home_feed import apply_home_feed, curated_hero_ids, has_downloadable_apk  # noqa: E402
from pinyin_utils import fill_catalog_pinyin  # noqa: E402
from version_utils import (  # noqa: E402
    latest_release_version_name,
    normalize_catalog_versions,
    packages_match,
    release_version_name,
)
from official_site_apps import (  # noqa: E402
    DEFAULT_REPORT_JSON,
    DEFAULT_REPORT_MD,
    update_catalog_with_official_sites,
)
from recommendation_metrics import (  # noqa: E402
    DEFAULT_METRICS_PATH,
    DEFAULT_SNAPSHOTS_PATH,
    load_recommendation_metrics,
    read_json,
    write_json_atomic,
)
from metadata_refresh import (  # noqa: E402
    METADATA_REFRESH_VERSION,
    apply_repo_metadata,
    latest_release_asset_url,
    now_iso as metadata_now_iso,
    refresh_app_metadata_content,
)

GITHUB_REPO_RE = re.compile(r"github\.com[/:]([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)", re.IGNORECASE)
GITLAB_REPO_RE = re.compile(r"gitlab\.com/([A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)+)", re.IGNORECASE)
MAX_RELEASE_APK_ASSETS = 32


def github_repo_from_app(app: dict[str, Any]) -> str | None:
    for src in app.get("sources") or []:
        if src.get("type") != "github":
            continue
        repo = src.get("repoFullName") or src.get("sourceId")
        if isinstance(repo, str) and "/" in repo:
            return repo.strip().strip("/").removesuffix(".git")
    for field in ("repository", "website"):
        value = app.get(field)
        if isinstance(value, str):
            m = GITHUB_REPO_RE.search(value.strip())
            if m:
                return m.group(1).rstrip("/").removesuffix(".git")
    return None


def gitlab_project_from_app(app: dict[str, Any]) -> str | None:
    value = app.get("repository")
    if not isinstance(value, str):
        return None
    m = GITLAB_REPO_RE.search(value.strip())
    if not m:
        return None
    return m.group(1).rstrip("/").removesuffix(".git")


def _public_get(client: httpx.Client, url: str, **kwargs: Any) -> httpx.Response | None:
    """GET a non-GitHub URL without forwarding the client's Authorization header.

    The shared API client carries a GitHub token; GitLab must never receive it.
    This also bypasses the GitHub quota tracker, which must only observe GitHub responses.
    """
    request = client.build_request("GET", url, **kwargs)
    request.headers.pop("Authorization", None)
    request.headers.pop("authorization", None)
    try:
        return client.send(request)
    except httpx.HTTPError:
        return None


def gitlab_latest_commit_timestamp(client: httpx.Client, project: str) -> str | None:
    """Latest default-branch commit on GitLab: API first, then public Atom feed."""
    resp = _public_get(
        client,
        f"https://gitlab.com/api/v4/projects/{quote(project, safe='')}/repository/commits",
        params={"per_page": 1},
        timeout=20.0,
    )
    if resp is not None and resp.status_code == 200:
        try:
            commits = resp.json()
        except ValueError:
            commits = []
        if isinstance(commits, list) and commits:
            committed = normalize_timestamp(
                commits[0].get("committed_date") or commits[0].get("created_at")
            )
            if committed:
                return committed
    # Public project Atom feed (no auth) as fallback.
    feed = _public_get(
        client,
        f"https://gitlab.com/{project}/-/commits/master.atom",
        timeout=20.0,
    )
    if feed is None or feed.status_code != 200:
        return None
    m = re.search(r"<entry>.*?<updated>([^<]+)</updated>", feed.text, re.DOTALL)
    if not m:
        return None
    return normalize_timestamp(m.group(1))


def normalize_timestamp(value: Any) -> str | None:
    if not isinstance(value, str) or not value.strip():
        return None
    raw = value.strip()
    try:
        parsed = datetime.fromisoformat(raw.replace("Z", "+00:00"))
    except ValueError:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def configure_api_budget(min_remaining: int = 0) -> None:
    """Reset quota tracking for a run and set the remaining-quota reserve."""
    global _RATE_LIMIT_UNTIL, _RATE_REMAINING, _MIN_REMAINING, _BUDGET_EXHAUSTED
    with _RATE_LIMIT_LOCK:
        _RATE_LIMIT_UNTIL = 0.0
        _RATE_REMAINING = None
        _MIN_REMAINING = max(0, int(min_remaining))
        _BUDGET_EXHAUSTED = False


def api_budget_exhausted() -> bool:
    with _RATE_LIMIT_LOCK:
        if _BUDGET_EXHAUSTED:
            return True
        if _RATE_REMAINING is not None and _RATE_REMAINING <= _MIN_REMAINING:
            return True
        return bool(_RATE_LIMIT_UNTIL and time.time() < _RATE_LIMIT_UNTIL)


def _record_rate_limit(resp: httpx.Response) -> None:
    global _RATE_REMAINING, _BUDGET_EXHAUSTED
    raw = resp.headers.get("x-ratelimit-remaining")
    if raw is None:
        return
    try:
        remaining = int(raw)
    except ValueError:
        return
    with _RATE_LIMIT_LOCK:
        _RATE_REMAINING = remaining
        if remaining <= _MIN_REMAINING:
            _BUDGET_EXHAUSTED = True


def _api_get(client: httpx.Client, url: str, **kwargs: Any) -> httpx.Response | None:
    global _RATE_LIMIT_UNTIL
    if api_budget_exhausted():
        return None
    for attempt in range(3):
        try:
            resp = client.get(url, **kwargs)
        except httpx.HTTPError:
            if attempt < 2:
                time.sleep(1.0 + attempt)
                continue
            return None
        _record_rate_limit(resp)
        if resp.status_code in (403, 429) and attempt < 2:
            retry_after = resp.headers.get("retry-after")
            wait = min(float(retry_after), 30.0) if retry_after and retry_after.isdigit() else 2.0
            if resp.headers.get("x-ratelimit-remaining") == "0":
                reset = resp.headers.get("x-ratelimit-reset")
                if reset and reset.isdigit():
                    remaining_s = int(reset) - int(time.time())
                    if remaining_s > 30:
                        with _RATE_LIMIT_LOCK:
                            _RATE_LIMIT_UNTIL = float(int(reset) + 1)
                        return resp
                    wait = max(1.0, float(remaining_s + 1))
                return resp
            time.sleep(min(wait, 30.0))
            continue
        if resp.status_code >= 500 and attempt < 2:
            time.sleep(1.0 + attempt)
            continue
        return resp
    return None


def build_release_assets(
    live_release: dict[str, Any],
    old_assets: list[dict[str, Any]],
) -> list[dict[str, Any]]:
    old_by_url = {a.get("url"): a for a in old_assets}
    old_by_name = {a.get("fileName"): a for a in old_assets}
    assets: list[dict[str, Any]] = []
    seen_urls: set[str] = set()
    for item in live_release.get("assets") or []:
        fname = str(item.get("name") or "")
        url = item.get("browser_download_url")
        if not url or url in seen_urls or not fname.lower().endswith(".apk"):
            continue
        seen_urls.add(url)
        old = old_by_url.get(url) or old_by_name.get(fname) or {}
        live_downloads = normalize_download_count(item.get("download_count"))
        assets.append({
            "url": url,
            "fileName": fname,
            "sizeBytes": item.get("size"),
            "downloadCount": live_downloads if live_downloads is not None else old.get("downloadCount"),
            "abis": list(old.get("abis") or detect_abis(fname)),
            "minSdk": old.get("minSdk"),
            "targetSdk": old.get("targetSdk"),
            "sha256": parse_digest(item.get("digest")),
            "localSha256": None,
            "signingCertSha256": None,
            "isSplitApk": bool(old.get("isSplitApk", False)),
            "hasTvBanner": old.get("hasTvBanner"),
            "sourceType": "github_release",
        })
        if len(assets) >= MAX_RELEASE_APK_ASSETS:
            break
    return assets


def probe_asset_manifest(
    asset: dict[str, Any],
    manifest_client: httpx.Client | None,
    probe_cache: dict[str, dict[str, Any] | None] | None = None,
) -> dict[str, Any] | None:
    """Read real manifest declarations for an APK asset via HTTP Range requests."""
    if manifest_client is None:
        return None
    url = asset.get("url")
    if not isinstance(url, str) or not url:
        return None
    if probe_cache is not None and url in probe_cache:
        return probe_cache[url]
    try:
        meta = read_remote_apk_metadata(url, manifest_client, include_manifest=True)
    except Exception:  # noqa: BLE001 - a probe failure must not abort refresh
        meta = None
    if probe_cache is not None:
        probe_cache[url] = meta
    return meta


def filter_assets_by_package(
    assets: list[dict[str, Any]],
    expected_package: str | None,
    manifest_client: httpx.Client | None,
    *,
    probe_cache: dict[str, dict[str, Any] | None] | None = None,
) -> tuple[list[dict[str, Any]], dict[str, dict[str, Any]]]:
    """Keep only APK assets whose real manifest package belongs to the app.

    When no manifest client is supplied (unit tests or metadata-only paths),
    assets are returned unchanged so existing behaviour is preserved. In a
    real refresh every new asset must be verified: an unreadable APK or a
    package mismatch is excluded so mixed repos (TV + phone assistant, TV +
    server, etc.) cannot leak another app's release into this catalog entry.
    """
    if manifest_client is None or not expected_package:
        return list(assets), {}
    kept: list[dict[str, Any]] = []
    metas: dict[str, dict[str, Any]] = {}
    for asset in assets:
        meta = probe_asset_manifest(asset, manifest_client, probe_cache)
        if not meta or not packages_match(expected_package, meta.get("packageName")):
            continue
        kept.append(asset)
        url = asset.get("url")
        if isinstance(url, str):
            metas[url] = meta
        apply_variant_metadata(asset, meta)
    return kept, metas


def match_live_release(existing: dict[str, Any], live_releases: list[dict[str, Any]]) -> dict[str, Any] | None:
    release_url = existing.get("releaseUrl")
    if release_url:
        for live in live_releases:
            if live.get("html_url") == release_url:
                return live
        tag = release_url.rsplit("/tag/", 1)[-1] if "/tag/" in release_url else None
        if tag:
            for live in live_releases:
                if live.get("tag_name") == tag:
                    return live
    return None


def latest_release_published_at(app: dict[str, Any]) -> str | None:
    """Newest release publish time across the catalog's releases (UTC ISO strings sort lexically)."""
    stamps: list[str] = []
    for release in app.get("releases") or []:
        ts = normalize_timestamp(release.get("publishedAt"))
        if ts:
            stamps.append(ts)
    return max(stamps) if stamps else None


def _sort_releases_newest_first(releases: list[dict[str, Any]]) -> None:
    releases.sort(
        key=lambda rel: normalize_timestamp(rel.get("publishedAt")) or "",
        reverse=True,
    )


def refresh_releases_for_app(
    client: httpx.Client,
    repo: str,
    app: dict[str, Any],
    *,
    etag_cache: dict[str, Any] | None = None,
    state_out: dict[str, Any] | None = None,
    manifest_client: httpx.Client | None = None,
) -> tuple[int, int, int]:
    """Refresh existing release assets/downloads and append newly published releases.

    Incremental: releases already present in the catalog are updated in place (assets, sizes,
    SHA-256 and download counts), while only releases published *after* the newest known
    release are appended. Older releases are history: backfilling them on every first refresh
    would multiply assets and variant probes without adding useful versions. Conditional
    requests with If-None-Match reuse the cached ETag and do not consume GitHub API quota on
    a 304 response.
    """
    entry = etag_cache.get(repo) if isinstance(etag_cache, dict) else None
    headers = None
    if isinstance(entry, dict) and isinstance(entry.get("releasesEtag"), str):
        headers = {"If-None-Match": entry["releasesEtag"]}
    resp = _api_get(
        client,
        f"https://api.github.com/repos/{repo}/releases",
        params={"per_page": 30},
        headers=headers,
        timeout=25.0,
    )
    if resp is None:
        if isinstance(state_out, dict) and api_budget_exhausted():
            state_out["deferred"] = True
        return 0, 0, 0
    if resp.status_code == 304:
        return 0, 0, 0
    if resp.status_code != 200:
        if isinstance(state_out, dict) and api_budget_exhausted():
            state_out["deferred"] = True
        return 0, 0, 0
    if isinstance(etag_cache, dict) and resp.headers.get("etag"):
        etag_cache.setdefault(repo, {})["releasesEtag"] = resp.headers["etag"]
    try:
        live_releases = resp.json()
    except ValueError:
        return 0, 0, 0
    if not isinstance(live_releases, list):
        return 0, 0, 0
    releases = app.setdefault("releases", [])
    known_stamps: list[str] = []
    for rel in releases:
        ts = normalize_timestamp(rel.get("publishedAt"))
        if ts:
            known_stamps.append(ts)
    refreshed_releases = 0
    refreshed_assets = 0
    added_releases = 0
    probe_cache: dict[str, dict[str, Any] | None] = {}
    expected_package = app.get("packageName")
    for existing in releases:
        # Only GitHub-backed releases are replaced; leave F-Droid assets untouched.
        assets = existing.get("assets") or []
        if any(a.get("sourceType") == "fdroid" for a in assets):
            continue
        live = match_live_release(existing, live_releases)
        if live is None:
            continue
        new_assets = build_release_assets(live, assets)
        if not new_assets:
            continue
        old_urls = {a.get("url") for a in assets if a.get("url")}
        fresh_assets = [a for a in new_assets if a.get("url") not in old_urls]
        fresh_metas: dict[str, dict[str, Any]] = {}
        if fresh_assets and manifest_client is not None and expected_package:
            kept_fresh, fresh_metas = filter_assets_by_package(
                fresh_assets, expected_package, manifest_client, probe_cache=probe_cache
            )
            kept_urls = {a.get("url") for a in kept_fresh}
            new_assets = [
                a for a in new_assets
                if a.get("url") in old_urls or a.get("url") in kept_urls
            ]
            if not new_assets:
                continue
        existing["assets"] = new_assets
        if fresh_metas:
            live_tag = live.get("tag_name")
            version = release_version_name(live_tag, fresh_metas)
            if version:
                existing["versionName"] = version
        live_published = normalize_timestamp(live.get("published_at"))
        if live_published:
            existing["publishedAt"] = live_published
            known_stamps.append(live_published)
        refreshed_releases += 1
        refreshed_assets += len(new_assets)

    newest_known = max(known_stamps) if known_stamps else None

    known_urls = {
        str(rel.get("releaseUrl") or "").rstrip("/")
        for rel in releases
        if rel.get("releaseUrl")
    }
    known_tags: set[str] = set()
    for rel in releases:
        url = str(rel.get("releaseUrl") or "")
        if "/tag/" in url:
            known_tags.add(url.rsplit("/tag/", 1)[-1])
    for live in live_releases:
        if not isinstance(live, dict) or live.get("draft"):
            continue
        html_url = str(live.get("html_url") or "").rstrip("/")
        tag = str(live.get("tag_name") or "")
        if (html_url and html_url in known_urls) or (tag and tag in known_tags):
            continue
        live_published = normalize_timestamp(live.get("published_at"))
        if newest_known is not None and (not live_published or live_published <= newest_known):
            # Historical release older than what the catalog already has: skip.
            continue
        new_assets = build_release_assets(live, [])
        if not new_assets:
            continue
        # New releases must belong to this app. A repo may publish its TV app
        # and a phone assistant/server/watch app from the same Releases page.
        if manifest_client is not None and expected_package:
            new_assets, metas = filter_assets_by_package(
                new_assets, expected_package, manifest_client, probe_cache=probe_cache
            )
            if not new_assets:
                continue
        else:
            metas = {}
        version_name = release_version_name(tag, metas)
        if not version_name:
            # No clean version from manifest or tag: leave the release for the
            # next run instead of publishing a label like "beta" or "release".
            continue
        body = (live.get("body") or "").strip()
        releases.append({
            "versionName": version_name,
            "versionCode": None,
            "publishedAt": live_published,
            "changelog": body[:1200] if body else None,
            "prerelease": bool(live.get("prerelease")),
            "releaseUrl": live.get("html_url"),
            "assets": new_assets,
        })
        if html_url:
            known_urls.add(html_url)
        if tag:
            known_tags.add(tag)
        added_releases += 1
        refreshed_assets += len(new_assets)

    if refreshed_releases or added_releases:
        _sort_releases_newest_first(releases)
        apply_download_total(app)
    version_name = latest_release_version_name(app)
    if version_name:
        app["versionName"] = version_name
    return refreshed_releases, refreshed_assets, added_releases


def task_refresh_app(
    app: dict[str, Any],
    api_client: httpx.Client,
    *,
    refresh_releases: bool,
    etag_cache: dict[str, Any] | None = None,
    manifest_client: httpx.Client | None = None,
) -> dict[str, Any]:
    result = {
        "id": app.get("id"),
        "repo": None,
        "defaultBranch": None,
        "pushedAt": None,
        "notModified": False,
        "updated": False,
        "metadataChanged": False,
        "needsContent": False,
        "needsPermissions": False,
        "error": None,
        "releases": 0,
        "assets": 0,
        "addedReleases": 0,
        "deferred": False,
    }
    repo = github_repo_from_app(app)
    if repo:
        result["repo"] = repo
        cached = etag_cache.get(repo) if isinstance(etag_cache, dict) else None
        metadata_was_fresh = (
            isinstance(cached, dict)
            and cached.get("metadataVersion") == METADATA_REFRESH_VERSION
        )
        headers = None
        if (
            metadata_was_fresh
            and isinstance(cached, dict)
            and isinstance(cached.get("repoEtag"), str)
        ):
            headers = {"If-None-Match": cached["repoEtag"]}
        resp = _api_get(api_client, f"https://api.github.com/repos/{repo}", headers=headers, timeout=20.0)
        if resp is not None and resp.status_code == 304 and isinstance(cached, dict):
            pushed_at = normalize_timestamp(cached.get("pushedAt"))
            branch = cached.get("defaultBranch")
            result["defaultBranch"] = branch if isinstance(branch, str) and branch else None
            result["pushedAt"] = pushed_at
            result["notModified"] = True
            ok = True
        elif resp is not None and resp.status_code == 200:
            ok = True
            try:
                data = resp.json()
            except ValueError:
                data = {}
            if not isinstance(data, dict):
                data = {}
            pushed_at = normalize_timestamp(data.get("pushed_at"))
            result["pushedAt"] = pushed_at
            branch = data.get("default_branch")
            if isinstance(branch, str) and branch.strip():
                result["defaultBranch"] = branch.strip()
            previous_repo_name = cached.get("repoName") if isinstance(cached, dict) else None
            if not previous_repo_name and "/" in str(repo):
                # First metadata pass: the catalog's repository URL still carries
                # the previous repo name if GitHub redirected a renamed repo.
                previous_repo_name = str(repo).split("/")[-1]
            previous_repo_description = (
                cached.get("repoDescription") if isinstance(cached, dict) else None
            )
            if apply_repo_metadata(
                app,
                data,
                previous_repo_name=previous_repo_name,
                previous_repo_description=previous_repo_description,
            ):
                result["metadataChanged"] = True
            if isinstance(etag_cache, dict):
                entry = etag_cache.setdefault(repo, {})
                etag = resp.headers.get("etag")
                if etag:
                    entry["repoEtag"] = etag
                if pushed_at:
                    entry["pushedAt"] = pushed_at
                if result["defaultBranch"]:
                    entry["defaultBranch"] = result["defaultBranch"]
                entry["metadataVersion"] = METADATA_REFRESH_VERSION
                repo_name = data.get("name")
                entry["repoName"] = repo_name if isinstance(repo_name, str) else None
                repo_description = data.get("description")
                entry["repoDescription"] = (
                    repo_description.strip()
                    if isinstance(repo_description, str) else ""
                )
        else:
            ok = False
            status = resp.status_code if resp is not None else "network"
            result["error"] = f"{repo}: {status}"
            if api_budget_exhausted():
                result["deferred"] = True
        if ok:
            content_state = cached.get("contentState") if isinstance(cached, dict) else None
            content_matches = (
                isinstance(content_state, dict)
                and content_state.get("checked") is True
                and content_state.get("pushedAt") == (pushed_at or "")
                and content_state.get("branch") == (result["defaultBranch"] or "")
            )
            result["needsContent"] = bool(
                (not metadata_was_fresh)
                or (not content_matches)
                or not str(app.get("summary") or "").strip()
                or not str(app.get("description") or "").strip()
            )
            if refresh_releases:
                release_state: dict[str, Any] = {}
                (
                    result["releases"],
                    result["assets"],
                    result["addedReleases"],
                ) = refresh_releases_for_app(
                    api_client,
                    repo,
                    app,
                    etag_cache=etag_cache,
                    state_out=release_state,
                    manifest_client=manifest_client,
                )
                if release_state.get("deferred"):
                    result["deferred"] = True
                # updatedAt is the publish time of the newest release package; the repo's
                # pushed_at is only a fallback for repositories without any release.
                release_ts = latest_release_published_at(app)
                if release_ts:
                    app["updatedAt"] = release_ts
                    result["updated"] = True
                elif pushed_at:
                    app["updatedAt"] = pushed_at
                    result["updated"] = True
            elif pushed_at:
                app["updatedAt"] = pushed_at
                result["updated"] = True
            latest_asset = latest_release_asset_url(app)
            perm_state = cached.get("permissionsState") if isinstance(cached, dict) else None
            perm_matches = (
                isinstance(perm_state, dict)
                and perm_state.get("checked") is True
                and perm_state.get("pushedAt") == (pushed_at or "")
                and perm_state.get("assetUrl") == (latest_asset or "")
            )
            result["needsPermissions"] = bool(
                (not metadata_was_fresh)
                or (not perm_matches)
                or bool(result["addedReleases"])
            )
        else:
            status = resp.status_code if resp is not None else "network"
            result["error"] = f"{repo}: {status}"
            if api_budget_exhausted():
                result["deferred"] = True
    else:
        project = gitlab_project_from_app(app)
        if project:
            committed = gitlab_latest_commit_timestamp(api_client, project)
            if committed:
                app["updatedAt"] = committed
                result["updated"] = True
            elif result["error"] is None:
                result["error"] = f"{project}: no commit timestamp"

    return result


def assets_needing_variant_metadata(apps: list[dict[str, Any]]) -> list[dict[str, Any]]:
    pending: list[dict[str, Any]] = []
    seen_urls: set[str] = set()
    for app in apps:
        for release in app.get("releases") or []:
            for asset in release.get("assets") or []:
                url = asset.get("url")
                if asset.get("sourceType") != "github_release" or not url or url in seen_urls:
                    continue
                if asset.get("minSdk") is not None and asset.get("targetSdk") is not None:
                    continue
                seen_urls.add(url)
                pending.append(asset)
    return pending


def apply_variant_metadata(asset: dict[str, Any], meta: dict[str, Any] | None) -> bool:
    if not meta:
        return False
    changed = False
    if meta.get("minSdk") is not None:
        asset["minSdk"] = meta["minSdk"]
        changed = True
    if meta.get("targetSdk") is not None:
        asset["targetSdk"] = meta["targetSdk"]
        changed = True
    if meta.get("abis"):
        asset["abis"] = meta["abis"]
        changed = True
    return changed


def write_atomic(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix=".catalog-", suffix=".tmp", dir=str(path.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as fh:
            fh.write(text)
        os.replace(tmp_name, path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise


def select_refresh_apps(
    apps: list[dict[str, Any]],
    etag_cache: dict[str, Any] | None,
    max_new_repos: int = 0,
) -> tuple[list[dict[str, Any]], int]:
    """Limit cold-start batches to repos without a cached repo ETag.

    Repos that already have an ETag only send cheap conditional requests, so
    they never consume the new-repo batch. Apps without a GitHub repo (GitLab,
    official-site) are always selected. Apps beyond the batch are left untouched
    and picked up by the next scheduled run.
    """
    selected: list[dict[str, Any]] = []
    new_count = 0
    skipped = 0
    limit = max(0, int(max_new_repos))
    cache = etag_cache if isinstance(etag_cache, dict) else {}
    for app in apps:
        repo = github_repo_from_app(app)
        cached = cache.get(repo) if repo else None
        warm = isinstance(cached, dict) and isinstance(cached.get("repoEtag"), str)
        is_new = bool(repo) and not warm
        if is_new and limit > 0:
            if new_count >= limit:
                skipped += 1
                continue
            new_count += 1
        selected.append(app)
    return selected, skipped


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Refresh repository update times and APK variant metadata")
    parser.add_argument("--catalog", type=Path, default=DEFAULT_CATALOG)
    parser.add_argument("--bootstrap", type=Path, default=DEFAULT_BOOTSTRAP)
    parser.add_argument("--api-workers", type=int, default=8)
    parser.add_argument("--asset-workers", type=int, default=24)
    parser.add_argument("--skip-releases", action="store_true", help="Only refresh updatedAt")
    parser.add_argument("--skip-variants", action="store_true", help="Do not probe APK minSdk/targetSdk/ABIs")
    parser.add_argument("--skip-official-sites", action="store_true", help="Do not refresh official website apps")
    parser.add_argument("--skip-official-discovery", action="store_true", help="Do not crawl whitelisted companies; use curated sites only")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--only-id", default="", help="comma-separated app ids (debugging)")
    parser.add_argument("--etag-cache", type=Path, default=DEFAULT_ETAG_CACHE, help="GitHub conditional request ETag cache")
    parser.add_argument("--metrics", type=Path, default=DEFAULT_METRICS_PATH, help="Scheme C recommendation metrics sidecar")
    parser.add_argument("--snapshots", type=Path, default=DEFAULT_SNAPSHOTS_PATH, help="Download snapshot history file")
    parser.add_argument("--skip-recommendation", action="store_true", help="Do not collect README/download-growth metrics")
    parser.add_argument("--content-workers", type=int, default=12, help="Workers for README/media/permission metadata refreshes")
    parser.add_argument("--recommendation-workers", type=int, default=12)
    parser.add_argument("--recommendation-ttl-days", type=int, default=7)
    parser.add_argument(
        "--max-new-repos",
        type=int,
        default=0,
        help="Cold-start batching: max GitHub repos without a cached ETag to refresh this run (0 = unlimited)",
    )
    parser.add_argument(
        "--min-remaining",
        type=int,
        default=100,
        help="Stop GitHub API work when x-ratelimit-remaining reaches this reserve",
    )
    args = parser.parse_args(argv)

    configure_api_budget(args.min_remaining)
    etag_cache = read_json(args.etag_cache, {})
    if not isinstance(etag_cache, dict):
        etag_cache = {}

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    baseline_fingerprint = catalog_content_fingerprint(catalog)
    apps = catalog.get("apps") or []
    only_ids = {part.strip() for part in args.only_id.split(",") if part.strip()}
    if only_ids:
        apps = [app for app in apps if app.get("id") in only_ids]
    apps, skipped_new_repos = select_refresh_apps(apps, etag_cache, args.max_new_repos)
    if skipped_new_repos:
        print(
            f"[refresh] cold-start batch: skipped {skipped_new_repos} GitHub repos without ETag "
            "(will continue next run)",
            flush=True,
        )
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    api_headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "TVAppStore-CatalogBuilder/1.0",
    }
    if token:
        api_headers["Authorization"] = f"Bearer {token}"
    raw_headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}

    limits = httpx.Limits(
        max_connections=max(16, args.asset_workers * 2),
        max_keepalive_connections=max(8, args.asset_workers),
    )
    t0 = time.time()
    results: list[dict[str, Any]] = []
    assets_probed = 0
    assets_enriched = 0
    prefetched_readmes: dict[str, dict[str, Any]] = {}
    content_checked = 0
    content_changed = 0
    media_refreshed = 0
    permissions_checked = 0
    permission_failed = 0
    content_errors = 0
    with httpx.Client(headers=api_headers, follow_redirects=True, timeout=30.0, limits=limits) as api_client, \
            httpx.Client(headers=raw_headers, follow_redirects=True, timeout=30.0, limits=limits) as raw_client:
        # Phase 1: repository updatedAt + live release asset lists (GitHub API).
        with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.api_workers)) as pool:
            futures = [
                pool.submit(
                    task_refresh_app,
                    app,
                    api_client,
                    refresh_releases=not args.skip_releases,
                    etag_cache=etag_cache,
                    manifest_client=raw_client,
                )
                for app in apps
            ]
            for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
                try:
                    res = fut.result()
                except Exception as exc:  # keep the rest of the catalog refresh going
                    res = {"id": None, "updated": False, "error": f"exception: {type(exc).__name__}: {exc}"}
                results.append(res)
                if idx % 25 == 0 or idx == len(apps):
                    updated = sum(1 for r in results if r.get("updated"))
                    errors = sum(1 for r in results if r.get("error"))
                    print(
                        f"[refresh] metadata {idx}/{len(apps)} updated={updated} errors={errors} "
                        f"notModified={sum(1 for r in results if r.get('notModified'))} elapsed={time.time() - t0:.0f}s",
                        flush=True,
                    )

        deferred_count = sum(1 for r in results if r.get("deferred"))

        # Phase 2: real APK manifest SDK levels and native ABIs via Range requests.
        if not args.skip_variants and deferred_count == 0:
            pending_assets = assets_needing_variant_metadata(apps)
            print(f"[variants] probing {len(pending_assets)} APK assets ...", flush=True)
            if pending_assets:
                with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.asset_workers)) as pool:
                    futures = {
                        pool.submit(read_remote_apk_metadata, str(asset["url"]), raw_client): asset
                        for asset in pending_assets
                    }
                    for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
                        asset = futures[fut]
                        assets_probed += 1
                        try:
                            meta = fut.result()
                        except Exception:
                            meta = None
                        if apply_variant_metadata(asset, meta):
                            assets_enriched += 1
                        if idx % 100 == 0 or idx == len(pending_assets):
                            print(
                                f"[variants] {idx}/{len(pending_assets)} enriched={assets_enriched} elapsed={time.time() - t0:.0f}s",
                                flush=True,
                            )

        # Phase 3: README/media/permissions refresh only for apps whose repo
        # changed, gained a release, or still lack incremental metadata state.
        if deferred_count == 0:
            result_by_id = {
                str(r.get("id")): r for r in results if r.get("id") is not None
            }
            pending_content: list[tuple[dict[str, Any], dict[str, Any]]] = []
            for app in apps:
                res = result_by_id.get(str(app.get("id")))
                if not res or not res.get("repo") or res.get("deferred"):
                    continue
                if not (res.get("needsContent") or res.get("needsPermissions")):
                    continue
                pending_content.append((app, res))
            if pending_content:
                print(
                    f"[metadata] refreshing content for {len(pending_content)} apps "
                    f"(workers={max(1, args.content_workers)}) ...",
                    flush=True,
                )
                state_now = metadata_now_iso()

                def _content_task(app: dict[str, Any], res: dict[str, Any]) -> tuple[str, dict[str, Any]]:
                    repo = str(res["repo"])
                    entry = etag_cache.get(repo) if isinstance(etag_cache, dict) else None
                    previous = entry.get("contentState") if isinstance(entry, dict) else None
                    out = refresh_app_metadata_content(
                        raw_client,
                        app,
                        repo,
                        str(res.get("defaultBranch") or ""),
                        check_content=bool(res.get("needsContent")),
                        check_permissions=bool(res.get("needsPermissions")),
                        previous_content_state=previous if isinstance(previous, dict) else None,
                        pushed_at=str(res.get("pushedAt") or ""),
                        now=state_now,
                        api_client=api_client,
                    )
                    return repo, out

                with concurrent.futures.ThreadPoolExecutor(
                    max_workers=max(1, args.content_workers)
                ) as pool:
                    futures = {
                        pool.submit(_content_task, app, res): (app, res)
                        for app, res in pending_content
                    }
                    for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
                        app, res = futures[fut]
                        try:
                            repo, out = fut.result()
                        except Exception as exc:  # keep other apps refreshing
                            content_errors += 1
                            if content_errors <= 5:
                                print(
                                    f"[metadata] failed {app.get('id')}: {type(exc).__name__}: {exc}",
                                    flush=True,
                                )
                            continue
                        if out.get("contentChecked"):
                            content_checked += 1
                        if out.get("changed"):
                            content_changed += 1
                        if out.get("mediaRefreshed"):
                            media_refreshed += 1
                        if out.get("permissionsChecked"):
                            permissions_checked += 1
                        if out.get("permissionFailed"):
                            permission_failed += 1
                        readmes = out.get("readmes")
                        if isinstance(readmes, dict):
                            prefetched_readmes[str(app.get("id"))] = readmes
                        state_updates = out.get("stateUpdates")
                        if isinstance(state_updates, dict) and state_updates and isinstance(etag_cache, dict):
                            entry = etag_cache.setdefault(repo, {})
                            if not isinstance(entry, dict):
                                entry = {}
                                etag_cache[repo] = entry
                            for key, value in state_updates.items():
                                entry[key] = value
                        if idx % 25 == 0 or idx == len(pending_content):
                            print(
                                f"[metadata] {idx}/{len(pending_content)} content={content_checked} "
                                f"changed={content_changed} media={media_refreshed} "
                                f"permissions={permissions_checked} failed={permission_failed} "
                                f"elapsed={time.time() - t0:.0f}s",
                                flush=True,
                            )

    # Only persist the ETag cache when the whole refresh completed: if the API
    # budget cut the run short we must not advance ETags for unpublished data.
    if not args.dry_run and deferred_count == 0:
        write_json_atomic(args.etag_cache, etag_cache)

    errors = [r for r in results if r.get("error")]
    if errors:
        print(f"[refresh] errors ({len(errors)}):", flush=True)
        for err in errors[:30]:
            print(f"  - {err.get('id')}: {err.get('error')}", flush=True)

    if args.dry_run:
        print("[refresh] dry-run: nothing written", flush=True)
        return 0

    if deferred_count:
        print(
            f"[refresh] API budget exhausted: {deferred_count} apps deferred; "
            "keeping the existing catalog and ETag state for the next run",
            flush=True,
        )
        return 0

    # Prune using fresh live download counts only after a full (non-debug) refresh.
    # Always operate on the full catalog, never the cold-start refresh batch:
    # repos skipped by --max-new-repos must stay in the published catalog.
    if not only_ids:
        catalog_apps = catalog.get("apps") or []
        protected_hero_ids = set(curated_hero_ids(catalog_apps))
        pruned = [
            app
            for app in catalog_apps
            if app_below_min_downloads(app) and str(app.get("id")) not in protected_hero_ids
        ]
        if pruned:
            catalog_apps = [
                app
                for app in catalog_apps
                if not app_below_min_downloads(app) or str(app.get("id")) in protected_hero_ids
            ]
            catalog["apps"] = catalog_apps
            print(
                f"[refresh] pruned {len(pruned)} apps below {MIN_DOWNLOADS} downloads",
                flush=True,
            )

    # Curated + whitelist-discovered official product websites (apps outside
    # official TV app stores). Technical fields are verified from the real APK;
    # existing entries from other sources are never overwritten.
    official_errors: list[str] = []
    if not only_ids and not args.skip_official_sites:
        with httpx.Client(
            headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) TVAppStore-CatalogBuilder/1.0"},
            follow_redirects=True,
            timeout=30.0,
        ) as official_client:
            official_stats = update_catalog_with_official_sites(
                catalog,
                official_client,
                discover=not args.skip_official_discovery,
                report_json=DEFAULT_REPORT_JSON,
                report_md=DEFAULT_REPORT_MD,
            )
        official_errors = list(official_stats.get("errors") or [])
        if official_errors:
            print(f"[official] errors ({len(official_errors)}):", flush=True)
            for item in official_errors[:20]:
                print(f"  - {item}", flush=True)

    # Apps without any downloadable APK asset are never published.
    catalog_apps = catalog.get("apps") or []
    undownloadable = [app for app in catalog_apps if not has_downloadable_apk(app)]
    if undownloadable:
        catalog["apps"] = [app for app in catalog_apps if has_downloadable_apk(app)]
        print(
            f"[refresh] pruned {len(undownloadable)} apps without downloadable APK",
            flush=True,
        )

    # Scheme C recommendation data (download growth snapshots, README/release content).
    # README fetches use raw.githubusercontent.com (no GitHub REST API quota); the rest
    # reuses the release/manifest data already refreshed above.
    metrics = load_recommendation_metrics(args.metrics)
    if not only_ids and not args.skip_recommendation:
        from collect_recommendation_data import update_recommendation_data  # noqa: PLC0415

        repo_branches = {
            str(r.get("repo")): str(r.get("defaultBranch"))
            for r in results
            if r.get("repo") and r.get("defaultBranch")
        }
        rec = update_recommendation_data(
            catalog,
            metrics_path=args.metrics,
            snapshots_path=args.snapshots,
            workers=args.recommendation_workers,
            ttl_days=args.recommendation_ttl_days,
            repo_branches=repo_branches,
            prefetched_readmes=prefetched_readmes,
        )
        metrics = rec["metrics"]
        snap = rec["snapshot"]
        content = rec["content"]
        summary = rec["summary"]
        print(
            f"[recommendation] snapshots={snap['snapshotCount']} growthApps={snap['appsWithGrowth']} "
            f"readmeFetched={content['fetched']} cached={content['cached']} failed={content['failed']} "
            f"content={summary['content']} readme={summary['contentReadme']} "
            f"chinese={summary['contentChinese']} positiveGrowth={summary['growthPositive']}",
            flush=True,
        )

    pinyin_filled = fill_catalog_pinyin(catalog)
    if pinyin_filled:
        print(f"[refresh] filled pinyin for {len(pinyin_filled)} app(s)", flush=True)
    version_changed = normalize_catalog_versions(catalog)
    if version_changed:
        print("[refresh] normalized release/app versions", flush=True)
    now = datetime.now(timezone.utc)
    now_iso = now.strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now_iso
    # Recommendation ordering lives in the catalog builder, never in the client.
    apply_home_feed(catalog, int(now.timestamp() * 1000), metrics=metrics)
    if catalog_content_fingerprint(catalog) == baseline_fingerprint:
        print("[refresh] no meaningful content changes; catalogVersion not bumped", flush=True)
        return 0
    catalog["contentHash"] = compute_content_hash(catalog)
    try:
        CatalogValidator().validate(catalog)
    except ValueError as exc:
        print(f"[schema] FAILED:\n{exc}", file=sys.stderr)
        return 1
    text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    write_atomic(args.catalog, text)
    write_atomic(args.bootstrap, text)
    print(
        f"[done] catalogVersion={catalog['catalogVersion']} apps={len(catalog.get('apps') or [])} "
        f"updatedAtChanged={sum(1 for r in results if r.get('updated'))} "
        f"metadataUpdated={sum(1 for r in results if r.get('metadataChanged'))} "
        f"releasesRefreshed={sum(r.get('releases', 0) for r in results)} "
        f"releasesAdded={sum(r.get('addedReleases', 0) for r in results)} "
        f"contentChecked={content_checked} contentChanged={content_changed} "
        f"mediaRefreshed={media_refreshed} permissionsUpdated={permissions_checked} "
        f"permissionFailed={permission_failed} contentErrors={content_errors} "
        f"assetsProbed={assets_probed} "
        f"assetsEnriched={assets_enriched} errors={len(errors)}",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
