"""Helpers for clean version display and release package ownership."""

from __future__ import annotations

import re
from datetime import datetime, timezone
from typing import Any, Iterable, Mapping

# Standard display forms such as 1.2.3, 33.07s, 1.1.1-beta.1, 2026-09-17,
# 1.2.0.r1292.alpha.
# Build suffixes may be textual (1.1.1-beta.1), numeric (5.0-662,
# 2026.12.27-1047), or build metadata (1.3.5+0).
_VERSION_SUFFIX = r"(?:[._+-][A-Za-z0-9][A-Za-z0-9._-]*|[A-Za-z][A-Za-z0-9._-]*)?"
STANDARD_VERSION_RE = re.compile(r"^\d+(?:\.\d+)*" + _VERSION_SUFFIX + r"$")
DATE_VERSION_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")

# Package segment suffixes that are build flavours of the same app. Suffixes
# such as .phone, .mobile, .remote, .auth, .assistant, .keys, .nightly or
# .runtime identify a different app/helper and must not inherit releases.
SAFE_VARIANT_SEGMENTS = frozenset({
    "tv", "lite", "debug", "beta", "fdroid", "root", "gecko", "x5",
    "api19", "legacy", "nofirebase", "home",
})

# Extract a dotted version (optionally v-prefixed and with a build suffix)
# from release tags like android-tv-v0.7.40 or release-v1.8.1.
_TAG_DOTTED_VERSION_RE = re.compile(
    r"(?i)(?<![A-Za-z0-9])v?(\d+(?:\.\d+)+" + _VERSION_SUFFIX + r")"
)
# Fallback for tags like luna_shield_V1.
_TAG_V_SINGLE_VERSION_RE = re.compile(
    r"(?i)(?:^|[^A-Za-z0-9])v(\d+)(?:$|[^A-Za-z0-9])"
)


def _strip_leading_v(value: str) -> str:
    if len(value) > 1 and value[0] in "vV" and value[1].isdigit():
        return value[1:]
    return value


def is_standard_version(value: Any) -> bool:
    if not isinstance(value, str):
        return False
    text = value.strip()
    if not text:
        return False
    return bool(STANDARD_VERSION_RE.match(text) or DATE_VERSION_RE.match(text))


def clean_version_name(value: Any) -> str | None:
    """Return a version suitable for display, or None when there is no value.

    Real APK manifest versionName is preferred by callers. Tags are only a
    fallback; prefix/suffix labels such as `android-tv-v` or `release-` are
    stripped so the UI shows a normal version number.
    """
    if not isinstance(value, str):
        return None
    text = value.strip()
    if not text:
        return None
    text = re.sub(r"(?i)\.(?:apk|aab|xapk|exe)$", "", text).strip()
    if not text:
        return None
    # Some manifests use a tilde before the pre-release tag (12.0.0~beta1).
    text = text.replace("~", "-")
    text = _strip_leading_v(text)
    if is_standard_version(text):
        return text
    match = _TAG_DOTTED_VERSION_RE.search(text)
    if match:
        candidate = match.group(1)
        if is_standard_version(candidate):
            return candidate
    match = _TAG_V_SINGLE_VERSION_RE.search(text)
    if match:
        return match.group(1)
    return None


def display_version(preferred_manifest_version: Any, tag: Any = None) -> str | None:
    """Choose the cleanest real version: manifest version first, then tag."""
    manifest = clean_version_name(preferred_manifest_version)
    if manifest:
        return manifest
    return clean_version_name(tag)


_VERSION_TOKEN_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._+-]*$")


def normalize_version_name(value: Any) -> str | None:
    """Normalize a real version string, preserving manifest-native forms.

    Standard versions and tag-prefixed labels are cleaned the same way as
    [clean_version_name]. Real manifest-native strings that contain digits but
    are not dotted semver (for example `beta_150`) are preserved unchanged so
    the catalog stays accurate for update comparisons. Pure labels such as
    `develop`, `stable`, `nightly` or `release` are rejected.
    """
    if not isinstance(value, str):
        return None
    text = value.strip()
    if not text:
        return None
    cleaned = clean_version_name(text)
    if cleaned:
        return cleaned
    text = re.sub(r"(?i)\.(?:apk|aab|xapk|exe)$", "", text).strip()
    text = text.replace("~", "-")
    candidate = _strip_leading_v(text)
    if _VERSION_TOKEN_RE.match(candidate) and any(ch.isdigit() for ch in candidate):
        return candidate
    return None


