"""Scheme C recommendation data metrics (sidecar, not part of the catalog schema).

The catalog schema documents only published app fields, so recommendation-only
data lives next to it in output/recommendation_metrics.json and
output/download_snapshots.json. Everything here is derived from real data:

- downloadGrowth: current GitHub release download total compared with a real
  earlier snapshot (no fabricated growth, missing when no baseline exists);
- content: README / release text analysis (screenshots, Chinese copy, changelog);
- repoBranches: default branch captured from the GitHub repo API response so
  raw.githubusercontent.com README fetches need no extra REST API calls.

The Android app never reads these files: home_feed.py consumes them on the
server and publishes only the ordered app IDs in catalog.homeFeed.
"""

from __future__ import annotations

import json
import os
import re
import tempfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

BUILDER_DIR = Path(__file__).resolve().parent
DEFAULT_METRICS_PATH = BUILDER_DIR / "output" / "recommendation_metrics.json"
DEFAULT_SNAPSHOTS_PATH = BUILDER_DIR / "output" / "download_snapshots.json"

METRICS_VERSION = 1
DAY_MS = 24 * 60 * 60 * 1000
GROWTH_WINDOW_DAYS = 7
MIN_BASELINE_AGE_MS = 12 * 60 * 60 * 1000
MAX_BASELINE_AGE_DAYS = GROWTH_WINDOW_DAYS + 30
MAX_SNAPSHOTS = 120
SNAPSHOT_RETENTION_DAYS = 90
SNAPSHOT_REPLACE_WINDOW_MS = 60 * 60 * 1000
CONTENT_CACHE_DAYS = 7

CJK_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff]")
_MD_IMG_RE = re.compile(r"!\[[^\]]*\]\((https?://[^)\s]+)\)")
_HTML_IMG_RE = re.compile(r"""<img[^>]+src=["'](https?://[^"']+)["']""", re.I)
_BADGE_RE = re.compile(
    r"(shields\.io|badgen\.net|github\.com/.+/workflows/.+/badge|codecov\.io|travis-ci\.org|"
    r"circleci\.com|img\.shields\.io|star-history\.com|hits\.seeyoufarm\.com)",
    re.I,
)


