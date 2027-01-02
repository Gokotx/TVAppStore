"""Server-side home feed recommendation for TVAppStore.

The Android client does not rank apps. This module builds the home shelves
(hero, editorial, charts, media, tools, all) from catalog metadata plus the
scheme C sidecar metrics (download growth snapshots, README/release content,
APK manifest completeness) and stores only app IDs in `catalog.homeFeed`;
the client loads and displays the order exactly as published.

Scheme B (stars, downloads, forks, recency, metadata richness, TV evidence,
official source trust, APK verification) and scheme C (download growth,
README/release content, APK manifest completeness) are merged as a weighted
average. Missing metrics are excluded and the remaining weights are
renormalized, so apps without a data source (e.g. official-site apps without
GitHub stars) are not penalized as zero. A deterministic daily jitter keeps a
small amount of rotation on the "all" shelf.

The home hero ("Editors' Pick") is a fixed manual list from
config/hero_apps.yaml, ranked by its own deterministic weighted score (no
daily jitter). Curated picks also become the catalog's featured flags.
"""

from __future__ import annotations

import math
from dataclasses import dataclass
from datetime import datetime, timezone
from functools import cmp_to_key
from pathlib import Path
from typing import Any, Callable, Iterable

import yaml

DAY_MS = 24 * 60 * 60 * 1000
RECENCY_HALF_LIFE_DAYS = 90.0
EDITORIAL_LIMIT = 6
CHARTS_LIMIT = 6
ALGORITHM = "tvappstore-home-feed-v3"
SHELF_FIELDS = ("hero", "editorial", "charts", "media", "tools", "all")
DEFAULT_HERO_APPS_PATH = Path(__file__).resolve().parent / "config" / "hero_apps.yaml"
DEFAULT_HERO_ICONS_PATH = Path(__file__).resolve().parent / "config" / "hero_icons.yaml"
REPO_ROOT = Path(__file__).resolve().parents[1]
PUBLIC_ASSET_BASE_URL = "https://raw.githubusercontent.com/Gokotx/TVAppStore/main/"

MEDIA_CATEGORIES = frozenset(
    {
        "media-center",
        "video-player",
        "streaming",
        "iptv",
        "games",
        "music",
    }
)
TOOL_CATEGORIES = frozenset(
    {
        "launcher",
        "browser",
        "file-manager",
        "system-tools",
    }
)
TV_TAGS = frozenset(
    {
        "android-tv",
        "androidtv",
        "google-tv",
        "googletv",
        "fire-tv",
        "firetv",
        "leanback",
        "tv",
    }
)

# Weighted-average profiles: scheme B signals + scheme C signals + daily jitter.
# Each profile sums to 1.0 when every metric is available; unavailable metrics
# are dropped and the remaining weights renormalized per app.
# Home hero ranking for manually curated apps. Emphasis on stars/downloads and
# metadata/content completeness; deterministic (no daily jitter).
HERO_WEIGHTS = {
    "stars": 0.16,
    "downloads": 0.16,
    "forks": 0.04,
    "recency": 0.10,
    "richness": 0.12,
    "tv": 0.06,
    "trust": 0.04,
    "apk": 0.10,
    "growth": 0.08,
    "content": 0.14,
}
EDITORIAL_WEIGHTS = {
    "stars": 0.12,
    "downloads": 0.09,
    "forks": 0.03,
    "recency": 0.16,
    "richness": 0.11,
    "tv": 0.07,
    "trust": 0.08,
    "apk": 0.08,
    "growth": 0.10,
    "content": 0.14,
    "jitter": 0.02,
}
CHART_WEIGHTS = {
    "stars": 0.32,
    "downloads": 0.28,
    "forks": 0.10,
    "growth": 0.25,
    "recency": 0.05,
}
MEDIA_WEIGHTS = {
    "stars": 0.14,
    "downloads": 0.16,
    "recency": 0.20,
    "richness": 0.11,
    "tv": 0.09,
    "trust": 0.05,
    "apk": 0.08,
    "growth": 0.08,
    "content": 0.08,
    "jitter": 0.01,
}
TOOL_WEIGHTS = {
    "stars": 0.16,
    "downloads": 0.15,
    "forks": 0.05,
    "recency": 0.19,
    "richness": 0.11,
    "tv": 0.06,
    "trust": 0.05,
    "apk": 0.08,
    "growth": 0.07,
    "content": 0.06,
    "jitter": 0.02,
}
ALL_WEIGHTS = {
    "stars": 0.17,
    "downloads": 0.14,
    "forks": 0.06,
    "recency": 0.17,
    "richness": 0.10,
    "tv": 0.07,
    "trust": 0.06,
    "apk": 0.07,
    "growth": 0.08,
    "content": 0.06,
    "jitter": 0.02,
}


