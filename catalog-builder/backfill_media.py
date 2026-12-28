"""Backfill real preview artwork (screenshots/banner/icon) for every catalog app.

Re-runs the media discovery (README Markdown + HTML + relative paths, repository
tree scan, fastlane paths) for each app that has a GitHub repository, adds the
newly found verified landscape previews to the existing ones, and replaces
GitHub owner avatars with the real icon when one exists or None otherwise so the
client draws its own monogram placeholder.

Usage:
    python catalog-builder/backfill_media.py --report artifacts/media_audit.txt
"""

from __future__ import annotations

import argparse
import concurrent.futures
import json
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
ANDROID_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"
SCHEMA_PATH = ROOT / "schema" / "catalog.schema.json"

sys.path.insert(0, str(BUILDER_DIR))
from backfill_permissions import default_branch, github_repo_of  # noqa: E402
from expand_github_catalog import find_readmes  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from media import ImageProbe, fetch_tree_paths, find_media, is_avatar_url  # noqa: E402
from permissions import api_headers  # noqa: E402

MAX_SHOTS = 8
FDROID_CACHE = OUT_DIR / "fdroid_index_v2.json"


def fdroid_screenshots(meta: dict[str, Any] | None, pkg: str) -> list[dict[str, Any]]:
    """Official F-Droid preview images (TV shots first, then phone) from the cached index."""
    if not meta or not pkg:
        return []
    sc = meta.get("screenshots") or {}
    shots: list[dict[str, Any]] = []

    def add_kind(kind: str) -> None:
        locs = sc.get(kind) or {}
        if not isinstance(locs, dict):
            return
        ordered = sorted(locs.items(), key=lambda kv: (0 if str(kv[0]).lower().startswith("en") else 1, str(kv[0])))
        for _loc, items in ordered:
            for item in items or []:
                name = str((item or {}).get("name") or "") if isinstance(item, dict) else ""
                if not name:
                    continue
                path = name if name.startswith("/") else f"/{pkg}/{name}"
                url = "https://f-droid.org/repo" + path
                shots.append({
                    "url": url,
                    "source": f"https://f-droid.org/packages/{pkg}/",
                    "license": None,
                    "width": None,
                    "height": None,
                })

    add_kind("tv")
    add_kind("phone")
    return shots


