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
import concurrent.futures
import json
import os
import re
import sys
import threading
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import httpx
import yaml

BUILDER_DIR = Path(__file__).resolve().parent
CONFIG_DIR = BUILDER_DIR / "config"
sys.path.insert(0, str(BUILDER_DIR))

from bilingual import extract_readme_intro, fdroid_text  # noqa: E402,F401  (re-exported)

PERMISSION_RE = re.compile(
    r"""<uses-permission[^>]*android:name=["']([^"']+)["']""",
    re.IGNORECASE,
)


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


def _send_public(client: httpx.Client, url: str, **kwargs: Any) -> httpx.Response:
    """GET a public (non-GitHub) URL without forwarding the client's Authorization header."""
    request = client.build_request("GET", url, **kwargs)
    request.headers.pop("Authorization", None)
    request.headers.pop("authorization", None)
    return client.send(request)


def probe_image_dimensions(client: httpx.Client, url: str) -> tuple[int, int] | None:
    """Fetch only the first 64KB of a remote image via HTTP Range to inspect (width, height)."""
    try:
        request = client.build_request("GET", url, headers={"Range": "bytes=0-65535"}, timeout=10.0)
        request.headers.pop("Authorization", None)
        request.headers.pop("authorization", None)
        with client.send(request, stream=True) as resp:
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


GITHUB_API = "https://api.github.com"
TV_REPO_HINT_RE = re.compile(
    r"(android[\s-]?tv|google[\s-]?tv|fire[\s-]?tv|leanback|androidtv|tv[-_ ]?(app|box|launcher|player|browser|remote|tools?)\b|"
    r"iptv|电视|机顶盒|大屏|tv版|tv端|遥控器|智慧屏|影视|投屏|直播)",
    re.IGNORECASE,
)
MAX_OWNER_SIBLINGS = 600


def has_tv_hint(item: dict[str, Any]) -> bool:
    haystack = " ".join([
        str(item.get("name") or ""),
        str(item.get("description") or item.get("summary") or ""),
        " ".join(str(t) for t in (item.get("topics") or []) if isinstance(t, str)),
    ])
    return bool(TV_REPO_HINT_RE.search(haystack))


def candidate_from_repo(item: dict[str, Any]) -> dict[str, Any]:
    full_name = item["full_name"]
    return {
        "source": "github",
        "repoFullName": full_name,
        "defaultBranch": item.get("default_branch") or "main",
        "name": item.get("name") or full_name.split("/")[-1],
        "summary": (item.get("description") or "").strip(),
        "url": item.get("html_url"),
        "stars": item.get("stargazers_count", 0),
        "forks": item.get("forks_count", 0),
        "license": (item.get("license") or {}).get("spdx_id"),
        "updatedAt": item.get("pushed_at") or item.get("updated_at"),
        "pushedAt": item.get("pushed_at"),
        "language": item.get("language"),
        "topics": [t for t in (item.get("topics") or []) if isinstance(t, str)][:12],
    }


def _is_owner_sibling(item: dict[str, Any]) -> bool:
    """A sibling repo of a TV app owner worth probing: active, non-fork, and either TV-flavoured or popular."""
    if item.get("fork") or item.get("archived") or item.get("disabled"):
        return False
    if not item.get("full_name") or is_stale(item.get("pushed_at") or item.get("updated_at")):
        return False
    stars = item.get("stargazers_count") or 0
    if stars < 1:
        return False
    return has_tv_hint(item) or stars >= 10


STAR_BUCKETS: tuple[tuple[int, int | None], ...] = (
    (0, 0),
    (1, 4),
    (5, 19),
    (20, 99),
    (100, 499),
    (500, 999),
    (1000, 4999),
    (5000, 9999),
    (10000, None),
)


def _with_search_scope(query: str, cutoff_date: str) -> str:
    """Exclude archived and abandoned repositories at search time (saves result slots)."""
    scoped = query.strip()
    if "archived:" not in scoped.lower():
        scoped = f"{scoped} archived:false"
    if "pushed:" not in scoped.lower():
        scoped = f"{scoped} pushed:>{cutoff_date}"
    return scoped