@dataclass
class _Signals:
    app: dict[str, Any]
    app_id: str
    stars: int
    downloads_raw: int
    updated_at: str
    primary_category: str
    values: dict[str, float | None]


def _is_number(value: Any) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool)


def _int_or_zero(value: Any) -> int:
    if not _is_number(value):
        return 0
    return max(0, int(value))


def _optional_int(value: Any) -> int | None:
    if not _is_number(value):
        return None
    return max(0, int(value))


def _apk_asset_url(asset: Any) -> bool:
    if not isinstance(asset, dict):
        return False
    url = asset.get("url")
    if not isinstance(url, str) or not url.strip():
        return False
    path = url.strip().split("?", 1)[0].split("#", 1)[0].lower()
    return path.endswith(".apk") or asset.get("sourceType") == "official_website"


def has_downloadable_apk(app: Any) -> bool:
    """True when the app has at least one non-empty APK download asset."""
    if not isinstance(app, dict):
        return False
    releases = app.get("releases")
    if not isinstance(releases, list):
        return False
    for release in releases:
        if not isinstance(release, dict):
            continue
        assets = release.get("assets")
        if not isinstance(assets, list):
            continue
        if any(_apk_asset_url(asset) for asset in assets):
            return True
    return False


# Home recommendations target modern Android TV devices (Android 7+/64-bit capable).
# Apps that only ship legacy 32-bit or pre-Android-7 APKs stay searchable in the
# catalog but are not promoted on the home shelves where their detail page would
# show no installable APK on current 64-bit-only Android TV / emulator images.
RECOMMENDABLE_MIN_TARGET_SDK = 24
RECOMMENDABLE_ABIS = frozenset({"arm64-v8a", "x86_64", "universal"})


def _asset_recommendable(asset: Any) -> bool:
    if not _apk_asset_url(asset) or asset.get("isSplitApk"):
        return False
    target_sdk = asset.get("targetSdk")
    if isinstance(target_sdk, (int, float)) and not isinstance(target_sdk, bool):
        if target_sdk < RECOMMENDABLE_MIN_TARGET_SDK:
            return False
    abis = asset.get("abis")
    if isinstance(abis, list) and abis:
        lowered = {str(abi).strip().lower() for abi in abis if isinstance(abi, str)}
        if not (lowered & RECOMMENDABLE_ABIS):
            return False
    return True


def has_recommendable_apk(app: Any) -> bool:
    """True when the app has an APK installable on modern 64-bit Android TV devices."""
    if not isinstance(app, dict):
        return False
    releases = app.get("releases")
    if not isinstance(releases, list):
        return False
    for release in releases:
        if not isinstance(release, dict):
            continue
        assets = release.get("assets")
        if not isinstance(assets, list):
            continue
        if any(_asset_recommendable(asset) for asset in assets):
            return True
    return False


def _is_blank(value: Any) -> bool:
    return not isinstance(value, str) or not value.strip()


def _parse_updated_at_ms(value: Any) -> int | None:
    if not isinstance(value, str):
        return None
    raw = value.strip()
    if not raw:
        return None
    try:
        dt = datetime.fromisoformat(raw.replace("Z", "+00:00"))
    except ValueError:
        try:
            dt = datetime.fromisoformat(raw[:10])
        except ValueError:
            return None
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return int(dt.timestamp() * 1000)