def _iso_from_ms(now_ms: int) -> str:
    return datetime.fromtimestamp(now_ms / 1000, tz=timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def parse_timestamp_ms(value: Any) -> int | None:
    if not isinstance(value, str) or not value.strip():
        return None
    raw = value.strip()
    try:
        dt = datetime.fromisoformat(raw.replace("Z", "+00:00"))
    except ValueError:
        return None
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return int(dt.timestamp() * 1000)


def _now_ms(now_ms: int | None = None) -> int:
    if now_ms is not None:
        return int(now_ms)
    return int(datetime.now(timezone.utc).timestamp() * 1000)


def read_json(path: Path, default: Any) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def write_json_atomic(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
    fd, tmp_name = tempfile.mkstemp(prefix="." + path.name + "-", suffix=".tmp", dir=str(path.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)
        os.replace(tmp_name, path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise


# ---- download snapshots & growth ------------------------------------------------

def app_download_totals(apps: list[dict[str, Any]]) -> dict[str, int]:
    """Current known download total per app (only real non-negative integers)."""
    totals: dict[str, int] = {}
    for app in apps:
        if not isinstance(app, dict):
            continue
        app_id = app.get("id")
        popularity = app.get("popularity")
        if not isinstance(app_id, str) or not isinstance(popularity, dict):
            continue
        value = popularity.get("downloads")
        if isinstance(value, bool) or not isinstance(value, int) or value < 0:
            continue
        totals[app_id] = value
    return totals


def load_snapshots(path: Path) -> list[dict[str, Any]]:
    data = read_json(path, {"snapshots": []})
    snapshots = data.get("snapshots") if isinstance(data, dict) else None
    if not isinstance(snapshots, list):
        return []
    valid: list[dict[str, Any]] = []
    for item in snapshots:
        if not isinstance(item, dict):
            continue
        if parse_timestamp_ms(item.get("takenAt")) is None:
            continue
        downloads = item.get("downloads")
        if not isinstance(downloads, dict):
            continue
        valid.append(item)
    valid.sort(key=lambda snap: parse_timestamp_ms(snap.get("takenAt")) or 0)
    return valid


def pick_growth_baseline(
    snapshots: list[dict[str, Any]],
    now_ms: int,
    *,
    window_days: int = GROWTH_WINDOW_DAYS,
    min_age_ms: int = MIN_BASELINE_AGE_MS,
    max_age_days: int = MAX_BASELINE_AGE_DAYS,
) -> dict[str, Any] | None:
    """Pick the real snapshot closest to N days ago (never newer than min_age_ms)."""
    target_age = window_days * DAY_MS
    candidates: list[tuple[int, dict[str, Any]]] = []
    for snap in snapshots:
        taken = parse_timestamp_ms(snap.get("takenAt"))
        if taken is None:
            continue
        age = now_ms - taken
        if age < min_age_ms or age > max_age_days * DAY_MS:
            continue
        candidates.append((age, snap))
    if not candidates:
        return None
    return min(candidates, key=lambda pair: abs(pair[0] - target_age))[1]


def compute_download_growth(
    current: dict[str, int],
    snapshots: list[dict[str, Any]],
    now_ms: int,
) -> dict[str, dict[str, Any]]:
    """Current downloads vs baseline snapshot; empty when no real baseline exists."""
    baseline = pick_growth_baseline(snapshots, now_ms)
    if baseline is None:
        return {}
    base_downloads = baseline.get("downloads") or {}
    baseline_at = baseline.get("takenAt")
    baseline_ms = parse_timestamp_ms(baseline_at) or now_ms
    window_days = max(1, round((now_ms - baseline_ms) / DAY_MS))
    result: dict[str, dict[str, Any]] = {}
    for app_id, cur in current.items():
        if isinstance(cur, bool) or not isinstance(cur, int) or cur < 0:
            continue
        old = base_downloads.get(app_id)
        if isinstance(old, bool) or not isinstance(old, int) or old < 0:
            # App entered the catalog after the baseline snapshot: its whole
            # current total is new since the baseline, not invented data.
            old = 0
        result[app_id] = {
            "baseline": old,
            "current": cur,
            "delta": cur - old,
            "windowDays": window_days,
            "baselineAt": baseline_at,
        }
    return result


def trim_snapshots(snapshots: list[dict[str, Any]], now_ms: int) -> list[dict[str, Any]]:
    cutoff = now_ms - SNAPSHOT_RETENTION_DAYS * DAY_MS
    kept = [
        snap for snap in snapshots
        if (parse_timestamp_ms(snap.get("takenAt")) or 0) >= cutoff
    ]
    if len(kept) > MAX_SNAPSHOTS:
        kept = kept[-MAX_SNAPSHOTS:]
    return kept


def record_download_snapshot(
    catalog: dict[str, Any],
    snapshots_path: Path = DEFAULT_SNAPSHOTS_PATH,
    now_ms: int | None = None,
) -> dict[str, Any]:
    """Append the current real download totals and return recomputed growth metrics."""
    now_ms = _now_ms(now_ms)
    now_iso = _iso_from_ms(now_ms)
    snapshots = load_snapshots(snapshots_path)
    current = app_download_totals(catalog.get("apps") or [])
    growth = compute_download_growth(current, snapshots, now_ms)
    new_snap = {"takenAt": now_iso, "downloads": current}
    last_ms = parse_timestamp_ms(snapshots[-1].get("takenAt")) if snapshots else None
    if last_ms is not None and 0 <= now_ms - last_ms < SNAPSHOT_REPLACE_WINDOW_MS:
        snapshots[-1] = new_snap
    else:
        snapshots.append(new_snap)
    snapshots = trim_snapshots(snapshots, now_ms)
    write_json_atomic(snapshots_path, {"version": 1, "snapshots": snapshots})
    return {
        "growth": growth,
        "snapshotCount": len(snapshots),
        "appsWithGrowth": len(growth),
        "baselineAt": next(iter(growth.values())).get("baselineAt") if growth else None,
    }


# ---- README / release content metrics -------------------------------------------

def _image_urls(text: str | None) -> list[str]:
    if not text:
        return []
    found: list[str] = []
    for pattern in (_MD_IMG_RE, _HTML_IMG_RE):
        for match in pattern.finditer(text):
            url = match.group(1).strip()
            if url and not _BADGE_RE.search(url) and url not in found:
                found.append(url)
    return found


def analyze_content(
    app: dict[str, Any],
    en_readme: str | None = None,
    zh_readme: str | None = None,
    fetched_at: str | None = None,
) -> dict[str, Any]:
    """Derive recommendation content metrics from real README/release text."""
    en = en_readme or ""
    zh = zh_readme or ""
    readme_images = _image_urls(en) + [u for u in _image_urls(zh) if u not in _image_urls(en)]
    release_images: list[str] = []
    changelog_present = False
    for release in app.get("releases") or []:
        if not isinstance(release, dict):
            continue
        body = release.get("changelog")
        if isinstance(body, str) and body.strip():
            changelog_present = True
            for url in _image_urls(body):
                if url not in release_images:
                    release_images.append(url)
    app_copy = " ".join(
        str(app.get(field) or "")
        for field in ("name", "summary", "description", "summaryEn", "descriptionEn")
    )
    has_chinese = bool(CJK_RE.search(app_copy) or (zh and CJK_RE.search(zh)))
    return {
        "readmeFound": bool(en or zh),
        "readmeZhFound": bool(zh and CJK_RE.search(zh)),
        "readmeChars": len(en) + len(zh),
        "readmeScreenshots": len(readme_images),
        "releaseScreenshots": len(release_images),
        "changelogPresent": changelog_present,
        "hasChineseCopy": has_chinese,
        "fetchedAt": fetched_at,
    }


# ---- metrics file ----------------------------------------------------------------

def empty_metrics() -> dict[str, Any]:
    return {
        "version": METRICS_VERSION,
        "updatedAt": None,
        "repoBranches": {},
        "content": {},
        "downloadGrowth": {},
    }


def normalize_metrics(data: Any) -> dict[str, Any]:
    base = empty_metrics()
    if not isinstance(data, dict):
        return base
    for key in ("repoBranches", "content", "downloadGrowth"):
        value = data.get(key)
        if isinstance(value, dict):
            base[key] = value
    if isinstance(data.get("updatedAt"), str):
        base["updatedAt"] = data["updatedAt"]
    return base


def load_recommendation_metrics(path: Path = DEFAULT_METRICS_PATH) -> dict[str, Any]:
    return normalize_metrics(read_json(path, {}))


def save_recommendation_metrics(metrics: dict[str, Any], path: Path = DEFAULT_METRICS_PATH) -> None:
    write_json_atomic(path, normalize_metrics(metrics))


def merge_repo_branches(metrics: dict[str, Any], branches: dict[str, str]) -> int:
    """Merge {repo: branch} into metrics['repoBranches']; returns updated count."""
    target = metrics.setdefault("repoBranches", {})
    updated = 0
    for repo, branch in branches.items():
        if not isinstance(repo, str) or not repo or not isinstance(branch, str) or not branch:
            continue
        if target.get(repo) != branch:
            target[repo] = branch
            updated += 1
    return updated


def update_content_cache(
    metrics: dict[str, Any],
    app_id: str,
    content: dict[str, Any],
) -> None:
    metrics.setdefault("content", {})[app_id] = content


def is_content_cache_fresh(
    content: dict[str, Any] | None,
    now_ms: int,
    ttl_days: int = CONTENT_CACHE_DAYS,
) -> bool:
    if not isinstance(content, dict):
        return False
    fetched_ms = parse_timestamp_ms(content.get("fetchedAt"))
    if fetched_ms is None:
        return False
    return 0 <= now_ms - fetched_ms < ttl_days * DAY_MS


def summarize_metrics(metrics: dict[str, Any]) -> dict[str, int]:
    content = metrics.get("content") if isinstance(metrics.get("content"), dict) else {}
    growth = metrics.get("downloadGrowth") if isinstance(metrics.get("downloadGrowth"), dict) else {}
    branches = metrics.get("repoBranches") if isinstance(metrics.get("repoBranches"), dict) else {}
    return {
        "repoBranches": len(branches),
        "content": len(content),
        "contentReadme": sum(1 for c in content.values() if isinstance(c, dict) and c.get("readmeFound")),
        "contentChinese": sum(1 for c in content.values() if isinstance(c, dict) and c.get("hasChineseCopy")),
        "growth": len(growth),
        "growthPositive": sum(
            1 for g in growth.values() if isinstance(g, dict) and isinstance(g.get("delta"), int) and g["delta"] > 0
        ),
    }