def process_app(
    app: dict[str, Any],
    fdroid_icons: dict[str, dict[str, Any]],
    fdroid_meta: dict[str, dict[str, Any]],
    results: list[str],
    stats: dict[str, Any],
    lock: threading.Lock,
) -> None:
    media = dict(app.get("media") or {})
    old_icon = media.get("icon")
    old_shots = [s for s in (media.get("screenshots") or []) if isinstance(s, dict) and s.get("url")]
    repo = github_repo_of(app)
    new_media: dict[str, Any] | None = None
    note = "no-github-repo"
    if repo:
        # Fresh clients per app: a long-lived keep-alive pool shared across threads
        # can stay clogged with connections after timeouts, stalling every worker.
        limits = httpx.Limits(max_connections=12, max_keepalive_connections=6)
        try:
            with httpx.Client(headers={"User-Agent": "TVAppStore-CatalogBuilder/1.0"}, timeout=12.0, follow_redirects=True, limits=limits) as client, \
                    httpx.Client(headers=api_headers(), timeout=20.0, follow_redirects=True, limits=limits) as api_client:
                probe = ImageProbe(client)
                branch = default_branch(api_client, repo) or "main"
                readmes = find_readmes(client, repo, branch)
                readme = readmes.get("en") or readmes.get("zh")
                tree_paths = fetch_tree_paths(api_client, repo, branch)
                new_media = find_media(
                    client,
                    repo,
                    branch,
                    readme,
                    (app.get("packageName") or "").lower(),
                    fdroid_icons,
                    api_client=api_client,
                    tree_paths=tree_paths,
                    probe=probe,
                )
            note = f"repo={repo} shotsNew={len(new_media['screenshots'])}"
        except Exception as exc:  # keep going: one bad repo must not sink the run
            note = f"repo={repo} error={type(exc).__name__}"

    # Icon: real icon from F-Droid/fastlane/tree; never the owner avatar.
    icon = (new_media or {}).get("icon")
    if not icon and old_icon and not is_avatar_url(old_icon):
        icon = old_icon
    # Banner: new banner, else the previous non-avatar banner/tile, else first screenshot.
    banner = (new_media or {}).get("banner")
    if not banner:
        old_banner = media.get("banner") or media.get("tile")
        if old_banner and not is_avatar_url(old_banner):
            banner = old_banner

    shots: list[dict[str, Any]] = []
    seen: set[str] = set()
    for shot in (new_media or {}).get("screenshots") or []:
        url = shot.get("url")
        if url and url not in seen and not is_avatar_url(url):
            seen.add(url)
            shots.append(shot)
    pkg = app.get("packageName") or ""
    for shot in fdroid_screenshots(fdroid_meta.get(pkg.lower()), pkg):
        if len(shots) >= MAX_SHOTS:
            break
        url = shot.get("url")
        if url and url not in seen:
            seen.add(url)
            shots.append(shot)
    for shot in old_shots:
        if len(shots) >= MAX_SHOTS:
            break
        url = shot.get("url")
        if url and url not in seen and not is_avatar_url(url):
            seen.add(url)
            shots.append(shot)
    if not banner and shots:
        banner = shots[0]["url"]

    media.update({
        "icon": icon,
        "tile": banner,
        "banner": banner,
        "hero": banner,
        "screenshots": shots[:MAX_SHOTS],
    })
    app["media"] = media

    with lock:
        stats["done"] += 1
        stats["avatarIconsBefore"] += int(bool(old_icon) and is_avatar_url(old_icon))
        stats["placeholderIconsAfter"] += int(not icon)
        stats["noShotsAfter"] += int(not shots)
        stats["gainedShots"] += max(0, len(shots) - len(old_shots))
        stats["noBannerAfter"] += int(not banner)
        results.append(
            f"{app['id']} | {note} | icon={'placeholder' if not icon else ('avatar->placeholder' if is_avatar_url(old_icon) else 'kept')} "
            f"| shots {len(old_shots)}->{len(shots)} | banner={'yes' if banner else 'no'}"
        )
        done = stats["done"]
    if done % 25 == 0:
        print(f"[media] {done}/{stats['total']} apps", flush=True)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--report", default="", help="optional path for the per-app report")
    parser.add_argument("--workers", type=int, default=10)
    parser.add_argument("--only-empty", action="store_true",
                        help="only re-check apps that still lack real screenshots or a real icon")
    args = parser.parse_args()

    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    apps: list[dict[str, Any]] = catalog.get("apps") or []
    lock = threading.Lock()
    results: list[str] = []
    stats: dict[str, Any] = {
        "total": len(apps), "done": 0, "avatarIconsBefore": 0, "placeholderIconsAfter": 0,
        "noShotsBefore": sum(1 for a in apps if not (a.get("media") or {}).get("screenshots")),
        "noShotsAfter": 0, "gainedShots": 0, "noBannerAfter": 0,
    }
    t0 = time.time()
    fdroid_meta: dict[str, dict[str, Any]] = {}
    if FDROID_CACHE.exists():
        try:
            fd_index = json.loads(FDROID_CACHE.read_text(encoding="utf-8"))
            for fd_pkg, fd_data in (fd_index.get("packages") or {}).items():
                if isinstance(fd_data, dict) and isinstance(fd_data.get("metadata"), dict):
                    fdroid_meta[fd_pkg.lower()] = fd_data["metadata"]
        except (OSError, ValueError):
            fdroid_meta = {}
    # F-Droid icons already stored on catalog apps (never avatars) are reused as icon candidates.
    fdroid_icons: dict[str, dict[str, Any]] = {}
    for a in apps:
        icon = (a.get("media") or {}).get("icon")
        if icon and not is_avatar_url(icon):
            fdroid_icons[(a.get("packageName") or "").lower()] = {"icon": icon}
    targets = apps
    if args.only_empty:
        def _needs_media(a: dict[str, Any]) -> bool:
            m = a.get("media") or {}
            icon = m.get("icon")
            return (not m.get("screenshots")) or (not icon) or is_avatar_url(icon)
        targets = [a for a in apps if _needs_media(a)]
    print(f"[media] apps={len(apps)} targets={len(targets)}", flush=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futures = [
            pool.submit(process_app, app, fdroid_icons, fdroid_meta, results, stats, lock)
            for app in targets
        ]
        for fut in concurrent.futures.as_completed(futures):
            try:
                fut.result()
            except Exception as exc:  # defensive: never abort the whole backfill
                print(f"[media] worker error: {type(exc).__name__}: {exc}", flush=True)

    summary = {k: v for k, v in stats.items() if k != "done"}
    summary["seconds"] = round(time.time() - t0)
    print("[media-audit] " + json.dumps(summary, ensure_ascii=False), flush=True)
    if args.report:
        report_path = Path(args.report)
        if not report_path.is_absolute():
            report_path = ROOT / report_path
        report_path.parent.mkdir(parents=True, exist_ok=True)
        report_path.write_text(
            json.dumps(summary, ensure_ascii=False) + "\n\n" + "\n".join(sorted(results)) + "\n",
            encoding="utf-8",
        )
        print(f"[media-audit] report written: {report_path}")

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
