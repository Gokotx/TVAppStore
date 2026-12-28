"""Backfill Android permissions declared across a repo's TV app modules.

Some app entries show an empty permission card because their TV manifest
declares no <uses-permission> itself: a build-flavor manifest inherits them
from the module's src/main manifest, and a separate TV module gets them from
the library modules it depends on. This script re-reads each GitHub repo's
manifest(s), unions the real declared permissions and adds only those that were
missing. Nothing is inferred; apps that genuinely declare no permission stay empty.

Usage:
    python catalog-builder/backfill_permissions.py
    python catalog-builder/backfill_permissions.py --report artifacts/permissions_audit.txt
"""

from __future__ import annotations

import argparse
import concurrent.futures
import json
import re
import sys
import threading
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

ROOT = Path(__file__).resolve().parents[1]
BUILDER_DIR = Path(__file__).resolve().parent
OUT_DIR = BUILDER_DIR / "output"
CATALOG_PATH = OUT_DIR / "catalog.json"
FDROID_CACHE = OUT_DIR / "fdroid_index_v2.json"
ANDROID_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"
SCHEMA_PATH = ROOT / "schema" / "catalog.schema.json"

sys.path.insert(0, str(BUILDER_DIR))
from expand_github_catalog import probe_manifest, raw_url  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from permissions import PermissionCollector, api_headers, merge_permissions  # noqa: E402

GITHUB_REPO_RE = re.compile(r"github\.com/([^/\s]+/[^/\s#?]+)")


def github_repo_of(app: dict[str, Any], fd_meta: dict[str, Any] | None = None) -> str | None:
    for src in app.get("sources") or []:
        if src.get("type") == "github" and src.get("repoFullName"):
            return str(src["repoFullName"]).strip().strip("/") or None
    for candidate in (app.get("repository"), (fd_meta or {}).get("sourceCode")):
        match = GITHUB_REPO_RE.search(candidate or "")
        if match:
            return match.group(1).removesuffix(".git")
    return None


def default_branch(api_client: httpx.Client, repo: str) -> str | None:
    try:
        resp = api_client.get(f"https://api.github.com/repos/{repo}", timeout=12.0)
        if resp.status_code == 200:
            return str(resp.json().get("default_branch") or "main")
    except (httpx.HTTPError, ValueError):
        return None
    return None


