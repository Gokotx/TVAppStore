"""Multi-source catalog enrichment & F-Droid TV discovery builder.

1. Enriches the existing curated GitHub apps with real AndroidManifest.xml
   <uses-permission> declarations and clean multi-paragraph README.md descriptions
   (via raw.githubusercontent.com — does not consume GitHub REST API quota).
2. Downloads/caches F-Droid official index-v2.json and strictly filters real
   Android TV apps (declares android.software.leanback, has tvScreenshots, or
   matches TV-native app metadata).
3. Merges duplicate packageNames across GitHub + F-Droid (preserving GitHub
   releases/stars while adding F-Droid source, permissions, and richer copy).
4. Validates everything against schema/catalog.schema.json and writes both
   catalog-builder/output/catalog.json and android-app/.../bootstrap_catalog.json.
"""

from __future__ import annotations

import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

ROOT = Path(__file__).resolve().parents[1]
BUILDER_DIR = Path(__file__).resolve().parent
OUT_DIR = BUILDER_DIR / "output"
CATALOG_PATH = OUT_DIR / "catalog.json"
FDROID_CACHE = OUT_DIR / "fdroid_index_v2.json"
ANDROID_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"

sys.path.insert(0, str(BUILDER_DIR))
from discover_all_sources import (  # noqa: E402
    MAX_STALE_YEARS,
    PERMISSION_RE,
    is_stale,
)
from permissions import PermissionCollector, api_headers, merge_permissions  # noqa: E402
from bilingual import (  # noqa: E402
    apply_bilingual_sources,
    clean_html_text,
    contains_cjk,
    english_companion,
    extract_readme_intro,
    fdroid_text,
    fetch_github_readme_texts,
    github_readme_intros,
)
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from home_feed import apply_home_feed  # noqa: E402
from recommendation_metrics import load_recommendation_metrics  # noqa: E402
from pinyin_utils import derive_pinyin_fields  # noqa: E402

FDROID_INDEX_URL = "https://f-droid.org/repo/index-v2.json"
FDROID_REPO_BASE = "https://f-droid.org/repo"

