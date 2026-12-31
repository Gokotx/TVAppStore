from __future__ import annotations

import re
from typing import Any

from storage.models import ApkAsset, AssetSourceType, ReleaseInfo
from version_utils import release_version_name

_ABI_HINTS: list[tuple[re.Pattern[str], str]] = [
    (re.compile(r"(arm64[-_]v8a|aarch64|arm64)", re.I), "arm64-v8a"),
    (re.compile(r"(armeabi[-_]v7a|armv7|arm32)", re.I), "armeabi-v7a"),
    (re.compile(r"(x86_64|amd64)", re.I), "x86_64"),
    (re.compile(r"(?<![a-z0-9_])x86(?![_0-9])", re.I), "x86"),
    (re.compile(r"universal", re.I), "universal"),
]


def infer_abi_hints_from_filename(file_name: str) -> list[str]:
    """Extract ABI hints from filename ONLY (not authoritative native-lib verification)."""
    hints: list[str] = []
    for pat, abi in _ABI_HINTS:
        if pat.search(file_name) and abi not in hints:
            hints.append(abi)
    return hints


def parse_github_release(raw_release: dict[str, Any]) -> ReleaseInfo | None:
    tag = raw_release.get("tag_name") or raw_release.get("name")
    if not tag:
        return None
    version_name = release_version_name(tag)
    if not version_name:
        return None
    assets: list[ApkAsset] = []
    for item in raw_release.get("assets") or []:
        fname = str(item.get("name") or "")
        url = item.get("browser_download_url")
        if not fname or not url:
            continue
        lower = fname.lower()
        if not (lower.endswith(".apk") or lower.endswith(".apks") or lower.endswith(".xapk") or lower.endswith(".aab")):
            continue
        is_split = lower.endswith((".apks", ".xapk", ".aab"))
        # GitHub sometimes returns asset.digest like "sha256:..."
        digest_raw = item.get("digest")
        sha256: str | None = None
        if isinstance(digest_raw, str) and digest_raw.lower().startswith("sha256:"):
            candidate = digest_raw.split(":", 1)[1].strip()
            if len(candidate) == 64:
                sha256 = candidate.lower()
        assets.append(
            ApkAsset(
                url=url,
                file_name=fname,
                size_bytes=item.get("size"),
                abis=infer_abi_hints_from_filename(fname),  # type: ignore[arg-type]
                sha256=sha256,
                is_split_apk=is_split,
                source_type=AssetSourceType.GITHUB_RELEASE,
            )
        )
    if not assets:
        return None
    return ReleaseInfo(
        version_name=version_name,
        published_at=raw_release.get("published_at"),
        changelog=raw_release.get("body"),
        prerelease=bool(raw_release.get("prerelease", False)),
        release_url=raw_release.get("html_url"),
        assets=assets,
    )