def _normalize_log(value: int, max_log: float) -> float:
    if value <= 0 or max_log <= 0.0:
        return 0.0
    return min(max(math.log(1.0 + value) / max_log, 0.0), 1.0)


def _recency_score(updated_at: str, now_ms: int) -> float:
    updated_ms = _parse_updated_at_ms(updated_at)
    if updated_ms is None:
        return 0.0
    age_days = max(0, now_ms - updated_ms) / DAY_MS
    return min(max(math.exp(-math.log(2.0) * age_days / RECENCY_HALF_LIFE_DAYS), 0.0), 1.0)


def _richness_score(app: dict[str, Any]) -> float:
    media = app.get("media") if isinstance(app.get("media"), dict) else {}
    score = 0
    if not _is_blank(media.get("icon")) or not _is_blank(media.get("tile")):
        score += 1
    screenshots = media.get("screenshots")
    if isinstance(screenshots, list) and screenshots:
        score += 1
    if not _is_blank(app.get("description")) or not _is_blank(app.get("summary")):
        score += 1
    if not _is_blank(app.get("license")):
        score += 1
    if not _is_blank(app.get("repository")) or not _is_blank(app.get("website")):
        score += 1
    releases = app.get("releases")
    if isinstance(releases, list) and releases:
        score += 1
    return score / 6.0


def _tv_affinity_score(app: dict[str, Any]) -> float:
    tags = app.get("tags")
    if not isinstance(tags, list):
        return 0.0
    for tag in tags:
        if isinstance(tag, str) and tag.strip().lower() in TV_TAGS:
            return 1.0
    return 0.0


def _tv_evidence_score(app: dict[str, Any]) -> float:
    """Prefer verified manifest compatibility levels over tag keywords."""
    compatibility = app.get("compatibility")
    level = compatibility.get("level") if isinstance(compatibility, dict) else None
    if isinstance(level, str):
        mapped = {"T1": 1.0, "T2": 0.75, "T3": 0.4}.get(level.strip().upper())
        if mapped is not None:
            return mapped
    return _tv_affinity_score(app)


def _official_trust(app: dict[str, Any]) -> float | None:
    """1.0 for apps backed by an official source; unavailable (None) otherwise."""
    sources = app.get("sources")
    if not isinstance(sources, list):
        return None
    for source in sources:
        if not isinstance(source, dict):
            continue
        if source.get("trustLevel") == "official" or source.get("type") == "official_website":
            return 1.0
    return None


def _apk_quality_score(app: dict[str, Any]) -> float | None:
    """Completeness of real APK manifest metadata (None when none is known)."""
    releases = app.get("releases")
    if not isinstance(releases, list):
        return None
    permissions = app.get("permissions")
    has_permissions = isinstance(permissions, list) and len(permissions) > 0
    best: float | None = None
    for release in releases:
        if not isinstance(release, dict):
            continue
        version_hits = 0
        if _is_number(release.get("versionCode")):
            version_hits += 1
        if not _is_blank(release.get("versionName")):
            version_hits += 1
        assets = release.get("assets")
        if not isinstance(assets, list):
            continue
        for asset in assets:
            if not _apk_asset_url(asset):
                continue
            hits = 0
            has_manifest = False
            for key in ("minSdk", "targetSdk"):
                if _is_number(asset.get(key)):
                    hits += 1
                    has_manifest = True
            if isinstance(asset.get("abis"), list):
                hits += 1
                has_manifest = True
            if any(
                isinstance(asset.get(key), str) and asset[key].strip()
                for key in ("sha256", "localSha256", "signingCertSha256")
            ):
                hits += 1
                has_manifest = True
            if not has_manifest:
                continue
            total = hits + (1 if has_permissions else 0) + version_hits
            score = min(total / 7.0, 1.0)
            best = score if best is None else max(best, score)
    return best


def _metrics_growth_maps(metrics: dict[str, Any] | None) -> tuple[dict[str, dict[str, Any]], float]:
    if not isinstance(metrics, dict):
        return {}, 0.0
    raw = metrics.get("downloadGrowth")
    if not isinstance(raw, dict):
        return {}, 0.0
    entries = {str(k): v for k, v in raw.items() if isinstance(v, dict)}
    max_delta = 0
    for entry in entries.values():
        delta = entry.get("delta")
        if _is_number(delta) and delta > max_delta:
            max_delta = int(delta)
    return entries, math.log(1.0 + max_delta) if max_delta > 0 else 0.0


