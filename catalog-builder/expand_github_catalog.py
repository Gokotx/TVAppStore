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

import argparse
import concurrent.futures
import json
import os
import re
import sys
import threading
import time
import zipfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

ROOT = Path(__file__).resolve().parents[1]
BUILDER_DIR = Path(__file__).resolve().parent
OUT_DIR = BUILDER_DIR / "output"
CATALOG_PATH = OUT_DIR / "catalog.json"
CANDIDATES_PATH = OUT_DIR / "discovered_candidates.json"
CHECKPOINT_PATH = OUT_DIR / "expand_checkpoint.jsonl"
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
from download_stats import (  # noqa: E402
    MIN_DOWNLOADS,
    app_below_min_downloads,
    app_download_total,
    meets_min_downloads,
    normalize_download_count,
)
from fetch_real_catalog import analyze_manifest_text, detect_abis, parse_digest  # noqa: E402
from apk_manifest import read_apk_manifest, tv_evidence  # noqa: E402
from apk_remote import read_remote_apk_metadata  # noqa: E402
from media import ImageProbe, check_image, fetch_tree_paths, find_media, is_avatar_url  # noqa: E402
from permissions import PermissionCollector, api_headers, merge_permissions  # noqa: E402
from pinyin_utils import derive_pinyin_fields  # noqa: E402
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from home_feed import apply_home_feed, curated_hero_ids  # noqa: E402
from catalog_guard import catalog_content_fingerprint  # noqa: E402
from version_utils import (  # noqa: E402
    normalize_catalog_versions,
    packages_match,
    release_version_name,
)
from recommendation_metrics import load_recommendation_metrics  # noqa: E402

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
    r"sdk|framework|roadmap|cheatsheet|reading list|interview|dotfiles|config files|"
    r"vpn protocol|magisk|adb script|mirror of|read-only mirror)\b",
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
    skip_standard_paths: bool = False,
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

    if not skip_standard_paths:
        for path in MANIFEST_PATHS:
            res = try_path(path)
            if not res:
                continue
            if has_tv_flags(res[0]):
                return res
            fallback = fallback or res

    # Fixed paths missed or had no TV module: enumerate every manifest in the repo tree.
    if api_client is not None:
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


# Category keywords. English and Chinese are both matched: many TV apps only describe
# themselves in Chinese, and without these they all fell through to system-tools.
CATEGORY_RULES: list[tuple[str, tuple[str, ...]]] = [
    ("iptv", ("iptv", "m3u", "live tv", "tuner", "television channel", "epg", "dvb", "xtream",
              "直播", "央视", "卫视", "cctv", "频道", "机顶盒")),
    ("media-center", ("jellyfin", "kodi", "emby", "plex", "media center", "media server", "dlna", "upnp",
                      "media player", "媒体中心", "媒体服务器", "媒体库", "影音库", "影视库")),
    ("launcher", ("launcher", "home screen", "homescreen", "桌面", "启动器", "launchy")),
    ("browser", ("browser", "webview", "web view", "浏览器")),
    ("file-manager", ("file manager", "file explorer", "filemanager", "ftp", "smb", "samba", "torrent", "nas",
                      "文件管理", "文件浏览", "文件传输", "局域网传输", "tvfilebox", "filebox", "es文件")),
    ("games", ("game", "emulator", "retro", "moonlight", "gamestream", "controller", "joystick",
               "游戏", "模拟器", "手柄", "串流游戏")),
    ("streaming", ("youtube", "invidious", "peertube", "twitch", "podcast", "stream", "music", "radio", "audio",
                   "bilibili", "哔哩哔哩", "b站", "弹幕", "douyin", "抖音", "快手", "音乐", "电台", "广播",
                   "spotify", "ktv", "k歌", "soundcloud", "听歌", "歌词", "网易云", "mp3")),
    ("video-player", ("video", "player", "mpv", "vlc", "cinema", "movie", "anime", "photo", "gallery",
                      "影视", "视频", "播放器", "追番", "动漫", "电影", "短剧", "剧集", "相册", "看片")),
]
# Named streaming services (checked before launcher/browser: "Twitch box" is a player, not a browser).
STRONG_STREAMING = ("youtube", "invidious", "peertube", "twitch", "bilibili", "哔哩哔哩", "b站", "弹幕",
                    "douyin", "抖音", "快手", "spotify", "ktv", "k歌", "soundcloud", "网易云", "听歌", "歌词", "mp3")
