"""Collect scheme C recommendation data for every catalog app.

Data sources (no extra GitHub REST API quota):
- download totals -> local snapshot history (output/download_snapshots.json);
- README (English/Chinese) -> raw.githubusercontent.com (not the REST API),
  with a per-app cache and repo default-branch cache from refresh_catalog;
- release screenshots/changelog -> already stored in catalog releases;
- APK manifest fields/permissions -> already stored in catalog assets/app.

Usage:
    python catalog-builder/collect_recommendation_data.py
    python catalog-builder/collect_recommendation_data.py --skip-readme
    python catalog-builder/collect_recommendation_data.py --force --workers 12
"""

from __future__ import annotations

import argparse
import concurrent.futures
import re
import sys
import threading
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

BUILDER_DIR = Path(__file__).resolve().parent
DEFAULT_CATALOG = BUILDER_DIR / "output" / "catalog.json"
sys.path.insert(0, str(BUILDER_DIR))

from bilingual import extract_readme_intro, is_chinese_text, raw_github_url  # noqa: E402
from recommendation_metrics import (  # noqa: E402
    CONTENT_CACHE_DAYS,
    DEFAULT_METRICS_PATH,
    DEFAULT_SNAPSHOTS_PATH,
    analyze_content,
    is_content_cache_fresh,
    load_recommendation_metrics,
    merge_repo_branches,
    record_download_snapshot,
    save_recommendation_metrics,
    summarize_metrics,
)

GITHUB_REPO_RE = re.compile(r"github\.com/([^/\s]+/[^/\s#?]+)")
README_EN_FALLBACKS = ("README_EN.md", "README_en.md", "README.en.md")
README_ZH_CANDIDATES = ("README.zh.md", "README_zh.md", "README.zh-CN.md")
README_BASE_NAMES = ("README.md", "readme.md", "README.rst")


def github_repo_of(app: dict[str, Any]) -> str | None:
    for src in app.get("sources") or []:
        if isinstance(src, dict) and src.get("type") == "github":
            repo = src.get("repoFullName") or src.get("sourceId")
            if isinstance(repo, str) and "/" in repo:
                return repo.strip().strip("/").removesuffix(".git")
    match = GITHUB_REPO_RE.search(app.get("repository") or "")
    if match:
        return match.group(1).removesuffix(".git")
    return None


def _get_readme_text(client: httpx.Client, url: str, timeout: float) -> str | None:
    try:
        resp = client.get(url, timeout=timeout)
    except httpx.HTTPError:
        return None
    if resp.status_code != 200:
        return None
    text = (resp.text or "").strip()
    return text if len(text) >= 20 else None


def fetch_repo_readmes(
    client: httpx.Client,
    repo: str,
    branches: tuple[str, ...],
    timeout: float = 6.0,
) -> dict[str, Any]:
    """Fetch README text via raw.githubusercontent.com with as few requests as possible.

    Typical English repo: README.md + up to 3 Chinese-variant probes. Typical
    Chinese repo: README.md + up to 3 English-variant probes. Repos without a
    README are probed on at most two branches.
    """
    for branch in branches:
        base: str | None = None
        for name in README_BASE_NAMES:
            base = _get_readme_text(client, raw_github_url(repo, branch, name), timeout)
            if base:
                break
        if not base:
            for name in README_ZH_CANDIDATES[:2]:
                zh = _get_readme_text(client, raw_github_url(repo, branch, name), timeout)
                if zh:
                    return {"en": None, "zh": zh, "branch": branch}
            continue
        intro = extract_readme_intro(base, max_chars=800)
        if is_chinese_text(intro):
            en: str | None = None
            for name in README_EN_FALLBACKS:
                text = _get_readme_text(client, raw_github_url(repo, branch, name), timeout)
                if text and not is_chinese_text(extract_readme_intro(text, max_chars=800)):
                    en = text
                    break
            return {"en": en, "zh": base, "branch": branch}
        zh = None
        for name in README_ZH_CANDIDATES:
            text = _get_readme_text(client, raw_github_url(repo, branch, name), timeout)
            if text and is_chinese_text(extract_readme_intro(text, max_chars=800)):
                zh = text
                break
        return {"en": base, "zh": zh, "branch": branch}
    return {"en": None, "zh": None, "branch": None}


