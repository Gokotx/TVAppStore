"""Fetch a real, schema-validated open-source Android TV catalog from GitHub.

- Strictly honest: no fabricated SHA-256 hashes (only uses GitHub's asset.digest
  when it is a valid sha256:<64-hex> string; otherwise null).
- Extracts real TV compatibility evidence from the repository's AndroidManifest.xml
  via raw.githubusercontent.com (does not consume GitHub REST API quota).
- Validates output against schema/catalog.schema.json.
"""

from __future__ import annotations

import hashlib
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from download_stats import app_download_total, normalize_download_count  # noqa: E402
from apk_remote import read_remote_apk_metadata  # noqa: E402
from version_utils import (  # noqa: E402
    normalize_catalog_versions,
    packages_match,
    release_version_name,
)
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from home_feed import apply_home_feed  # noqa: E402
from recommendation_metrics import load_recommendation_metrics  # noqa: E402

OUT_CATALOG = Path(__file__).resolve().parent / "output" / "catalog.json"
ANDROID_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"

TARGET_REPOS: list[dict[str, Any]] = [
    {
        "id": "jellyfin-androidtv",
        "repo": "jellyfin/jellyfin-androidtv",
        "packageName": "org.jellyfin.androidtv",
        "name": "Jellyfin for Android TV",
        "nameEn": "Jellyfin TV",
        "category": "media-center",
        "featured": True,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "jellyfin",
        "pinyinInitials": "jf",
    },
    {
        "id": "smarttube",
        "repo": "yuliskov/SmartTube",
        "packageName": "org.smarttube.stable",
        "name": "SmartTube",
        "nameEn": "SmartTube",
        "category": "streaming",
        "featured": True,
        "manifestPaths": ["smarttubetv/src/main/AndroidManifest.xml", "common/src/main/AndroidManifest.xml"],
        "pinyin": "smarttube",
        "pinyinInitials": "st",
    },
    {
        "id": "nova-video-player",
        "repo": "nova-video-player/aos-AVP",
        "packageName": "org.courville.nova",
        "name": "Nova Video Player",
        "nameEn": "Nova Video Player",
        "category": "video-player",
        "featured": True,
        "manifestPaths": ["src/main/AndroidManifest.xml"],
        "pinyin": "nova shipin bofangqi",
        "pinyinInitials": "nvp",
    },
    {
        "id": "moonlight-android",
        "repo": "moonlight-stream/moonlight-android",
        "packageName": "com.limelight",
        "name": "Moonlight",
        "nameEn": "Moonlight Game Streaming",
        "category": "games",
        "featured": True,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "moonlight",
        "pinyinInitials": "ml",
    },
    {
        "id": "tv-bro",
        "repo": "truefedex/tv-bro",
        "packageName": "com.phlox.tvwebbrowser",
        "name": "TV Bro",
        "nameEn": "TV Bro Browser",
        "category": "browser",
        "featured": False,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "tv bro liulanqi",
        "pinyinInitials": "tb",
    },
    {
        "id": "aerial-views",
        "repo": "theothernt/AerialViews",
        "packageName": "com.neilturner.aerialviews",
        "name": "Aerial Views",
        "nameEn": "Aerial Views Screensaver",
        "category": "system-tools",
        "featured": False,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "aerial views pingbao",
        "pinyinInitials": "av",
    },
    {
        "id": "just-player",
        "repo": "moneytoo/Player",
        "packageName": "com.brouken.player",
        "name": "Just (Video) Player",
        "nameEn": "Just Player",
        "category": "video-player",
        "featured": False,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "just player",
        "pinyinInitials": "jp",
    },
    {
        "id": "mpv-android",
        "repo": "mpv-android/mpv-android",
        "packageName": "is.xyz.mpv",
        "name": "mpv-android",
        "nameEn": "mpv-android",
        "category": "video-player",
        "featured": False,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "mpv android",
        "pinyinInitials": "mpv",
    },
    {
        "id": "mytv-android",
        "repo": "mytv-android/mytv-android",
        "packageName": "top.yogiczy.mytv.tv",
        "name": "my-tv 电视直播",
        "nameEn": "mytv-android",
        "category": "iptv",
        "featured": False,
        "manifestPaths": ["tv/src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml"],
        "pinyin": "mytv dianshi zhibo",
        "pinyinInitials": "mtv",
    },
    {
        "id": "leankey-keyboard",
        "repo": "tsynik/LeanKeyKeyboard",
        "packageName": "org.liskovsoft.androidtv.rukeyboard",
        "name": "LeanKey Keyboard",
        "nameEn": "LeanKey Keyboard",
        "category": "system-tools",
        "featured": False,
        "manifestPaths": ["leankeykeyboard/src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml"],
        "pinyin": "leankey shurufa",
        "pinyinInitials": "lk",
    },
    {
        "id": "halo-tv",
        "repo": "Null9797/halo-tv",
        "packageName": "com.halotv.launcher",
        "name": "HaloTV",
        "nameEn": "HaloTV Launcher",
        "category": "launcher",
        "featured": True,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "halotv zhuomian",
        "pinyinInitials": "htv",
    },
    {
        "id": "amaze-file-manager",
        "repo": "TeamAmaze/AmazeFileManager",
        "packageName": "com.amaze.filemanager",
        "name": "Amaze File Manager",
        "nameEn": "Amaze File Manager",
        "category": "file-manager",
        "featured": False,
        "manifestPaths": ["app/src/main/AndroidManifest.xml"],
        "pinyin": "amaze wenjian guanli",
        "pinyinInitials": "afm",
    },
]

