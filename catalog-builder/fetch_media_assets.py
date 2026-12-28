"""Discover and verify remote HTTPS image URLs (icons & screenshots) for catalog.json.

Strictly stores remote URLs only — does NOT save any image binaries locally.
The Android TV client loads them on demand using Coil AsyncImage with caching.
"""

from __future__ import annotations

import hashlib
import json
import re
import sys
from pathlib import Path
from typing import Any
from urllib.parse import urljoin

import httpx

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from generator.validator import CatalogValidator  # noqa: E402

CATALOG_PATH = Path(__file__).resolve().parent / "output" / "catalog.json"
BOOTSTRAP_PATH = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"

HEADERS = {
    "User-Agent": "TVAppStore-MediaUrlDiscovery/1.0",
    "Accept": "*/*",
}

FDROID_PACKAGES = {
    "jellyfin-androidtv": "org.jellyfin.androidtv",
    "nova-video-player": "org.courville.nova",
    "moonlight-android": "com.limelight",
    "just-player": "com.brouken.player",
    "mpv-android": "is.xyz.mpv",
    "amaze-file-manager": "com.amaze.filemanager",
}

CURATED_ICONS: dict[str, list[str]] = {
    "jellyfin-androidtv": [
        "https://f-droid.org/repo/org.jellyfin.androidtv/en-US/icon.png",
        "https://raw.githubusercontent.com/jellyfin/jellyfin-androidtv/master/app/src/main/res/mipmap-xxxhdpi/app_icon.png",
    ],
    "smarttube": [
        "https://raw.githubusercontent.com/yuliskov/SmartTube/master/smarttubetv/src/main/res/mipmap-xxxhdpi/app_icon.png",
    ],
    "nova-video-player": [
        "https://f-droid.org/repo/org.courville.nova/en-US/icon.png",
    ],
    "moonlight-android": [
        "https://f-droid.org/repo/com.limelight/en-US/icon.png",
    ],
    "just-player": [
        "https://f-droid.org/repo/com.brouken.player/en-US/icon.png",
    ],
    "mpv-android": [
        "https://f-droid.org/repo/is.xyz.mpv/en-US/icon.png",
    ],
    "amaze-file-manager": [
        "https://f-droid.org/repo/com.amaze.filemanager/en-US/icon.png",
    ],
}

CURATED_SCREENSHOTS: dict[str, list[str]] = {
    "jellyfin-androidtv": [
        "https://raw.githubusercontent.com/jellyfin/jellyfin-androidtv/master/fastlane/metadata/android/en-US/images/tvScreenshots/1.png",
        "https://raw.githubusercontent.com/jellyfin/jellyfin-androidtv/master/fastlane/metadata/android/en-US/images/tvScreenshots/2.png",
        "https://raw.githubusercontent.com/jellyfin/jellyfin-androidtv/master/fastlane/metadata/android/en-US/images/tvScreenshots/3.png",
    ],
}


def is_reachable_image(client: httpx.Client, url: str) -> bool:
    """Check HTTP status & Content-Type via HEAD (fallback GET range), without saving anything."""
    try:
        r = client.head(url, timeout=8.0)
        if r.status_code == 405 or r.status_code == 403:
            r = client.get(url, headers={**HEADERS, "Range": "bytes=0-1023"}, timeout=8.0)
        if r.status_code not in (200, 206):
            return False
        ctype = (r.headers.get("content-type") or "").lower()
        if ctype.startswith("image/"):
            return True
        # Some CDNs omit content-type on HEAD
        if any(url.lower().split("?")[0].endswith(ext) for ext in (".png", ".jpg", ".jpeg", ".webp")):
            return "text/html" not in ctype
        return False
    except httpx.HTTPError:
        return False


def fetch_fdroid_page_urls(client: httpx.Client, pkg: str) -> tuple[list[str], list[str]]:
    icons: list[str] = []
    shots: list[str] = []
    try:
        r = client.get(f"https://f-droid.org/en/packages/{pkg}/", timeout=10.0)
        if r.status_code != 200:
            return icons, shots
        html = r.text
        for m in re.findall(r'https://f-droid\.org/repo/icons(?:-640|-480|-320)?/[^"\'\s>]+\.(?:png|jpg|webp)', html):
            if m not in icons:
                icons.append(m)
        for m in re.findall(rf'https://f-droid\.org/repo/{re.escape(pkg)}/[^"\'\s>]+\.(?:png|jpg|webp)', html):
            if "icon" in m.lower():
                if m not in icons:
                    icons.append(m)
            else:
                if m not in shots:
                    shots.append(m)
        icons.sort(key=lambda u: 0 if "icons-640" in u else (1 if "icons-480" in u else 2))
    except httpx.HTTPError:
        pass
    return icons, shots