def _growth_score(app_id: str, growth_map: dict[str, dict[str, Any]], max_growth_log: float) -> float | None:
    entry = growth_map.get(app_id)
    if not isinstance(entry, dict):
        return None
    delta = entry.get("delta")
    if not _is_number(delta):
        return None
    if max_growth_log <= 0.0:
        return 0.0
    return min(max(math.log(1.0 + max(0.0, float(delta))) / max_growth_log, 0.0), 1.0)


def _content_score(entry: Any) -> float | None:
    """Content completeness from README/release analysis; None when not collected."""
    if not isinstance(entry, dict):
        return None
    shots = 0
    for key in ("readmeScreenshots", "releaseScreenshots"):
        value = entry.get(key)
        if _is_number(value):
            shots += int(value)
    chars = entry.get("readmeChars")
    return (
        0.30 * (1.0 if entry.get("readmeFound") else 0.0)
        + 0.20 * (1.0 if entry.get("hasChineseCopy") else 0.0)
        + 0.25 * min(shots / 3.0, 1.0)
        + 0.15 * (1.0 if entry.get("changelogPresent") else 0.0)
        + 0.10 * min((chars if _is_number(chars) else 0) / 1500.0, 1.0)
    )


def _category_list(app: dict[str, Any]) -> list[dict[str, Any]]:
    categories = app.get("categories")
    if not isinstance(categories, list):
        return []
    return [c for c in categories if isinstance(c, dict)]


def _primary_category(app: dict[str, Any]) -> str:
    categories = _category_list(app)
    primary = next((c for c in categories if c.get("isPrimary")), None)
    if primary is None and categories:
        primary = categories[0]
    raw = primary.get("id") if primary else None
    if not isinstance(raw, str):
        return "other"
    normalized = raw.strip().lower()
    return normalized or "other"


def _has_category(app: dict[str, Any], wanted: frozenset[str]) -> bool:
    for category in _category_list(app):
        cid = category.get("id")
        if isinstance(cid, str) and cid.strip().lower() in wanted:
            return True
    return False


def _daily_jitter(app_id: str, epoch_day: int) -> float:
    """Deterministic [0, 1) value per app and UTC day (FNV-1a, same as the old client)."""
    value = 1125899906842597
    key = f"{app_id}#{epoch_day}"
    for ch in key:
        value ^= ord(ch)
        value = (value * 1099511628211) & 0xFFFFFFFFFFFFFFFF
    positive = value >> 1
    return (positive % 1000003) / 1000003.0


def _signals(
    app: dict[str, Any],
    now_ms: int,
    epoch_day: int,
    max_star_log: float,
    max_download_log: float,
    max_fork_log: float,
    growth_map: dict[str, dict[str, Any]],
    max_growth_log: float,
    content_map: dict[str, Any],
) -> _Signals:
    popularity = app.get("popularity") if isinstance(app.get("popularity"), dict) else {}
    stars = _optional_int(popularity.get("stars"))
    downloads = _optional_int(popularity.get("downloads"))
    forks = _optional_int(popularity.get("forks"))
    app_id = str(app.get("id", ""))
    updated_at = app.get("updatedAt")
    updated_text = updated_at if isinstance(updated_at, str) else ""
    content_entry = content_map.get(app_id)
    values: dict[str, float | None] = {
        "stars": _normalize_log(stars, max_star_log) if stars is not None else None,
        "downloads": _normalize_log(downloads, max_download_log) if downloads is not None else None,
        "forks": _normalize_log(forks, max_fork_log) if forks is not None else None,
        "recency": _recency_score(updated_text, now_ms),
        "richness": _richness_score(app),
        "tv": _tv_evidence_score(app),
        "trust": _official_trust(app),
        "apk": _apk_quality_score(app),
        "growth": _growth_score(app_id, growth_map, max_growth_log),
        "content": _content_score(content_entry),
        "jitter": _daily_jitter(app_id, epoch_day),
    }
    return _Signals(
        app=app,
        app_id=app_id,
        stars=stars if stars is not None else 0,
        downloads_raw=downloads if downloads is not None else 0,
        updated_at=updated_text,
        primary_category=_primary_category(app),
        values=values,
    )


