"""Discover real app artwork (icon, wide banner, landscape preview screenshots).

Preview images often already live in the GitHub repository but are referenced in
ways the old crawler ignored:

- HTML <img src="..."> tags (and <picture><source srcset>) inside README;
- relative paths such as ./screenshots/tv.png or img/banner.png;
- image files committed under screenshots/, img/, docs/ ... that the README may
  not link at all.

This module resolves all three, verifies every remote image (real dimensions via
an HTTP Range probe), keeps only landscape preview images, and never falls back
to the repository owner's avatar: a missing icon stays None so the client draws
its own monogram placeholder.
"""

from __future__ import annotations

import html
import posixpath
import re
from typing import Any, Callable

import httpx

try:
    from discover_all_sources import parse_image_size
except ImportError:  # pragma: no cover - package import fallback
    from .discover_all_sources import parse_image_size  # type: ignore

AVATAR_URL_RE = re.compile(r"^https?://(?:www\.)?github\.com/[A-Za-z0-9_.-]+\.png(?:\?.*)?$", re.IGNORECASE)
IMAGE_EXT_RE = re.compile(r"\.(?:png|jpe?g|webp|gif)(?:$|[?#])", re.IGNORECASE)
MD_IMG_RE = re.compile(r"!\[[^\]]*\]\(\s*<?([^)\s>]+)>?(?:\s+[\"'][^\"']*[\"'])?\s*\)")
HTML_IMG_RE = re.compile(r"<img\b[^>]*?\bsrc\s*=\s*([\"'])(.*?)\1", re.IGNORECASE | re.DOTALL)
HTML_SOURCE_RE = re.compile(r"<source\b[^>]*?\bsrcset\s*=\s*([\"'])(.*?)\1", re.IGNORECASE | re.DOTALL)
GITHUB_BLOB_RE = re.compile(r"^https?://github\.com/([^/]+/[^/]+)/(?:blob|raw)/([^/]+)/(.+)$", re.IGNORECASE)

# Files that decorate a README but never show the app: badges, stats, socials, QR codes, videos.
NON_PREVIEW_TOKENS = (
    "shields.io", "badgen.net", "badge.fury.io", "badges.", "/badge", "badge-", "-badge", "workflow",
    "travis", "circleci", "codecov", "coveralls", "appveyor", "snyk.io", "deps.rs", "bestpractices",
    "openssf", "scorecard", "license", "star-history", "starchart", "github-readme-stats",
    "github-profile", "visitor", "profile-counter", "komarev", "count.jetc", "hits.seeyoufarm",
    "opencollective", "ko-fi", "buymeacoffee", "patreon", "afdian", "liberapay", "paypal",
    "youtube", "youtu.be", "ytimg", "bilibili", "twitter", "x.com", "telegram", "t.me", "discord",
    "matrix.to", "weibo", "qrcode", "qr_code", "qr-code", "erweima", "微信群", "公众号", "donate",
    "sponsor", "wechat", "play.google.com", "f-droid.org/badge", "fdroid.org/badge", "apps.apple.com",
    "altstore", "aptoide", "amazon.com", "img.shields", "flat.svg", ".svg", "wakatime", "gitee.com",
    "gitter", "codefactor", "codacy", "sonarcloud", "deepsource", "houndci", "scrutinizer",
)
BANNER_NAME_RE = re.compile(r"(banner|feature[_-]?graphic|feature|cover|hero|header|backdrop|promo|poster)", re.IGNORECASE)
SHOT_NAME_RE = re.compile(r"(screenshot|screen[_-]?shot|screen|preview|showcase|shot|demo|slide)", re.IGNORECASE)
ICON_NAME_RE = re.compile(r"(?:^|/)([^/]*?)(ic_launcher|app_icon|appicon|icon|logo|launcher)([^/]*)\.(?:png|webp|jpe?g)$", re.IGNORECASE)
ICON_SKIP_RE = re.compile(r"(foreground|background|monochrome|adaptive|notification|splash|badge|small|vector|play_store|feature|banner|round)", re.IGNORECASE)

