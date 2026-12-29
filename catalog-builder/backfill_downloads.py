"""Backfill GitHub release download counts into the existing catalog.

For every app backed by a GitHub repository, reads the repository's public
Releases API (`/repos/{owner}/{repo}/releases`, which exposes
`assets[].download_count`), records the count on each matching GitHub APK asset
and stores the sum of the catalog's listed GitHub assets in
`popularity.downloads`. Apps without GitHub releases (for example F-Droid
apps) are left without a download total instead of a fabricated zero.

Usage:
    GITHUB_TOKEN=... python catalog-builder/backfill_downloads.py
"""

from __future__ import annotations

import argparse
import concurrent.futures
import json
import os
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

BUILDER_DIR = Path(__file__).resolve().parent
ROOT = BUILDER_DIR.parent
DEFAULT_CATALOG = BUILDER_DIR / "output" / "catalog.json"
DEFAULT_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"

sys.path.insert(0, str(BUILDER_DIR))
from download_stats import apply_asset_download_counts, apply_download_total  # noqa: E402
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from refresh_catalog import _api_get, github_repo_from_app, write_atomic  # noqa: E402


def task_backfill_app(app: dict[str, Any], client: httpx.Client) -> dict[str, Any]:
    result: dict[str, Any] = {
        "id": app.get("id"),
        "repo": None,
        "updatedAssets": 0,
        "downloads": None,
        "error": None,
    }
    repo = github_repo_from_app(app)
    if not repo:
        return result
    result["repo"] = repo
    resp = _api_get(
        client,
        f"https://api.github.com/repos/{repo}/releases",
        params={"per_page": 100},
        timeout=25.0,
    )
    if resp is None:
        result["error"] = f"{repo}: network"
        return result
    if resp.status_code != 200:
        result["error"] = f"{repo}: {resp.status_code}"
        return result
    try:
        live_releases = resp.json()
    except ValueError:
        result["error"] = f"{repo}: invalid json"
        return result
    if not isinstance(live_releases, list):
        result["error"] = f"{repo}: unexpected payload"
        return result

    updated = apply_asset_download_counts(app, live_releases)
    result["updatedAssets"] = updated
    if updated > 0:
        result["downloads"] = apply_download_total(app)
    return result


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Backfill GitHub release download counts")
    parser.add_argument("--catalog", type=Path, default=DEFAULT_CATALOG)
    parser.add_argument("--bootstrap", type=Path, default=DEFAULT_BOOTSTRAP)
    parser.add_argument("--workers", type=int, default=8)
    parser.add_argument("--only-id", default="", help="comma-separated app ids (debugging)")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    apps = catalog.get("apps") or []
    only_ids = {part.strip() for part in args.only_id.split(",") if part.strip()}
    if only_ids:
        apps = [app for app in apps if app.get("id") in only_ids]

    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "TVAppStore-CatalogBuilder/1.0",
    }
    token = os.environ.get("GITHUB_TOKEN", "").strip() or os.environ.get("GH_TOKEN", "").strip()
    if token:
        headers["Authorization"] = f"Bearer {token}"
    limits = httpx.Limits(max_connections=max(16, args.workers * 2), max_keepalive_connections=max(8, args.workers))

    t0 = time.time()
    results: list[dict[str, Any]] = []
    with httpx.Client(headers=headers, follow_redirects=True, timeout=30.0, limits=limits) as client:
        with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
            futures = [pool.submit(task_backfill_app, app, client) for app in apps]
            for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
                try:
                    res = fut.result()
                except Exception as exc:  # keep the rest of the backfill going
                    res = {"id": None, "updatedAssets": 0, "downloads": None, "error": f"exception: {type(exc).__name__}: {exc}"}
                results.append(res)
                if idx % 25 == 0 or idx == len(apps):
                    matched = sum(1 for r in results if r.get("updatedAssets", 0) > 0)
                    errors = sum(1 for r in results if r.get("error"))
                    print(
                        f"[downloads] {idx}/{len(apps)} matched={matched} errors={errors} elapsed={time.time() - t0:.0f}s",
                        flush=True,
                    )

    errors = [r for r in results if r.get("error")]
    if errors:
        print(f"[downloads] errors ({len(errors)}):", flush=True)
        for err in errors[:30]:
            print(f"  - {err.get('id')}: {err.get('error')}", flush=True)

    matched = sum(1 for r in results if r.get("updatedAssets", 0) > 0)
    total_assets = sum(int(r.get("updatedAssets") or 0) for r in results)
    with_downloads = sum(1 for r in results if r.get("downloads") is not None)
    print(
        f"[downloads] matchedApps={matched} assets={total_assets} withDownloads={with_downloads} "
        f"errors={len(errors)}",
        flush=True,
    )
    if args.dry_run:
        print("[downloads] dry-run: nothing written", flush=True)
        return 0
    if total_assets == 0:
        print("[downloads] no asset counts found; catalog not modified", file=sys.stderr, flush=True)
        return 1

    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now_iso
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
        f"[done] catalogVersion={catalog['catalogVersion']} apps={len(apps)} "
        f"assetsUpdated={total_assets} appsWithDownloads={with_downloads}",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