def fetch_github_readme_urls(client: httpx.Client, repo_full: str) -> tuple[list[str], list[str]]:
    icons: list[str] = []
    shots: list[str] = []
    try:
        r = client.get(
            f"https://api.github.com/repos/{repo_full}/readme",
            headers={**HEADERS, "Accept": "application/vnd.github.raw+json"},
            timeout=10.0,
        )
        if r.status_code != 200:
            return icons, shots
        md = r.text
        urls = re.findall(r'!\[[^\]]*\]\(([^)\s]+)\)', md)
        urls += re.findall(r'<img[^>]+src=["\']([^"\']+)["\']', md, flags=re.IGNORECASE)
        base_raw = f"https://raw.githubusercontent.com/{repo_full}/HEAD/"
        for u in urls:
            u = u.strip()
            if not u or u.startswith("data:"):
                continue
            if not u.startswith("http"):
                u = urljoin(base_raw, u)
            low = u.lower()
            if any(skip in low for skip in [
                "shields.io", "badge", "travis", "github/workflow", "crowdin",
                "weblate", "codecov", "buymeacoffee", "ko-fi", "paypal", "patreon",
                "opencollective", "f-droid.org/badge", "get-it-on", "play.google",
                "google-play", "donate", "sponsor", "star-history", "github-readme-stats",
                ".svg", "img.shields", "releases/latest", "actions/workflows",
                "fdroid.gitlab.io", "izzyondroid",
            ]):
                continue
            if any(k in low for k in ["logo", "icon", "app_icon", "ic_launcher"]):
                if u not in icons:
                    icons.append(u)
            elif any(k in low for k in [
                "screenshot", "screen", "preview", "demo", "tv_", "banner",
                "user-images.githubusercontent.com", "github.com/user-attachments/assets",
                ".png", ".jpg", ".jpeg", ".webp",
            ]):
                if u not in shots:
                    shots.append(u)
    except httpx.HTTPError:
        pass
    return icons, shots


def main() -> int:
    payload = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    apps = payload["apps"]
    stats = {"icons": 0, "screenshots": 0}

    with httpx.Client(headers=HEADERS, timeout=12.0, follow_redirects=True) as client:
        for app in apps:
            app_id = app["id"]
            repo_full = app["sources"][0]["repoFullName"] if app.get("sources") else None

            icon_candidates: list[str] = list(CURATED_ICONS.get(app_id, []))
            shot_candidates: list[str] = list(CURATED_SCREENSHOTS.get(app_id, []))

            if app_id in FDROID_PACKAGES:
                fd_icons, fd_shots = fetch_fdroid_page_urls(client, FDROID_PACKAGES[app_id])
                icon_candidates = fd_icons + icon_candidates
                shot_candidates = fd_shots + shot_candidates

            if repo_full:
                gh_icons, gh_shots = fetch_github_readme_urls(client, repo_full)
                for u in gh_icons:
                    if u not in icon_candidates:
                        icon_candidates.append(u)
                for u in gh_shots:
                    if u not in shot_candidates:
                        shot_candidates.append(u)

            icon_url = None
            for u in icon_candidates[:6]:
                if is_reachable_image(client, u):
                    icon_url = u
                    break

            # Fallback to GitHub owner avatar URL (remote HTTPS)
            if not icon_url and app.get("developer"):
                avatar = f"https://github.com/{app['developer']}.png?size=256"
                if is_reachable_image(client, avatar):
                    icon_url = avatar

            shots: list[dict[str, Any]] = []
            for u in shot_candidates[:10]:
                if len(shots) >= 4:
                    break
                if is_reachable_image(client, u):
                    shots.append({
                        "url": u,
                        "source": u,
                        "license": app.get("license"),
                        "width": None,
                        "height": None,
                    })

            if icon_url:
                stats["icons"] += 1
            stats["screenshots"] += len(shots)

            app["media"] = {
                "icon": icon_url,
                "tile": shots[0]["url"] if shots else None,
                "banner": shots[0]["url"] if shots else None,
                "hero": shots[0]["url"] if shots else None,
                "screenshots": shots,
            }
            print(
                f"  [{app_id}] icon={icon_url or 'NONE'} | shots={len(shots)}",
                flush=True,
            )

        r_lim = client.get("https://api.github.com/rate_limit")
        if r_lim.status_code == 200:
            core = r_lim.json().get("resources", {}).get("core", {})
            print(f"GitHub REST rate limit remaining: {core.get('remaining')}/{core.get('limit')}", flush=True)

    payload["catalogVersion"] = int(payload.get("catalogVersion", 3)) + 1
    canonical = json.dumps(payload["apps"], sort_keys=True, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    payload["contentHash"] = "sha256:" + hashlib.sha256(canonical).hexdigest()

    validator = CatalogValidator()
    validator.validate(payload)

    text = json.dumps(payload, ensure_ascii=False, indent=2) + "\n"
    CATALOG_PATH.write_text(text, encoding="utf-8")
    BOOTSTRAP_PATH.write_text(text, encoding="utf-8")
    print(f"\nSaved remote URLs only: {stats['icons']} icons, {stats['screenshots']} screenshots (catalogVersion={payload['catalogVersion']})")
    print("Schema validation: PASSED")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())