def _collect_one(
    client: httpx.Client,
    app: dict[str, Any],
    repo: str | None,
    cached_branch: str | None,
    now_iso: str,
) -> tuple[str, dict[str, Any], str | None, bool]:
    if not repo:
        return str(app.get("id")), analyze_content(app, fetched_at=now_iso), None, None
    branches = tuple(dict.fromkeys(b for b in (cached_branch, "main", "master") if b))
    readmes = fetch_repo_readmes(client, repo, branches)
    content = analyze_content(app, readmes.get("en"), readmes.get("zh"), fetched_at=now_iso)
    return str(app.get("id")), content, readmes.get("branch"), repo


def update_recommendation_data(
    catalog: dict[str, Any],
    *,
    metrics_path: Path = DEFAULT_METRICS_PATH,
    snapshots_path: Path = DEFAULT_SNAPSHOTS_PATH,
    workers: int = 12,
    ttl_days: int = CONTENT_CACHE_DAYS,
    fetch_readmes: bool = True,
    force: bool = False,
    now_ms: int | None = None,
    repo_branches: dict[str, str] | None = None,
    timeout: float = 6.0,
    prefetched_readmes: dict[str, dict[str, Any]] | None = None,
) -> dict[str, Any]:
    """Update snapshot/growth metrics + README content cache, then save metrics.

    `prefetched_readmes` maps app ids to READMEs already fetched by the metadata
    refresh pass in the same run, avoiding a duplicate raw.githubusercontent.com
    request while keeping recommendation content metrics in sync.
    """
    now_ms = now_ms if now_ms is not None else int(datetime.now(timezone.utc).timestamp() * 1000)
    now_iso = datetime.fromtimestamp(now_ms / 1000, tz=timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    apps = [app for app in (catalog.get("apps") or []) if isinstance(app, dict)]
    metrics = load_recommendation_metrics(metrics_path)
    branches = metrics.setdefault("repoBranches", {})
    if repo_branches:
        merge_repo_branches(metrics, repo_branches)

    snapshot_stats = record_download_snapshot(catalog, snapshots_path, now_ms)
    metrics["downloadGrowth"] = snapshot_stats["growth"]

    old_content = metrics.get("content") if isinstance(metrics.get("content"), dict) else {}
    now_iso_dt = now_iso
    new_content: dict[str, Any] = {}
    pending: list[tuple[dict[str, Any], str | None, str | None]] = []
    stats = {
        "apps": len(apps),
        "githubApps": 0,
        "cached": 0,
        "fetched": 0,
        "prefetched": 0,
        "localOnly": 0,
        "readmeFound": 0,
        "readmeZhFound": 0,
        "failed": 0,
        "workers": max(1, workers),
    }
    for app in apps:
        app_id = str(app.get("id"))
        cached = old_content.get(app_id)
        repo = github_repo_of(app)
        if repo:
            stats["githubApps"] += 1
        prefetched = prefetched_readmes.get(app_id) if isinstance(prefetched_readmes, dict) else None
        if (
            repo
            and isinstance(prefetched, dict)
            and "en" in prefetched
            and "zh" in prefetched
        ):
            new_content[app_id] = analyze_content(
                app,
                prefetched.get("en"),
                prefetched.get("zh"),
                fetched_at=now_iso_dt,
            )
            stats["prefetched"] += 1
            branch = prefetched.get("branch")
            if branch:
                branches[repo] = branch
            continue
        fresh = is_content_cache_fresh(cached, now_ms, ttl_days=ttl_days) and not force
        if fresh or (repo and not fetch_readmes and isinstance(cached, dict)):
            new_content[app_id] = cached
            stats["cached"] += 1
            continue
        if repo and not fetch_readmes:
            # Record what the catalog already knows without marking the README
            # as fetched, so a later full run still collects the real README.
            new_content[app_id] = analyze_content(app, fetched_at=None)
            stats["localOnly"] += 1
        elif repo:
            pending.append((app, repo, branches.get(repo)))
        else:
            new_content[app_id] = analyze_content(app, fetched_at=now_iso_dt)
            stats["localOnly"] += 1

    if pending:
        t0 = time.time()
        print(f"[metrics] fetching READMEs for {len(pending)} repos (workers={stats['workers']}) ...", flush=True)
        lock = threading.Lock()
        limits = httpx.Limits(max_connections=max(8, workers * 2), max_keepalive_connections=max(4, workers))
        headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
        with httpx.Client(headers=headers, follow_redirects=True, timeout=timeout + 2.0, limits=limits) as client:
            def work(item: tuple[dict[str, Any], str, str | None]):
                app, repo, cached_branch = item
                return _collect_one(client, app, repo, cached_branch, now_iso_dt)
            with concurrent.futures.ThreadPoolExecutor(max_workers=stats["workers"]) as pool:
                futures = [pool.submit(work, item) for item in pending]
                for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
                    try:
                        app_id, content, branch, repo = fut.result()
                    except Exception as exc:  # keep going on a single bad repo
                        with lock:
                            stats["failed"] += 1
                        if stats["failed"] <= 5:
                            print(f"[metrics] failed item: {type(exc).__name__}: {exc}", flush=True)
                        continue
                    with lock:
                        new_content[app_id] = content
                        stats["fetched"] += 1
                        stats["readmeFound"] += int(bool(content.get("readmeFound")))
                        stats["readmeZhFound"] += int(bool(content.get("readmeZhFound")))
                        if branch and repo:
                            branches[repo] = branch
                        done = stats["fetched"] + stats["failed"]
                    if done % 50 == 0 or done == len(pending):
                        print(
                            f"[metrics] readme {done}/{len(pending)} readmeFound={stats['readmeFound']} "
                            f"zh={stats['readmeZhFound']} failed={stats['failed']} elapsed={time.time() - t0:.0f}s",
                            flush=True,
                        )

    metrics["content"] = new_content
    metrics["updatedAt"] = now_iso
    save_recommendation_metrics(metrics, metrics_path)
    summary = summarize_metrics(metrics)
    return {"snapshot": snapshot_stats, "content": stats, "summary": summary, "metrics": metrics}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Collect scheme C recommendation metrics")
    parser.add_argument("--catalog", type=Path, default=DEFAULT_CATALOG)
    parser.add_argument("--metrics", type=Path, default=DEFAULT_METRICS_PATH)
    parser.add_argument("--snapshots", type=Path, default=DEFAULT_SNAPSHOTS_PATH)
    parser.add_argument("--workers", type=int, default=12)
    parser.add_argument("--ttl-days", type=int, default=CONTENT_CACHE_DAYS)
    parser.add_argument("--skip-readme", action="store_true", help="Do not fetch README text (snapshot only)")
    parser.add_argument("--force", action="store_true", help="Ignore the README content cache TTL")
    args = parser.parse_args(argv)

    catalog = __import__("json").loads(args.catalog.read_text(encoding="utf-8"))
    result = update_recommendation_data(
        catalog,
        metrics_path=args.metrics,
        snapshots_path=args.snapshots,
        workers=args.workers,
        ttl_days=args.ttl_days,
        fetch_readmes=not args.skip_readme,
        force=args.force,
    )
    snap = result["snapshot"]
    content = result["content"]
    summary = result["summary"]
    print(
        f"[done] snapshots={snap['snapshotCount']} growthApps={snap['appsWithGrowth']} "
        f"readmeFetched={content['fetched']} cached={content['cached']} failed={content['failed']} "
        f"metrics content={summary['content']} contentReadme={summary['contentReadme']} "
        f"contentChinese={summary['contentChinese']} growth={summary['growth']} positive={summary['growthPositive']}"
    )
    print(f"[done] wrote {args.metrics} and {args.snapshots}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