# Repository tree paths that never contain app preview images.
TREE_EXCLUDE_RE = re.compile(
    r"(^|/)(\.git|\.github|\.idea|node_modules|build|dist|gradle|res|resources|drawable|mipmap|raw|values|"
    r"vendor|third_party|samples?|examples?|tests?|__tests__|fastlane|target|out|\.gradle)(/|$)",
    re.IGNORECASE,
)
ICON_TREE_EXCLUDE_RE = re.compile(
    r"(^|/)(\.git|\.idea|node_modules|dist|gradle|vendor|third_party|samples?|examples?|tests?|__tests__|target|out)(/|$)",
    re.IGNORECASE,
)
TREE_IMAGE_SKIP_TOKENS = (
    "icon", "logo", "avatar", "favicon", "badge", "qrcode", "qr_code", "qr-code", "erweima", "marker",
    "ic_launcher", "splash", "placeholder", "og-image", "og_image", "social-preview", "wechat", "alipay",
    "wallpaper", "background",
)
# Device hints in a path: TV-flavoured previews are preferred, phone/tablet/desktop ones come last.
TV_DEVICE_RE = re.compile(r"(^|[/_.-])(tv|leanback|television|bigscreen)([/_.-]|$)", re.IGNORECASE)
NON_TV_DEVICE_RE = re.compile(
    r"(^|[/_.-])(phone|phones|mobile|tablet|pad|pc|desktop|windows|macos|osx|linux|web|wear|watch)([/_.-]|$)",
    re.IGNORECASE,
)


def device_rank(url: str) -> int:
    """0 = TV-looking preview, 1 = no device hint, 2 = phone/tablet/desktop-only preview."""
    low = url.lower()
    if TV_DEVICE_RE.search(low):
        return 0
    if NON_TV_DEVICE_RE.search(low):
        return 2
    return 1
TREE_MEDIA_DIR_RE = re.compile(r"(^|/)(screenshots?|screens|previews?|showcase|demos?|pics?|images?|img|media|docs?)(/|$)")

FASTLANE_SHOTS = [
    f"fastlane/metadata/android/en-US/images/{kind}/{i}.png"
    for kind in ("tvScreenshots", "phoneScreenshots")
    for i in range(1, 5)
]
# Standard fastlane files (tvBanner.png / featureGraphic.png) and the variant where
# those names are directories holding numbered images.
FASTLANE_BANNERS = [
    "fastlane/metadata/android/en-US/images/tvBanner.png",
    "fastlane/metadata/android/en-US/images/featureGraphic.png",
    *[
        f"fastlane/metadata/android/en-US/images/{kind}/{i}.png"
        for kind in ("tvBanner", "featureGraphic")
        for i in range(1, 3)
    ],
]


def is_avatar_url(url: str | None) -> bool:
    """True for GitHub's default owner avatar (https://github.com/<owner>.png)."""
    return bool(url) and bool(AVATAR_URL_RE.match(url.strip()))


def resolve_repo_url(url: str, repo: str, branch: str) -> str | None:
    """Turn a README image reference (absolute, relative or GitHub blob link) into a raw URL."""
    raw = html.unescape((url or "").strip())
    if not raw or raw.startswith(("data:", "javascript:", "#", "mailto:")):
        return None
    if raw.startswith("//"):
        raw = "https:" + raw
    elif raw.startswith("http://"):
        raw = "https://" + raw[len("http://"):]
    if raw.startswith("https://"):
        match = GITHUB_BLOB_RE.match(raw)
        if match:
            path = match.group(3).split("?")[0].split("#")[0]
            return f"https://raw.githubusercontent.com/{match.group(1)}/{match.group(2)}/{path}"
        return raw
    if raw.startswith("/"):
        rel = raw.lstrip("/")
        parts = rel.split("/")
        if len(parts) >= 4 and parts[2] in ("raw", "blob"):
            return resolve_repo_url("https://github.com/" + rel, repo, branch)
        return None
    rel = raw.split("#")[0].split("?")[0].strip()
    if not rel:
        return None
    rel = posixpath.normpath(rel.lstrip("/"))
    if rel in (".", "..") or rel.startswith("../"):
        return None
    return f"https://raw.githubusercontent.com/{repo}/{branch}/{rel}"


def is_preview_candidate(url: str) -> bool:
    """Image extension and not a badge / stats / social / video decoration."""
    low = url.lower()
    if not IMAGE_EXT_RE.search(low.split("?")[0]):
        return False
    return not any(token in low for token in NON_PREVIEW_TOKENS)


def readme_image_urls(readme: str | None, repo: str, branch: str) -> list[str]:
    """All image URLs referenced by a README (Markdown and HTML), in document order."""
    text = readme or ""
    found: list[tuple[int, str]] = []
    for match in MD_IMG_RE.finditer(text):
        found.append((match.start(), match.group(1)))
    for match in HTML_IMG_RE.finditer(text):
        found.append((match.start(), match.group(2)))
    for match in HTML_SOURCE_RE.finditer(text):
        srcset = match.group(2).split(",")[0].strip().split(" ")[0]
        found.append((match.start(), srcset))
    found.sort(key=lambda item: item[0])
    urls: list[str] = []
    for _pos, raw in found:
        resolved = resolve_repo_url(raw, repo, branch)
        if resolved and resolved not in urls:
            urls.append(resolved)
    return urls


