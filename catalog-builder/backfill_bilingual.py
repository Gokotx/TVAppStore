"""Backfill bilingual fields (name/nameEn, summary/summaryEn, description/descriptionEn).

Reads catalog.json, fetches real English + Chinese README texts for every GitHub
sourced app and merges F-Droid zh/en metadata from the cached official index.
No machine translation and no invented copy: a missing language stays null and
the client falls back to the other language.

Usage:
    python catalog-builder/backfill_bilingual.py
    python catalog-builder/backfill_bilingual.py --report artifacts/bilingual_audit.txt
"""

from __future__ import annotations

import argparse
import concurrent.futures
import json
import os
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
from bilingual import (  # noqa: E402
    apply_bilingual_sources,
    contains_cjk,
    fetch_github_readme_texts,
    github_readme_intros,
)
from generator.validator import CatalogValidator  # noqa: E402

GITHUB_REPO_RE = re.compile(r"github\.com/([^/\s]+/[^/\s#?]+)")
CJK_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff]")


def github_repo_of(app: dict[str, Any]) -> str | None:
    for src in app.get("sources") or []:
        if src.get("type") == "github" and src.get("repoFullName"):
            return str(src["repoFullName"]).strip().strip("/") or None
    match = GITHUB_REPO_RE.search(app.get("repository") or "")
    if match:
        return match.group(1).removesuffix(".git")
    return None


