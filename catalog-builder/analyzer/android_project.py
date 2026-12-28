from __future__ import annotations

import re
from dataclasses import dataclass, field


@dataclass(slots=True)
class QualificationResult:
    qualified: bool
    status: str  # "qualified" | "rejected" | "needs_review"
    reason: str
    application_ids: list[str] = field(default_factory=list)
    is_library_only: bool = False


_EXCLUDED_DESC_PATTERNS = [
    re.compile(r"\b(android\s+library|kotlin\s+library|java\s+library|sdk\s+for|sample\s+code|tutorial|awesome\s+list)\b", re.I),
    re.compile(r"\b(backend\s+server|rest\s+api\s+server|docker\s+image)\b", re.I),
]

_APP_PLUGIN_RE = re.compile(r"""(?:id\s*\(\s*['"]com\.android\.application['"]\s*\)|apply\s+plugin\s*:\s*['"]com\.android\.application['"]|alias\s*\([^)]*android\.application[^)]*\))""")
_LIB_PLUGIN_RE = re.compile(r"""(?:id\s*\(\s*['"]com\.android\.library['"]\s*\)|apply\s+plugin\s*:\s*['"]com\.android\.library['"]|alias\s*\([^)]*android\.library[^)]*\))""")
_APP_ID_RE = re.compile(r"""applicationId\s*=?\s*['"]([a-zA-Z][a-zA-Z0-9_.]*)['"]""")


def qualify_project(
    *,
    name: str,
    description: str = "",
    gradle_files: dict[str, str] | None = None,
    has_apk_release: bool = False,
    topics: list[str] | None = None,
) -> QualificationResult:
    """Determine whether a candidate repository is a genuine Android application."""
    gradle_files = gradle_files or {}
    topics_lower = {t.lower() for t in (topics or [])}
    has_app_plugin = False
    has_lib_plugin = False
    app_ids: list[str] = []

    for content in gradle_files.values():
        if _APP_PLUGIN_RE.search(content):
            has_app_plugin = True
        if _LIB_PLUGIN_RE.search(content):
            has_lib_plugin = True
        for m in _APP_ID_RE.finditer(content):
            app_ids.append(m.group(1))

    # Deduplicate preserving order
    app_ids = list(dict.fromkeys(app_ids))

    if has_app_plugin:
        return QualificationResult(
            qualified=True,
            status="qualified",
            reason="Found com.android.application plugin in Gradle build script",
            application_ids=app_ids,
        )

    if has_lib_plugin and not has_app_plugin and not has_apk_release:
        return QualificationResult(
            qualified=False,
            status="rejected",
            reason="Project only declares com.android.library without an application module or APK release",
            is_library_only=True,
        )

    if has_apk_release:
        return QualificationResult(
            qualified=True,
            status="qualified",
            reason="Repository publishes APK release assets",
            application_ids=app_ids,
        )

    combined = f"{name} {description}"
    for pat in _EXCLUDED_DESC_PATTERNS:
        if pat.search(combined) and not has_apk_release:
            return QualificationResult(
                qualified=False,
                status="rejected",
                reason=f"Matched non-app exclusion pattern: {pat.pattern}",
            )

    if topics_lower & {"android-tv", "androidtv", "google-tv", "leanback", "android-app"}:
        return QualificationResult(
            qualified=False,
            status="needs_review",
            reason="Android-related topics present, but no Gradle application plugin or APK release verified yet",
            application_ids=app_ids,
        )

    return QualificationResult(
        qualified=False,
        status="needs_review",
        reason="Insufficient evidence to confirm project is an installable Android application",
    )