def tree_image_candidates(tree_paths: list[str] | None, repo: str, branch: str) -> tuple[list[str], list[str], list[str]]:
    """(banner_urls, screenshot_urls, icon_urls) guessed from the repository tree, ranked."""
    banners: list[str] = []
    shots: list[str] = []
    icons: list[str] = []
    if not tree_paths:
        return banners, shots, icons

    shot_ranked: list[tuple[tuple[int, int, int, str], str]] = []
    icon_ranked: list[tuple[tuple[int, int, int, int, int, int, str], str]] = []
    for path in tree_paths:
        low = path.lower()
        if not IMAGE_EXT_RE.search(low.split("?")[0]):
            continue
        name = posixpath.basename(low)
        if ICON_NAME_RE.search(low):
            # Icon paths like smartyoutubetv/... legitimately contain words that
            # only disqualify README previews (youtube, bilibili, ...).  Apply
            # those tokens to the file name only, while still allowing a repo's
            # root build/icon.png and .github/assets/icon.png convention.
            if any(token in name for token in NON_PREVIEW_TOKENS):
                continue
            if ICON_TREE_EXCLUDE_RE.search(low):
                continue
            if low.startswith("build/") and low.count("/") > 1:
                continue
            if not ICON_SKIP_RE.search(name):
                # Prefer the real Android launcher artifact over release variants
                # (beta/kids), web copies, and deep fixture directories.
                variant_penalty = 1 if re.search(r"/(?:beta|kids|debug|dev|night|release|demo|sample)/", low) else 0
                in_res = 0 if re.search(r"/res/(?:mipmap|drawable)[^/]*/", low) else 1
                in_web = 1 if re.search(r"/(?:web|public|docs?|site|pages?|assets)/", low) else 0
                rank = (
                    variant_penalty,
                    in_res,
                    in_web,
                    0 if "xxxhdpi" in low else 1 if "xxhdpi" in low else 2 if "xhdpi" in low else 3 if "hdpi" in low else 4,
                    0 if "ic_launcher" in name else 1,
                    path.count("/"),
                    low,
                )
                icon_ranked.append((rank, f"https://raw.githubusercontent.com/{repo}/{branch}/{path}"))
            continue
        if any(token in low for token in NON_PREVIEW_TOKENS):
            continue
        if TREE_EXCLUDE_RE.search(low):
            continue
        if any(token in name for token in TREE_IMAGE_SKIP_TOKENS):
            continue
        url = f"https://raw.githubusercontent.com/{repo}/{branch}/{path}"
        if BANNER_NAME_RE.search(name):
            banners.append(url)
            continue
        in_media_dir = bool(TREE_MEDIA_DIR_RE.search(low))
        if not (in_media_dir or SHOT_NAME_RE.search(name)):
            continue
        rank = (
            0 if any(k in low for k in ("screenshot", "screen_shot", "screen-shot", "preview", "showcase")) else 1,
            0 if path.count("/") <= 2 else 1,
            path.count("/"),
            low,
        )
        shot_ranked.append((rank, url))

    banners.sort(key=lambda u: (0 if "banner" in u.lower() else 1, u.count("/"), u))
    shot_ranked.sort(key=lambda item: item[0])
    icon_ranked.sort(key=lambda item: item[0])
    shots = [url for _rank, url in shot_ranked]
    icons = [url for _rank, url in icon_ranked]
    return banners, shots, icons


def fetch_tree_paths(api_client: httpx.Client | None, repo: str, branch: str) -> list[str]:
    if api_client is None:
        return []
    try:
        resp = api_client.get(
            f"https://api.github.com/repos/{repo}/git/trees/{branch}",
            params={"recursive": 1},
            timeout=20.0,
        )
        if resp.status_code != 200:
            return []
        tree = resp.json().get("tree") or []
    except (httpx.HTTPError, ValueError):
        return []
    return [str(item.get("path") or "") for item in tree if item.get("type") == "blob"]


def check_image(client: httpx.Client, url: str) -> tuple[int, int] | None:
    """Fetch the first bytes of a remote image and read its real (width, height)."""
    try:
        resp = client.get(
            url,
            headers={"Range": "bytes=0-131071", "User-Agent": "TVAppStore-CatalogBuilder/1.0"},
            timeout=5.0,
        )
        if resp.status_code not in (200, 206):
            return None
        data = resp.content
        if resp.status_code == 200 and len(data) > 262144:
            data = data[:262144]
        return parse_image_size(data)
    except httpx.HTTPError:
        return None


class ImageProbe:
    """Caches image dimension checks so a URL is fetched at most once per run."""

    def __init__(self, client: httpx.Client, check: Callable[[httpx.Client, str], tuple[int, int] | None] = check_image) -> None:
        self.client = client
        self.check = check
        self.cache: dict[str, tuple[int, int] | None] = {}

    def size(self, url: str) -> tuple[int, int] | None:
        if url not in self.cache:
            self.cache[url] = self.check(self.client, url)
        return self.cache[url]