CATEGORIES = [
    {"id": "media-center", "name": "媒体中心", "nameEn": "Media Center", "order": 10},
    {"id": "video-player", "name": "视频播放", "nameEn": "Video Player", "order": 20},
    {"id": "streaming", "name": "在线串流", "nameEn": "Streaming", "order": 30},
    {"id": "iptv", "name": "IPTV 直播", "nameEn": "IPTV", "order": 40},
    {"id": "launcher", "name": "桌面启动器", "nameEn": "Launcher", "order": 50},
    {"id": "browser", "name": "电视浏览器", "nameEn": "TV Browser", "order": 60},
    {"id": "file-manager", "name": "文件管理", "nameEn": "File Manager", "order": 70},
    {"id": "games", "name": "游戏串流", "nameEn": "Games", "order": 80},
    {"id": "system-tools", "name": "系统工具", "nameEn": "System Tools", "order": 90},
]

HEADERS = {
    "User-Agent": "TVAppStore-CatalogBuilder/1.0",
    "Accept": "application/vnd.github+json",
}

SHA256_RE = re.compile(r"^[a-fA-F0-9]{64}$")


def parse_digest(digest: str | None) -> str | None:
    if not digest:
        return None
    val = digest.strip()
    if val.lower().startswith("sha256:"):
        val = val[7:].strip()
    return val.lower() if SHA256_RE.match(val) else None


def detect_abis(file_name: str) -> list[str]:
    lower = file_name.lower()
    abis: list[str] = []
    if "arm64-v8a" in lower or "arm64" in lower:
        abis.append("arm64-v8a")
    if "armeabi-v7a" in lower or "armv7" in lower:
        abis.append("armeabi-v7a")
    if "x86_64" in lower:
        abis.append("x86_64")
    elif "x86" in lower:
        abis.append("x86")
    if not abis and ("universal" in lower or "all" in lower or "fat" in lower):
        abis.append("universal")
    return abis