def backfill_one(
    app: dict[str, Any],
    fd_meta: dict[str, Any] | None,
    client: httpx.Client,
    api_client: httpx.Client,
    results: list[str],
    stats: dict[str, int],
    lock: threading.Lock,
) -> None:
    before = list(app.get("permissions") or [])
    repo = github_repo_of(app, fd_meta)
    line = f"{app['id']} | repo={repo or '-'} | before={len(before)}"
    if repo:
        branch = default_branch(api_client, repo)
        manifest_res = probe_manifest(client, repo, branch or "main", api_client) if branch else None
        if manifest_res:
            manifest_text, manifest_url = manifest_res
            prefix = raw_url(repo, branch or "main", "")
            manifest_path = manifest_url[len(prefix):] if manifest_url.startswith(prefix) else ""
            collected = PermissionCollector(client, api_client, repo, branch or "main", raw_url).collect(
                manifest_path, manifest_text
            )
            merged = merge_permissions(before, collected)
            app["permissions"] = merged
            line += f" | manifest={manifest_path} | collected={len(collected)} | after={len(merged)}"
        else:
            line += " | no-manifest-found"
    else:
        line += " | no-github-repo"
    after = list(app.get("permissions") or [])
    with lock:
        results.append(line + (" | gained=" + ",".join(p.rsplit(".", 1)[-1] for p in after[len(before):]) if len(after) > len(before) else ""))
        stats["done"] += 1
        stats["resolved"] += int("manifest=" in line)
        stats["gainedApps"] += int(len(after) > len(before))
        stats["gainedPerms"] += len(after) - len(before)
        stats["stillEmpty"] = sum(1 for a in stats["_apps"] if not a.get("permissions"))
        done = stats["done"]
    if done % 25 == 0:
        print(f"[permissions] {done}/{stats['total']} apps", flush=True)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--report", default="", help="optional path for the per-app report")
    parser.add_argument("--workers", type=int, default=12)
    parser.add_argument("--only-empty", action="store_true", help="only retry apps whose permission list is still empty")
    args = parser.parse_args()

    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    apps: list[dict[str, Any]] = catalog.get("apps") or []
    targets = [a for a in apps if not a.get("permissions")] if args.only_empty else apps

    fdroid_meta: dict[str, dict[str, Any]] = {}
    if FDROID_CACHE.exists():
        try:
            fd_index = json.loads(FDROID_CACHE.read_text(encoding="utf-8"))
            for pkg, pdata in (fd_index.get("packages") or {}).items():
                if isinstance(pdata, dict) and isinstance(pdata.get("metadata"), dict):
                    fdroid_meta[pkg.lower()] = pdata["metadata"]
        except (OSError, ValueError):
            fdroid_meta = {}
    empty_before = sum(1 for a in apps if not a.get("permissions"))
    print(f"[permissions] apps={len(apps)}, emptyBefore={empty_before}, cachedFdroidPackages={len(fdroid_meta)}", flush=True)

    lock = threading.Lock()
    results: list[str] = []
    stats: dict[str, Any] = {
        "total": len(targets),
        "done": 0,
        "resolved": 0,
        "gainedApps": 0,
        "gainedPerms": 0,
        "stillEmpty": empty_before,
        "_apps": apps,
    }
    t0 = time.time()
    limits = httpx.Limits(max_connections=max(8, args.workers * 2), max_keepalive_connections=max(8, args.workers))
    headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
    with httpx.Client(headers=headers, timeout=12.0, follow_redirects=True, limits=limits) as client, \
            httpx.Client(headers=api_headers(), timeout=20.0, follow_redirects=True, limits=limits) as api_client:
        with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
            futures = [
                pool.submit(
                    backfill_one, app, fdroid_meta.get((app.get("packageName") or "").lower()), client, api_client, results, stats, lock
                )
                for app in targets
            ]
            for fut in concurrent.futures.as_completed(futures):
                fut.result()
    print(
        f"[permissions] finished in {time.time() - t0:.0f}s: resolved={stats['resolved']}, "
        f"gainedApps={stats['gainedApps']}, gainedPerms={stats['gainedPerms']}, stillEmpty={stats['stillEmpty']}",
        flush=True,
    )

    summary = {
        "total": len(apps),
        "emptyBefore": empty_before,
        "emptyAfter": sum(1 for a in apps if not a.get("permissions")),
        "resolved": stats["resolved"],
        "gainedApps": stats["gainedApps"],
        "gainedPerms": stats["gainedPerms"],
    }
    print("[audit] " + json.dumps(summary, ensure_ascii=False))
    if args.report:
        report_path = Path(args.report)
        if not report_path.is_absolute():
            report_path = ROOT / report_path
        report_path.parent.mkdir(parents=True, exist_ok=True)
        report_path.write_text(
            json.dumps(summary, ensure_ascii=False) + "\n\n" + "\n".join(sorted(results)) + "\n",
            encoding="utf-8",
        )
        print(f"[audit] report written: {report_path}")

    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now_iso
    catalog["apps"] = apps

    validator = CatalogValidator(SCHEMA_PATH)
    try:
        validator.validate(catalog)
    except ValueError as exc:
        print(f"[schema] FAILED:\n{exc}")
        return 1

    out_text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    CATALOG_PATH.write_text(out_text, encoding="utf-8")
    ANDROID_BOOTSTRAP.write_text(out_text, encoding="utf-8")
    print(f"[done] catalogVersion={catalog['catalogVersion']} totalApps={len(apps)} wrote catalog + bootstrap")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