def _weighted_score(weights: dict[str, float], values: dict[str, float | None]) -> float:
    """Weighted average over available metrics (renormalized by available weights)."""
    numerator = 0.0
    denominator = 0.0
    for key, weight in weights.items():
        value = values.get(key)
        if value is None:
            continue
        numerator += weight * value
        denominator += weight
    if denominator <= 0.0:
        return 0.0
    return numerator / denominator


def _hero_score(s: _Signals) -> float:
    return _weighted_score(HERO_WEIGHTS, s.values)


def _editorial_score(s: _Signals) -> float:
    return _weighted_score(EDITORIAL_WEIGHTS, s.values)


def _chart_score(s: _Signals) -> float:
    return _weighted_score(CHART_WEIGHTS, s.values)


def _media_score(s: _Signals) -> float:
    return _weighted_score(MEDIA_WEIGHTS, s.values)


def _tool_score(s: _Signals) -> float:
    return _weighted_score(TOOL_WEIGHTS, s.values)


def _all_score(s: _Signals) -> float:
    return _weighted_score(ALL_WEIGHTS, s.values)


def _rank_compare(score: Callable[[_Signals], float]) -> Callable[[_Signals, _Signals], int]:
    def compare(a: _Signals, b: _Signals) -> int:
        sa, sb = score(a), score(b)
        if sa != sb:
            return -1 if sa > sb else 1
        if a.stars != b.stars:
            return -1 if a.stars > b.stars else 1
        if a.downloads_raw != b.downloads_raw:
            return -1 if a.downloads_raw > b.downloads_raw else 1
        if a.updated_at != b.updated_at:
            return -1 if a.updated_at > b.updated_at else 1
        if a.app_id != b.app_id:
            return -1 if a.app_id < b.app_id else 1
        return 0

    return compare


def _sorted_signals(items: Iterable[_Signals], score: Callable[[_Signals], float]) -> list[_Signals]:
    return sorted(items, key=cmp_to_key(_rank_compare(score)))


def _pick_editorial(candidates: list[_Signals], limit: int) -> list[_Signals]:
    if limit <= 0:
        return []
    ordered = _sorted_signals(candidates, _editorial_score)
    picked: list[_Signals] = []
    used_categories: set[str] = set()
    for signal in ordered:
        if signal.primary_category in used_categories:
            continue
        picked.append(signal)
        used_categories.add(signal.primary_category)
        if len(picked) == limit:
            break
    if len(picked) < limit:
        picked_ids = {s.app_id for s in picked}
        for signal in ordered:
            if signal.app_id in picked_ids:
                continue
            picked.append(signal)
            if len(picked) == limit:
                break
    return picked


def _interleave_by_category(candidates: list[_Signals], score: Callable[[_Signals], float]) -> list[_Signals]:
    if not candidates:
        return []
    groups: dict[str, list[_Signals]] = {}
    for signal in candidates:
        groups.setdefault(signal.primary_category, []).append(signal)
    queues = [
        sorted(queue, key=cmp_to_key(_rank_compare(score)))
        for queue in groups.values()
    ]
    queues.sort(key=lambda queue: -score(queue[0]))
    indices = [0] * len(queues)
    result: list[_Signals] = []
    while True:
        added = False
        for i, queue in enumerate(queues):
            index = indices[i]
            if index >= len(queue):
                continue
            result.append(queue[index])
            indices[i] = index + 1
            added = True
        if not added:
            break
    return result


