"""Shared guards for automated catalog publication.

The automation pipeline compares the freshly built catalog with the currently
published bootstrap catalog, refuses rollbacks / suspicious app-count drops /
unverifiable entries, and skips publication when nothing meaningful changed.
"""

from __future__ import annotations

import copy
import hashlib
import json
from typing import Any, Iterable

from download_stats import MIN_DOWNLOADS, app_below_min_downloads
from generator.catalog_generator import compute_content_hash
from generator.validator import CatalogValidator
from home_feed import curated_hero_ids, has_downloadable_apk
from version_utils import latest_release_version_name, normalize_version_name

# Packages explicitly excluded by editorial policy (e.g. discontinued apps).
EXCLUDED_PACKAGES = frozenset({"com.ixigua.android.tv.bestv"})
DEFAULT_MAX_APP_DROP_RATIO = 0.10

_VOLATILE_TOP_KEYS = ("catalogVersion", "generatedAt", "contentHash", "signature")


def _normalized_for_fingerprint(catalog: dict[str, Any]) -> dict[str, Any]:
    data = copy.deepcopy(catalog)
    for key in _VOLATILE_TOP_KEYS:
        data.pop(key, None)
    home = data.get("homeFeed")
    if isinstance(home, dict):
        home.pop("generatedAt", None)
    for app in data.get("apps") or []:
        if not isinstance(app, dict):
            continue
        for source in app.get("sources") or []:
            if isinstance(source, dict):
                source.pop("lastFetchedAt", None)
        compat = app.get("compatibility")
        if isinstance(compat, dict):
            for key in ("evidence", "negativeEvidence", "unknownEvidence"):
                for item in compat.get(key) or []:
                    if isinstance(item, dict):
                        item.pop("detectedAt", None)
    return data


def canonical_json(value: Any) -> str:
    return json.dumps(value, sort_keys=True, separators=(",", ":"), ensure_ascii=False)


def catalog_content_fingerprint(catalog: dict[str, Any]) -> str:
    """Stable hash of catalog content, ignoring version/timestamp noise."""
    body = _normalized_for_fingerprint(catalog)
    return hashlib.sha256(canonical_json(body).encode("utf-8")).hexdigest()


def prune_legacy_baseline_apps(
    baseline: dict[str, Any],
) -> tuple[dict[str, Any], int]:
    """Return a copy of [baseline] without legacy below-threshold apps.

    This is only for the one-time cold-start migration where the published
    catalog predates the download threshold. Apps with unknown download counts
    are kept because they are not treated as zero by the threshold policy.
    """
    cleaned = copy.deepcopy(baseline) if isinstance(baseline, dict) else {}
    apps = cleaned.get("apps")
    if not isinstance(apps, list):
        return cleaned, 0
    protected_hero_ids = set(curated_hero_ids(app for app in apps if isinstance(app, dict)))
    kept = [
        app
        for app in apps
        if not (
            isinstance(app, dict)
            and app_below_min_downloads(app)
            and str(app.get("id")) not in protected_hero_ids
        )
    ]
    cleaned["apps"] = kept
    return cleaned, len(apps) - len(kept)


def _version_issue(value: Any) -> str | None:
    if not isinstance(value, str) or not value.strip():
        return "missing versionName"
    normalized = normalize_version_name(value)
    if normalized is None:
        return f"invalid versionName {value!r}"
    if normalized != value:
        return f"versionName is not normalized: {value!r} (expected {normalized!r})"
    return None