def analyze_manifest_text(manifest_xml: str, source_url: str, detected_at: str) -> dict[str, Any]:
    evidence: list[dict[str, Any]] = []
    negative: list[dict[str, Any]] = []
    unknown: list[dict[str, Any]] = []

    has_leanback_launcher = "android.intent.category.LEANBACK_LAUNCHER" in manifest_xml
    has_leanback_feature = re.search(
        r'android:name="android\.software\.leanback"[^>]*', manifest_xml
    )
    has_touch_not_req = re.search(
        r'android:name="android\.hardware\.touchscreen"[^>]*android:required="false"',
        manifest_xml,
    ) or re.search(
        r'android:required="false"[^>]*android:name="android\.hardware\.touchscreen"',
        manifest_xml,
    )
    has_banner = "android:banner=" in manifest_xml
    has_live_tv = "android.software.live_tv" in manifest_xml

    score = 45
    if has_leanback_launcher:
        score += 30
        evidence.append({
            "code": "LEANBACK_LAUNCHER",
            "content": "Manifest 声明了 LEANBACK_LAUNCHER 入口，支持在 Android TV 桌面显示。",
            "source": source_url,
            "method": "manifest",
            "confidence": 0.95,
            "detectedAt": detected_at,
        })
    else:
        unknown.append({
            "code": "NO_LEANBACK_LAUNCHER",
            "content": "主 Manifest 未直接检测到 LEANBACK_LAUNCHER（可能在变体或模块中声明）。",
            "source": source_url,
            "method": "manifest",
            "confidence": 0.6,
            "detectedAt": detected_at,
        })

    if has_leanback_feature:
        score += 10
        evidence.append({
            "code": "FEATURE_LEANBACK",
            "content": "声明了 android.software.leanback 特性。",
            "source": source_url,
            "method": "manifest",
            "confidence": 0.92,
            "detectedAt": detected_at,
        })

    if has_touch_not_req:
        score += 10
        evidence.append({
            "code": "TOUCHSCREEN_NOT_REQUIRED",
            "content": "声明 android.hardware.touchscreen required=false，不依赖触屏操作。",
            "source": source_url,
            "method": "manifest",
            "confidence": 0.92,
            "detectedAt": detected_at,
        })

    if has_banner:
        score += 5
        evidence.append({
            "code": "HAS_TV_BANNER",
            "content": "配置了 android:banner 电视横幅图标。",
            "source": source_url,
            "method": "manifest",
            "confidence": 0.88,
            "detectedAt": detected_at,
        })

    if has_live_tv:
        evidence.append({
            "code": "FEATURE_LIVE_TV",
            "content": "声明支持 android.software.live_tv。",
            "source": source_url,
            "method": "manifest",
            "confidence": 0.85,
            "detectedAt": detected_at,
        })

    score = min(score, 96)
    if has_leanback_launcher and (has_touch_not_req or has_leanback_feature):
        level = "T1"
        summary = "原生适配 Android TV（源码 Manifest 已核验 LEANBACK 入口）"
        confidence = 0.90
    elif has_leanback_launcher or has_banner:
        level = "T2"
        summary = "支持 Android TV 入口，部分特性待实机确认"
        confidence = 0.78
    else:
        level = "T3"
        summary = "未在主 Manifest 发现完整 TV 入口声明，建议侧载实机测试"
        confidence = 0.62

    unknown.append({
        "code": "RUNTIME_UNVERIFIED",
        "content": "尚未完成真机遥控器焦点与播放链路回归测试。",
        "source": source_url,
        "method": "runtime_test",
        "confidence": 1.0,
        "detectedAt": detected_at,
    })

    return {
        "level": level,
        "score": score,
        "confidence": confidence,
        "summary": summary,
        "evidence": evidence,
        "negativeEvidence": negative,
        "unknownEvidence": unknown,
        "blockingReasons": [],
        "verifiedOnDevice": False,
        "hasTvBanner": has_banner,
    }


