"""Expand catalog.json with real Android TV apps discovered from GitHub.

For each discovered GitHub candidate (from discovered_candidates.json):
1. Probe real AndroidManifest.xml via raw.githubusercontent.com (no API quota).
2. Require genuine TV evidence (LEANBACK_LAUNCHER / android.software.leanback / android:banner).
3. Require at least one public GitHub Release containing an .apk asset.
4. Extract packageName, declared permissions, README intro, icon & widescreen
   screenshots (verified remote HTTPS URLs only), Release SHA-256 when provided
   by GitHub's asset.digest (never fabricated).
5. Deduplicate by packageName / repoFullName, validate against schema and write
   catalog.json + android-app bootstrap_catalog.json.
"""

from __future__ import annotations

import concurrent.futures
import json
import os
import re
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

ROOT = Path(__file__).resolve().parents[1]
BUILDER_DIR = Path(__file__).resolve().parent
OUT_DIR = BUILDER_DIR / "output"
CATALOG_PATH = OUT_DIR / "catalog.json"
CANDIDATES_PATH = OUT_DIR / "discovered_candidates.json"
FDROID_CACHE = OUT_DIR / "fdroid_index_v2.json"
ANDROID_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"

sys.path.insert(0, str(BUILDER_DIR))
from discover_all_sources import (  # noqa: E402
    MAX_STALE_YEARS,
    PERMISSION_RE,
    is_stale,
    parse_image_size,
)
from bilingual import (  # noqa: E402
    apply_bilingual_sources,
    contains_cjk,
    fetch_github_readme_texts,
    github_readme_intros,
)
from fetch_real_catalog import analyze_manifest_text, detect_abis, parse_digest  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402

MANIFEST_PATHS = [
    "app/src/main/AndroidManifest.xml",
    "androidApp/src/main/AndroidManifest.xml",
    "app/src/main/AndroidManifest.xml",
    "tv/src/main/AndroidManifest.xml",
    "mobile/src/main/AndroidManifest.xml",
    "app-tv/src/main/AndroidManifest.xml",
    "app/src/tv/AndroidManifest.xml",
    "app/src/main/AndroidManifest.xml",
]

ICON_PATHS = [
    "fastlane/metadata/android/en-US/images/icon.png",
    "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
    "app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png",
    "app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp",
    "app/src/main/res/mipmap-xxxhdpi/app_icon.png",
    "app/src/main/res/drawable/ic_launcher.png",
    "app/src/main/res/drawable/icon.png",
]
FASTLANE_SHOTS = [
    f"fastlane/metadata/android/en-US/images/{kind}/{i}.png"
    for kind in ("tvScreenshots", "featureGraphic", "phoneScreenshots")
    for i in range(1, 5)
]
NON_APP_RE = re.compile(
    r"\b(awesome|curated list|collection of|tutorial|sample app|template|boilerplate|"
    r"library|sdk|framework|guide|roadmap|cheatsheet|reading list|interview|course|"
    r"dotfiles|config files|proxy|vpn protocol|rom|kernel|magisk|root|adb script|bot)\b",
    re.IGNORECASE,
)
MD_IMG_RE = re.compile(r"!\[[^\]]*\]\((https?://[^)\s]+)\)")
RAW_HEADERS = {"User-Agent": "TVAppStore-CatalogBuilder/1.0"}
TV_APK_RE = re.compile(r"(^|[\s._-])(tv|androidtv|android-tv|leanback|television)([\s._-]|$)", re.IGNORECASE)


