from __future__ import annotations

from urllib.parse import urlparse

from storage.models import AppEntry


def _normalize_repo_url(url: str | None) -> str | None:
    if not url:
        return None
    parsed = urlparse(url.strip().rstrip("/"))
    if not parsed.netloc:
        return None
    path = parsed.path.removesuffix(".git").lower()
    return f"{parsed.netloc.lower()}{path}"


def _dedup_keys(app: AppEntry) -> list[str]:
    """Deduplication priority: packageName > GitHub Repo ID > Repo URL > Source App ID.

    Intentionally NEVER uses app display name as a merge key.
    """
    keys: list[str] = []
    if app.package_name:
        keys.append(f"pkg:{app.package_name.lower()}")
    for src in app.sources:
        if src.type.value == "github" and src.source_id:
            keys.append(f"ghid:{src.source_id}")
        norm = _normalize_repo_url(src.url)
        if norm and src.type.value == "github":
            keys.append(f"repo:{norm}")
        if src.source_id:
            keys.append(f"src:{src.type.value}:{src.source_id.lower()}")
    repo_norm = _normalize_repo_url(app.repository)
    if repo_norm:
        keys.append(f"repo:{repo_norm}")
    return keys


def _merge_pair(base: AppEntry, incoming: AppEntry) -> AppEntry:
    # Merge sources without duplicates
    seen_src = {(s.type, s.source_id) for s in base.sources}
    merged_sources = list(base.sources)
    for src in incoming.sources:
        if (src.type, src.source_id) not in seen_src:
            merged_sources.append(src)
            seen_src.add((src.type, src.source_id))

    # Merge releases by versionName
    seen_rel = {r.version_name for r in base.releases}
    merged_releases = list(base.releases)
    for rel in incoming.releases:
        if rel.version_name not in seen_rel:
            merged_releases.append(rel)
            seen_rel.add(rel.version_name)

    # Merge tags preserving order
    merged_tags = list(dict.fromkeys([*base.tags, *incoming.tags]))

    # Prefer higher-confidence compatibility report
    compat = (
        incoming.compatibility
        if incoming.compatibility.confidence > base.compatibility.confidence
        else base.compatibility
    )

    return base.model_copy(
        update={
            "name_en": base.name_en or incoming.name_en,
            "summary": base.summary or incoming.summary,
            "description": base.description if len(base.description) >= len(incoming.description) else incoming.description,
            "developer": base.developer or incoming.developer,
            "website": base.website or incoming.website,
            "repository": base.repository or incoming.repository,
            "license": base.license or incoming.license,
            "version_name": base.version_name or incoming.version_name,
            "tags": merged_tags,
            "sources": merged_sources,
            "releases": merged_releases,
            "compatibility": compat,
            "featured": base.featured or incoming.featured,
        }
    )


def deduplicate_apps(apps: list[AppEntry]) -> list[AppEntry]:
    result: list[AppEntry] = []
    key_to_idx: dict[str, int] = {}

    for app in apps:
        keys = _dedup_keys(app)
        match_idx: int | None = None
        for k in keys:
            if k in key_to_idx:
                match_idx = key_to_idx[k]
                break

        if match_idx is None:
            idx = len(result)
            result.append(app)
            for k in keys:
                key_to_idx[k] = idx
        else:
            merged = _merge_pair(result[match_idx], app)
            result[match_idx] = merged
            for k in _dedup_keys(merged):
                key_to_idx[k] = match_idx
    return result