# Phrases that mention another category only to rule it out ("no Android emulator needed", "desktop client").
DISTRACTION_PHRASES = ("安卓模拟器", "android emulator", "桌面客户端", "桌面端", "桌面版", "desktop app",
                       "desktop-app", "desktop client", "terminal emulator")
# Live TV is only a side feature of a VOD app (TVBox / 影视仓 style): do not call those IPTV.
IPTV_WEAK_KEYWORDS = ("直播", "频道")
VOD_KEYWORDS = ("影视", "短剧", "电影", "剧集", "点播", "vod", "movie")


def _rule_hits(cat_id: str, keywords: tuple[str, ...], text: str, game_text: str) -> list[str]:
    haystack = game_text if cat_id == "games" else text
    hits = [k for k in keywords if k in haystack]
    if cat_id == "iptv" and hits and all(k in IPTV_WEAK_KEYWORDS for k in hits) and any(w in text for w in VOD_KEYWORDS):
        return []
    return hits


def map_category(name: str, summary: str, topics: list[str]) -> str:
    text = f"{name} {summary} {' '.join(topics)}".lower()
    for phrase in DISTRACTION_PHRASES:
        text = text.replace(phrase, " ")
    game_text = text
    rules = dict(CATEGORY_RULES)
    if _rule_hits("iptv", rules["iptv"], text, game_text) or _rule_hits("media-center", rules["media-center"], text, game_text):
        return "iptv" if _rule_hits("iptv", rules["iptv"], text, game_text) else "media-center"
    if any(k in text for k in STRONG_STREAMING):
        return "streaming"
    for cat_id in ("launcher", "browser", "file-manager", "games", "streaming", "video-player"):
        if _rule_hits(cat_id, rules[cat_id], text, game_text):
            return cat_id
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
    """Modern manifests omit package="..."; read applicationId / namespace from Gradle instead.

    The TV declaration often sits in a library module (e.g. app/ui/src/main), while
    applicationId lives in the parent application module, so walk up module by module.
    """
    module_dir = manifest_path.split("/src/")[0] if "/src/" in manifest_path else ""
    candidates: list[str] = []
    d = module_dir
    while d:
        candidates += [f"{d}/build.gradle.kts", f"{d}/build.gradle"]
        d = d.rsplit("/", 1)[0] if "/" in d else ""
    candidates += ["build.gradle.kts", "build.gradle", "settings.gradle.kts", "settings.gradle"]
    candidates = list(dict.fromkeys(candidates))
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


TV_HINT_RE = re.compile(
    r"(android[\s-]?tv|google[\s-]?tv|fire[\s-]?tv|leanback|androidtv|电视|机顶盒|大屏|tv版|tv 版|tv端|遥控器|智慧屏)",
    re.IGNORECASE,
)
# Only used as a fallback when a release server does not support HTTP Range requests.
MAX_APK_BYTES = 256 * 1024 * 1024