def slug_id(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-") or "app"


def raw_url(repo: str, branch: str, path: str) -> str:
    return f"https://raw.githubusercontent.com/{repo}/{branch}/{path}"


def has_tv_flags(manifest_xml: str) -> bool:
    return (
        "LEANBACK_LAUNCHER" in manifest_xml
        or "android.software.leanback" in manifest_xml
        or "android:banner=" in manifest_xml
    )


# Multi-module repos keep the TV app in places like "tv/app/src/main" or "addons/x/app/src/main",
# so the fixed MANIFEST_PATHS list alone misses them. Ask the git-trees API for every manifest.
TV_MODULE_RE = re.compile(r"(^|/)(tv|television|leanback|androidtv|android-tv)(/|$)", re.IGNORECASE)
GENERATED_PATH_RE = re.compile(r"(^|/)(build|src/(androidTest|test))/")


def discover_manifest_paths(api_client: httpx.Client | None, repo: str, branch: str) -> list[str]:
    if api_client is None:
        return []
    try:
        r = api_client.get(
            f"https://api.github.com/repos/{repo}/git/trees/{branch}",
            params={"recursive": 1},
            timeout=15.0,
        )
        if r.status_code != 200:
            return []
        tree = r.json().get("tree") or []
    except (httpx.HTTPError, ValueError):
        return []
    paths = [
        str(t.get("path") or "")
        for t in tree
        if t.get("type") == "blob" and str(t.get("path") or "").endswith("AndroidManifest.xml")
    ]
    paths = [path for path in paths if path and not GENERATED_PATH_RE.search(path)]

    def rank(path: str) -> tuple[int, int, int, str]:
        is_tv_module = 0 if TV_MODULE_RE.search(path) else 1
        is_main = 0 if ("/src/main/" in f"/{path}" or path == "AndroidManifest.xml") else 1
        return (is_tv_module, is_main, path.count("/"), path)

    return sorted(set(paths), key=rank)[:10]


def probe_manifest(
    client: httpx.Client,
    repo: str,
    branch: str,
    api_client: httpx.Client | None = None,
) -> tuple[str, str] | None:
    """Return the best AndroidManifest.xml for a repo, preferring one with TV flags."""
    seen: set[str] = set()
    fallback: tuple[str, str] | None = None

    def try_path(path: str) -> tuple[str, str] | None:
        if path in seen:
            return None
        seen.add(path)
        try:
            r = client.get(raw_url(repo, branch, path), timeout=6.0)
            if r.status_code == 200 and "<manifest" in r.text:
                return r.text, raw_url(repo, branch, path)
        except httpx.HTTPError:
            return None
        return None

    for path in MANIFEST_PATHS:
        res = try_path(path)
        if not res:
            continue
        if has_tv_flags(res[0]):
            return res
        fallback = fallback or res

    # Fixed paths missed or had no TV module: enumerate every manifest in the repo tree.
    for path in discover_manifest_paths(api_client, repo, branch):
        res = try_path(path)
        if not res:
            continue
        if has_tv_flags(res[0]):
            return res
        fallback = fallback or res
    return fallback


def find_readmes(client: httpx.Client, repo: str, branch: str) -> dict[str, str | None]:
    """Fetch both the English and the Chinese README texts."""
    branches = tuple(dict.fromkeys((branch, "main", "master")))
    return fetch_github_readme_texts(client, repo, branches=branches, timeout=7.0)


def check_image(client: httpx.Client, url: str) -> tuple[int, int] | None:
    try:
        r = client.get(url, headers={"Range": "bytes=0-131071", "User-Agent": RAW_HEADERS["User-Agent"]}, timeout=8.0)
        if r.status_code not in (200, 206):
            return None
        data = r.content
        if r.status_code == 200 and len(data) > 262144:
            data = data[:262144]
        size = parse_image_size(data)
        return size
    except httpx.HTTPError:
        return None


def map_category(name: str, summary: str, topics: list[str]) -> str:
    text = f"{name} {summary} {' '.join(topics)}".lower()
    if any(k in text for k in ("iptv", "m3u", "live tv", "tuner", "television channel", "epg", "dvb", "xtream")):
        return "iptv"
    if any(k in text for k in ("jellyfin", "kodi", "emby", "plex", "media center", "media server", "dlna", "upnp", "media player")):
        return "media-center"
    if any(k in text for k in ("launcher", "home screen", "homescreen")):
        return "launcher"
    if any(k in text for k in ("browser", "webview", "web view")):
        return "browser"
    if any(k in text for k in ("file manager", "explorer", "ftp", "smb", "samba", "torrent", "nas")):
        return "file-manager"
    game_text = text.replace("terminal emulator", "")
    if any(k in game_text for k in ("game", "emulator", "retro", "moonlight", "gamestream", "controller", "joystick")):
        return "games"
    if any(k in text for k in ("youtube", "invidious", "peertube", "twitch", "podcast", "stream", "music", "radio", "audio")):
        return "streaming"
    if any(k in text for k in ("video", "player", "mpv", "vlc", "cinema", "movie", "anime", "photo", "gallery")):
        return "video-player"
    return "system-tools"


def normalize_package(pkg: str | None) -> str | None:
    if not pkg:
        return None
    pkg = pkg.strip()
    if re.fullmatch(r"[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+", pkg):
        return pkg
    return None


def extract_package(manifest_xml: str) -> str | None:
    m = re.search(r'<manifest[^>]*\bpackage="([^"]+)"', manifest_xml)
    if m:
        return normalize_package(m.group(1))
    m = re.search(r'namespace\s*[=:]\s*["\']([a-zA-Z][\w.]+)["\']', manifest_xml)
    return normalize_package(m.group(1)) if m else None


APP_ID_RE = re.compile(r"""\bapplicationId\s*=?\s*["']([a-zA-Z][a-zA-Z0-9_.]*)["']""")
NAMESPACE_RE = re.compile(r"""\bnamespace\s*=?\s*["']([a-zA-Z][a-zA-Z0-9_.]*)["']""")


def extract_package_from_gradle(
    client: httpx.Client, repo: str, branch: str, manifest_path: str
) -> str | None:
    """Modern manifests omit package="..."; read applicationId / namespace from Gradle instead."""
    module_dir = manifest_path.split("/src/")[0] if "/src/" in manifest_path else ""
    candidates: list[str] = []
    if module_dir:
        candidates += [f"{module_dir}/build.gradle.kts", f"{module_dir}/build.gradle"]
    candidates += ["build.gradle.kts", "build.gradle", "settings.gradle.kts", "settings.gradle"]
    for path in candidates:
        try:
            r = client.get(raw_url(repo, branch, path), timeout=6.0)
        except httpx.HTTPError:
            continue
        if r.status_code != 200:
            continue
        for rx in (APP_ID_RE, NAMESPACE_RE):
            m = rx.search(r.text)
            if m:
                pkg = normalize_package(m.group(1))
                if pkg:
                    return pkg
    return None


def probe_candidate(
    client: httpx.Client,
    cand: dict[str, Any],
    api_client: httpx.Client | None = None,
) -> dict[str, Any] | None:
    repo = cand["repoFullName"]
    branch = cand.get("defaultBranch") or "main"
    summary = (cand.get("summary") or "").strip()

    # Abandoned projects (no update in MAX_STALE_YEARS) are never crawled.
    if is_stale(cand.get("updatedAt")):
        return None
    if NON_APP_RE.search(summary) or NON_APP_RE.search(cand.get("name") or ""):
        return None
    if cand.get("forks", 0) == 0 and cand.get("stars", 0) < 5:
        return None

    manifest_res = probe_manifest(client, repo, branch, api_client)
    if not manifest_res:
        return None
    manifest_text, manifest_url = manifest_res

    # Strict TV evidence check
    has_leanback_launcher = "LEANBACK_LAUNCHER" in manifest_text
    has_leanback_feature = "android.software.leanback" in manifest_text
    has_banner = "android:banner=" in manifest_text
    if not (has_leanback_launcher or has_leanback_feature):
        return None

    package_name = extract_package(manifest_text)
    if not package_name:
        prefix = raw_url(repo, branch, "")
        manifest_path = manifest_url[len(prefix):] if manifest_url.startswith(prefix) else ""
        package_name = extract_package_from_gradle(client, repo, branch, manifest_path)
    if not package_name:
        return None

    readmes = find_readmes(client, repo, branch)
    return {
        "candidate": cand,
        "manifestText": manifest_text,
        "manifestUrl": manifest_url,
        "hasLeanbackLauncher": has_leanback_launcher,
        "hasLeanbackFeature": has_leanback_feature,
        "hasBanner": has_banner,
        "packageName": package_name,
        "readme": readmes.get("en") or readmes.get("zh"),
        "readmeEn": readmes.get("en"),
        "readmeZh": readmes.get("zh"),
    }


def fetch_github_releases(client: httpx.Client, repo: str) -> list[dict[str, Any]]:
    try:
        r = client.get(f"https://api.github.com/repos/{repo}/releases", params={"per_page": 8})
        if r.status_code != 200:
            return []
        raw_releases = r.json()
    except httpx.HTTPError:
        return []

    releases: list[dict[str, Any]] = []
    for rel in raw_releases:
        if rel.get("draft"):
            continue
        apk_assets: list[dict[str, Any]] = []
        for a in rel.get("assets") or []:
            fname = a.get("name") or ""
            if not fname.lower().endswith(".apk"):
                continue
            apk_assets.append({
                "url": a.get("browser_download_url"),
                "fileName": fname,
                "sizeBytes": a.get("size"),
                "abis": detect_abis(fname),
                "minSdk": None,
                "targetSdk": None,
                "sha256": parse_digest(a.get("digest")),
                "localSha256": None,
                "signingCertSha256": None,
                "isSplitApk": False,
                "hasTvBanner": None,
                "sourceType": "github_release",
            })
        if not apk_assets:
            continue
        tv_assets = [a for a in apk_assets if TV_APK_RE.search(a["fileName"] or "")]
        if tv_assets:
            apk_assets = tv_assets
        tag = rel.get("tag_name") or ""
        body = (rel.get("body") or "").strip()
        releases.append({
            "versionName": tag.lstrip("vV") or tag or "1.0",
            "versionCode": None,
            "publishedAt": rel.get("published_at"),
            "changelog": body[:1200] if body else None,
            "prerelease": bool(rel.get("prerelease")),
            "releaseUrl": rel.get("html_url"),
            "assets": apk_assets[:6],
        })
        if len(releases) >= 2:
            break
    return releases


def find_media(
    client: httpx.Client, repo: str, branch: str, readme: str | None, package_name_lower: str, fdroid_icons: dict[str, dict[str, Any]]
) -> dict[str, Any]:
    icon_url: str | None = None
    # Prefer F-Droid official icon if this package also exists there
    if package_name_lower in fdroid_icons:
        icon_url = fdroid_icons[package_name_lower].get("icon")
    if not icon_url:
        for p in ICON_PATHS:
            u = raw_url(repo, branch, p)
            if check_image(client, u):
                icon_url = u
                break
    if not icon_url:
        icon_url = f"https://github.com/{repo.split('/')[0]}.png?size=256"

    shots: list[dict[str, Any]] = []
    seen: set[str] = set()

    def add_if_valid(url: str) -> None:
        if url in seen or len(shots) >= 6:
            return
        seen.add(url)
        size = check_image(client, url)
        if not size:
            return
        w, h = size
        if w >= 480 and h >= 240 and (w / h) >= 1.05:
            shots.append({"url": url, "source": url, "license": None, "width": w, "height": h})

    for p in FASTLANE_SHOTS:
        if len(shots) >= 6:
            break
        add_if_valid(raw_url(repo, branch, p))

    if len(shots) < 2 and readme:
        for m in MD_IMG_RE.findall(readme):
            if len(shots) >= 4:
                break
            if any(x in m.lower() for x in ("badge", "shields.io", "travis", "codecov", "workflow", "star", "license", ".svg")):
                continue
            add_if_valid(m)

    banner = shots[0]["url"] if shots else icon_url
    return {
        "icon": icon_url,
        "tile": banner,
        "banner": banner,
        "hero": banner,
        "screenshots": shots,
    }


def main() -> int:
    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    apps: list[dict[str, Any]] = catalog.get("apps") or []
    existing_pkgs = {a["packageName"].lower() for a in apps}
    existing_repos = {
        s.get("repoFullName", "").lower()
        for a in apps
        for s in (a.get("sources") or [])
        if s.get("repoFullName")
    }

    api_headers = {
        "User-Agent": "TVAppStore-CatalogBuilder/1.0",
        "Accept": "application/vnd.github+json",
    }
    token = os.getenv("GITHUB_TOKEN") or os.getenv("GH_TOKEN")
    if token:
        api_headers["Authorization"] = f"Bearer {token}"

    cand_payload = json.loads(CANDIDATES_PATH.read_text(encoding="utf-8"))
    gh_candidates = [c for c in cand_payload.get("candidates", []) if c.get("source") == "github"]
    gh_candidates.sort(key=lambda c: (c.get("stars") or 0, c.get("forks") or 0), reverse=True)
    gh_candidates = [c for c in gh_candidates if c["repoFullName"].lower() not in existing_repos]
    fresh_candidates: list[dict[str, Any]] = []
    skipped_stale = 0
    for c in gh_candidates:
        if is_stale(c.get("updatedAt")):
            skipped_stale += 1
        else:
            fresh_candidates.append(c)
    gh_candidates = fresh_candidates
    print(
        f"[expand] github candidates to probe: {len(gh_candidates)} "
        f"(already in catalog: {len(existing_repos)}, skipped not updated in {MAX_STALE_YEARS}y: {skipped_stale})",
        flush=True,
    )

    raw_client = httpx.Client(headers=RAW_HEADERS, timeout=10.0, follow_redirects=True)
    api_client = httpx.Client(headers=api_headers, timeout=20.0, follow_redirects=True)
    probed: list[dict[str, Any]] = []
    t0 = time.time()
    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
        futures = [pool.submit(probe_candidate, raw_client, c, api_client) for c in gh_candidates]
        for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
            try:
                res = fut.result()
            except Exception:
                res = None
            if res:
                probed.append(res)
            if idx % 200 == 0:
                print(f"[expand] probed {idx}/{len(gh_candidates)}, TV-evidence hits={len(probed)}, elapsed={time.time()-t0:.0f}s", flush=True)
    print(f"[expand] probe done: {len(probed)} repos with real TV manifest evidence", flush=True)

    # Cached F-Droid metadata (bilingual name/summary/description fallback) and icon map
    fdroid_meta: dict[str, dict[str, Any]] = {}
    if FDROID_CACHE.exists():
        try:
            cached_index = json.loads(FDROID_CACHE.read_text(encoding="utf-8"))
            for fd_pkg, fd_data in (cached_index.get("packages") or {}).items():
                if isinstance(fd_data, dict) and isinstance(fd_data.get("metadata"), dict):
                    fdroid_meta[fd_pkg.lower()] = fd_data["metadata"]
        except (OSError, ValueError):
            fdroid_meta = {}
    fdroid_icons: dict[str, dict[str, Any]] = {}
    # reuse cached F-Droid data already merged into existing apps
    for a in apps:
        if a.get("media", {}).get("icon"):
            fdroid_icons[a["packageName"].lower()] = {"icon": a["media"]["icon"]}

    added: list[dict[str, Any]] = []
    skipped_no_apk = 0
    skipped_dup = 0
    seen_pkgs = set(existing_pkgs)
    seen_ids = {a["id"] for a in apps}

    for res in probed:
        cand = res["candidate"]
        repo = cand["repoFullName"]
        pkg = res["packageName"]
        pkg_lower = pkg.lower()
        if pkg_lower in seen_pkgs:
            skipped_dup += 1
            continue

        releases = fetch_github_releases(api_client, repo)
        if not releases:
            skipped_no_apk += 1
            continue

        branch = cand.get("defaultBranch") or "main"
        manifest_text = res["manifestText"]
        manifest_url = res["manifestUrl"]
        compat = analyze_manifest_text(manifest_text, manifest_url, now_iso)
        has_tv_banner = compat.pop("hasTvBanner")
        for rel_item in releases:
            for asset in rel_item["assets"]:
                asset["hasTvBanner"] = has_tv_banner

        perms = list(dict.fromkeys(PERMISSION_RE.findall(manifest_text)))
        readme_en = res.get("readmeEn")
        readme_zh = res.get("readmeZh")
        readme = res.get("readme")
        zh_intro, en_intro = github_readme_intros(readme_en, readme_zh, max_chars=520)
        summary = (cand.get("summary") or "").strip()

        topics = [t for t in (cand.get("topics") or []) if isinstance(t, str)][:10]
        raw_name = (cand.get("name") or repo.split("/")[-1]).strip()
        # Clean common repo-style suffixes
        display_name = raw_name.replace("-", " ").replace("_", " ").strip()
        if len(display_name) > 48:
            display_name = display_name[:48].rstrip()

        cat_id = map_category(display_name, summary, topics)
        license_id = cand.get("license")
        if license_id in ("NOASSERTION", ""):
            license_id = None

        media = find_media(raw_client, repo, branch, readme, pkg_lower, fdroid_icons)

        base_id = slug_id(raw_name)
        app_id = base_id
        n = 2
        while app_id in seen_ids:
            app_id = f"{base_id}-{n}"
            n += 1
        seen_ids.add(app_id)
        seen_pkgs.add(pkg_lower)

        app = {
            "id": app_id,
            "packageName": pkg,
            "name": display_name,
            "nameEn": None,
            "summary": summary,
            "description": "",
            "developer": repo.split("/")[0],
            "website": (cand.get("url") or f"https://github.com/{repo}"),
            "repository": cand.get("url") or f"https://github.com/{repo}",
            "license": license_id,
            "categories": [{"id": cat_id, "confidence": 0.85, "isPrimary": True, "source": "rule"}],
            "tags": topics,
            "permissions": perms,
            "pinyin": re.sub(r"[^a-z0-9]", "", display_name.lower()),
            "pinyinInitials": "".join(w[0] for w in re.findall(r"[a-zA-Z0-9]+", display_name.lower()) if w)[:8],
            "popularity": {
                "stars": int(cand.get("stars") or 0),
                "forks": int(cand.get("forks") or 0),
                "watchers": 0,
                "openIssues": 0,
            },
            "compatibility": compat,
            "sources": [
                {
                    "type": "github",
                    "sourceId": repo,
                    "url": cand.get("url") or f"https://github.com/{repo}",
                    "repoFullName": repo,
                    "trustLevel": "verified_repo",
                    "lastFetchedAt": now_iso,
                }
            ],
            "releases": releases,
            "media": media,
            "featured": False,
            "reviewStatus": "approved",
            "updatedAt": cand.get("updatedAt") or now_iso,
        }
        # Bilingual fields: real Chinese + English README intros, F-Droid zh/en metadata fallback.
        apply_bilingual_sources(app, fd_meta=fdroid_meta.get(pkg_lower), zh_readme=zh_intro, en_readme=en_intro)
        if not (app.get("description") or "").strip():
            fallback_desc = summary or f"来自 GitHub 的开源 Android TV 应用（{repo}）。"
            app["description"] = fallback_desc
            app["descriptionEn"] = fallback_desc if not contains_cjk(fallback_desc) else None
        if not (app.get("summary") or "").strip():
            fallback_summary = (app.get("description") or "")[:100]
            app["summary"] = fallback_summary
            if not contains_cjk(fallback_summary):
                app["summaryEn"] = fallback_summary
        added.append(app)
        print(f"  + {display_name} ({pkg}) ★{cand.get('stars')} | {cat_id} | perms={len(perms)} | shots={len(media['screenshots'])} | apks={len(releases[0]['assets'])}", flush=True)

    raw_client.close()
    api_client.close()

    apps.extend(added)
    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now_iso
    catalog["apps"] = apps

    validator = CatalogValidator(ROOT / "schema" / "catalog.schema.json")
    try:
        validator.validate(catalog)
    except ValueError as exc:
        print(f"[schema] FAILED:\n{exc}")
        return 1

    out_text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    CATALOG_PATH.write_text(out_text, encoding="utf-8")
    ANDROID_BOOTSTRAP.write_text(out_text, encoding="utf-8")
    print(f"[done] catalogVersion={catalog['catalogVersion']} totalApps={len(apps)} added={len(added)} skippedDup={skipped_dup} skippedNoApk={skipped_no_apk}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())