def _is_landscape(size: tuple[int, int] | None) -> bool:
    if not size:
        return False
    w, h = size
    return w >= 480 and h >= 240 and (w / h) >= 1.05


def _is_icon_shape(size: tuple[int, int] | None) -> bool:
    if not size:
        return False
    w, h = size
    if w < 96 or h < 96:
        return False
    ratio = w / h
    return 0.8 <= ratio <= 1.25


def find_media(
    client: httpx.Client,
    repo: str,
    branch: str,
    readme: str | None,
    package_name_lower: str,
    fdroid_icons: dict[str, dict[str, Any]],
    *,
    api_client: httpx.Client | None = None,
    tree_paths: list[str] | None = None,
    probe: ImageProbe | None = None,
    icon_paths: list[str] | None = None,
    max_shots: int = 6,
) -> dict[str, Any]:
    """Build the media block from real, verified remote images only.

    - icon: F-Droid icon, then known launcher icon paths, then icon-like files in
      the repo tree; never the owner's GitHub avatar.
    - screenshots: landscape (>= 480x240, aspect >= 1.05) preview images from
      fastlane, README (Markdown + HTML + relative paths) and the repo tree.
    - banner/tile/hero: the widest banner-like image, else the first screenshot,
      else None (the client then draws its own artwork placeholder).
    """
    probe = probe or ImageProbe(client)
    if tree_paths is None:
        tree_paths = fetch_tree_paths(api_client, repo, branch)
    tree_banners, tree_shots, tree_icons = tree_image_candidates(tree_paths, repo, branch)
    readme_urls = readme_image_urls(readme, repo, branch)

    def raw(path: str) -> str:
        return f"https://raw.githubusercontent.com/{repo}/{branch}/{path}"

    tree_set = set(tree_paths or [])

    def listed(path: str) -> bool:
        # When the tree is known, only probe fixed paths that actually exist (saves blind 404 round-trips).
        return not tree_set or path in tree_set

    # ---- icon ---------------------------------------------------------
    icon_url: str | None = None
    fd_icon = (fdroid_icons.get(package_name_lower) or {}).get("icon")
    if fd_icon and not is_avatar_url(fd_icon):
        icon_url = fd_icon
    if not icon_url:
        for path in (icon_paths if icon_paths is not None else ("fastlane/metadata/android/en-US/images/icon.png",)):
            url = raw(path)
            if _is_icon_shape(probe.size(url)):
                icon_url = url
                break
    if not icon_url:
        for url in tree_icons[:20]:
            if _is_icon_shape(probe.size(url)):
                icon_url = url
                break

    # ---- banner -------------------------------------------------------
    banner_candidates: list[str] = [raw(p) for p in FASTLANE_BANNERS if listed(p)]
    banner_candidates += [u for u in readme_urls if is_preview_candidate(u) and BANNER_NAME_RE.search(posixpath.basename(u.split("?")[0]))][:4]
    banner_candidates += tree_banners[:4]
    banner_url: str | None = None
    for url in banner_candidates:
        if is_avatar_url(url):
            continue
        size = probe.size(url)
        if _is_landscape(size) and size[0] / size[1] >= 1.25:
            banner_url = url
            break

    # ---- screenshots --------------------------------------------------
    tv_fastlane = [f"fastlane/metadata/android/en-US/images/tvScreenshots/{i}.png" for i in range(1, 5)]
    phone_fastlane = [f"fastlane/metadata/android/en-US/images/phoneScreenshots/{i}.png" for i in range(1, 5)]
    shot_candidates: list[str] = [raw(p) for p in tv_fastlane if listed(p)]
    flexible: list[str] = [
        u for u in readme_urls
        if is_preview_candidate(u) and not BANNER_NAME_RE.search(posixpath.basename(u.split("?")[0]))
    ][:18]
    flexible += tree_shots[:18]
    # Stable sort: TV-looking previews first, then unlabelled, then phone/tablet/desktop ones.
    shot_candidates += sorted(flexible, key=device_rank)
    shot_candidates += [raw(p) for p in phone_fastlane if listed(p)]

    shots: list[dict[str, Any]] = []
    seen: set[str] = set()
    for url in shot_candidates:
        if len(shots) >= max_shots:
            break
        if url in seen or url == banner_url or is_avatar_url(url):
            continue
        seen.add(url)
        size = probe.size(url)
        if not _is_landscape(size):
            continue
        shots.append({"url": url, "source": url, "license": None, "width": size[0], "height": size[1]})

    if not banner_url and shots:
        banner_url = shots[0]["url"]

    return {
        "icon": icon_url,
        "tile": banner_url,
        "banner": banner_url,
        "hero": banner_url,
        "screenshots": shots,
    }