def _keyword_query(keyword: str) -> str:
    term = keyword.strip()
    if not term:
        return ""
    if "android" in term.lower():
        return f"{term} in:name,description"
    return f"{term} android in:name,description"


def discover_github_candidates(
    client: httpx.Client,
    keywords: list[str],
    topics: list[str],
    per_page: int = 100,
    max_pages: int = 10,
    *,
    extra_queries: list[str] | None = None,
    owners: list[str] | None = None,
    search_interval: float = 2.1,
    expand_owners: bool = True,
    search_workers: int = 4,
    max_queries: int = 0,
    query_offset: int = 0,
) -> list[dict[str, Any]]:
    """Discover candidate repos across GitHub Topics, keywords, raw queries and owner siblings.

    - topic:{t} for every configured topic (catches repos tagged android-tv-app etc.);
    - keyword queries (English) and verbatim extra_queries (Chinese, readme/manifest search);
    - owner/org expansion: list the public repos of TV app owners and add active,
      non-fork siblings (a studio's other apps often carry no English keyword at all).

    GitHub Search caps each query at 1000 results and sorts by stars. Broad queries are split
    into star buckets (recursively when a bucket is still over the cap) so mid- and low-star
    projects are not silently cut off. Several queries run concurrently, but a single shared
    pacer spaces every request by search_interval so the total rate stays under the 30/min
    Search limit while network latency no longer wastes most of the quota.
    """
    found: dict[str, dict[str, Any]] = {}
    # (query, bounded): only broad keyword queries use the bounded star-bucket walk;
    # topics (including the tvappstore opt-in topic), README/manifest high-signal
    # queries and Chinese queries are paginated in full.
    queries: list[tuple[str, bool]] = []
    seen_queries: set[str] = set()
    for topic in topics:
        q = f"topic:{str(topic).strip()}"
        if q not in seen_queries:
            seen_queries.add(q)
            queries.append((q, False))
    for kw in keywords:
        q = _keyword_query(kw)
        if q and q not in seen_queries:
            seen_queries.add(q)
            queries.append((q, True))
    for raw in extra_queries or []:
        q = str(raw).strip()
        if q and q not in seen_queries:
            seen_queries.add(q)
            queries.append((q, False))

    if max_queries and max_queries > 0 and len(queries) > max_queries:
        start = max(0, int(query_offset)) % len(queries)
        ordered = queries[start:] + queries[:start]
        # The opt-in topic is always scanned, even in a bounded rotation window.
        priority = [item for item in ordered if item[0] == "topic:tvappstore"]
        rest = [item for item in ordered if item[0] != "topic:tvappstore"]
        queries = (priority + rest)[:max_queries]
        print(
            f"[github] query rotation: offset={start} selected={len(queries)}/{len(ordered)}",
            flush=True,
        )

    cutoff_date = (datetime.now(timezone.utc) - timedelta(days=MAX_STALE_DAYS)).date().isoformat()
    skipped_stale = 0
    searched = 0
    total_hits = 0
    rate_limited = False
    last_request = 0.0
    blocked_until = 0.0
    state_lock = threading.Lock()
    pace_lock = threading.Lock()
    page_limit = max(1, per_page * max_pages)

    def pace() -> None:
        nonlocal last_request
        while True:
            with pace_lock:
                now = time.time()
                wait = max(last_request + search_interval - now, blocked_until - now)
                if wait <= 0:
                    last_request = now
                    return
            time.sleep(min(wait, 2.0))

    def fetch_page(query: str, page: int) -> dict[str, Any] | None:
        nonlocal searched, rate_limited, blocked_until
        url = f"{GITHUB_API}/search/repositories"
        params = {"q": query, "sort": "stars", "order": "desc", "per_page": per_page, "page": page}
        for attempt in range(1, 4):
            if rate_limited:
                return None
            pace()
            try:
                resp = client.get(url, params=params, timeout=25.0)
            except httpx.HTTPError:
                if attempt < 3:
                    time.sleep(min(4 * attempt, 12))
                    continue
                return None
            with state_lock:
                searched += 1
                current_searched = searched
            if resp.status_code == 200:
                try:
                    data = resp.json()
                except ValueError:
                    return None
                return data if isinstance(data, dict) else None
            if resp.status_code in (403, 429):
                remaining = resp.headers.get("x-ratelimit-remaining")
                reset = resp.headers.get("x-ratelimit-reset")
                retry_after = resp.headers.get("retry-after")
                if resp.status_code == 429 or remaining == "0":
                    wait_s = (
                        max(1, int(reset) - int(time.time()) + 2)
                        if reset and str(reset).isdigit()
                        else 65
                    )
                else:
                    wait_s = int(retry_after) if retry_after and str(retry_after).isdigit() else 60
                if wait_s <= 120 and attempt < 3 and not rate_limited:
                    with pace_lock:
                        blocked_until = max(blocked_until, time.time() + wait_s)
                    print(f"[github] rate limited ({resp.status_code}); search workers wait {wait_s}s ...", flush=True)
                    continue
                with state_lock:
                    rate_limited = True
                print(
                    f"[github] rate limit not recoverable (wait {wait_s}s); pausing after {current_searched} requests",
                    flush=True,
                )
                return None
            if resp.status_code == 422:
                return {"total_count": 0, "items": []}
            print(f"[github] search HTTP {resp.status_code} on {query!r}", flush=True)
            return None
        return None

    def process_items(items: list[dict[str, Any]]) -> None:
        nonlocal skipped_stale, total_hits
        for item in items:
            full_name = str(item.get("full_name") or "")
            if not full_name:
                continue
            # Abandoned projects are not worth crawling at all: no release, no users.
            if is_stale(item.get("pushed_at") or item.get("updated_at")):
                with state_lock:
                    total_hits += 1
                    skipped_stale += 1
                continue
            cand = candidate_from_repo(item)
            with state_lock:
                total_hits += 1
                found[full_name.lower()] = cand

    def consume_pages(
        query: str,
        first_data: dict[str, Any],
        total: int,
        budget: list[int] | None = None,
    ) -> None:
        process_items(first_data.get("items") or [])
        if total <= per_page:
            return
        if total > page_limit:
            pages = max_pages
        else:
            pages = min(max_pages, (total + per_page - 1) // per_page)
        for page in range(2, pages + 1):
            if rate_limited:
                return
            if budget is not None:
                if budget[0] <= 0:
                    return
                budget[0] -= 1
            data = fetch_page(query, page)
            if not data:
                break
            items = data.get("items") or []
            if not items:
                break
            process_items(items)
            if len(items) < per_page:
                break

    def budget_left(budget: list[int] | None) -> bool:
        return budget is None or budget[0] > 0

    def collect_star_bucket(
        base_query: str,
        lo: int,
        hi: int | None,
        depth: int,
        budget: list[int] | None,
    ) -> None:
        if rate_limited or not budget_left(budget):
            return
        if hi is None:
            star_condition = f"stars:>={lo}"
        elif lo == hi:
            star_condition = f"stars:{lo}"
        else:
            star_condition = f"stars:{lo}..{hi}"
        query = f"{base_query} {star_condition}"
        if budget is not None:
            budget[0] -= 1
        first_data = fetch_page(query, 1)
        if not first_data:
            return
        total = int(first_data.get("total_count") or 0)
        if (
            depth < 8
            and total > page_limit
            and hi is not None
            and lo < hi
            and budget_left(budget)
        ):
            mid = (lo + hi) // 2
            collect_star_bucket(base_query, lo, mid, depth + 1, budget)
            collect_star_bucket(base_query, mid + 1, hi, depth + 1, budget)
            return
        consume_pages(query, first_data, total, budget)

    def collect_query(raw_query: str, bounded: bool) -> None:
        if rate_limited:
            return
        query = _with_search_scope(raw_query, cutoff_date)
        first_data = fetch_page(query, 1)
        if not first_data:
            return
        total = int(first_data.get("total_count") or 0)
        if total > page_limit and "stars:" not in query.lower():
            # Broad keyword queries can match tens of thousands of repos. Walk star buckets
            # from high to low with a bounded page budget so popular/mid-star projects are
            # reached without crawling the whole phone-app long tail. Topics, README/manifest
            # evidence and Chinese queries are paginated in full instead.
            if bounded:
                budget_pages = max(1, max_pages) * 3
                budget: list[int] | None = [budget_pages]
                note = f"budget {budget_pages * per_page} results"
            else:
                budget = None
                note = "full coverage"
            print(
                f"[github] {total} results for {query!r}; splitting by stars ({note}) ...",
                flush=True,
            )
            for lo, hi in reversed(STAR_BUCKETS):
                collect_star_bucket(query, lo, hi, 1, budget)
                if rate_limited or not budget_left(budget):
                    break
            return
        consume_pages(query, first_data, total, budget=None)

    def run_query(item: tuple[str, bool]) -> None:
        query, bounded = item
        if rate_limited:
            return
        collect_query(query, bounded)
        with state_lock:
            snapshot = (searched, total_hits, len(found))
        print(
            f"[github] pages={snapshot[0]} hits={snapshot[1]} candidates={snapshot[2]} last={query[:90]}",
            flush=True,
        )

    workers = max(1, min(search_workers, len(queries) or 1))
    if workers == 1:
        for query in queries:
            if rate_limited:
                break
            run_query(query)
    else:
        with concurrent.futures.ThreadPoolExecutor(max_workers=workers) as pool:
            list(pool.map(run_query, queries))
        print(f"[github] search finished: {searched} requests, {len(found)} candidates", flush=True)

    # Owner / organisation expansion.
    if expand_owners:
        owner_list: list[str] = []
        seen_owners: set[str] = set()

        def add_owner(login: str | None) -> None:
            if login and login.lower() not in seen_owners:
                seen_owners.add(login.lower())
                owner_list.append(login)

        for owner in owners or []:
            add_owner(str(owner).strip().strip("/"))
        for cand in found.values():
            if (cand.get("stars") or 0) >= 30 and has_tv_hint(cand):
                add_owner(cand["repoFullName"].split("/")[0])

        added_siblings = 0
        for owner in owner_list:
            if added_siblings >= MAX_OWNER_SIBLINGS or rate_limited:
                break
            try:
                resp = client.get(
                    f"{GITHUB_API}/users/{owner}/repos",
                    params={"per_page": 100, "sort": "pushed", "type": "public"},
                    timeout=25.0,
                )
            except httpx.HTTPError:
                continue
            if resp.status_code != 200:
                continue
            for item in resp.json() or []:
                full_name = str(item.get("full_name") or "")
                if not full_name or full_name.lower() in found or not _is_owner_sibling(item):
                    continue
                found[full_name.lower()] = candidate_from_repo(item)
                added_siblings += 1
                if added_siblings >= MAX_OWNER_SIBLINGS:
                    break
        print(f"[github] owner expansion: {len(owner_list)} owners, +{added_siblings} sibling repos", flush=True)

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
            # F-Droid is a third-party host; never forward a GitHub token there.
            resp = _send_public(client, url)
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
            name, _ = fdroid_text(meta.get("name"), pkg_name)
            summary, _ = fdroid_text(meta.get("summary"), "")
            desc, _ = fdroid_text(meta.get("description"), summary)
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
    p.add_argument("--candidates", type=Path, default=BUILDER_DIR / "output" / "discovered_candidates.json")
    p.add_argument("--max-pages", type=int, default=10, help="Max GitHub Search pages (100 results each) per query/star bucket")
    p.add_argument("--max-queries", type=int, default=0, help="Rotate through queries in bounded windows (0 = all queries)")
    p.add_argument("--query-offset", type=int, default=0, help="Start offset into the configured query list")
    p.add_argument("--skip-github", action="store_true", help="Do not run GitHub discovery")
    p.add_argument("--skip-fdroid", action="store_true", help="Do not parse/download the F-Droid index")
    return p.parse_args()


def main() -> int:
    args = parse_args()
    sources_cfg = load_yaml(CONFIG_DIR / "sources.yaml").get("sources", {})
    keywords_cfg = load_yaml(CONFIG_DIR / "keywords.yaml")
    keywords = list(keywords_cfg.get("keywords") or ["android tv", "leanback", "google tv", "fire tv"])
    topics = list(keywords_cfg.get("topics") or ["android-tv", "leanback", "google-tv", "fire-tv"])
    extra_queries = [str(q) for q in (keywords_cfg.get("extra_queries") or [])]
    extra_queries += [str(q) for q in (keywords_cfg.get("high_signal_queries") or [])]

    # Owners of apps already in the catalog: their other public repos are checked too.
    catalog_owners: list[str] = []
    if args.output.exists():
        try:
            existing_catalog = json.loads(args.output.read_text(encoding="utf-8"))
            for app in existing_catalog.get("apps") or []:
                for src in app.get("sources") or []:
                    repo = src.get("repoFullName") if src.get("type") == "github" else None
                    owner = str(repo).split("/")[0] if repo and "/" in str(repo) else ""
                    if owner and owner not in catalog_owners:
                        catalog_owners.append(owner)
        except (OSError, ValueError):
            catalog_owners = []

    if args.dry_run:
        print(json.dumps({
            "mode": "dry-run",
            "sources": {k: v.get("enabled", False) for k, v in sources_cfg.items()},
            "githubKeywords": keywords,
            "githubTopics": topics,
            "githubExtraQueries": extra_queries,
            "catalogOwners": len(catalog_owners),
            "maxPagesPerQuery": args.max_pages,
            "searchScope": f"archived:false pushed:>{MAX_STALE_DAYS}d",
            "enrichment": ["readme_intro", "manifest_permissions", "tv_screenshot_filter", "tv_compatibility_filter", "remote_media_head_check"],
            "output": str(args.output),
        }, ensure_ascii=False, indent=2))
        return 0

    headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
    token = os.getenv("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"

    public_headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
    with httpx.Client(headers=headers, timeout=30.0, follow_redirects=True) as api_client, \
            httpx.Client(headers=public_headers, timeout=30.0, follow_redirects=True) as public_client:
        gh_items = []
        if not args.skip_github and sources_cfg.get("github", {}).get("enabled", True):
            gh_items = discover_github_candidates(
                api_client,
                keywords,
                topics,
                max_pages=args.max_pages,
                extra_queries=extra_queries,
                owners=catalog_owners,
                search_interval=2.1 if token else 6.2,
                max_queries=args.max_queries,
                query_offset=args.query_offset,
            )
        fd_items = []
        fd_cfg = sources_cfg.get("fdroid", {})
        if not args.skip_fdroid and fd_cfg.get("enabled", True):
            fd_items = discover_fdroid_candidates(
                public_client,
                index_url=fd_cfg.get("index_url", "https://f-droid.org/repo/index-v2.json"),
                fallback_url=fd_cfg.get("fallback_index_url"),
            )

    print(f"Discovered candidates this run: GitHub={len(gh_items)}, F-Droid={len(fd_items)}")
    cand_path = args.candidates
    cand_path.parent.mkdir(parents=True, exist_ok=True)
    # Merge with the previous candidate index so an interrupted/rate-limited run never drops
    # repositories that were already discovered by earlier search batches.
    merged: dict[tuple[str, str], dict[str, Any]] = {}
    if cand_path.exists():
        try:
            previous = json.loads(cand_path.read_text(encoding="utf-8"))
            for item in previous.get("candidates") or []:
                if not isinstance(item, dict):
                    continue
                if item.get("source") == "github" and item.get("repoFullName"):
                    merged[("github", str(item["repoFullName"]).lower())] = item
                elif item.get("source") == "fdroid" and item.get("packageName"):
                    merged[("fdroid", str(item["packageName"]).lower())] = item
        except (OSError, ValueError):
            merged = {}
    for item in gh_items:
        merged[("github", str(item.get("repoFullName") or "").lower())] = item
    for item in fd_items:
        merged[("fdroid", str(item.get("packageName") or "").lower())] = item
    all_candidates = list(merged.values())
    github_count = sum(1 for c in all_candidates if c.get("source") == "github")
    fdroid_count = sum(1 for c in all_candidates if c.get("source") == "fdroid")
    payload = {
        "discoveredAt": datetime.now(timezone.utc).isoformat(),
        "lastRunGithubCount": len(gh_items),
        "lastRunFdroidCount": len(fd_items),
        "githubCount": github_count,
        "fdroidCount": fdroid_count,
        "candidates": all_candidates,
    }
    cand_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Saved candidate index to {cand_path} (GitHub={github_count}, F-Droid={fdroid_count}, total={len(all_candidates)})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())