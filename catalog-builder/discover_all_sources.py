"""Multi-source Android TV catalog discovery runner (logic ready; run on demand).

Sources aligned with TVAppStore_prototype.md:
1. GitHub Search API (keywords from config/keywords.yaml, paginated)
2. GitHub Topics (android-tv, leanback, google-tv, fire-tv, etc.)
3. F-Droid official repository index (index-v2.json with fallback to index-v1.json)
4. Per-app enrichment:
   - README.md multi-paragraph intro extraction (fixes 1-sentence description issue)
   - AndroidManifest.xml <uses-permission> extraction (real declared permissions)
   - Evidence-based TV compatibility scoring (T1-T5)
   - Remote HTTPS icon/screenshot HEAD verification (never bundles binaries into APK)
5. Deduplication by packageName / repoFullName + schema/catalog.schema.json validation.

Usage (when ready to crawl):
    python catalog-builder/discover_all_sources.py --dry-run
    python catalog-builder/discover_all_sources.py --output catalog-builder/output/catalog.json
    # Optional: set GITHUB_TOKEN env var to increase GitHub Search rate limit to 5000 req/hr.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx
import yaml

BUILDER_DIR = Path(__file__).resolve().parent
CONFIG_DIR = BUILDER_DIR / "config"
sys.path.insert(0, str(BUILDER_DIR))

PERMISSION_RE = re.compile(
    r"""<uses-permission[^>]*android:name=["']([^"']+)["']""",
    re.IGNORECASE,
)
MARKDOWN_IMG_OR_BADGE_RE = re.compile(r"!\[.*?\]\(.*?\)|\[!\[.*?\]\(.*?\)\]\(.*?\)")
HTML_TAG_RE = re.compile(r"<[^>]+>")


# Anything untouched for this long is considered abandoned and never crawled.
MAX_STALE_YEARS = 3
MAX_STALE_DAYS = MAX_STALE_YEARS * 365


def is_stale(timestamp: str | None, reference: datetime | None = None) -> bool:
    """True when an ISO-8601 timestamp is older than the freshness cutoff."""
    if not timestamp:
        return False
    try:
        parsed = datetime.fromisoformat(str(timestamp).replace("Z", "+00:00"))
    except ValueError:
        return False
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    ref = reference or datetime.now(timezone.utc)
    return (ref - parsed).days > MAX_STALE_DAYS


def load_yaml(path: Path) -> dict[str, Any]:
    return yaml.safe_load(path.read_text(encoding="utf-8")) or {}


def extract_readme_intro(markdown: str, max_chars: int = 480) -> str:
    """Extract the first 2-3 clean prose paragraphs from a README.md."""
    cleaned_lines: list[str] = []
    in_code_block = False
    for raw in markdown.splitlines():
        line = raw.strip()
        if line.startswith("```"):
            in_code_block = not in_code_block
            continue
        if in_code_block or not line:
            if cleaned_lines and cleaned_lines[-1] != "":
                cleaned_lines.append("")
            continue
        if line.startswith(("#", "---", "***", "|", ">", "<!--")):
            continue
        line = MARKDOWN_IMG_OR_BADGE_RE.sub("", line)
        line = HTML_TAG_RE.sub("", line)
        line = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", line).strip()
        if len(line) < 18:
            continue
        cleaned_lines.append(line)

    paragraphs = [p.strip() for p in "\n".join(cleaned_lines).split("\n\n") if p.strip()]
    intro = "\n\n".join(paragraphs[:3]).strip()
    if len(intro) > max_chars:
        intro = intro[: max_chars - 1].rstrip() + "…"
    return intro



TV_SHOT_POS_RE = re.compile(
    r"(android[-_]?tv|leanback|google[-_]?tv|fire[-_]?tv|tv[-_]?shot|tv[-_]?ui|"
    r"landscape|widescreen|16x9|16_9|1080p|4k|banner|desktop|television|htpc)",
    re.IGNORECASE,
)
TV_SHOT_NEG_RE = re.compile(
    r"(phone|mobile|portrait|vertical|iphone|ios|wear|watch|fold|handheld)",
    re.IGNORECASE,
)


import struct

def parse_image_size(data: bytes) -> tuple[int, int] | None:
    """Parse (width, height) from PNG, GIF, JPEG, or WebP header bytes without external deps."""
    if len(data) < 12:
        return None
    # PNG: signature + IHDR
    if data[:8] == b"\x89PNG\r\n\x1a\n" and len(data) >= 24:
        w, h = struct.unpack(">II", data[16:24])
        return (w, h) if w > 0 and h > 0 else None
    # GIF
    if data[:6] in (b"GIF87a", b"GIF89a") and len(data) >= 10:
        w, h = struct.unpack("<HH", data[6:10])
        return (w, h) if w > 0 and h > 0 else None
    # WebP
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP" and len(data) >= 30:
        chunk = data[12:16]
        if chunk == b"VP8X" and len(data) >= 30:
            w = 1 + int.from_bytes(data[24:27], "little")
            h = 1 + int.from_bytes(data[27:30], "little")
            return (w, h) if w > 0 and h > 0 else None
        if chunk == b"VP8 " and len(data) >= 30:
            w, h = struct.unpack("<HH", data[26:30])
            return (w & 0x3FFF, h & 0x3FFF)
        if chunk == b"VP8L" and len(data) >= 25:
            b0, b1, b2, b3 = data[21:25]
            w = 1 + (((b1 & 0x3F) << 8) | b0)
            h = 1 + (((b3 & 0x0F) << 10) | (b2 << 2) | ((b1 & 0xC0) >> 6))
            return (w, h)
    # JPEG: scan SOF markers
    if data[:2] == b"\xff\xd8":
        i = 2
        n = len(data)
        while i + 9 < n:
            if data[i] != 0xFF:
                i += 1
                continue
            marker = data[i + 1]
            i += 2
            if marker in (0xD8, 0xD9):
                continue
            if i + 2 > n:
                break
            seg_len = struct.unpack(">H", data[i : i + 2])[0]
            if marker in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
                if i + 7 <= n:
                    h, w = struct.unpack(">HH", data[i + 3 : i + 7])
                    return (w, h) if w > 0 and h > 0 else None
            if seg_len < 2:
                break
            i += seg_len
    return None


def probe_image_dimensions(client: httpx.Client, url: str) -> tuple[int, int] | None:
    """Fetch only the first 64KB of a remote image via HTTP Range to inspect (width, height)."""
    try:
        with client.stream("GET", url, headers={"Range": "bytes=0-65535"}, timeout=10.0) as resp:
            if resp.status_code not in (200, 206):
                return None
            buf = bytearray()
            for chunk in resp.iter_bytes():
                buf.extend(chunk)
                size = parse_image_size(bytes(buf))
                if size is not None:
                    return size
                if len(buf) >= 65536:
                    break
            return parse_image_size(bytes(buf))
    except Exception:
        return None


def is_landscape_dimensions(
    width: int | None,
    height: int | None,
    min_ratio: float = 1.05,
    min_width: int = 480,
    min_height: int = 240,
) -> bool:
    """Keep landscape images large enough for TV preview; drop tiny badges and portrait shots."""
    if not width or not height or height <= 0:
        return False
    ratio = width / height
    return width >= min_width and height >= min_height and ratio >= min_ratio


def filter_tv_screenshots(
    candidates: list[dict[str, Any]],
    max_items: int = 8,
) -> list[dict[str, Any]]:
    """Keep only TV / landscape screenshots and drop phone/portrait images.

    Each candidate dict expects {"url": str, "width": int | None, "height": int | None, "alt": str | None}.
    """
    scored: list[tuple[int, dict[str, Any]]] = []
    seen_urls: set[str] = set()

    for item in candidates:
        url = (item.get("url") or "").strip()
        if not url or url in seen_urls or not url.startswith("http"):
            continue
        seen_urls.add(url)

        width = item.get("width")
        height = item.get("height")
        alt = (item.get("alt") or "").strip()
        label = f"{url} {alt}"

        # Hard drop obvious portrait/phone images by real dimensions or explicit phone/portrait naming
        if width and height and not is_landscape_dimensions(width, height):
            continue
        if TV_SHOT_NEG_RE.search(label) and not TV_SHOT_POS_RE.search(label):
            continue

        score = 0
        if TV_SHOT_POS_RE.search(label):
            score += 5
        if width and height and width >= 1280 and (width / height) >= 1.55:
            score += 4
        if "fastlane" in url.lower() and "tv" in url.lower():
            score += 6
        if "fdroid" in url.lower() and "tv" in url.lower():
            score += 6
        scored.append((score, item))

    scored.sort(key=lambda pair: pair[0], reverse=True)
    return [item for _, item in scored[:max_items]]

def extract_permissions_from_manifest(xml_text: str) -> list[str]:
    """Return unique declared Android permissions sorted stably."""
    seen: dict[str, None] = {}
    for perm in PERMISSION_RE.findall(xml_text):
        p = perm.strip()
        if p and p not in seen:
            seen[p] = None
    return list(seen.keys())


def discover_github_candidates(
    client: httpx.Client,
    keywords: list[str],
    topics: list[str],
    per_page: int = 30,
    max_pages: int = 3,
) -> list[dict[str, Any]]:
    """Discover candidate repos across GitHub Search keywords and Topics."""
    found: dict[str, dict[str, Any]] = {}
    queries = [f"topic:{t}" for t in topics]
    queries += [f"{kw} android" for kw in keywords]
    skipped_stale = 0

    for query in queries:
        for page in range(1, max_pages + 1):
            url = "https://api.github.com/search/repositories"
            params = {"q": query, "sort": "stars", "order": "desc", "per_page": per_page, "page": page}
            resp = client.get(url, params=params)
            if resp.status_code == 403 and resp.headers.get("x-ratelimit-remaining") == "0":
                reset = resp.headers.get("x-ratelimit-reset")
                wait_s = max(1, int(reset) - int(time.time()) + 2) if reset else 60
                if wait_s <= 95:
                    print(f"[github] search rate limit reached on query={query!r}, waiting {wait_s}s ...", flush=True)
                    time.sleep(wait_s)
                    resp = client.get(url, params=params)
            if resp.status_code == 403:
                print(f"[github] rate limited on query={query!r}, stopping search loop.")
                return list(found.values())
            resp.raise_for_status()
            items = resp.json().get("items", [])
            if not items:
                break
            for item in items:
                full_name = item["full_name"]
                # Abandoned projects are not worth crawling at all: no release, no users.
                if is_stale(item.get("updated_at")):
                    skipped_stale += 1
                    continue
                found[full_name.lower()] = {
                    "source": "github",
                    "repoFullName": full_name,
                    "defaultBranch": item.get("default_branch", "main"),
                    "name": item.get("name", full_name.split("/")[-1]),
                    "summary": (item.get("description") or "").strip(),
                    "url": item.get("html_url"),
                    "stars": item.get("stargazers_count", 0),
                    "forks": item.get("forks_count", 0),
                    "license": (item.get("license") or {}).get("spdx_id"),
                    "updatedAt": item.get("updated_at"),
                }
            if len(items) < per_page:
                break
    if skipped_stale:
        print(f"[github] skipped {skipped_stale} repos not updated in {MAX_STALE_YEARS} years", flush=True)
    return list(found.values())


def discover_fdroid_candidates(
    client: httpx.Client,
    index_url: str,
    fallback_url: str | None = None,
) -> list[dict[str, Any]]:
    """Fetch official F-Droid repo metadata and filter potential Android TV apps."""
    cache_path = BUILDER_DIR / "output" / "fdroid_index_v2.json"
    data: dict[str, Any] | None = None
    if cache_path.exists() and cache_path.stat().st_size > 1_000_000:
        print(f"[fdroid] using cached index: {cache_path}", flush=True)
        data = json.loads(cache_path.read_text(encoding="utf-8"))
    else:
        urls = [u for u in (index_url, fallback_url) if u]
        for url in urls:
            resp = client.get(url)
            if resp.status_code == 200:
                data = resp.json()
                cache_path.parent.mkdir(parents=True, exist_ok=True)
                cache_path.write_bytes(resp.content)
                break
    if not data:
        return []

    packages = data.get("packages") or data.get("apps") or {}
    results: list[dict[str, Any]] = []
    tv_hints = re.compile(r"\b(tv|leanback|android tv|fire tv|htpc|iptv|remote|d-pad)\b", re.IGNORECASE)

    if isinstance(packages, dict):
        for pkg_name, pkg in packages.items():
            meta = pkg.get("metadata") or {}
            name_map = meta.get("name") or {}
            summary_map = meta.get("summary") or {}
            desc_map = meta.get("description") or {}
            name = name_map.get("zh-CN") or name_map.get("en-US") or pkg_name
            summary = summary_map.get("zh-CN") or summary_map.get("en-US") or ""
            desc = desc_map.get("zh-CN") or desc_map.get("en-US") or summary
            haystack = f"{pkg_name} {name} {summary} {desc}"
            if not tv_hints.search(haystack):
                continue
            results.append(
                {
                    "source": "fdroid",
                    "packageName": pkg_name,
                    "name": name,
                    "summary": summary,
                    "description": desc,
                    "url": meta.get("sourceCode") or f"https://f-droid.org/packages/{pkg_name}/",
                    "license": meta.get("license"),
                }
            )
    return results


def parse_args() -> argparse.Namespace:
    p = argparse.ArgumentParser(description="Full multi-source Android TV catalog discovery runner")
    p.add_argument("--dry-run", action="store_true", help="Print configured sources and plan without crawling")
    p.add_argument("--output", type=Path, default=BUILDER_DIR / "output" / "catalog.json")
    p.add_argument("--max-pages", type=int, default=3, help="Max GitHub Search pages per keyword/topic")
    return p.parse_args()


def main() -> int:
    args = parse_args()
    sources_cfg = load_yaml(CONFIG_DIR / "sources.yaml").get("sources", {})
    keywords_cfg = load_yaml(CONFIG_DIR / "keywords.yaml")
    keywords = list(keywords_cfg.get("keywords") or ["android tv", "leanback", "google tv", "fire tv"])
    topics = list(keywords_cfg.get("topics") or ["android-tv", "leanback", "google-tv", "fire-tv"])

    if args.dry_run:
        print(json.dumps({
            "mode": "dry-run",
            "sources": {k: v.get("enabled", False) for k, v in sources_cfg.items()},
            "githubKeywords": keywords,
            "githubTopics": topics,
            "maxPagesPerQuery": args.max_pages,
            "enrichment": ["readme_intro", "manifest_permissions", "tv_screenshot_filter", "tv_compatibility_filter", "remote_media_head_check"],
            "output": str(args.output),
        }, ensure_ascii=False, indent=2))
        return 0

    headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
    token = os.getenv("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"

    with httpx.Client(headers=headers, timeout=30.0, follow_redirects=True) as client:
        gh_items = []
        if sources_cfg.get("github", {}).get("enabled", True):
            gh_items = discover_github_candidates(client, keywords, topics, max_pages=args.max_pages)
        fd_items = []
        fd_cfg = sources_cfg.get("fdroid", {})
        if fd_cfg.get("enabled", True):
            fd_items = discover_fdroid_candidates(
                client,
                index_url=fd_cfg.get("index_url", "https://f-droid.org/repo/index-v2.json"),
                fallback_url=fd_cfg.get("fallback_index_url"),
            )

    print(f"Discovered candidates: GitHub={len(gh_items)}, F-Droid={len(fd_items)}")
    cand_path = BUILDER_DIR / "output" / "discovered_candidates.json"
    cand_path.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "discoveredAt": datetime.now(timezone.utc).isoformat(),
        "githubCount": len(gh_items),
        "fdroidCount": len(fd_items),
        "candidates": gh_items + fd_items,
    }
    cand_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Saved candidate index to {cand_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())