def load_hero_app_selectors(path: Path | str = DEFAULT_HERO_APPS_PATH) -> list[str]:
    """Load the manually curated hero list (IDs, package names, or app names)."""
    config_path = Path(path)
    if not config_path.exists():
        return []
    try:
        data = yaml.safe_load(config_path.read_text(encoding="utf-8"))
    except (OSError, yaml.YAMLError) as exc:
        raise ValueError(f"invalid hero apps config {config_path}: {exc}") from exc
    if data is None:
        return []
    raw = data.get("apps") if isinstance(data, dict) else data
    if not isinstance(raw, list):
        return []
    selectors: list[str] = []
    for item in raw:
        value: Any = None
        if isinstance(item, str):
            value = item
        elif isinstance(item, dict):
            for key in ("id", "packageName", "nameEn", "name"):
                candidate = item.get(key)
                if isinstance(candidate, str) and candidate.strip():
                    value = candidate
                    break
        if isinstance(value, str) and value.strip():
            selectors.append(value.strip())
    return selectors


def load_hero_icon_overrides(path: Path | str = DEFAULT_HERO_ICONS_PATH) -> dict[str, str]:
    """Load verified icon URLs for curated Hero apps.

    Values may be absolute HTTPS URLs or repository-relative asset paths
    (for example catalog-assets/icons/mydv.png). Local paths must exist so a
    typo fails the build instead of silently publishing a broken Hero icon.
    """
    config_path = Path(path)
    if not config_path.exists():
        return {}
    try:
        data = yaml.safe_load(config_path.read_text(encoding="utf-8"))
    except (OSError, yaml.YAMLError) as exc:
        raise ValueError(f"invalid hero icons config {config_path}: {exc}") from exc
    raw = data.get("icons") if isinstance(data, dict) else None
    if not isinstance(raw, dict):
        return {}
    overrides: dict[str, str] = {}
    for key, value in raw.items():
        app_id = str(key).strip() if key is not None else ""
        ref = str(value).strip() if value is not None else ""
        if not app_id or not ref:
            continue
        if ref.startswith(("https://", "http://")):
            overrides[app_id] = ref
            continue
        rel = ref.replace("\\", "/").lstrip("/")
        asset_path = REPO_ROOT / rel
        if not rel or not asset_path.is_file():
            raise ValueError(f"hero icon for {app_id!r} not found: {ref!r}")
        overrides[app_id] = PUBLIC_ASSET_BASE_URL + rel
    return overrides


def apply_hero_icon_overrides(
    apps: Iterable[Any],
    hero_ids: Iterable[str],
    overrides: dict[str, str] | None = None,
) -> list[str]:
    """Ensure curated Hero apps use their verified icon assets."""
    if overrides is None:
        overrides = load_hero_icon_overrides()
    targets = set(str(app_id) for app_id in hero_ids if str(app_id))
    applied: list[str] = []
    for app in apps:
        if not isinstance(app, dict):
            continue
        app_id = str(app.get("id") or "")
        icon_url = overrides.get(app_id)
        if not icon_url or app_id not in targets:
            continue
        media = app.get("media")
        if not isinstance(media, dict):
            media = {}
            app["media"] = media
        if media.get("icon") != icon_url:
            media["icon"] = icon_url
        applied.append(app_id)
    return applied


def _normalize_hero_label(value: Any) -> str:
    return " ".join(str(value).split()).casefold()


