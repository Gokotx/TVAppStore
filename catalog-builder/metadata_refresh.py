"""Incremental metadata refresh for existing catalog apps.

The refresh pipeline already requests `/repos/{repo}` with ETag caching.  This
module turns that response into catalog updates at zero additional REST cost and
runs the expensive content probes (README, media, APK permissions) only when the
upstream repository actually changed or when the persisted metadata state is
missing / outdated.

State is stored inside `github_etag_cache.json` (persisted on the
`automation-state` branch), so unchanged repositories do no README/media/APK
work and no extra API quota is spent.
"""

from __future__ import annotations

import re
from datetime import datetime, timezone
from typing import Any

import httpx

from apk_remote import read_remote_apk_metadata
from bilingual import (
    contains_cjk,
    existing_language_pair,
    github_readme_intros,
    resolve_fields,
)
from collect_recommendation_data import fetch_repo_readmes
from media import (
    ImageProbe,
    find_media,
    readme_image_urls,
)
from pinyin_utils import derive_pinyin_fields, ensure_pinyin_fields
from version_utils import packages_match

METADATA_REFRESH_VERSION = 1
MAX_MEDIA_SHOTS = 6
_HTTPS_URL_RE = re.compile(r"^https://\S+$")


def now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _clean(value: Any) -> str:
    return value.strip() if isinstance(value, str) else ""


def display_repo_name(name: Any) -> str:
    raw = _clean(name)
    if not raw:
        return ""
    display = raw.replace("-", " ").replace("_", " ").strip()
    return display[:48].rstrip()


def _set_field(app: dict[str, Any], key: str, value: Any) -> bool:
    if app.get(key) == value:
        return False
    app[key] = value
    return True


def _normalize_topics(topics: Any) -> list[str]:
    if not isinstance(topics, list):
        return []
    out: list[str] = []
    for topic in topics:
        if not isinstance(topic, str):
            continue
        value = topic.strip()
        if value and value not in out:
            out.append(value)
        if len(out) >= 10:
            break
    return out


def _normalize_person_name(value: str) -> tuple[str, str]:
    return derive_pinyin_fields(value)


def _apply_repo_name(
    app: dict[str, Any],
    repo_data: dict[str, Any],
    previous_repo_name: str | None,
) -> bool:
    new_display = display_repo_name(repo_data.get("name"))
    if not new_display:
        return False
    changed = False
    base = _clean(app.get("name"))
    en = _clean(app.get("nameEn"))
    old_display = display_repo_name(previous_repo_name)
    if old_display and old_display.casefold() != new_display.casefold():
        old_values = {
            old_display.casefold(),
            _clean(previous_repo_name).casefold(),
        }
        if base and not contains_cjk(base) and base.casefold() in old_values:
            changed = _set_field(app, "name", new_display) or changed
            if en and en.casefold() in old_values:
                changed = _set_field(app, "nameEn", new_display) or changed
            else:
                changed = _set_field(app, "nameEn", new_display) or changed
        elif en and en.casefold() in old_values:
            changed = _set_field(app, "nameEn", new_display) or changed
            if not base:
                changed = _set_field(app, "name", new_display) or changed
    # Fill missing companions only; never replace a curated display name just
    # because the repository slug differs from it.
    if not _clean(app.get("name")):
        changed = _set_field(app, "name", new_display) or changed
    if not _clean(app.get("nameEn")):
        base_now = _clean(app.get("name"))
        if base_now and not contains_cjk(base_now):
            changed = _set_field(app, "nameEn", base_now) or changed
        elif not contains_cjk(new_display):
            changed = _set_field(app, "nameEn", new_display) or changed
    base_now = _clean(app.get("name"))
    if changed and base_now:
        pinyin, initials = _normalize_person_name(base_now)
        changed = _set_field(app, "pinyin", pinyin) or changed
        changed = _set_field(app, "pinyinInitials", initials) or changed
    return changed