def apk_evidence_xml(parsed: dict[str, Any], package_name: str) -> str:
    """Render the parsed APK manifest declarations as plain XML for compatibility analysis."""
    parts = [f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{package_name}">']
    for feat, required in parsed.get("features") or []:
        parts.append(f'<uses-feature android:name="{feat}" android:required="{"true" if required else "false"}"/>')
    for perm in parsed.get("permissions") or []:
        parts.append(f'<uses-permission android:name="{perm}"/>')
    app_attr = ' android:banner="@drawable/__apk_banner"' if parsed.get("hasBanner") else ""
    parts.append(f"<application{app_attr}><activity><intent-filter>")
    for cat in parsed.get("categories") or []:
        parts.append(f'<category android:name="{cat}"/>')
    parts.append("</intent-filter></activity></application></manifest>")
    return "".join(parts)


def download_apk_bytes(client: httpx.Client, url: str, max_bytes: int = MAX_APK_BYTES) -> bytes | None:
    try:
        with client.stream("GET", url, timeout=60.0, follow_redirects=True) as resp:
            if resp.status_code != 200:
                return None
            chunks: list[bytes] = []
            total = 0
            for chunk in resp.iter_bytes():
                total += len(chunk)
                if total > max_bytes:
                    return None
                chunks.append(chunk)
    except httpx.HTTPError:
        return None
    return b"".join(chunks)


def release_apk_url(releases: list[dict[str, Any]]) -> tuple[str, str] | None:
    """(apk url, release page url) of the best APK asset (TV-named assets first, then largest)."""
    for rel in releases:
        assets = [a for a in (rel.get("assets") or []) if a.get("url")]
        if not assets:
            continue
        tv_assets = [a for a in assets if TV_APK_RE.search(a.get("fileName") or "")]
        pick = tv_assets or assets
        best = max(pick, key=lambda a: a.get("sizeBytes") or 0)
        return str(best["url"]), str(rel.get("releaseUrl") or "")
    return None


def read_release_manifest(client: httpx.Client, apk_url: str) -> dict[str, Any] | None:
    """Read a release APK's manifest via Range requests, falling back to a full download."""
    remote = read_remote_apk_metadata(apk_url, client=client, include_manifest=True)
    if remote and remote.get("packageName"):
        return remote
    blob = download_apk_bytes(client, apk_url)
    if not blob:
        return None
    try:
        return read_apk_manifest(blob)
    except (KeyError, ValueError, zipfile.BadZipFile):
        return None


def release_apk_package(
    client: httpx.Client, api_client: httpx.Client | None, repo: str
) -> tuple[str, list[str]] | None:
    """(packageName, permissions) read from the published release APK's real manifest."""
    if api_client is None:
        return None
    releases = fetch_github_releases(api_client, repo)
    apk = release_apk_url(releases) if releases else None
    if not apk:
        return None
    parsed = read_release_manifest(client, apk[0])
    if not parsed:
        return None
    pkg = normalize_package(str(parsed.get("packageName") or ""))
    if not pkg:
        return None
    return pkg, list(parsed.get("permissions") or [])


def has_tv_hint_text(cand: dict[str, Any], readme: str = "") -> bool:
    """Cheap TV-keyword gate based on metadata + README (no GitHub API needed)."""
    hint_text = " ".join([
        str(cand.get("summary") or ""),
        str(cand.get("name") or ""),
        " ".join(str(t) for t in (cand.get("topics") or [])),
        (readme or "")[:8000],
    ])
    return bool(TV_HINT_RE.search(hint_text))


def probe_release_only(
    client: httpx.Client,
    api_client: httpx.Client | None,
    cand: dict[str, Any],
    branch: str,
    readmes: dict[str, str | None] | None = None,
) -> dict[str, Any] | None:
    """Release-only repositories (docs + APK releases, no manifest in the source tree).

    The published APK's compiled AndroidManifest.xml is the real declaration, so the
    package name, permissions and TV flags are read straight from it. Only apps whose
    APK really declares a TV entry (leanback launcher / feature / banner) qualify.
    """
    repo = cand["repoFullName"]
    if api_client is None:
        return None
    if readmes is None:
        readmes = find_readmes(client, repo, branch)
    readme = readmes.get("en") or readmes.get("zh") or ""
    # Do not spend GitHub API calls (or download APKs) of repos with no TV hint anywhere.
    if not has_tv_hint_text(cand, readme):
        return None
    releases = fetch_github_releases(api_client, repo)
    if not releases:
        return None
    apk = release_apk_url(releases)
    if not apk:
        return None
    apk_url, release_page = apk
    parsed = read_release_manifest(client, apk_url)
    if not parsed:
        return None
    package_name = normalize_package(str(parsed.get("packageName") or ""))
    if not package_name:
        return None
    evidence = tv_evidence(parsed)
    if not (evidence["hasLeanbackLauncher"] or evidence["hasLeanbackFeature"] or evidence["hasBanner"]):
        return None
    return {
        "candidate": cand,
        "manifestText": apk_evidence_xml(parsed, package_name),
        "manifestUrl": release_page or apk_url,
        "hasLeanbackLauncher": evidence["hasLeanbackLauncher"],
        "hasLeanbackFeature": evidence["hasLeanbackFeature"],
        "hasBanner": evidence["hasBanner"],
        "packageName": package_name,
        "permissions": list(parsed.get("permissions") or []),
        "manifestPath": "",
        "apkVerified": True,
        "readme": readmes.get("en") or readmes.get("zh"),
        "readmeEn": readmes.get("en"),
        "readmeZh": readmes.get("zh"),
    }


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

    # Standard manifest paths first (raw.githubusercontent.com, no GitHub API quota).
    manifest_res = probe_manifest(client, repo, branch, None)
    readmes_cache: dict[str, str | None] | None = None
    manifest_has_tv = bool(manifest_res and has_tv_flags(manifest_res[0]))
    if not manifest_has_tv:
        # Before spending any GitHub API call on the tree/releases endpoints, require a
        # cheap TV hint in the candidate metadata or README. Repos without one cannot
        # reasonably be TV apps (the standard manifests are already known not to be TV).
        readmes_cache = find_readmes(client, repo, branch)
        readme_hint = readmes_cache.get("en") or readmes_cache.get("zh") or ""
        if not has_tv_hint_text(cand, readme_hint):
            return None
        manifest_res = probe_manifest(
            client, repo, branch, api_client, skip_standard_paths=True
        )
        if not manifest_res:
            # Repos that only publish docs + release APKs: verify the APK's own manifest instead.
            return probe_release_only(client, api_client, cand, branch, readmes=readmes_cache)
        manifest_has_tv = has_tv_flags(manifest_res[0])
        if not manifest_has_tv:
            # The source manifest may be a phone/default flavor while the published APK is the TV
            # build (or the real manifest lives in a release asset). Verify the APK itself before
            # rejecting the repository.
            return probe_release_only(client, api_client, cand, branch, readmes=readmes_cache)
    manifest_text, manifest_url = manifest_res

    # Strict TV evidence check in source manifests. Accept a TV banner too: some
    # TV-targeted apps ship a leanback-less manifest with android:banner.
    has_leanback_launcher = "LEANBACK_LAUNCHER" in manifest_text
    has_leanback_feature = "android.software.leanback" in manifest_text
    has_banner = "android:banner=" in manifest_text

    prefix = raw_url(repo, branch, "")
    manifest_path = manifest_url[len(prefix):] if manifest_url.startswith(prefix) else ""
    package_name = extract_package(manifest_text)
    if not package_name:
        package_name = extract_package_from_gradle(client, repo, branch, manifest_path)
    apk_perms: list[str] = []
    if not package_name:
        # Some repos keep applicationId in buildSrc / convention plugins; the published
        # APK's compiled manifest still carries the real package name (and permissions).
        from_apk = release_apk_package(client, api_client, repo)
        if not from_apk:
            return None
        package_name, apk_perms = from_apk

    # Real permissions: this manifest + the module's main manifest + library modules it depends on.
    perms = PermissionCollector(client, api_client, repo, branch, raw_url).collect(manifest_path, manifest_text)
    perms = merge_permissions(perms, apk_perms)
    readmes = readmes_cache or find_readmes(client, repo, branch)
    return {
        "candidate": cand,
        "manifestText": manifest_text,
        "manifestUrl": manifest_url,
        "manifestPath": manifest_path,
        "apkVerified": False,
        "permissions": perms,
        "hasLeanbackLauncher": has_leanback_launcher,
        "hasLeanbackFeature": has_leanback_feature,
        "hasBanner": has_banner,
        "packageName": package_name,
        "readme": readmes.get("en") or readmes.get("zh"),
        "readmeEn": readmes.get("en"),
        "readmeZh": readmes.get("zh"),
    }


def fetch_repo_pushed_at(client: httpx.Client, repo: str) -> str | None:
    """Repository's last push time (not GitHub search's metadata updated_at)."""
    try:
        r = client.get(f"https://api.github.com/repos/{repo}", timeout=15.0)
        if r.status_code == 200:
            return r.json().get("pushed_at")
    except httpx.HTTPError:
        pass
    return None


def _iso_timestamp(value: Any) -> str:
    if not isinstance(value, str) or not value.strip():
        return ""
    try:
        parsed = datetime.fromisoformat(value.strip().replace("Z", "+00:00"))
    except ValueError:
        return ""
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def fetch_github_releases(
    client: httpx.Client,
    repo: str,
    *,
    manifest_client: httpx.Client | None = None,
    expected_package: str | None = None,
) -> list[dict[str, Any]]:
    """Fetch the newest APK-bearing releases (up to 10), newest first.

    GitHub returns releases in creation order, which is not always the publish order (a
    backport release can be created later with an older published_at). Sort explicitly so the
    catalog always records the real latest release date and download total.
    """
    try:
        r = client.get(f"https://api.github.com/repos/{repo}/releases", params={"per_page": 30})
        if r.status_code != 200:
            return []
        raw_releases = r.json()
    except httpx.HTTPError:
        return []
    if not isinstance(raw_releases, list):
        return []
    raw_releases.sort(
        key=lambda rel: _iso_timestamp(rel.get("published_at") or rel.get("created_at"))
        if isinstance(rel, dict)
        else "",
        reverse=True,
    )

    releases: list[dict[str, Any]] = []
    for rel in raw_releases:
        if not isinstance(rel, dict) or rel.get("draft"):
            continue
        apk_assets: list[dict[str, Any]] = []
        asset_metas: dict[str, dict[str, Any]] = {}
        for a in rel.get("assets") or []:
            fname = a.get("name") or ""
            if not fname.lower().endswith(".apk"):
                continue
            asset = {
                "url": a.get("browser_download_url"),
                "fileName": fname,
                "sizeBytes": a.get("size"),
                "downloadCount": normalize_download_count(a.get("download_count")),
                "abis": detect_abis(fname),
                "minSdk": None,
                "targetSdk": None,
                "sha256": parse_digest(a.get("digest")),
                "localSha256": None,
                "signingCertSha256": None,
                "isSplitApk": False,
                "hasTvBanner": None,
                "sourceType": "github_release",
            }
            if manifest_client is not None and expected_package and asset.get("url"):
                try:
                    meta = read_remote_apk_metadata(
                        str(asset["url"]), manifest_client, include_manifest=True
                    )
                except Exception:  # noqa: BLE001 - unreadable asset is not trusted
                    meta = None
                if not meta or not packages_match(expected_package, meta.get("packageName")):
                    continue
                if meta.get("minSdk") is not None:
                    asset["minSdk"] = meta["minSdk"]
                if meta.get("targetSdk") is not None:
                    asset["targetSdk"] = meta["targetSdk"]
                if meta.get("abis"):
                    asset["abis"] = meta["abis"]
                if asset.get("url"):
                    asset_metas[str(asset["url"])] = meta
            apk_assets.append(asset)
        if not apk_assets:
            continue
        tv_assets = [a for a in apk_assets if TV_APK_RE.search(a["fileName"] or "")]
        if tv_assets:
            apk_assets = tv_assets
        tag = rel.get("tag_name") or ""
        kept_metas = [
            asset_metas[str(a["url"])]
            for a in apk_assets
            if str(a.get("url")) in asset_metas
        ]
        version_name = release_version_name(tag, kept_metas)
        if not version_name:
            continue
        body = (rel.get("body") or "").strip()
        releases.append({
            "versionName": version_name,
            "versionCode": None,
            "publishedAt": _iso_timestamp(rel.get("published_at")) or rel.get("published_at"),
            "changelog": body[:1200] if body else None,
            "prerelease": bool(rel.get("prerelease")),
            "releaseUrl": rel.get("html_url"),
            "assets": apk_assets[:24],
        })
        if len(releases) >= 10:
            break
    return releases


class ApiRateGate:
    """Process-wide gate for GitHub API core rate limits.

    Every API response reports X-RateLimit-Remaining/Reset. When the budget reaches
    zero, requests block until the window resets instead of silently failing (which
    would make the expansion miss TV apps). Threads share one gate.
    """

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._remaining: int | None = None
        self._reset_at = 0.0
        self._warned_reset = 0.0

    def wait(self) -> None:
        while True:
            with self._lock:
                if self._remaining is None or self._remaining > 0:
                    return
                now = time.time()
                if now >= self._reset_at + 1.0:
                    # Window should have reset; let requests refresh the headers.
                    self._remaining = None
                    return
                wait = self._reset_at + 1.0 - now
                announce = self._warned_reset != self._reset_at
                if announce:
                    self._warned_reset = self._reset_at
            if announce:
                print(f"[expand] GitHub API rate limit reached; waiting {wait:.0f}s for reset", flush=True)
            time.sleep(min(wait, 10.0))

    def observe(self, response: httpx.Response) -> None:
        headers = response.headers
        rem = headers.get("x-ratelimit-remaining")
        reset = headers.get("x-ratelimit-reset")
        retry_after = headers.get("retry-after")
        with self._lock:
            if reset:
                try:
                    reset_f = float(reset)
                    if reset_f > self._reset_at:
                        self._reset_at = reset_f
                        self._remaining = None
                except ValueError:
                    pass
            if rem is not None:
                try:
                    rem_i = int(rem)
                    self._remaining = rem_i if self._remaining is None else min(self._remaining, rem_i)
                except ValueError:
                    pass
            if response.status_code == 429 or retry_after:
                try:
                    delay = float(retry_after) if retry_after else 60.0
                except ValueError:
                    delay = 60.0
                self._reset_at = max(self._reset_at, time.time() + delay)
                self._remaining = 0
            if response.status_code == 403 and rem == "0":
                self._remaining = 0

    @staticmethod
    def is_rate_limited(response: httpx.Response) -> bool:
        if response.status_code == 429:
            return True
        if response.headers.get("retry-after"):
            return True
        return response.status_code == 403 and response.headers.get("x-ratelimit-remaining") == "0"


API_RATE_GATE = ApiRateGate()


class GatedApiClient(httpx.Client):
    """httpx client that waits for / retries across GitHub API rate-limit windows."""

    def send(self, request: httpx.Request, **kwargs: Any) -> httpx.Response:
        response: httpx.Response | None = None
        for _ in range(8):
            API_RATE_GATE.wait()
            response = super().send(request, **kwargs)
            API_RATE_GATE.observe(response)
            if not ApiRateGate.is_rate_limited(response):
                return response
            response.close()
            API_RATE_GATE.wait()
        assert response is not None
        return response


def new_clients() -> tuple[httpx.Client, httpx.Client]:
    """Raw + rate-limit-aware API clients for one task."""
    limits = httpx.Limits(max_connections=8, max_keepalive_connections=4)
    raw = httpx.Client(headers=RAW_HEADERS, timeout=10.0, follow_redirects=True, limits=limits)
    api = GatedApiClient(headers=api_headers(), timeout=20.0, follow_redirects=True, limits=limits)
    return raw, api


_WORKER_CLIENTS = threading.local()


def _worker_clients() -> tuple[httpx.Client, httpx.Client]:
    pair = getattr(_WORKER_CLIENTS, "pair", None)
    if pair is None:
        pair = new_clients()
        _WORKER_CLIENTS.pair = pair
    return pair


def _probe_task(cand: dict[str, Any]) -> dict[str, Any] | None:
    raw, api = _worker_clients()
    try:
        return probe_candidate(raw, cand, api)
    except Exception:
        # Recycle stalled connections so one bad request does not poison the worker.
        try:
            raw.close()
            api.close()
        except Exception:
            pass
        _WORKER_CLIENTS.pair = None
        return None


def main() -> int:
    parser = argparse.ArgumentParser(description="Expand catalog.json with discovered GitHub TV apps")
    parser.add_argument("--only-repos", default="", help="comma-separated owner/name repos to probe (default: all)")
    parser.add_argument("--workers", type=int, default=32, help="concurrent probe workers (default: 32)")
    parser.add_argument("--catalog", type=Path, default=CATALOG_PATH)
    parser.add_argument("--bootstrap", type=Path, default=ANDROID_BOOTSTRAP)
    parser.add_argument("--candidates", type=Path, default=CANDIDATES_PATH)
    parser.add_argument("--checkpoint", type=Path, default=CHECKPOINT_PATH)
    parser.add_argument("--max-candidates", type=int, default=0, help="Probe at most N unchecked candidates this run (0 = all)")
    args = parser.parse_args()
    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    baseline_fingerprint = catalog_content_fingerprint(catalog)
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

    cand_payload = json.loads(args.candidates.read_text(encoding="utf-8"))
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
    only_repos = {r.strip().lower() for r in args.only_repos.split(",") if r.strip()}
    if only_repos:
        gh_candidates = [c for c in gh_candidates if c["repoFullName"].lower() in only_repos]
    selected_candidates = list(gh_candidates)

    # Resume support: every probed repo (hit or miss) is appended to a JSONL
    # checkpoint, so a long scan can be interrupted and continued without redoing
    # raw/API work.
    checkpoint: dict[str, dict[str, Any] | None] = {}
    if args.checkpoint.exists():
        try:
            with args.checkpoint.open("r", encoding="utf-8") as fh:
                for line in fh:
                    line = line.strip()
                    if not line:
                        continue
                    try:
                        rec = json.loads(line)
                    except ValueError:
                        continue
                    repo_key = str(rec.get("repo") or "").lower()
                    if repo_key:
                        checkpoint[repo_key] = rec.get("result")
        except OSError:
            checkpoint = {}
    if only_repos:
        remaining_candidates = selected_candidates
    else:
        remaining_candidates = [
            c for c in selected_candidates if c["repoFullName"].lower() not in checkpoint
        ]
    if args.max_candidates > 0:
        remaining_candidates = remaining_candidates[: args.max_candidates]
    print(
        f"[expand] github candidates: {len(selected_candidates)} selected, "
        f"{len(checkpoint)} already checkpointed, {len(remaining_candidates)} left to probe "
        f"(already in catalog: {len(existing_repos)}, skipped not updated in {MAX_STALE_YEARS}y: {skipped_stale})",
        flush=True,
    )

    raw_client, api_client = new_clients()
    t0 = time.time()
    args.checkpoint.parent.mkdir(parents=True, exist_ok=True)
    checkpoint_fp = args.checkpoint.open("a", encoding="utf-8")
    try:
        with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
            futures = {pool.submit(_probe_task, c): c for c in remaining_candidates}
            for idx, fut in enumerate(concurrent.futures.as_completed(futures), 1):
                cand = futures[fut]
                try:
                    res = fut.result()
                except Exception:
                    res = None
                checkpoint[cand["repoFullName"].lower()] = res
                try:
                    checkpoint_fp.write(
                        json.dumps({"repo": cand["repoFullName"], "result": res}, ensure_ascii=False) + "\n"
                    )
                    checkpoint_fp.flush()
                except OSError:
                    pass
                if idx % 200 == 0:
                    hits_so_far = sum(
                        1 for c in selected_candidates if checkpoint.get(c["repoFullName"].lower())
                    )
                    print(
                        f"[expand] probed {idx}/{len(remaining_candidates)}, TV-evidence hits={hits_so_far}, "
                        f"elapsed={time.time()-t0:.0f}s",
                        flush=True,
                    )
    finally:
        checkpoint_fp.close()

    probed: list[dict[str, Any]] = [
        res
        for c in selected_candidates
        for res in [checkpoint.get(c["repoFullName"].lower())]
        if res
    ]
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
        if a.get("media", {}).get("icon") and not is_avatar_url(a["media"]["icon"]):
            fdroid_icons[a["packageName"].lower()] = {"icon": a["media"]["icon"]}

    added: list[dict[str, Any]] = []
    skipped_no_apk = 0
    skipped_low_downloads = 0
    skipped_dup = 0
    seen_pkgs = set(existing_pkgs)
    seen_ids = {a["id"] for a in apps}

    for res in probed:
        # Fresh clients per result: a shared keep-alive pool can stay clogged with
        # connections after timeouts, which would stall the whole run.
        raw_client.close()
        api_client.close()
        raw_client, api_client = new_clients()
        cand = res["candidate"]
        repo = cand["repoFullName"]
        pkg = res["packageName"]
        pkg_lower = pkg.lower()
        if pkg_lower in seen_pkgs:
            skipped_dup += 1
            continue

        releases = fetch_github_releases(
            api_client,
            repo,
            manifest_client=raw_client,
            expected_package=pkg,
        )
        if not releases:
            skipped_no_apk += 1
            continue
        downloads = app_download_total(releases)
        if not meets_min_downloads(downloads):
            skipped_low_downloads += 1
            continue
        repo_updated_at = fetch_repo_pushed_at(api_client, repo) or cand.get("pushedAt")
        release_published_at = max(
            (rel.get("publishedAt") for rel in releases if rel.get("publishedAt")),
            default=None,
        )

        branch = cand.get("defaultBranch") or "main"
        manifest_text = res["manifestText"]
        manifest_url = res["manifestUrl"]
        compat = analyze_manifest_text(manifest_text, manifest_url, now_iso)
        has_tv_banner = compat.pop("hasTvBanner")
        for rel_item in releases:
            for asset in rel_item["assets"]:
                asset["hasTvBanner"] = has_tv_banner

        perms = list(res.get("permissions") or [])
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

        media = find_media(raw_client, repo, branch, readme, pkg_lower, fdroid_icons, api_client=api_client)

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
            "versionName": releases[0].get("versionName") if releases else None,
            "categories": [{"id": cat_id, "confidence": 0.85, "isPrimary": True, "source": "rule"}],
            "tags": topics,
            "permissions": perms,
            "pinyin": derive_pinyin_fields(display_name)[0],
            "pinyinInitials": derive_pinyin_fields(display_name)[1],
            "popularity": {
                "stars": int(cand.get("stars") or 0),
                "forks": int(cand.get("forks") or 0),
                "watchers": 0,
                "openIssues": 0,
                "downloads": app_download_total(releases),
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
            # Publish time of the newest release package; repo push time only as fallback.
            "updatedAt": release_published_at or repo_updated_at,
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

    protected_hero_ids = set(curated_hero_ids(apps))
    pruned = [
        a
        for a in apps
        if app_below_min_downloads(a) and str(a.get("id")) not in protected_hero_ids
    ]
    if pruned:
        apps = [
            a
            for a in apps
            if not app_below_min_downloads(a) or str(a.get("id")) in protected_hero_ids
        ]
        print(
            f"[expand] pruned {len(pruned)} existing apps below {MIN_DOWNLOADS} downloads",
            flush=True,
        )
    if pruned:
        catalog["apps"] = apps
    if added:
        apps.extend(added)
        catalog["apps"] = apps
    version_changed = normalize_catalog_versions(catalog)
    if version_changed:
        print("[expand] normalized release/app versions", flush=True)
    if not pruned and not added and not version_changed:
        print("[expand] no catalog changes", flush=True)
        return 0
    apply_home_feed(
        catalog,
        int(datetime.now(timezone.utc).timestamp() * 1000),
        metrics=load_recommendation_metrics(),
    )
    if catalog_content_fingerprint(catalog) == baseline_fingerprint:
        print("[expand] no meaningful content changes; catalogVersion not bumped", flush=True)
        return 0
    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now_iso
    catalog["contentHash"] = compute_content_hash(catalog)

    validator = CatalogValidator(ROOT / "schema" / "catalog.schema.json")
    try:
        validator.validate(catalog)
    except ValueError as exc:
        print(f"[schema] FAILED:\n{exc}")
        return 1

    out_text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    args.catalog.parent.mkdir(parents=True, exist_ok=True)
    args.bootstrap.parent.mkdir(parents=True, exist_ok=True)
    args.catalog.write_text(out_text, encoding="utf-8")
    args.bootstrap.write_text(out_text, encoding="utf-8")
    print(f"[done] catalogVersion={catalog['catalogVersion']} totalApps={len(apps)} added={len(added)} skippedDup={skipped_dup} skippedNoApk={skipped_no_apk} skippedLowDownloads={skipped_low_downloads}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())