def normalize_manifest_version(value: Any) -> str | None:
    """Validate/normalize an APK manifest versionName without inventing a value."""
    return normalize_version_name(value)


def is_version_like(value: Any) -> bool:
    return normalize_version_name(value) is not None


def _version_code_key(meta: Any) -> int:
    if not isinstance(meta, dict):
        return -1
    raw = meta.get("versionCode")
    if isinstance(raw, bool):
        return -1
    if isinstance(raw, int):
        return raw if raw >= 0 else -1
    if isinstance(raw, str) and raw.strip().isdigit():
        return int(raw.strip())
    return -1


def release_version_name(
    tag: Any,
    metas: Mapping[str, Any] | Iterable[Any] | None = None,
) -> str | None:
    """Select the release version from probed manifests, then the release tag.

    Manifest versionName is authoritative. When multiple APK variants carry
    different versions, the highest real versionCode wins. The tag is only a
    fallback, cleaned of labels such as `v`, `release-` or `tv-`. Returns None
    when neither source yields a version-like value.
    """
    if isinstance(metas, Mapping):
        values = list(metas.values())
    elif metas is None:
        values = []
    else:
        values = list(metas)
    ordered = sorted(
        enumerate(values),
        key=lambda item: (-_version_code_key(item[1]), item[0]),
    )
    for _, meta in ordered:
        if not isinstance(meta, dict):
            continue
        version = normalize_manifest_version(meta.get("versionName"))
        if version:
            return version
    return normalize_version_name(tag)


def _version_timestamp_key(value: Any) -> str:
    if not isinstance(value, str) or not value.strip():
        return ""
    raw = value.strip()
    try:
        parsed = datetime.fromisoformat(raw.replace("Z", "+00:00"))
    except ValueError:
        return raw
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def latest_release_version_name(app: dict[str, Any]) -> str | None:
    """Normalized versionName of the newest release (by publishedAt)."""
    releases = [rel for rel in (app.get("releases") or []) if isinstance(rel, dict)]
    if not releases:
        return None
    newest = max(
        releases,
        key=lambda rel: _version_timestamp_key(rel.get("publishedAt")),
    )
    return normalize_version_name(newest.get("versionName"))


def normalize_catalog_versions(catalog: dict[str, Any]) -> bool:
    """Clean release versions and keep app.versionName synced to newest release.

    Returns True when the catalog was changed. Invalid release versions are left
    untouched so publication validation can report them instead of fabricating
    a replacement value.
    """
    changed = False
    apps = catalog.get("apps")
    if not isinstance(apps, list):
        return False
    for app in apps:
        if not isinstance(app, dict):
            continue
        releases = app.get("releases")
        if isinstance(releases, list):
            for release in releases:
                if not isinstance(release, dict):
                    continue
                raw = release.get("versionName")
                normalized = normalize_version_name(raw)
                if normalized is not None and normalized != raw:
                    release["versionName"] = normalized
                    changed = True
        app_version = latest_release_version_name(app)
        if app_version is not None and app.get("versionName") != app_version:
            app["versionName"] = app_version
            changed = True
    return changed


def packages_match(expected_package: str | None, actual_package: str | None) -> bool:
    """Whether an APK belongs to the app package (including package variants).

    Exact match is required. A package segment suffix (for example
    `app.halotv.launcher.lite` for `app.halotv.launcher`) is accepted as a
    flavour of the same app, while a shared prefix without the dot boundary
    (or an unrelated package such as `app.halotv.assistant`) is rejected.
    """
    if not expected_package or not actual_package:
        return False
    expected = expected_package.strip().lower()
    actual = actual_package.strip().lower()
    if not expected or not actual:
        return False
    if actual == expected:
        return True
    if not actual.startswith(expected + "."):
        return False
    suffix_segments = actual[len(expected) + 1:].split(".")
    return bool(suffix_segments) and all(
        segment in SAFE_VARIANT_SEGMENTS for segment in suffix_segments
    )