def _apply_repo_summary(
    app: dict[str, Any],
    repo_data: dict[str, Any],
    previous_repo_description: str | None,
) -> bool:
    new_description = _clean(repo_data.get("description"))
    if not new_description:
        return False
    changed = False
    old_zh, old_en = existing_language_pair(app, "summary")
    old_repo_desc = _clean(previous_repo_description)
    if contains_cjk(new_description):
        if old_en and old_repo_desc and old_en == old_repo_desc and not contains_cjk(old_repo_desc):
            old_en = ""
        base, summary_en = resolve_fields(new_description, old_en, app.get("summary") or "")
    else:
        if old_zh and old_repo_desc and old_zh == old_repo_desc and contains_cjk(old_repo_desc):
            old_zh = ""
        base, summary_en = resolve_fields(old_zh, new_description, app.get("summary") or "")
    if base:
        changed = _set_field(app, "summary", base) or changed
        changed = _set_field(app, "summaryEn", summary_en) or changed
    return changed


def _category_id(app: dict[str, Any]) -> str | None:
    from expand_github_catalog import map_category  # noqa: PLC0415

    tags = [tag for tag in app.get("tags") or [] if isinstance(tag, str)]
    return map_category(
        str(app.get("name") or ""),
        str(app.get("summary") or ""),
        tags,
    )


def apply_repo_metadata(
    app: dict[str, Any],
    repo_data: dict[str, Any],
    *,
    previous_repo_name: str | None = None,
    previous_repo_description: str | None = None,
) -> bool:
    """Update catalog metadata fields from a `/repos/{owner}/{repo}` response.

    Only real values from GitHub are applied.  Missing or unknown values keep
    the existing catalog data, and `popularity.downloads` is never touched here
    because it is computed from releases.
    """
    if not isinstance(repo_data, dict):
        return False
    changed = False
    name_changed = _apply_repo_name(app, repo_data, previous_repo_name)
    summary_changed = _apply_repo_summary(app, repo_data, previous_repo_description)
    changed = name_changed or summary_changed or changed

    owner = repo_data.get("owner")
    login = _clean(owner.get("login")) if isinstance(owner, dict) else ""
    if login:
        changed = _set_field(app, "developer", login) or changed

    repository = _clean(repo_data.get("html_url"))
    if repository and _HTTPS_URL_RE.match(repository):
        changed = _set_field(app, "repository", repository) or changed

    homepage = _clean(repo_data.get("homepage"))
    if homepage and _HTTPS_URL_RE.match(homepage):
        changed = _set_field(app, "website", homepage) or changed

    license_data = repo_data.get("license")
    spdx = _clean(license_data.get("spdx_id")) if isinstance(license_data, dict) else ""
    if spdx and spdx not in ("NOASSERTION", "NOASSERTION-"):
        changed = _set_field(app, "license", spdx) or changed

    tags_changed = False
    if "topics" in repo_data and isinstance(repo_data.get("topics"), list):
        tags_changed = _set_field(app, "tags", _normalize_topics(repo_data.get("topics")))
        changed = tags_changed or changed

    categories = app.get("categories") or []
    has_manual_category = any(
        isinstance(c, dict) and c.get("source") == "manual" for c in categories
    )
    if not has_manual_category and (
        not categories or name_changed or summary_changed or tags_changed
    ):
        new_cat = _category_id(app)
        if new_cat:
            current_single_rule = (
                len(categories) == 1
                and isinstance(categories[0], dict)
                and categories[0].get("id") == new_cat
                and categories[0].get("source") == "rule"
                and categories[0].get("isPrimary") is True
            )
            if not current_single_rule:
                changed = _set_field(
                    app,
                    "categories",
                    [{
                        "id": new_cat,
                        "confidence": 0.85,
                        "isPrimary": True,
                        "source": "rule",
                    }],
                ) or changed

    popularity_updates: dict[str, int] = {}
    for field, api_key in (
        ("stars", "stargazers_count"),
        ("forks", "forks_count"),
        ("watchers", "subscribers_count"),
        ("openIssues", "open_issues_count"),
    ):
        value = repo_data.get(api_key)
        if isinstance(value, int) and not isinstance(value, bool) and value >= 0:
            popularity_updates[field] = value
    if popularity_updates:
        popularity = app.get("popularity")
        if not isinstance(popularity, dict):
            popularity = {}
            app["popularity"] = popularity
            changed = True
        for field, value in popularity_updates.items():
            if popularity.get(field) != value:
                popularity[field] = value
                changed = True
    changed = ensure_pinyin_fields(app) or changed
    return changed