def validate_publish_candidate(
    candidate: dict[str, Any],
    baseline: dict[str, Any] | None,
    *,
    max_drop_ratio: float = DEFAULT_MAX_APP_DROP_RATIO,
    excluded_packages: Iterable[str] = EXCLUDED_PACKAGES,
    validate_schema: bool = True,
) -> list[str]:
    """Return publication-blocking issues; empty list means safe to publish."""
    issues: list[str] = []
    if not isinstance(candidate, dict):
        return ["candidate catalog is not a JSON object"]
    if validate_schema:
        try:
            CatalogValidator().validate(candidate)
        except Exception as exc:  # noqa: BLE001 - report any schema failure verbatim
            issues.append(str(exc))
    expected_hash = compute_content_hash(candidate)
    if candidate.get("contentHash") != expected_hash:
        issues.append(
            f"contentHash mismatch: expected {expected_hash}, got {candidate.get('contentHash')!r}"
        )
    baseline = baseline if isinstance(baseline, dict) else {}
    baseline_version = baseline.get("catalogVersion")
    candidate_version = candidate.get("catalogVersion")
    if isinstance(baseline_version, int) and isinstance(candidate_version, int):
        if candidate_version <= baseline_version:
            issues.append(
                f"catalogVersion must increase: baseline={baseline_version} candidate={candidate_version}"
            )
    elif baseline_version is not None and not isinstance(candidate_version, int):
        issues.append("candidate catalogVersion must be an integer")

    apps = candidate.get("apps")
    if not isinstance(apps, list):
        issues.append("candidate apps must be a list")
        apps = []
    baseline_apps = baseline.get("apps") if isinstance(baseline.get("apps"), list) else []
    if baseline_apps:
        min_count = len(baseline_apps) * (1.0 - max(0.0, float(max_drop_ratio)))
        if len(apps) < min_count:
            issues.append(
                f"app count dropped too far: baseline={len(baseline_apps)} candidate={len(apps)} "
                f"(max drop ratio {max_drop_ratio:.0%})"
            )

    excluded = {str(p).lower() for p in excluded_packages}
    hero_ids = set(curated_hero_ids(app for app in apps if isinstance(app, dict)))
    seen_ids: set[str] = set()
    for app in apps:
        if not isinstance(app, dict):
            issues.append("apps contains a non-object entry")
            continue
        app_id = str(app.get("id") or "<missing-id>")
        if app_id in seen_ids:
            issues.append(f"{app_id}: duplicate app id")
        seen_ids.add(app_id)
        package = str(app.get("packageName") or "").lower()
        if package in excluded:
            issues.append(f"{app_id}: excluded package {package}")
        if not has_downloadable_apk(app):
            issues.append(f"{app_id}: no downloadable APK asset")
        releases = [rel for rel in (app.get("releases") or []) if isinstance(rel, dict)]
        for release in releases:
            release_issue = _version_issue(release.get("versionName"))
            if release_issue:
                issues.append(f"{app_id}: release {release_issue}")
            for asset in release.get("assets") or []:
                if not isinstance(asset, dict):
                    continue
                url = asset.get("url")
                if url and not str(url).startswith("https://"):
                    issues.append(f"{app_id}: non-HTTPS asset URL {str(url)[:120]}")
        app_version = app.get("versionName")
        if releases:
            app_issue = _version_issue(app_version)
            if app_issue:
                issues.append(f"{app_id}: app {app_issue}")
            newest_version = latest_release_version_name(app)
            if newest_version is not None and app_version != newest_version:
                issues.append(
                    f"{app_id}: app versionName {app_version!r} does not match "
                    f"newest release {newest_version!r}"
                )
        elif app_version is not None:
            app_issue = _version_issue(app_version)
            if app_issue:
                issues.append(f"{app_id}: app {app_issue}")
        for source in app.get("sources") or []:
            if not isinstance(source, dict):
                continue
            url = source.get("url")
            if url and not str(url).startswith("https://"):
                issues.append(f"{app_id}: non-HTTPS source URL {str(url)[:120]}")
        if app_id in hero_ids:
            media = app.get("media") if isinstance(app.get("media"), dict) else {}
            icon = media.get("icon")
            if not isinstance(icon, str) or not icon.strip().startswith("https://"):
                issues.append(f"{app_id}: curated hero is missing a valid icon")
    return issues