def resolve_hero_apps(apps: Iterable[Any], selectors: Iterable[str]) -> list[dict[str, Any]]:
    """Resolve curated selectors to catalog apps.

    Preference order per selector: exact ID, exact packageName, case-insensitive
    ID/packageName, then case-insensitive name/nameEn. Ambiguous or missing
    selectors are ignored instead of guessing. Duplicate picks are removed.
    """
    by_id: dict[str, dict[str, Any]] = {}
    by_id_lower: dict[str, list[dict[str, Any]]] = {}
    by_package: dict[str, list[dict[str, Any]]] = {}
    by_package_lower: dict[str, list[dict[str, Any]]] = {}
    by_name: dict[str, list[dict[str, Any]]] = {}
    for app in apps:
        if not isinstance(app, dict):
            continue
        app_id = app.get("id")
        if not isinstance(app_id, str) or not app_id.strip():
            continue
        by_id.setdefault(app_id, app)
        by_id_lower.setdefault(app_id.casefold(), []).append(app)
        package = app.get("packageName")
        if isinstance(package, str) and package.strip():
            by_package.setdefault(package.strip(), []).append(app)
            by_package_lower.setdefault(package.strip().casefold(), []).append(app)
        for key in ("name", "nameEn"):
            label = app.get(key)
            if isinstance(label, str) and label.strip():
                by_name.setdefault(_normalize_hero_label(label), []).append(app)

    seen: set[str] = set()
    resolved: list[dict[str, Any]] = []
    for raw_selector in selectors:
        if not isinstance(raw_selector, str):
            continue
        selector = raw_selector.strip()
        if not selector:
            continue
        match: dict[str, Any] | None = None
        if selector in by_id:
            match = by_id[selector]
        elif selector in by_package and len(by_package[selector]) == 1:
            match = by_package[selector][0]
        else:
            lowered = selector.casefold()
            candidates: list[dict[str, Any]] = []
            if lowered in by_id_lower:
                candidates = by_id_lower[lowered]
            elif lowered in by_package_lower:
                candidates = by_package_lower[lowered]
            else:
                candidates = by_name.get(_normalize_hero_label(selector), [])
            if len(candidates) == 1:
                match = candidates[0]
        if match is None:
            continue
        app_id = str(match["id"])
        if app_id in seen:
            continue
        seen.add(app_id)
        resolved.append(match)
    return resolved


def curated_hero_ids(
    apps: Iterable[Any],
    selectors: Iterable[str] | None = None,
    *,
    path: Path | str = DEFAULT_HERO_APPS_PATH,
) -> list[str]:
    """Resolve the configured curated hero list to app IDs."""
    if selectors is None:
        selectors = load_hero_app_selectors(path)
    return [str(app["id"]) for app in resolve_hero_apps(apps, selectors)]


def _sync_featured_flags(apps: Iterable[Any], hero_ids: Iterable[str]) -> None:
    hero_set = set(hero_ids)
    for app in apps:
        if isinstance(app, dict):
            app["featured"] = str(app.get("id", "")) in hero_set