def api_headers() -> dict[str, str]:
    headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0", "Accept": "application/vnd.github+json"}
    token = os.getenv("GITHUB_TOKEN") or os.getenv("GH_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers


def backfill_one(
    app: dict[str, Any],
    fd_meta: dict[str, Any] | None,
    client: httpx.Client,
    api_client: httpx.Client,
    stats: dict[str, int],
    lock: threading.Lock,
) -> None:
    repo = github_repo_of(app)
    zh_intro = ""
    en_intro = ""
    if repo:
        readmes: dict[str, Any] = {}
        try:
            readmes = fetch_github_readme_texts(client, repo, timeout=8.0, api_client=api_client)
            zh_intro, en_intro = github_readme_intros(readmes.get("en"), readmes.get("zh"), max_chars=520)
        except Exception:  # noqa: BLE001 - network hiccups only drop this app's README source
            pass
        with lock:
            stats["github"] += 1
            stats["readmeEn"] += int(bool(readmes.get("en")))
            stats["readmeZh"] += int(bool(readmes.get("zh")))
    # English fields are recomputed from real sources only, so junk left by an earlier
    # run can never win over a freshly fetched README / F-Droid entry.
    app["summaryEn"] = None
    app["descriptionEn"] = None
    apply_bilingual_sources(app, fd_meta=fd_meta, zh_readme=zh_intro, en_readme=en_intro)
    with lock:
        stats["done"] += 1
        done = stats["done"]
    if done % 25 == 0:
        print(f"[backfill] {done}/{stats['total']} apps", flush=True)


def audit(apps: list[dict[str, Any]]) -> tuple[list[str], dict[str, int]]:
    def cjk_in(value: Any) -> bool:
        return bool(isinstance(value, str) and CJK_RE.search(value))

    summary = {
        "total": len(apps),
        "baseNameCjk": sum(cjk_in(a.get("name")) for a in apps),
        "baseSummaryCjk": sum(cjk_in(a.get("summary")) for a in apps),
        "baseDescCjk": sum(cjk_in(a.get("description")) for a in apps),
        "nameEnCjk": sum(cjk_in(a.get("nameEn")) for a in apps),
        "summaryEnCjk": sum(cjk_in(a.get("summaryEn")) for a in apps),
        "descriptionEnCjk": sum(cjk_in(a.get("descriptionEn")) for a in apps),
        "nameEnSet": sum(bool(a.get("nameEn")) for a in apps),
        "summaryEnSet": sum(bool(a.get("summaryEn")) for a in apps),
        "descriptionEnSet": sum(bool(a.get("descriptionEn")) for a in apps),
        "nameEnMissing": sum(not a.get("nameEn") for a in apps),
        "summaryEnMissing": sum(not a.get("summaryEn") for a in apps),
        "descriptionEnMissing": sum(not a.get("descriptionEn") for a in apps),
    }
    lines: list[str] = []
    for a in apps:
        if cjk_in(a.get("nameEn")) or cjk_in(a.get("summaryEn")) or cjk_in(a.get("descriptionEn")):
            lines.append(f"CJK-IN-EN {a['id']} | {a.get('nameEn')!r} | {str(a.get('summaryEn'))[:40]!r}")
        if not a.get("summaryEn"):
            repo = github_repo_of(a) or "-"
            lines.append(f"NO-SUMMARY-EN {a['id']} | base_cjk={cjk_in(a.get('summary'))} | repo={repo} | {(a.get('summary') or '')[:50]!r}")
    return lines, summary


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--report", default="", help="optional path for the per-app audit report")
    parser.add_argument("--workers", type=int, default=16)
    args = parser.parse_args()

    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    apps: list[dict[str, Any]] = catalog.get("apps") or []

    fdroid_meta: dict[str, dict[str, Any]] = {}
    if FDROID_CACHE.exists():
        try:
            fd_index = json.loads(FDROID_CACHE.read_text(encoding="utf-8"))
            for pkg, pdata in (fd_index.get("packages") or {}).items():
                if isinstance(pdata, dict) and isinstance(pdata.get("metadata"), dict):
                    fdroid_meta[pkg.lower()] = pdata["metadata"]
        except (OSError, ValueError):
            fdroid_meta = {}
    print(f"[backfill] apps={len(apps)}, cachedFdroidPackages={len(fdroid_meta)}", flush=True)

    lock = threading.Lock()
    stats: dict[str, int] = {"total": len(apps), "done": 0, "github": 0, "readmeEn": 0, "readmeZh": 0}
    t0 = time.time()
    limits = httpx.Limits(max_connections=max(8, args.workers * 2), max_keepalive_connections=max(8, args.workers))
    headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
    with httpx.Client(headers=headers, timeout=12.0, follow_redirects=True, limits=limits) as client, \
            httpx.Client(headers=api_headers(), timeout=15.0, follow_redirects=True, limits=limits) as api_client:
        with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
            futures = [
                pool.submit(
                    backfill_one, app, fdroid_meta.get((app.get("packageName") or "").lower()), client, api_client, stats, lock
                )
                for app in apps
            ]
            for fut in concurrent.futures.as_completed(futures):
                fut.result()
    print(
        f"[backfill] finished in {time.time() - t0:.0f}s: githubApps={stats['github']}, "
        f"readmeEn={stats['readmeEn']}, readmeZh={stats['readmeZh']}",
        flush=True,
    )

    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now_iso
    catalog["apps"] = apps

    validator = CatalogValidator(SCHEMA_PATH)
    try:
        validator.validate(catalog)
    except ValueError as exc:
        print(f"[schema] FAILED:\n{exc}")
        return 1

    lines, summary = audit(apps)
    summary_text = json.dumps(summary, ensure_ascii=False)
    print(f"[audit] {summary_text}")
    if args.report:
        report_path = Path(args.report)
        if not report_path.is_absolute():
            report_path = ROOT / report_path
        report_path.parent.mkdir(parents=True, exist_ok=True)
        report_path.write_text(summary_text + "\n\n" + "\n".join(lines) + "\n", encoding="utf-8")
        print(f"[audit] report written: {report_path}")

    if summary["nameEnCjk"] or summary["summaryEnCjk"] or summary["descriptionEnCjk"]:
        print("[audit] WARNING: CJK characters found in *En fields; not writing catalog")
        return 1

    out_text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    CATALOG_PATH.write_text(out_text, encoding="utf-8")
    ANDROID_BOOTSTRAP.write_text(out_text, encoding="utf-8")
    print(f"[done] catalogVersion={catalog['catalogVersion']} totalApps={len(apps)} wrote catalog + bootstrap")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
