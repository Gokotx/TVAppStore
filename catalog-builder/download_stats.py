"""Helpers for GitHub release asset download counts.

The catalog uses the public GitHub Releases API's per-asset `download_count`
as its download data source. Counts are only recorded when the source actually
provides a non-negative integer; missing or malformed values stay None instead
of being guessed.
"""

from __future__ import annotations

from typing import Any

# Apps whose known download count is below this are not included in the catalog.
MIN_DOWNLOADS = 100


def normalize_download_count(value: Any) -> int | None:
    """Return a valid non-negative download count, or None when unavailable."""
    if isinstance(value, bool) or not isinstance(value, int):
        return None
    return value if value >= 0 else None


def app_download_total(releases: list[dict[str, Any]] | None) -> int | None:
    """Sum known download counts of all GitHub release APK assets in [releases].

    Returns None when no asset carries a known count, so F-Droid-only apps and
    unsupported sources report "no data" instead of a fabricated zero.
    """
    total = 0
    known = False
    for release in releases or []:
        for asset in (release or {}).get("assets") or []:
            if asset.get("sourceType") != "github_release":
                continue
            count = normalize_download_count(asset.get("downloadCount"))
            if count is None:
                continue
            total += count
            known = True
    return total if known else None


def meets_min_downloads(downloads: Any) -> bool:
    """True when a known aggregated download count meets the inclusion threshold."""
    if isinstance(downloads, bool) or not isinstance(downloads, int):
        return False
    return downloads >= MIN_DOWNLOADS


def app_below_min_downloads(app: dict[str, Any]) -> bool:
    """True when an app's known download count is below MIN_DOWNLOADS.

    Apps without download data (e.g. F-Droid-only apps) are not treated as zero
    and are not removed by this check.
    """
    downloads = (app.get("popularity") or {}).get("downloads")
    if isinstance(downloads, bool) or not isinstance(downloads, int):
        return False
    return downloads < MIN_DOWNLOADS


def apply_download_total(app: dict[str, Any]) -> int | None:
    """Recompute and store an app's aggregated download count in popularity."""
    total = app_download_total(app.get("releases"))
    popularity = app.get("popularity")
    if not isinstance(popularity, dict):
        popularity = {}
        app["popularity"] = popularity
    popularity["downloads"] = total
    return total


def apply_asset_download_counts(
    app: dict[str, Any],
    live_releases: list[dict[str, Any]],
) -> int:
    """Update existing GitHub assets with live API download_count values.

    Matches by download URL first, then by file name inside the matching release
    (matched via releaseUrl or tag) so identically named assets from different
    versions cannot borrow each other's counts. Existing values are left
    untouched when no live match exists. Returns the number of assets updated.
    """
    count_by_url: dict[str, int | None] = {}
    name_counts_by_release: dict[str, dict[str, list[int | None]]] = {}
    for release in live_releases or []:
        release = release or {}
        release_key = str(release.get("html_url") or "") or str(release.get("tag_name") or "")
        names: dict[str, list[int | None]] = {}
        for item in release.get("assets") or []:
            count = normalize_download_count(item.get("download_count"))
            url = item.get("browser_download_url")
            name = item.get("name")
            if isinstance(url, str) and url:
                count_by_url[url] = count
            if isinstance(name, str) and name:
                names.setdefault(name, []).append(count)
        if release_key:
            name_counts_by_release[release_key] = names

    updated = 0
    for release in app.get("releases") or []:
        release = release or {}
        release_url = release.get("releaseUrl")
        release_key = str(release_url or "")
        tag_key = release_url.rsplit("/tag/", 1)[-1] if isinstance(release_url, str) and "/tag/" in release_url else ""
        names = name_counts_by_release.get(release_key) or name_counts_by_release.get(tag_key) or {}
        for asset in release.get("assets") or []:
            if asset.get("sourceType") != "github_release":
                continue
            url = asset.get("url")
            name = asset.get("fileName")
            if isinstance(url, str) and url in count_by_url:
                count = count_by_url[url]
            elif isinstance(name, str) and len(names.get(name) or []) == 1:
                count = names[name][0]
            else:
                continue
            asset["downloadCount"] = count
            updated += 1
    return updated