def apply_readme_descriptions(
    app: dict[str, Any],
    en_readme: str | None,
    zh_readme: str | None,
    *,
    max_chars: int = 520,
) -> bool:
    """Refresh description/descriptionEn from real README intros.

    A language is only replaced when the fresh README provides same-language
    prose.  Existing valid copy (for example Chinese F-Droid text) is preserved
    when the repository has no fresh source in that language.
    """
    zh_intro, en_intro = github_readme_intros(en_readme, zh_readme, max_chars=max_chars)
    if not zh_intro and not en_intro:
        return False
    old_zh, old_en = existing_language_pair(app, "description")
    desc_zh = zh_intro or old_zh
    desc_en = en_intro or old_en
    base, out_en = resolve_fields(desc_zh, desc_en, app.get("description") or "")
    if not base:
        return False
    changed = _set_field(app, "description", base)
    changed = _set_field(app, "descriptionEn", out_en) or changed
    if not _clean(app.get("summary")):
        summary = base[:100].strip()
        sum_base, sum_en = resolve_fields(
            summary if contains_cjk(summary) else "",
            summary if not contains_cjk(summary) else "",
            summary,
        )
        changed = _set_field(app, "summary", sum_base) or changed
        changed = _set_field(app, "summaryEn", sum_en) or changed
    return changed


def media_is_incomplete(media: Any) -> bool:
    if not isinstance(media, dict):
        return True
    if not _clean(media.get("icon")):
        return True
    if not _clean(media.get("tile")):
        return True
    shots = media.get("screenshots")
    return not isinstance(shots, list) or not shots


def merge_media_into_app(app: dict[str, Any], fresh: dict[str, Any]) -> bool:
    """Merge verified fresh media candidates while keeping existing valid data."""
    if not isinstance(fresh, dict):
        return False
    existing = app.get("media")
    existing = dict(existing) if isinstance(existing, dict) else {}
    updated = dict(existing)
    changed = False
    for key in ("icon", "tile", "banner", "hero"):
        value = _clean(fresh.get(key))
        if value and updated.get(key) != value:
            updated[key] = value
            changed = True
    fresh_shots = [
        shot for shot in (fresh.get("screenshots") or [])
        if isinstance(shot, dict) and _clean(shot.get("url"))
    ]
    if fresh_shots:
        merged: list[dict[str, Any]] = []
        seen: set[str] = set()
        old_shots = existing.get("screenshots") if isinstance(existing.get("screenshots"), list) else []
        for shot in [*fresh_shots, *old_shots]:
            if not isinstance(shot, dict):
                continue
            url = _clean(shot.get("url"))
            if not url or url in seen:
                continue
            seen.add(url)
            merged.append(shot)
            if len(merged) >= MAX_MEDIA_SHOTS:
                break
        if merged != existing.get("screenshots"):
            updated["screenshots"] = merged
            changed = True
    if changed:
        app["media"] = updated
    return changed


def latest_release_asset_url(app: dict[str, Any]) -> str | None:
    releases = [r for r in (app.get("releases") or []) if isinstance(r, dict)]
    releases.sort(key=lambda rel: str(rel.get("publishedAt") or ""), reverse=True)
    for release in releases:
        for asset in release.get("assets") or []:
            if not isinstance(asset, dict) or asset.get("sourceType") == "fdroid":
                continue
            url = _clean(asset.get("url"))
            if url.startswith("https://"):
                return url
    return None


def refresh_permissions_for_app(
    client: httpx.Client,
    app: dict[str, Any],
) -> dict[str, Any]:
    """Read the latest release APK manifest and update declared permissions."""
    asset_url = latest_release_asset_url(app)
    if not asset_url:
        return {"ok": True, "changed": False, "assetUrl": None}
    try:
        meta = read_remote_apk_metadata(asset_url, client, include_manifest=True)
    except Exception:  # noqa: BLE001 - probe failure must keep existing permissions
        meta = None
    if not isinstance(meta, dict):
        return {"ok": False, "changed": False, "assetUrl": asset_url}
    expected = _clean(app.get("packageName"))
    if not expected or not packages_match(expected, meta.get("packageName")):
        return {"ok": False, "changed": False, "assetUrl": asset_url}
    permissions = meta.get("permissions")
    if not isinstance(permissions, list):
        return {"ok": False, "changed": False, "assetUrl": asset_url}
    cleaned: list[str] = []
    for item in permissions:
        if isinstance(item, str) and item and item not in cleaned:
            cleaned.append(item)
    changed = False
    if app.get("permissions") != cleaned:
        app["permissions"] = cleaned
        changed = True
    return {"ok": True, "changed": changed, "assetUrl": asset_url}