TV_DESC_RE = re.compile(
    r"\b(android\s*tv|google\s*tv|fire\s*tv|leanback|d-pad|dpad|tv\s*launcher|tv\s*friendly|set[- ]top|htpc)\b",
    re.IGNORECASE,
)
def slugify_id(pkg_name: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", pkg_name.lower()).strip("-")


def pick_localized_asset(mapping: Any) -> dict[str, Any] | None:
    if not isinstance(mapping, dict):
        return None
    for lang in ("en-US", "zh-CN", "en-GB", "en"):
        val = mapping.get(lang)
        if isinstance(val, dict) and val.get("name"):
            return val
    for val in mapping.values():
        if isinstance(val, dict) and val.get("name"):
            return val
    return None


def fdroid_asset_url(entry: dict[str, Any] | None) -> str | None:
    if not entry:
        return None
    name = entry.get("name")
    if not name or not isinstance(name, str):
        return None
    if name.startswith("http"):
        return name
    return f"{FDROID_REPO_BASE}/{name.lstrip('/')}"


def pick_localized_list(mapping: Any) -> list[dict[str, Any]]:
    if not isinstance(mapping, dict):
        return []
    for lang in ("en-US", "zh-CN", "en-GB", "en"):
        val = mapping.get(lang)
        if isinstance(val, list) and val:
            return val
    for val in mapping.values():
        if isinstance(val, list) and val:
            return val
    return []


def map_category(pkg_name: str, name: str, summary: str, fdroid_cats: list[str]) -> str:
    text = f"{pkg_name} {name} {summary} {' '.join(fdroid_cats)}".lower()
    if any(k in text for k in ("iptv", "m3u", "live tv", "tuner", "television channel", "epg", "dvb")):
        return "iptv"
    if any(k in text for k in ("jellyfin", "kodi", "emby", "plex", "media center", "media server", "dlna", "upnp")):
        return "media-center"
    if any(k in text for k in ("launcher", "home screen", "homescreen", "leanback launcher")):
        return "launcher"
    if any(k in text for k in ("browser", "web view", "webview")):
        return "browser"
    if any(k in text for k in ("file manager", "explorer", "archive", "ftp", "smb", "samba")):
        return "file-manager"
    if any(k in text for k in ("game", "emulator", "retro", "moonlight", "gamestream", "controller", "joystick")):
        return "games"
    if any(k in text for k in ("youtube", "invidious", "peertube", "twitch", "podcast", "stream", "music", "radio", "audio", "spot")):
        return "streaming"
    if any(k in text for k in ("video", "player", "mpv", "vlc", "cinema", "movie", "anime")):
        return "video-player"
    return "system-tools"


def ms_to_iso(ts: Any) -> str:
    if isinstance(ts, (int, float)) and ts > 0:
        return datetime.fromtimestamp(ts / 1000.0, tz=timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


RAW_MANIFEST_RE = re.compile(r"^https?://raw\.githubusercontent\.com/([^/]+/[^/]+)/([^/]+)/(.+)$")


def _raw_url(repo: str, branch: str, path: str) -> str:
    return f"https://raw.githubusercontent.com/{repo}/{branch}/{path}"


def enrich_existing_github_app(
    client: httpx.Client,
    app: dict[str, Any],
    fd_meta: dict[str, Any] | None = None,
    api_client: httpx.Client | None = None,
) -> tuple[bool, bool]:
    """Fetch real permissions, bilingual README intros and F-Droid metadata for an existing app."""
    got_perms = False
    got_desc = False

    repo_full = None
    for src in app.get("sources") or []:
        if src.get("type") == "github" and src.get("repoFullName"):
            repo_full = src["repoFullName"]
            break

    # 1. Manifest permissions via existing raw evidence URL, unioned with the module's
    #    main manifest and the library modules the TV module depends on.
    manifest_urls = [
        ev.get("source")
        for ev in (app.get("compatibility", {}).get("evidence") or [])
        if isinstance(ev.get("source"), str) and "AndroidManifest.xml" in ev.get("source", "")
    ]
    seen_perms: list[str] = list(app.get("permissions") or [])
    for m_url in dict.fromkeys(manifest_urls):
        try:
            resp = client.get(m_url)
        except Exception:
            continue
        if resp.status_code != 200:
            continue
        perms = list(dict.fromkeys(PERMISSION_RE.findall(resp.text)))
        base = RAW_MANIFEST_RE.match(m_url)
        if base:
            collector = PermissionCollector(client, api_client, base.group(1), base.group(2), _raw_url)
            perms = merge_permissions(perms, collector.collect(base.group(3), resp.text))
        seen_perms = merge_permissions(seen_perms, perms)
        if perms:
            got_perms = True
            break
    if seen_perms:
        app["permissions"] = seen_perms

    # 2. Bilingual README intros via raw.githubusercontent.com:
    #    README.md (English) + README.zh.md / README_zh.md / ... (Chinese)
    zh_readme = ""
    en_readme = ""
    if repo_full:
        readmes = fetch_github_readme_texts(client, repo_full)
        zh_intro, en_intro = github_readme_intros(readmes.get("en"), readmes.get("zh"), max_chars=520)
        zh_readme = zh_intro
        en_readme = en_intro

    before = (app.get("name"), app.get("nameEn"), app.get("summary"), app.get("summaryEn"), app.get("description"), app.get("descriptionEn"))
    apply_bilingual_sources(app, fd_meta=fd_meta, zh_readme=zh_readme, en_readme=en_readme)
    after = (app.get("name"), app.get("nameEn"), app.get("summary"), app.get("summaryEn"), app.get("description"), app.get("descriptionEn"))
    got_desc = bool(zh_readme or en_readme) and after[4:] != before[4:]

    return got_perms, got_desc


def load_fdroid_index(client: httpx.Client) -> dict[str, Any]:
    if FDROID_CACHE.exists() and FDROID_CACHE.stat().st_size > 1_000_000:
        print(f"[fdroid] using cached index: {FDROID_CACHE}")
        return json.loads(FDROID_CACHE.read_text(encoding="utf-8"))
    print(f"[fdroid] downloading {FDROID_INDEX_URL} ...")
    resp = client.get(FDROID_INDEX_URL, timeout=90.0)
    resp.raise_for_status()
    FDROID_CACHE.parent.mkdir(parents=True, exist_ok=True)
    FDROID_CACHE.write_bytes(resp.content)
    print(f"[fdroid] saved cache ({len(resp.content) / (1024 * 1024):.1f} MB)")
    return json.loads(resp.content.decode("utf-8"))


def build_fdroid_app_entry(pkg_name: str, pkg_data: dict[str, Any], now_iso: str) -> dict[str, Any] | None:
    meta = pkg_data.get("metadata") or {}
    versions = pkg_data.get("versions") or {}
    if not versions:
        return None

    # Sort versions by added timestamp descending
    sorted_vers = sorted(
        versions.values(),
        key=lambda v: (v.get("added") or 0, (v.get("manifest") or {}).get("versionCode") or 0),
        reverse=True,
    )
    latest = sorted_vers[0]
    manifest = latest.get("manifest") or {}
    features = [f.get("name") for f in (manifest.get("features") or []) if isinstance(f, dict) and f.get("name")]
    uses_perms = [
        p.get("name")
        for p in (manifest.get("usesPermission") or [])
        if isinstance(p, dict) and p.get("name")
    ]
    uses_perms = list(dict.fromkeys(uses_perms))

    screenshots_meta = meta.get("screenshots") or {}
    tv_shots_raw = pick_localized_list(screenshots_meta.get("tv"))
    phone_shots_raw = pick_localized_list(screenshots_meta.get("phone"))
    feature_graphic = pick_localized_asset(meta.get("featureGraphic"))
    icon_asset = pick_localized_asset(meta.get("icon"))

    # Bilingual metadata: base fields prefer real Chinese copy, *En fields keep English only.
    name, name_en = fdroid_text(meta.get("name"), pkg_name)
    summary, summary_en = fdroid_text(meta.get("summary"), "")
    summary = clean_html_text(summary, max_chars=600)
    summary_en = clean_html_text(summary_en, max_chars=600) if summary_en else None
    raw_desc, desc_en = fdroid_text(meta.get("description"), summary)
    desc = clean_html_text(raw_desc, max_chars=520) or summary
    desc_en = clean_html_text(desc_en, max_chars=520) if desc_en else None
    if desc_en and contains_cjk(desc_en):
        desc_en = None
    fdroid_cats = meta.get("categories") or []

    has_leanback = any("leanback" in f.lower() for f in features)
    has_tv_shots = len(tv_shots_raw) > 0
    mentions_tv = bool(TV_DESC_RE.search(f"{name} {summary} {desc}"))

    # Require real TV evidence (leanback feature, TV screenshots, or clear TV-native mention)
    if not (has_leanback or has_tv_shots):
        return None
    if not has_leanback and not mentions_tv:
        return None

    # Exclude phone-only remote/companion apps unless they have leanback
    if not has_leanback and re.search(r"from your phone|remote for ", summary, re.IGNORECASE):
        return None

    icon_url = fdroid_asset_url(icon_asset)
    if not icon_url:
        return None

    # Collect screenshots (prioritize TV screenshots, then featureGraphic, then phone screenshots)
    shot_entries: list[dict[str, Any]] = []
    seen_urls: set[str] = set()
    license_id = meta.get("license") or None

    def add_shot(asset: dict[str, Any] | None, default_w: int = 1280, default_h: int = 720) -> None:
        url = fdroid_asset_url(asset)
        if not url or url in seen_urls:
            return
        seen_urls.add(url)
        shot_entries.append(
            {
                "url": url,
                "source": url,
                "license": license_id,
                "width": default_w,
                "height": default_h,
            }
        )

    for s in tv_shots_raw[:4]:
        add_shot(s, 1920, 1080)
    if feature_graphic:
        add_shot(feature_graphic, 1024, 500)
    if len(shot_entries) < 2:
        for s in phone_shots_raw[:2]:
            add_shot(s, 1280, 720)

    banner_url = shot_entries[0]["url"] if shot_entries else icon_url
    file_info = latest.get("file") or {}
    apk_name = file_info.get("name")
    apk_url = f"{FDROID_REPO_BASE}/{apk_name.lstrip('/')}" if apk_name else None
    sha256_raw = file_info.get("sha256")
    sha256 = sha256_raw.lower() if isinstance(sha256_raw, str) and re.fullmatch(r"[a-fA-F0-9]{64}", sha256_raw) else None
    size_bytes = file_info.get("size") if isinstance(file_info.get("size"), int) else None
    min_sdk = manifest.get("usesSdk", {}).get("minSdkVersion") if isinstance(manifest.get("usesSdk"), dict) else None
    target_sdk = manifest.get("usesSdk", {}).get("targetSdkVersion") if isinstance(manifest.get("usesSdk"), dict) else None
    abis = manifest.get("nativecode") or []

    cat_id = map_category(pkg_name, name, summary, fdroid_cats)
    published_at = ms_to_iso(latest.get("added"))
    updated_at = ms_to_iso(meta.get("lastUpdated") or latest.get("added"))
    # Never crawl F-Droid packages that have not been updated for years.
    if is_stale(updated_at):
        return None

    evidence: list[dict[str, Any]] = []
    if has_leanback:
        evidence.append(
            {
                "code": "FEATURE_LEANBACK",
                "content": "F-Droid 官方索引 Manifest 声明了 android.software.leanback 电视特性。",
                "source": f"https://f-droid.org/packages/{pkg_name}/",
                "method": "manifest",
                "confidence": 0.94,
                "detectedAt": now_iso,
            }
        )
    if has_tv_shots:
        evidence.append(
            {
                "code": "HAS_TV_SCREENSHOTS",
                "content": "F-Droid 官方仓库提供了专属 Android TV 横屏截图。",
                "source": f"https://f-droid.org/packages/{pkg_name}/",
                "method": "metadata",
                "confidence": 0.90,
                "detectedAt": now_iso,
            }
        )

    score = 92 if (has_leanback and has_tv_shots) else (84 if has_leanback else 76)
    level = "T1" if (has_leanback and has_tv_shots) else "T2"

    releases: list[dict[str, Any]] = []
    if apk_url:
        releases.append(
            {
                "versionName": str(manifest.get("versionName") or "1.0"),
                "versionCode": int(manifest["versionCode"]) if isinstance(manifest.get("versionCode"), int) else None,
                "publishedAt": published_at,
                "changelog": fdroid_text(latest.get("whatsNew"), "")[0] or None,
                "prerelease": False,
                "releaseUrl": f"https://f-droid.org/packages/{pkg_name}/",
                "assets": [
                    {
                        "url": apk_url,
                        "fileName": Path(apk_name).name if apk_name else f"{pkg_name}.apk",
                        "sizeBytes": size_bytes,
                        "abis": abis if isinstance(abis, list) else [],
                        "minSdk": min_sdk if isinstance(min_sdk, int) else None,
                        "targetSdk": target_sdk if isinstance(target_sdk, int) else None,
                        "sha256": sha256,
                        "localSha256": None,
                        "signingCertSha256": None,
                        "isSplitApk": False,
                        "hasTvBanner": has_tv_shots,
                        "sourceType": "fdroid",
                    }
                ],
            }
        )

    repo_url = meta.get("sourceCode") or None
    web_url = meta.get("webSite") or f"https://f-droid.org/packages/{pkg_name}/"
    author = meta.get("authorName") or (pkg_name.split(".")[1] if len(pkg_name.split(".")) > 1 else "F-Droid")
    pinyin, pinyin_initials = derive_pinyin_fields(name)

    return {
        "id": slugify_id(pkg_name),
        "packageName": pkg_name,
        "name": name,
        "nameEn": english_companion(name, name_en),
        "summary": summary or desc[:80],
        "summaryEn": english_companion(summary or desc[:80], summary_en) if (summary or desc[:80]) else None,
        "description": desc,
        "descriptionEn": desc_en,
        "developer": str(author),
        "website": web_url,
        "repository": repo_url,
        "license": license_id,
        "versionName": releases[0].get("versionName") if releases else None,
        "categories": [{"id": cat_id, "confidence": 0.85, "isPrimary": True, "source": "rule"}],
        "tags": list(dict.fromkeys([c for c in fdroid_cats[:3] if isinstance(c, str)])),
        "permissions": uses_perms,
        "pinyin": pinyin,
        "pinyinInitials": pinyin_initials,
        "popularity": {
            "stars": 0,
            "forks": 0,
            "watchers": 0,
            "openIssues": 0,
        },
        "compatibility": {
            "level": level,
            "score": score,
            "confidence": 0.90 if has_leanback else 0.78,
            "summary": "原生适配 Android TV（F-Droid 官方 Manifest 已核验）" if has_leanback else "包含官方 Android TV 截图与元数据",
            "evidence": evidence,
            "negativeEvidence": [],
            "unknownEvidence": [
                {
                    "code": "RUNTIME_UNVERIFIED",
                    "content": "尚未完成真机遥控器焦点与播放链路回归测试。",
                    "source": f"https://f-droid.org/packages/{pkg_name}/",
                    "method": "runtime_test",
                    "confidence": 1.0,
                    "detectedAt": now_iso,
                }
            ],
            "blockingReasons": [],
            "verifiedOnDevice": False,
        },
        "sources": [
            {
                "type": "fdroid",
                "sourceId": pkg_name,
                "url": f"https://f-droid.org/packages/{pkg_name}/",
                "repoFullName": None,
                "trustLevel": "official",
                "lastFetchedAt": now_iso,
            }
        ],
        "releases": releases,
        "media": {
            "icon": icon_url,
            "tile": banner_url,
            "banner": banner_url,
            "hero": banner_url,
            "screenshots": shot_entries,
        },
        "featured": False,
        "reviewStatus": "approved",
        "updatedAt": updated_at,
    }


def main() -> int:
    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    apps: list[dict[str, Any]] = catalog.get("apps") or []
    fresh_apps = [a for a in apps if not is_stale(a.get("updatedAt"))]
    pruned = len(apps) - len(fresh_apps)
    if pruned:
        print(f"[freshness] dropped {pruned} apps not updated in {MAX_STALE_YEARS} years")
    apps = fresh_apps
    by_pkg: dict[str, dict[str, Any]] = {a["packageName"].lower(): a for a in apps}
    pkg_by_lower: dict[str, dict[str, Any]] = {}

    headers = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
    with httpx.Client(headers=headers, timeout=20.0, follow_redirects=True) as client, httpx.Client(
        headers=api_headers(), timeout=20.0, follow_redirects=True
    ) as api_client:
        # Step 1: Load official F-Droid index-v2.json (cached)
        fd_index = load_fdroid_index(client)
        packages = fd_index.get("packages") or {}
        pkg_by_lower = {k.lower(): v for k, v in packages.items() if isinstance(v, dict)}

        # Step 2: Enrich existing curated GitHub apps (permissions, bilingual READMEs, F-Droid metadata)
        gh_perm_ok = 0
        gh_desc_ok = 0
        for app in apps:
            pkg_data = pkg_by_lower.get(app["packageName"].lower())
            fd_meta = pkg_data.get("metadata") if isinstance(pkg_data, dict) else None
            p_ok, d_ok = enrich_existing_github_app(client, app, fd_meta=fd_meta, api_client=api_client)
            gh_perm_ok += int(p_ok)
            gh_desc_ok += int(d_ok)
        print(f"[github-enrich] existing={len(apps)}, gotPermissions={gh_perm_ok}, upgradedDescriptions={gh_desc_ok}")

    packages = fd_index.get("packages") or {}
    merged = 0
    added = 0
    skipped = 0

    for pkg_name, pkg_data in packages.items():
        if not isinstance(pkg_data, dict):
            continue
        existing = by_pkg.get(pkg_name.lower())
        if existing is not None:
            # Enrich existing GitHub app with F-Droid permissions, description, and source
            versions = pkg_data.get("versions") or {}
            meta = pkg_data.get("metadata") or {}
            if versions:
                latest = max(versions.values(), key=lambda v: v.get("added") or 0)
                manifest = latest.get("manifest") or {}
                uses_perms = [
                    p.get("name")
                    for p in (manifest.get("usesPermission") or [])
                    if isinstance(p, dict) and p.get("name")
                ]
                cur_perms = list(existing.get("permissions") or [])
                for p in uses_perms:
                    if p not in cur_perms:
                        cur_perms.append(p)
                if cur_perms:
                    existing["permissions"] = cur_perms

            apply_bilingual_sources(existing, fd_meta=meta)

            if not any(s.get("type") == "fdroid" for s in (existing.get("sources") or [])):
                existing.setdefault("sources", []).append(
                    {
                        "type": "fdroid",
                        "sourceId": pkg_name,
                        "url": f"https://f-droid.org/packages/{pkg_name}/",
                        "repoFullName": None,
                        "trustLevel": "official",
                        "lastFetchedAt": now_iso,
                    }
                )
            merged += 1
            continue

        entry = build_fdroid_app_entry(pkg_name, pkg_data, now_iso)
        if entry is None:
            skipped += 1
            continue
        apps.append(entry)
        by_pkg[pkg_name.lower()] = entry
        added += 1

    # Bump version and timestamp
    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now_iso
    catalog["apps"] = apps
    apply_home_feed(
        catalog,
        int(datetime.now(timezone.utc).timestamp() * 1000),
        metrics=load_recommendation_metrics(),
    )
    catalog["contentHash"] = compute_content_hash(catalog)

    # Validate against schema/catalog.schema.json
    validator = CatalogValidator(ROOT / "schema" / "catalog.schema.json")
    errors = validator.validate(catalog)
    if errors:
        print(f"[schema] FAILED with {len(errors)} error(s):")
        for err in errors[:10]:
            print("  -", err)
        return 1

    out_text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    CATALOG_PATH.write_text(out_text, encoding="utf-8")
    ANDROID_BOOTSTRAP.write_text(out_text, encoding="utf-8")

    with_perms = sum(1 for a in apps if a.get("permissions"))
    print(f"[done] catalogVersion={catalog['catalogVersion']} totalApps={len(apps)} (merged={merged}, added={added}, skipped={skipped}, withPermissions={with_perms})")
    print(f"[done] wrote {CATALOG_PATH} and {ANDROID_BOOTSTRAP}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())