def main() -> int:
    now = datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    apps: list[dict[str, Any]] = []
    skipped: list[str] = []

    with httpx.Client(headers=HEADERS, timeout=20.0, follow_redirects=True) as client:
        for spec in TARGET_REPOS:
            repo_full = spec["repo"]
            print(f"Fetching {repo_full} ...", flush=True)
            r_repo = client.get(f"https://api.github.com/repos/{repo_full}")
            if r_repo.status_code != 200:
                msg = f"{repo_full}: repo HTTP {r_repo.status_code}"
                print("  SKIP:", msg, flush=True)
                skipped.append(msg)
                continue
            repo = r_repo.json()

            default_branch = repo.get("default_branch") or "main"
            license_obj = repo.get("license") or {}
            spdx = license_obj.get("spdx_id")
            if spdx in ("NOASSERTION", ""):
                spdx = None

            # Releases (newest first): captures publish time and asset download counts together.
            releases: list[dict[str, Any]] = []
            r_rel = client.get(
                f"https://api.github.com/repos/{repo_full}/releases",
                params={"per_page": 30},
            )
            if r_rel.status_code == 200:
                raw_releases = r_rel.json()
                if isinstance(raw_releases, list):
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
                            if asset.get("url"):
                                try:
                                    meta = read_remote_apk_metadata(
                                        str(asset["url"]), client, include_manifest=True
                                    )
                                except Exception:  # noqa: BLE001
                                    meta = None
                                if not meta or not packages_match(spec["packageName"], meta.get("packageName")):
                                    continue
                                if meta.get("minSdk") is not None:
                                    asset["minSdk"] = meta["minSdk"]
                                if meta.get("targetSdk") is not None:
                                    asset["targetSdk"] = meta["targetSdk"]
                                if meta.get("abis"):
                                    asset["abis"] = meta["abis"]
                                if asset.get("url"):
                                    asset_metas[str(asset["url"])] = meta
                            else:
                                continue
                            apk_assets.append(asset)
                        if not rel.get("tag_name") or not apk_assets:
                            continue
                        kept_metas = [
                            asset_metas[str(a["url"])]
                            for a in apk_assets
                            if str(a.get("url")) in asset_metas
                        ]
                        version_name = release_version_name(rel["tag_name"], kept_metas)
                        if not version_name:
                            continue
                        body = (rel.get("body") or "").strip()
                        releases.append({
                            "versionName": version_name,
                            "versionCode": None,
                            "publishedAt": rel.get("published_at"),
                            "changelog": body[:1200] if body else None,
                            "prerelease": bool(rel.get("prerelease")),
                            "releaseUrl": rel.get("html_url"),
                            "assets": apk_assets[:24],
                        })
                        if len(releases) >= 10:
                            break
                    releases.sort(key=lambda item: item.get("publishedAt") or "", reverse=True)

            # Real AndroidManifest.xml via raw.githubusercontent.com (best-effort)
            manifest_text = None
            manifest_url = None
            for mpath in spec.get("manifestPaths") or []:
                url = f"https://raw.githubusercontent.com/{repo_full}/{default_branch}/{mpath}"
                try:
                    r_m = client.get(url, timeout=8.0)
                    if r_m.status_code == 200 and "<manifest" in r_m.text:
                        manifest_text = r_m.text
                        manifest_url = url
                        break
                except httpx.HTTPError:
                    break

            if manifest_text and manifest_url:
                compat = analyze_manifest_text(manifest_text, manifest_url, now)
                has_tv_banner = compat.pop("hasTvBanner")
                for rel_item in releases:
                    for asset in rel_item["assets"]:
                        asset["hasTvBanner"] = has_tv_banner
            else:
                # Honest metadata-only fallback if manifest wasn't found at expected paths
                repo_url = repo.get("html_url") or f"https://github.com/{repo_full}"
                compat = {
                    "level": "T3",
                    "score": 50,
                    "confidence": 0.45,
                    "summary": "来自 GitHub 实时元数据，暂未自动定位到主 AndroidManifest.xml",
                    "evidence": [
                        {
                            "code": "GITHUB_METADATA",
                            "content": f"GitHub 开源仓库：{repo_full}（★ {repo.get('stargazers_count', 0)}）",
                            "source": repo_url,
                            "method": "metadata",
                            "confidence": 0.9,
                            "detectedAt": now,
                        }
                    ],
                    "negativeEvidence": [],
                    "unknownEvidence": [
                        {
                            "code": "MANIFEST_NOT_LOCATED",
                            "content": "未在预设路径找到 AndroidManifest.xml，需进一步分析 APK 或子模块。",
                            "source": repo_url,
                            "method": "metadata",
                            "confidence": 1.0,
                            "detectedAt": now,
                        }
                    ],
                    "blockingReasons": [],
                    "verifiedOnDevice": False,
                }

            desc = (repo.get("description") or "").strip()
            website = (repo.get("homepage") or "").strip() or None
            if website and not (website.startswith("http://") or website.startswith("https://")):
                website = None

            topics = [str(t) for t in (repo.get("topics") or [])][:10]
            app_entry: dict[str, Any] = {
                "id": spec["id"],
                "packageName": spec["packageName"],
                "name": spec["name"],
                "nameEn": spec["nameEn"],
                "summary": desc if desc else f"开源 Android TV 应用（{repo_full}）",
                "description": desc if desc else f"来自 GitHub 的真实开源仓库 {repo_full}。",
                "developer": (repo.get("owner") or {}).get("login"),
                "website": website,
                "repository": repo.get("html_url"),
                "license": spdx,
                "versionName": releases[0].get("versionName") if releases else None,
                "categories": [
                    {
                        "id": spec["category"],
                        "confidence": 0.9,
                        "isPrimary": True,
                        "source": "rule",
                    }
                ],
                "tags": topics,
                "pinyin": spec.get("pinyin", ""),
                "pinyinInitials": spec.get("pinyinInitials", ""),
                "popularity": {
                    "stars": repo.get("stargazers_count"),
                    "forks": repo.get("forks_count"),
                    "watchers": repo.get("subscribers_count") or repo.get("watchers_count"),
                    "openIssues": repo.get("open_issues_count"),
                    "downloads": app_download_total(releases),
                },
                "compatibility": compat,
                "sources": [
                    {
                        "type": "github",
                        "sourceId": repo_full,
                        "url": repo.get("html_url"),
                        "repoFullName": repo_full,
                        "trustLevel": "verified_repo",
                        "lastFetchedAt": now,
                    }
                ],
                "releases": releases,
                "media": {
                    "icon": None,
                    "tile": None,
                    "banner": None,
                    "hero": None,
                    "screenshots": [],
                },
                "featured": bool(spec.get("featured")),
                "reviewStatus": "approved",
                # Publish time of the newest release package; repo push time only as fallback.
                "updatedAt": (releases[0].get("publishedAt") if releases else None) or repo.get("pushed_at"),
            }
            apps.append(app_entry)
            apk_count = len(releases[0]["assets"]) if releases else 0
            ver = releases[0]["versionName"] if releases else "no-release"
            print(
                f"  OK: {spec['name']} | ★{repo.get('stargazers_count')} | {compat['level']}({compat['score']}) | {ver} | {apk_count} APKs | license={spdx}",
                flush=True,
            )

        r_lim = client.get("https://api.github.com/rate_limit")
        if r_lim.status_code == 200:
            core = r_lim.json().get("resources", {}).get("core", {})
            print(f"GitHub REST rate limit remaining: {core.get('remaining')}/{core.get('limit')}", flush=True)

    featured_ids = [a["id"] for a in apps if a["featured"]]
    payload: dict[str, Any] = {
        "schemaVersion": 1,
        "catalogVersion": 3,
        "generatedAt": now,
        "contentHash": "sha256:" + "0" * 64,
        "signature": None,
        "categories": CATEGORIES,
        "featuredCollections": [
            {
                "id": "real-tv-picks",
                "title": "精选开源 TV 应用",
                "subtitle": "来自 GitHub 实时抓取与 Manifest 证据核验",
                "appIds": featured_ids,
            }
        ],
        "apps": apps,
    }

    if normalize_catalog_versions(payload):
        print("[fetch] normalized release/app versions", flush=True)
    apply_home_feed(
        payload,
        int(datetime.now(timezone.utc).timestamp() * 1000),
        metrics=load_recommendation_metrics(),
    )
    payload["contentHash"] = compute_content_hash(payload)

    validator = CatalogValidator()
    validator.validate(payload)

    OUT_CATALOG.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(payload, ensure_ascii=False, indent=2) + "\n"
    OUT_CATALOG.write_text(text, encoding="utf-8")
    ANDROID_BOOTSTRAP.write_text(text, encoding="utf-8")

    print(f"\nSaved {len(apps)} real apps (skipped {len(skipped)}) -> {OUT_CATALOG} & {ANDROID_BOOTSTRAP}")
    print("Schema validation: PASSED")
    if skipped:
        print("Skipped:", "; ".join(skipped))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())