def refresh_app_metadata_content(
    client: httpx.Client,
    app: dict[str, Any],
    repo: str,
    branch: str,
    *,
    check_content: bool = True,
    check_permissions: bool = True,
    previous_content_state: dict[str, Any] | None = None,
    pushed_at: str = "",
    timeout: float = 6.0,
    now: str | None = None,
    api_client: httpx.Client | None = None,
) -> dict[str, Any]:
    """Run the expensive part of incremental metadata refresh for one app.

    Returns state updates to persist only after the task completes, so failed
    probes are retried on the next run while existing catalog data is preserved.
    """
    checked_at = now or now_iso()
    result: dict[str, Any] = {
        "changed": False,
        "readmes": None,
        "stateUpdates": {},
        "contentChecked": False,
        "permissionsChecked": False,
        "permissionFailed": False,
        "mediaRefreshed": False,
    }
    base_branch = _clean(branch) or "main"
    if check_content:
        branches = tuple(dict.fromkeys(b for b in (base_branch, "main", "master") if b))
        readmes = fetch_repo_readmes(client, repo, branches, timeout=timeout)
        en_text = readmes.get("en")
        zh_text = readmes.get("zh")
        found_branch = readmes.get("branch")
        content_changed = apply_readme_descriptions(app, en_text, zh_text)
        result["changed"] = content_changed or result["changed"]
        media_branch = _clean(found_branch) or base_branch
        active_readme = en_text or zh_text
        fresh_urls = readme_image_urls(active_readme, repo, media_branch)
        previous = previous_content_state if isinstance(previous_content_state, dict) else None
        # Re-probe media only when the repo state is new, the README/branch
        # changed, or the previous check has not been persisted yet.  Missing
        # screenshots alone must not cause endless probes for unchanged repos.
        media_due = (
            previous is None
            or previous.get("mediaChecked") is not True
            or previous.get("mediaBranch") != media_branch
            or previous.get("readmeMediaUrls") != fresh_urls
            or previous.get("pushedAt") != _clean(pushed_at)
        )
        if media_due:
            probe = ImageProbe(client)
            existing_media = app.get("media") if isinstance(app.get("media"), dict) else {}
            missing_icon = not _clean(existing_media.get("icon"))
            fresh_media = find_media(
                client,
                repo,
                media_branch,
                active_readme,
                _clean(app.get("packageName")).lower(),
                {},
                api_client=api_client if missing_icon else None,
                tree_paths=None if missing_icon else [],
                probe=probe,
                max_shots=MAX_MEDIA_SHOTS,
            )
            media_changed = merge_media_into_app(app, fresh_media)
            result["changed"] = media_changed or result["changed"]
            result["mediaRefreshed"] = True
        content_state = dict(previous or {})
        content_state.update({
            "checked": True,
            "pushedAt": _clean(pushed_at),
            "branch": base_branch,
            "readmeBranch": media_branch,
            "readmeMediaUrls": fresh_urls,
            "checkedAt": checked_at,
        })
        if media_due:
            content_state.update({
                "mediaChecked": True,
                "mediaBranch": media_branch,
                "mediaCheckedAt": checked_at,
            })
        result["stateUpdates"]["contentState"] = content_state
        result["contentChecked"] = True
        result["readmes"] = {
            "en": en_text,
            "zh": zh_text,
            "branch": found_branch,
        }
    if check_permissions:
        perm = refresh_permissions_for_app(client, app)
        if perm.get("ok"):
            result["stateUpdates"]["permissionsState"] = {
                "checked": True,
                "pushedAt": _clean(pushed_at),
                "assetUrl": _clean(perm.get("assetUrl")),
                "checkedAt": checked_at,
            }
            result["permissionsChecked"] = True
            result["changed"] = bool(perm.get("changed")) or result["changed"]
        else:
            result["permissionFailed"] = True
    return result