def build_home_feed(
    apps: list[dict[str, Any]],
    now_ms: int | None = None,
    metrics: dict[str, Any] | None = None,
    hero_selectors: Iterable[str] | None = None,
) -> dict[str, Any]:
    """Build the home feed shelves as app ID lists (server-side recommendation).

    [metrics] is the scheme C sidecar data (downloadGrowth/content); when None
    the weighted average runs with scheme B catalog signals only. The hero shelf
    uses the manually curated hero list (config/hero_apps.yaml unless
    [hero_selectors] is given), ordered by HERO_WEIGHTS without daily jitter.
    """
    if now_ms is None:
        now_ms = int(datetime.now(timezone.utc).timestamp() * 1000)
    if not apps:
        return {
            "algorithm": ALGORITHM,
            "generatedAt": _iso_from_ms(now_ms),
            "hero": [],
            "editorial": [],
            "charts": [],
            "media": [],
            "tools": [],
            "all": [],
        }

    pool: list[dict[str, Any]] = []
    seen: set[str] = set()
    for app in apps:
        if not isinstance(app, dict):
            continue
        app_id = app.get("id")
        if not isinstance(app_id, str) or app_id in seen:
            continue
        if not has_downloadable_apk(app) or not has_recommendable_apk(app):
            continue
        seen.add(app_id)
        pool.append(app)

    def _max_popularity(field: str) -> int:
        values = []
        for app in pool:
            popularity = app.get("popularity")
            if isinstance(popularity, dict):
                val = popularity.get(field)
                if _is_number(val):
                    values.append(max(0, int(val)))
        return max(values, default=0) or 1

    max_star_log = math.log(1.0 + _max_popularity("stars"))
    max_download_log = math.log(1.0 + _max_popularity("downloads"))
    max_fork_log = math.log(1.0 + _max_popularity("forks"))
    epoch_day = now_ms // DAY_MS
    growth_map, max_growth_log = _metrics_growth_maps(metrics)
    raw_content = metrics.get("content") if isinstance(metrics, dict) else None
    content_map = raw_content if isinstance(raw_content, dict) else {}

    signals_by_id: dict[str, _Signals] = {
        str(app["id"]): _signals(
            app,
            now_ms,
            epoch_day,
            max_star_log,
            max_download_log,
            max_fork_log,
            growth_map,
            max_growth_log,
            content_map,
        )
        for app in pool
    }

    def sig(app: dict[str, Any]) -> _Signals:
        return signals_by_id[str(app["id"])]

    selectors = (
        load_hero_app_selectors() if hero_selectors is None else list(hero_selectors)
    )
    curated_apps = resolve_hero_apps(pool, selectors)
    if curated_apps:
        hero_apps = [s.app for s in _sorted_signals([sig(a) for a in curated_apps], _hero_score)]
    else:
        # No resolvable curated picks: keep the legacy fallback so partial
        # catalogs and synthetic fixtures still produce a usable hero shelf.
        featured = [app for app in pool if app.get("featured")]
        if featured:
            hero_apps = [s.app for s in _sorted_signals([sig(a) for a in featured], _hero_score)]
        else:
            hero_apps = [s.app for s in _sorted_signals([sig(a) for a in pool], _editorial_score)[:3]]
    hero_ids = {str(a["id"]) for a in hero_apps}

    editorial_signals = _pick_editorial(
        [sig(a) for a in pool if str(a["id"]) not in hero_ids],
        EDITORIAL_LIMIT,
    )
    editorial_apps = [s.app for s in editorial_signals]
    editorial_ids = {str(a["id"]) for a in editorial_apps}

    chart_pool = [a for a in pool if str(a["id"]) not in hero_ids and str(a["id"]) not in editorial_ids]
    chart_apps = [s.app for s in _sorted_signals([sig(a) for a in chart_pool], _chart_score)[:CHARTS_LIMIT]]
    shown_ids = hero_ids | editorial_ids | {str(a["id"]) for a in chart_apps}

    media_apps = [
        s.app
        for s in _sorted_signals(
            [
                sig(a)
                for a in pool
                if str(a["id"]) not in shown_ids and _has_category(a, MEDIA_CATEGORIES)
            ],
            _media_score,
        )
    ]

    tool_apps = [
        s.app
        for s in _interleave_by_category(
            [
                sig(a)
                for a in pool
                if str(a["id"]) not in shown_ids and _has_category(a, TOOL_CATEGORIES)
            ],
            _tool_score,
        )
    ]

    all_apps = [s.app for s in _sorted_signals([sig(a) for a in pool], _all_score)]

    return {
        "algorithm": ALGORITHM,
        "generatedAt": _iso_from_ms(now_ms),
        "hero": [str(a["id"]) for a in hero_apps],
        "editorial": [str(a["id"]) for a in editorial_apps],
        "charts": [str(a["id"]) for a in chart_apps],
        "media": [str(a["id"]) for a in media_apps],
        "tools": [str(a["id"]) for a in tool_apps],
        "all": [str(a["id"]) for a in all_apps],
    }


def _iso_from_ms(now_ms: int) -> str:
    return datetime.fromtimestamp(now_ms / 1000, tz=timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def apply_home_feed(
    catalog: dict[str, Any],
    now_ms: int | None = None,
    metrics: dict[str, Any] | None = None,
    hero_selectors: Iterable[str] | None = None,
    hero_icon_overrides: dict[str, str] | None = None,
) -> dict[str, Any]:
    """Prune apps without downloadable APKs and recompute `homeFeed` in place."""
    apps = catalog.get("apps")
    if isinstance(apps, list):
        catalog["apps"] = [app for app in apps if has_downloadable_apk(app)]
    feed = build_home_feed(catalog.get("apps") or [], now_ms, metrics, hero_selectors)
    _sync_featured_flags(catalog.get("apps") or [], feed.get("hero") or [])
    apply_hero_icon_overrides(
        catalog.get("apps") or [],
        feed.get("hero") or [],
        hero_icon_overrides,
    )
    catalog["homeFeed"] = feed
    return catalog
