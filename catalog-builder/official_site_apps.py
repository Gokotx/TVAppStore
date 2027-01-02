"""Build catalog entries from official product websites.

Some Android TV apps are not listed in official TV app stores but the vendor
publishes the Android TV APK directly on its official website. This module
fetches those pages, extracts the real APK links, reads each APK's binary
manifest over HTTP Range requests and only accepts packages whose manifest
declares the expected package name plus Android TV (LEANBACK) evidence.

No technical metadata is invented: version, minSdk/targetSdk, ABIs, permissions
and TV flags come from the APK manifest; file sizes come from HTTP; checksums
stay null unless the official source publishes them. Curated editorial copy,
download page URL rules and media URLs live in config/official_sites.yaml.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import copy
import html as html_lib
import json
import os
import re
import sys
import tempfile
import threading
import time
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from pathlib import Path
from types import SimpleNamespace
from typing import Any, Callable
from urllib.parse import unquote, urljoin, urlparse

import httpx
import yaml
from bs4 import BeautifulSoup

BUILDER_DIR = Path(__file__).resolve().parent
if str(BUILDER_DIR) not in sys.path:
    sys.path.insert(0, str(BUILDER_DIR))

from apk_remote import read_remote_apk_metadata  # noqa: E402
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from home_feed import apply_home_feed  # noqa: E402
from recommendation_metrics import load_recommendation_metrics  # noqa: E402
from media import check_image  # noqa: E402
from pinyin_utils import derive_pinyin_fields  # noqa: E402
from version_utils import normalize_catalog_versions, normalize_manifest_version  # noqa: E402

ROOT = BUILDER_DIR.parent
DEFAULT_CONFIG = BUILDER_DIR / "config" / "official_sites.yaml"
DEFAULT_COMPANIES_CONFIG = BUILDER_DIR / "config" / "official_companies.yaml"
DEFAULT_CATALOG = BUILDER_DIR / "output" / "catalog.json"
DEFAULT_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"
DEFAULT_STATE = BUILDER_DIR / "output" / "official_site_state.json"
DEFAULT_REPORT_JSON = BUILDER_DIR / "output" / "official_report.json"
DEFAULT_REPORT_MD = BUILDER_DIR / "output" / "official_report.md"
CATEGORIES_CONFIG = BUILDER_DIR / "config" / "categories.yaml"

USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) TVAppStore-CatalogBuilder/1.0"
ATTR_URL_RE = re.compile(r"""(?:href|src|data-[a-z0-9_-]+)\s*=\s*(?:"([^"]+)"|'([^']+)')""", re.IGNORECASE)
RAW_URL_RE = re.compile(r"""https?://[^\s"'<>\\)]+""", re.IGNORECASE)
APK_HINT_RE = re.compile(r"\.apk(?:$|[?#])", re.IGNORECASE)


class OfficialSiteError(RuntimeError):
    """Raised when an official page or APK cannot be verified safely."""


def now_iso() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def _as_list(value: Any) -> list[str]:
    if value is None:
        return []
    if isinstance(value, str):
        return [value]
    return [str(v) for v in value if v is not None]


def _header(headers: Any, name: str) -> str | None:
    if not headers:
        return None
    try:
        value = headers.get(name)
        if value:
            return str(value)
    except AttributeError:
        pass
    target = name.lower()
    try:
        for key, value in headers.items():
            if str(key).lower() == target and value:
                return str(value)
    except AttributeError:
        return None
    return None


def normalize_url(base_url: str, raw: str) -> str | None:
    value = html_lib.unescape((raw or "").strip()).replace("\\/", "/")
    if not value or value.startswith(("data:", "javascript:", "mailto:", "#")):
        return None
    if value.startswith("//"):
        value = "https:" + value
    try:
        absolute = urljoin(base_url, value)
        parsed = urlparse(absolute)
    except ValueError:
        return None
    if parsed.scheme not in ("http", "https") or not parsed.netloc:
        return None
    return absolute


def normalize_media_url(raw: str | None) -> str | None:
    if not raw:
        return None
    value = str(raw).strip()
    if not value:
        return None
    if value.startswith("//"):
        value = "https:" + value
    return value


def domain_matches(host: str, domain: str) -> bool:
    host = (host or "").strip().lower().rstrip(".")
    domain = (domain or "").strip().lower().lstrip(".").rstrip(".")
    if not host or not domain:
        return False
    return host == domain or host.endswith("." + domain)


def url_matches_domains(url: str, domains: list[str] | None) -> bool:
    """True when url's host is one of domains (or a subdomain). Empty list allows all."""
    if not domains:
        return True
    host = (urlparse(url).hostname or "").lower()
    return any(domain_matches(host, str(domain)) for domain in domains if domain)


def filter_apk_urls(
    urls: list[str],
    page_url: str,
    include_patterns: list[str] | None = None,
    exclude_patterns: list[str] | None = None,
    allowed_domains: list[str] | None = None,
    extra_url_patterns: list[str] | None = None,
) -> list[str]:
    includes = [re.compile(p, re.IGNORECASE) for p in (include_patterns or []) if p]
    excludes = [re.compile(p, re.IGNORECASE) for p in (exclude_patterns or []) if p]
    extras = [re.compile(p, re.IGNORECASE) for p in (extra_url_patterns or []) if p]
    filtered: list[str] = []
    seen: set[str] = set()
    for raw in urls or []:
        cleaned = str(raw or "").strip().strip("),;")
        absolute = normalize_url(page_url, cleaned)
        if not absolute:
            continue
        is_apk_hint = bool(APK_HINT_RE.search(absolute))
        if not is_apk_hint and not any(p.search(absolute) for p in extras):
            continue
        if allowed_domains and not url_matches_domains(absolute, allowed_domains):
            continue
        if includes and not any(p.search(absolute) for p in includes):
            continue
        if any(p.search(absolute) for p in excludes):
            continue
        if absolute in seen:
            continue
        seen.add(absolute)
        filtered.append(absolute)
    return filtered


def extract_url_candidates(text: str, base_url: str) -> list[str]:
    """Collect absolute URLs from attributes and raw text (HTML or JS bundles)."""
    cleaned = (text or "").replace("\\/", "/")
    found: list[str] = []
    seen: set[str] = set()
    raw_values: list[str] = []
    for match in ATTR_URL_RE.finditer(cleaned):
        raw_values.append(match.group(1) or match.group(2) or "")
    for match in RAW_URL_RE.finditer(cleaned):
        raw_values.append(match.group(0))
    for raw in raw_values:
        absolute = normalize_url(base_url, raw)
        if absolute and absolute not in seen:
            seen.add(absolute)
            found.append(absolute)
    return found


def extract_download_urls(
    text: str,
    base_url: str,
    download_patterns: list[str] | None,
    allowed_domains: list[str] | None = None,
) -> list[str]:
    """Extract official download endpoints that do not end in .apk.

    Only URLs explicitly matched by a per-company allow-pattern are returned;
    they are still verified by reading the real APK manifest before use.
    """
    patterns = [re.compile(p, re.IGNORECASE) for p in (download_patterns or []) if p]
    if not patterns:
        return []
    result: list[str] = []
    for absolute in extract_url_candidates(text, base_url):
        if allowed_domains and not url_matches_domains(absolute, allowed_domains):
            continue
        if any(p.search(absolute) for p in patterns):
            result.append(absolute)
    return result


def extract_apk_urls(
    page_html: str,
    page_url: str,
    include_patterns: list[str] | None = None,
    exclude_patterns: list[str] | None = None,
    allowed_domains: list[str] | None = None,
    extra_url_patterns: list[str] | None = None,
) -> list[str]:
    """Extract real APK links from page HTML, resolving relative/protocol URLs."""
    candidates = extract_url_candidates(page_html, page_url)
    return filter_apk_urls(
        candidates, page_url, include_patterns, exclude_patterns, allowed_domains, extra_url_patterns
    )


SCRIPT_SRC_RE = re.compile(r"""<script\b[^>]*?\bsrc\s*=\s*(?:"([^"]+)"|'([^']+)')""", re.IGNORECASE)


def extract_script_urls(page_html: str, page_url: str) -> list[str]:
    """Return absolute same-page script bundle URLs in document order."""
    text = (page_html or "").replace("\\/", "/")
    found: list[str] = []
    seen: set[str] = set()
    for match in SCRIPT_SRC_RE.finditer(text):
        url = normalize_url(page_url, match.group(1) or match.group(2) or "")
        if url and url not in seen:
            seen.add(url)
            found.append(url)
    return found


class StateStore:
    """Small JSON state cache for conditional page fetches and verified APK metadata."""

    def __init__(self, path: Path | str | None = None, data: dict[str, Any] | None = None) -> None:
        self.path = Path(path) if path else None
        self._lock = threading.Lock()
        base = data if isinstance(data, dict) else {}
        self.data: dict[str, Any] = {
            "version": 1,
            "updatedAt": base.get("updatedAt"),
            "pages": dict(base.get("pages") or {}),
            "apks": dict(base.get("apks") or {}),
        }
        self._dirty = False

    @classmethod
    def load(cls, path: Path | str | None) -> "StateStore | None":
        if path is None:
            return None
        p = Path(path)
        data: dict[str, Any] | None = None
        if p.exists():
            try:
                loaded = json.loads(p.read_text(encoding="utf-8"))
                if isinstance(loaded, dict):
                    data = loaded
            except (OSError, ValueError):
                data = None
        return cls(p, data)

    @property
    def dirty(self) -> bool:
        return self._dirty

    def page(self, url: str) -> dict[str, Any] | None:
        with self._lock:
            value = self.data["pages"].get(url)
            return copy.deepcopy(value) if isinstance(value, dict) else None

    def set_page(self, url: str, record: dict[str, Any]) -> None:
        with self._lock:
            if self.data["pages"].get(url) != record:
                self.data["pages"][url] = record
                self._dirty = True

    def apk(self, url: str) -> dict[str, Any] | None:
        with self._lock:
            value = self.data["apks"].get(url)
            return copy.deepcopy(value) if isinstance(value, dict) else None

    def set_apk(self, url: str, record: dict[str, Any]) -> None:
        with self._lock:
            if self.data["apks"].get(url) != record:
                self.data["apks"][url] = record
                self._dirty = True

    def save(self, *, force: bool = False) -> None:
        if not self.path:
            return
        with self._lock:
            if not self._dirty and not force:
                return
            self.data["updatedAt"] = now_iso()
            text = json.dumps(self.data, ensure_ascii=False, indent=2) + "\n"
            self._dirty = False
        write_atomic(self.path, text)


def _soup(page_html: str) -> BeautifulSoup:
    try:
        return BeautifulSoup(page_html or "", "lxml")
    except Exception:
        return BeautifulSoup(page_html or "", "html.parser")


def extract_page_metadata(page_html: str, page_url: str) -> dict[str, Any]:
    """Extract conservative page metadata (title, OG/meta copy, icons, images)."""
    soup = _soup(page_html)

    def clean(value: Any) -> str:
        return re.sub(r"\s+", " ", str(value or "")).strip()

    def meta_content(*keys: str) -> str | None:
        for key in keys:
            name, _, expected = key.partition("=")
            if _ == "=":
                tag = soup.find("meta", attrs={name: expected})
            else:
                tag = soup.find("meta", attrs={"property": key}) or soup.find("meta", attrs={"name": key})
            if tag and tag.get("content"):
                value = clean(tag.get("content"))
                if value:
                    return value
        return None

    def abs_url(raw: str | None) -> str | None:
        if not raw:
            return None
        normalized = normalize_url(page_url, raw)
        return normalized

    title_tag = soup.find("title")
    title = clean(title_tag.get_text(" ", strip=True) if title_tag else "")
    og_title = meta_content("og:title", "twitter:title")
    description = meta_content("name=description", "og:description", "twitter:description")
    og_description = meta_content("og:description", "twitter:description")
    site_name = meta_content("og:site_name", "application-name", "name=apple-mobile-web-app-title")
    h1_tag = soup.find("h1")
    h1 = clean(h1_tag.get_text(" ", strip=True) if h1_tag else "")

    icons: list[str] = []
    for link in soup.find_all("link", href=True):
        rel = " ".join(link.get("rel") or []).lower() if isinstance(link.get("rel"), list) else str(link.get("rel") or "").lower()
        if "icon" in rel:
            icon = abs_url(link.get("href"))
            if icon and icon not in icons:
                icons.append(icon)

    images: list[str] = []
    og_image = abs_url(meta_content("og:image", "twitter:image"))
    if og_image:
        images.append(og_image)
    for img in soup.find_all("img", src=True):
        src = abs_url(img.get("src"))
        if src and src not in images:
            images.append(src)
        if len(images) >= 40:
            break

    paragraphs: list[str] = []
    seen_paragraphs: set[str] = set()
    for p in soup.find_all("p"):
        text = clean(p.get_text(" ", strip=True))
        if len(text) < 12 or text in seen_paragraphs:
            continue
        seen_paragraphs.add(text)
        paragraphs.append(text)
        if len(paragraphs) >= 12:
            break

    return {
        "title": title,
        "ogTitle": og_title,
        "description": description,
        "ogDescription": og_description,
        "siteName": site_name,
        "h1": h1,
        "ogImage": og_image,
        "icons": icons,
        "images": images,
        "paragraphs": paragraphs,
    }


def extract_page_links(page_html: str, page_url: str) -> list[str]:
    soup = _soup(page_html)
    links: list[str] = []
    seen: set[str] = set()
    for anchor in soup.find_all("a", href=True):
        normalized = normalize_url(page_url, str(anchor.get("href") or ""))
        if not normalized or normalized in seen:
            continue
        if len(normalized) > 1000:
            continue
        seen.add(normalized)
        links.append(normalized)
        if len(links) >= 400:
            break
    return links


def _version_sort_key(text: str) -> tuple[int, ...]:
    parts = [int(n) for n in re.findall(r"\d+", text or "")]
    return tuple(parts) if parts else (0,)


def select_version_group(urls: list[str], group_pattern: str | None) -> list[str]:
    """Keep only the newest version group matched by group_pattern (if configured)."""
    if not urls or not group_pattern:
        return list(urls)
    pattern = re.compile(group_pattern, re.IGNORECASE)
    groups: dict[str, list[str]] = {}
    for url in urls:
        match = pattern.search(url)
        key = (match.group(1) if match and match.lastindex else (match.group(0) if match else "")) or ""
        groups.setdefault(key, []).append(url)
    matched_keys = [key for key in groups if key]
    if not matched_keys:
        return list(urls)
    newest = max(matched_keys, key=_version_sort_key)
    return groups[newest]


def parse_http_date(value: str | None) -> str | None:
    if not value:
        return None
    try:
        parsed = parsedate_to_datetime(value)
    except (TypeError, ValueError, IndexError):
        return None
    if parsed is None:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


MAX_PAGE_BYTES = 4 * 1024 * 1024
HTML_CONTENT_TYPES = ("html", "xhtml", "xml", "text/plain")


def _fetch_html_page(
    client: Any,
    url: str,
    *,
    headers: dict[str, str] | None = None,
    timeout: float = 30.0,
) -> Any:
    """GET a page without downloading huge binary bodies.

    Official download links often redirect to installers/APKs with no file
    extension in the URL. Using a streamed request lets us check the response
    Content-Type and size before reading the body, so a redirect to a 100 MB
    installer cannot block the crawler. Test doubles without .stream fall back
    to client.get().
    """
    stream_method = getattr(client, "stream", None)
    if stream_method is None:
        return client.get(url, headers=headers or None, timeout=timeout)
    with stream_method("GET", url, headers=headers or None, timeout=timeout) as resp:
        status = int(getattr(resp, "status_code", 0) or 0)
        if status >= 400:
            return SimpleNamespace(status_code=status, headers=resp.headers, url=resp.url, text="")
        content_type = str(resp.headers.get("content-type") or "").lower()
        if content_type and not any(token in content_type for token in HTML_CONTENT_TYPES):
            raise OfficialSiteError(f"page is not HTML ({content_type}): {url}")
        length_header = str(resp.headers.get("content-length") or "")
        if length_header.isdigit() and int(length_header) > MAX_PAGE_BYTES:
            raise OfficialSiteError(f"page too large ({length_header} bytes): {url}")
        chunks: list[bytes] = []
        total = 0
        for chunk in resp.iter_bytes():
            total += len(chunk)
            if total > MAX_PAGE_BYTES:
                raise OfficialSiteError(f"page too large (>{MAX_PAGE_BYTES} bytes): {url}")
            chunks.append(chunk)
        raw = b"".join(chunks)
        encoding = getattr(resp, "encoding", None) or "utf-8"
        try:
            text = raw.decode(encoding, errors="replace")
        except LookupError:
            text = raw.decode("utf-8", errors="replace")
        return SimpleNamespace(status_code=status, headers=resp.headers, url=resp.url, text=text)


def fetch_page_record(
    client: httpx.Client,
    url: str,
    *,
    state: StateStore | None = None,
    retries: int = 3,
) -> dict[str, Any]:
    """Fetch an official page with ETag/Last-Modified cache support.

    Returns extracted metadata/links so a 304 response can reuse the cached
    record without downloading or parsing the HTML again.
    """
    cached = state.page(url) if state else None
    headers: dict[str, str] = {}
    if cached:
        if cached.get("etag"):
            headers["If-None-Match"] = str(cached["etag"])
        if cached.get("lastModified"):
            headers["If-Modified-Since"] = str(cached["lastModified"])
    last_error: Exception | None = None
    for attempt in range(max(1, retries)):
        try:
            resp = _fetch_html_page(client, url, headers=headers or None, timeout=30.0)
            if resp.status_code == 304 and cached:
                result = dict(cached)
                result["cached"] = True
                return result
            if resp.status_code >= 400:
                raise OfficialSiteError(f"page HTTP {resp.status_code}: {url}")
            final_url = str(getattr(resp, "url", "") or url)
            body = resp.text or ""
            metadata = extract_page_metadata(body, final_url)
            apk_urls = extract_apk_urls(body, final_url)
            record: dict[str, Any] = {
                "etag": _header(resp.headers, "etag"),
                "lastModified": _header(resp.headers, "last-modified"),
                "httpLastModified": parse_http_date(_header(resp.headers, "last-modified")),
                "finalUrl": final_url,
                "metadata": metadata,
                "apkUrls": apk_urls,
                "resourceUrls": extract_url_candidates(body, final_url)[:300],
                "scriptUrls": extract_script_urls(body, final_url),
                "pageUrls": extract_page_links(body, final_url),
                "fetchedAt": now_iso(),
            }
            if state:
                state.set_page(url, record)
            result = dict(record)
            result["cached"] = False
            return result
        except (httpx.HTTPError, OfficialSiteError) as exc:
            last_error = exc
            if "not HTML" in str(exc) or "page too large" in str(exc):
                break
            if attempt + 1 < retries:
                time.sleep(1.0 + attempt)
    raise OfficialSiteError(f"page fetch failed: {url} ({last_error})")


def fetch_page(client: httpx.Client, url: str, *, retries: int = 3) -> tuple[str, str | None]:
    """Fetch an official page with retries; returns (html, Last-Modified ISO)."""
    last_error: Exception | None = None
    for attempt in range(max(1, retries)):
        try:
            resp = _fetch_html_page(client, url, timeout=30.0)
            if resp.status_code >= 400:
                raise OfficialSiteError(f"page HTTP {resp.status_code}: {url}")
            return resp.text, parse_http_date(_header(resp.headers, "last-modified"))
        except (httpx.HTTPError, OfficialSiteError) as exc:
            last_error = exc
            if "not HTML" in str(exc) or "page too large" in str(exc):
                break
            if attempt + 1 < retries:
                time.sleep(1.0 + attempt)
    raise OfficialSiteError(f"page fetch failed: {url} ({last_error})")


def _apk_last_modified(client: httpx.Client, url: str) -> str | None:
    try:
        resp = client.head(url, timeout=20.0)
        value = parse_http_date(_header(resp.headers, "last-modified"))
        if value:
            return value
    except httpx.HTTPError:
        pass
    try:
        resp = client.get(url, headers={"Range": "bytes=0-0"}, timeout=20.0)
        return parse_http_date(_header(resp.headers, "last-modified"))
    except httpx.HTTPError:
        return None


def _read_apk_metadata(
    client: httpx.Client,
    url: str,
    *,
    attempts: int = 3,
    allowed_domains: list[str] | None = None,
) -> dict[str, Any] | None:
    for attempt in range(max(1, attempts)):
        if allowed_domains:
            meta = read_remote_apk_metadata(
                url, client, include_manifest=True, allowed_domains=allowed_domains
            )
        else:
            meta = read_remote_apk_metadata(url, client, include_manifest=True)
        if meta:
            return meta
        if attempt + 1 < attempts:
            time.sleep(0.8)
    return None


def _probe_image_size(client: httpx.Client, url: str, *, attempts: int = 3) -> tuple[int, int] | None:
    for attempt in range(max(1, attempts)):
        dims = check_image(client, url)
        if dims:
            return dims
        if attempt + 1 < attempts:
            time.sleep(0.8)
    return None


def _apk_head_signature(
    client: httpx.Client,
    url: str,
    allowed_domains: list[str] | None = None,
) -> dict[str, str | None] | None:
    def host_ok(resp: Any) -> bool:
        if not allowed_domains:
            return True
        final_host = (urlparse(str(getattr(resp, "url", "") or url)).hostname or "").lower()
        return any(domain_matches(final_host, str(domain)) for domain in allowed_domains if domain)

    try:
        resp = client.head(url, timeout=20.0)
        if getattr(resp, "status_code", 200) < 400 and host_ok(resp):
            sig = {
                "etag": _header(resp.headers, "etag"),
                "lastModified": _header(resp.headers, "last-modified"),
                "contentLength": _header(resp.headers, "content-length"),
            }
            if any(sig.values()):
                return sig
        if not host_ok(resp):
            return None
    except (httpx.HTTPError, AttributeError):
        pass
    try:
        resp = client.get(url, headers={"Range": "bytes=0-0"}, timeout=20.0)
        if not host_ok(resp):
            return None
        sig = {
            "etag": _header(resp.headers, "etag"),
            "lastModified": _header(resp.headers, "last-modified"),
            "contentLength": _header(resp.headers, "content-range") or _header(resp.headers, "content-length"),
        }
        return sig if any(sig.values()) else None
    except (httpx.HTTPError, AttributeError):
        return None


def _same_apk_signature(left: dict[str, Any], right: dict[str, Any]) -> bool:
    keys = ("etag", "lastModified", "contentLength")
    if not any(left.get(k) for k in keys):
        return False
    return all((left.get(k) or None) == (right.get(k) or None) for k in keys)


def read_apk_metadata_cached(
    client: httpx.Client,
    url: str,
    state: StateStore | None = None,
    *,
    attempts: int = 3,
    allowed_domains: list[str] | None = None,
) -> dict[str, Any] | None:
    """Read real APK manifest metadata, reusing state only when HTTP validators match."""
    if state is None:
        return _read_apk_metadata(client, url, attempts=attempts, allowed_domains=allowed_domains)
    signature = _apk_head_signature(client, url, allowed_domains)
    cached = state.apk(url)
    if cached and signature and isinstance(cached.get("signature"), dict):
        if _same_apk_signature(signature, cached["signature"]) and isinstance(cached.get("meta"), dict):
            return cached["meta"]
    meta = _read_apk_metadata(client, url, attempts=attempts, allowed_domains=allowed_domains)
    if meta:
        state.set_apk(url, {
            "signature": signature,
            "meta": meta,
            "verifiedAt": now_iso(),
            "lastModified": parse_http_date((signature or {}).get("lastModified")),
        })
    return meta


def tv_manifest_evidence(meta: dict[str, Any]) -> dict[str, bool]:
    categories = [str(c) for c in (meta.get("categories") or [])]
    features_raw = meta.get("features") or []
    features: list[tuple[str, bool]] = []
    for item in features_raw:
        if isinstance(item, (list, tuple)) and len(item) >= 2:
            features.append((str(item[0]), bool(item[1])))
        elif isinstance(item, str):
            features.append((item, True))
    names = {name for name, _required in features}
    return {
        "hasLeanbackLauncher": any(c.endswith("LEANBACK_LAUNCHER") for c in categories),
        "hasLeanbackFeature": "android.software.leanback" in names,
        "hasTelevisionFeature": "android.hardware.type.television" in names,
        "touchscreenNotRequired": any(
            name == "android.hardware.touchscreen" and required is False for name, required in features
        ),
        "hasBanner": bool(meta.get("hasBanner")),
    }


def build_compatibility(tv: dict[str, bool], source_url: str, detected_at: str) -> dict[str, Any]:
    evidence: list[dict[str, Any]] = []
    score = 45

    def add(code: str, content: str, confidence: float) -> None:
        evidence.append({
            "code": code,
            "content": content,
            "source": source_url,
            "method": "apk_analysis",
            "confidence": confidence,
            "detectedAt": detected_at,
        })

    if tv.get("hasLeanbackLauncher"):
        score += 30
        add("LEANBACK_LAUNCHER", "APK Manifest 声明了 LEANBACK_LAUNCHER 入口，支持在 Android TV 桌面显示。", 0.95)
    if tv.get("hasLeanbackFeature"):
        score += 10
        add("FEATURE_LEANBACK", "APK Manifest 声明了 android.software.leanback 特性。", 0.92)
    if tv.get("hasTelevisionFeature"):
        add("FEATURE_TELEVISION", "APK Manifest 声明了 android.hardware.type.television 特性。", 0.88)
    if tv.get("touchscreenNotRequired"):
        score += 10
        add("TOUCHSCREEN_NOT_REQUIRED", "APK Manifest 声明 android.hardware.touchscreen required=false，不依赖触屏操作。", 0.92)
    if tv.get("hasBanner"):
        score += 5
        add("HAS_TV_BANNER", "APK Manifest 配置了 android:banner 电视横幅图标。", 0.88)

    score = min(score, 96)
    if tv.get("hasLeanbackLauncher") and (
        tv.get("touchscreenNotRequired") or tv.get("hasLeanbackFeature") or tv.get("hasTelevisionFeature")
    ):
        level = "T1"
        summary = "原生适配 Android TV（APK Manifest 已核验 LEANBACK 入口）"
        confidence = 0.90
    elif tv.get("hasLeanbackLauncher") or tv.get("hasBanner") or tv.get("hasTelevisionFeature"):
        level = "T2"
        summary = "支持 Android TV 入口，部分特性待实机确认"
        confidence = 0.78
    else:
        level = "T3"
        summary = "未在 APK Manifest 发现完整 TV 入口声明，建议侧载实机测试"
        confidence = 0.62

    return {
        "level": level,
        "score": score,
        "confidence": confidence,
        "summary": summary,
        "evidence": evidence,
        "negativeEvidence": [],
        "unknownEvidence": [{
            "code": "RUNTIME_UNVERIFIED",
            "content": "尚未完成真机遥控器焦点与播放链路回归测试。",
            "source": source_url,
            "method": "runtime_test",
            "confidence": 1.0,
            "detectedAt": detected_at,
        }],
        "blockingReasons": [],
        "verifiedOnDevice": False,
    }


def _merge_tv_evidence(variants: list[dict[str, Any]]) -> dict[str, bool]:
    merged = {
        "hasLeanbackLauncher": True,
        "hasLeanbackFeature": False,
        "hasTelevisionFeature": False,
        "touchscreenNotRequired": False,
        "hasBanner": False,
    }
    for variant in variants:
        tv = variant["tv"]
        merged["hasLeanbackLauncher"] = merged["hasLeanbackLauncher"] and tv["hasLeanbackLauncher"]
        for key in ("hasLeanbackFeature", "hasTelevisionFeature", "touchscreenNotRequired", "hasBanner"):
            merged[key] = merged[key] or tv[key]
    return merged


def _merge_permissions(variants: list[dict[str, Any]]) -> list[str]:
    merged: list[str] = []
    seen: set[str] = set()
    for variant in variants:
        for perm in variant["meta"].get("permissions") or []:
            name = str(perm)
            if name and name not in seen:
                seen.add(name)
                merged.append(name)
    return merged


def probe_variants(
    client: httpx.Client,
    apk_urls: list[str],
    expected_package: str,
    detected_at: str,
    state: StateStore | None = None,
    allowed_domains: list[str] | None = None,
) -> tuple[dict[str, Any], list[str], dict[str, bool], str | None]:
    """Probe real APKs, verify package + TV evidence, and build one release."""
    variants: list[dict[str, Any]] = []
    rejected: list[str] = []
    for url in apk_urls:
        meta = read_apk_metadata_cached(client, url, state, allowed_domains=allowed_domains)
        if not meta:
            rejected.append(f"{url}: APK manifest unreadable")
            continue
        actual_pkg = str(meta.get("packageName") or "").strip()
        if actual_pkg.lower() != expected_package.lower():
            rejected.append(f"{url}: package {actual_pkg or '?'} != {expected_package}")
            continue
        tv = tv_manifest_evidence(meta)
        if not (tv["hasLeanbackLauncher"] or tv["hasTelevisionFeature"]):
            rejected.append(f"{url}: missing LEANBACK_LAUNCHER/android.hardware.type.television")
            continue
        if not (tv["hasLeanbackFeature"] or tv["touchscreenNotRequired"] or tv["hasTelevisionFeature"] or tv["hasBanner"]):
            rejected.append(f"{url}: missing TV feature/touchscreen/banner evidence")
            continue
        version_name = normalize_manifest_version(meta.get("versionName"))
        if not version_name:
            rejected.append(f"{url}: manifest versionName missing or invalid")
            continue
        raw_code = meta.get("versionCode")
        version_code = int(raw_code) if isinstance(raw_code, int) and not isinstance(raw_code, bool) else None
        variants.append({
            "url": url,
            "meta": meta,
            "tv": tv,
            "versionName": version_name,
            "versionCode": version_code,
        })

    if not variants:
        detail = "; ".join(rejected[:6]) or "no APK links"
        raise OfficialSiteError(f"no valid Android TV APK verified ({detail})")

    # Group by versionName only: split APKs for different ABIs can carry different
    # versionCodes while still being the same release version.
    grouped: dict[str, list[dict[str, Any]]] = {}
    for variant in variants:
        grouped.setdefault(variant["versionName"], []).append(variant)
    version_name = max(grouped, key=_version_sort_key)
    chosen = grouped[version_name]
    codes = {variant["versionCode"] for variant in chosen if variant["versionCode"] is not None}
    version_code = next(iter(codes)) if len(codes) == 1 else None

    assets: list[dict[str, Any]] = []
    for variant in chosen:
        meta = variant["meta"]
        url = variant["url"]
        file_name = unquote(Path(urlparse(url).path).name) or "app.apk"
        abis = [str(a) for a in (meta.get("abis") or [])]
        assets.append({
            "url": url,
            "fileName": file_name,
            "sizeBytes": meta.get("sizeBytes") if isinstance(meta.get("sizeBytes"), int) else None,
            "downloadCount": None,
            "abis": abis,
            "minSdk": meta.get("minSdk") if isinstance(meta.get("minSdk"), int) else None,
            "targetSdk": meta.get("targetSdk") if isinstance(meta.get("targetSdk"), int) else None,
            "sha256": None,
            "localSha256": None,
            "signingCertSha256": None,
            "isSplitApk": False,
            "hasTvBanner": bool(meta.get("hasBanner")),
            "sourceType": "official_website",
        })

    apk_last_modified = _apk_last_modified(client, chosen[0]["url"])
    release: dict[str, Any] = {
        "versionName": version_name,
        "versionCode": version_code,
        "publishedAt": apk_last_modified,
        "changelog": None,
        "prerelease": False,
        "releaseUrl": None,
        "assets": assets,
    }
    return release, _merge_permissions(chosen), _merge_tv_evidence(chosen), apk_last_modified


def build_media(
    media_cfg: dict[str, Any] | None,
    client: httpx.Client,
    size_cache: dict[str, tuple[int, int] | None] | None = None,
    allowed_domains: list[str] | None = None,
) -> dict[str, Any]:
    """Verify curated official media URLs; drop anything that fails dimension/domain checks."""
    cfg = media_cfg or {}
    cache = size_cache if size_cache is not None else {}

    def size(url: str | None) -> tuple[int, int] | None:
        if not url:
            return None
        if allowed_domains and not url_matches_domains(url, allowed_domains):
            return None
        if url not in cache:
            cache[url] = _probe_image_size(client, url)
        return cache[url]

    def is_icon(value: tuple[int, int] | None) -> bool:
        if not value:
            return False
        w, h = value
        return w >= 96 and h >= 96 and 0.8 <= (w / h) <= 1.25

    def is_landscape(value: tuple[int, int] | None, min_ratio: float = 1.05) -> bool:
        if not value:
            return False
        w, h = value
        return w >= 480 and h >= 240 and (w / h) >= min_ratio

    icon_url = normalize_media_url(cfg.get("icon"))
    icon = icon_url if is_icon(size(icon_url)) else None

    shots: list[dict[str, Any]] = []
    seen: set[str] = set()
    for raw in _as_list(cfg.get("screenshots")):
        url = normalize_media_url(raw)
        if not url or url in seen:
            continue
        seen.add(url)
        dims = size(url)
        if not is_landscape(dims):
            continue
        shots.append({
            "url": url,
            "source": url,
            "license": cfg.get("license"),
            "width": dims[0],
            "height": dims[1],
        })

    banner_url = normalize_media_url(cfg.get("banner"))
    banner = banner_url if is_landscape(size(banner_url), 1.25) else None
    if not banner and shots:
        banner = shots[0]["url"]
    hero_url = normalize_media_url(cfg.get("hero"))
    hero = hero_url if is_landscape(size(hero_url), 1.25) else banner
    return {
        "icon": icon,
        "tile": banner,
        "banner": banner,
        "hero": hero,
        "screenshots": shots,
    }


def build_app_entry(
    site: dict[str, Any],
    client: httpx.Client,
    detected_at: str,
    known_categories: set[str] | None = None,
    size_cache: dict[str, tuple[int, int] | None] | None = None,
    state: StateStore | None = None,
) -> dict[str, Any]:
    site_id = str(site.get("id") or "").strip()
    package_name = str(site.get("packageName") or "").strip()
    page_url = str(site.get("pageUrl") or "").strip()
    if not site_id or not package_name or not page_url:
        raise OfficialSiteError("site config requires id, packageName and pageUrl")
    categories = _as_list(site.get("categories"))
    if not categories:
        raise OfficialSiteError("site config requires at least one category")
    if known_categories is not None:
        unknown = [c for c in categories if c not in known_categories]
        if unknown:
            raise OfficialSiteError(f"unknown categories: {', '.join(unknown)}")

    allowed_domains = _as_list(site.get("allowedAssetDomains"))
    if not allowed_domains:
        host = (urlparse(page_url).hostname or "").lower()
        allowed_domains = [host] if host else []

    page_last_modified: str | None = None
    apk_urls: list[str] = []
    page_error: str | None = None
    try:
        page_record = fetch_page_record(client, page_url, state=state)
        page_last_modified = page_record.get("httpLastModified")
        apk_urls = filter_apk_urls(
            list(page_record.get("apkUrls") or []),
            str(page_record.get("finalUrl") or page_url),
            _as_list(site.get("apkInclude")),
            _as_list(site.get("apkExclude")),
            allowed_domains,
            _as_list(site.get("downloadUrlPatterns")),
        )
    except OfficialSiteError as exc:
        page_error = str(exc)
    if not apk_urls:
        fallback = filter_apk_urls(
            _as_list(site.get("fallbackApkUrls")),
            page_url,
            None,
            _as_list(site.get("apkExclude")),
            allowed_domains,
            _as_list(site.get("downloadUrlPatterns")),
        )
        if fallback:
            apk_urls = fallback
        else:
            raise OfficialSiteError(page_error or "no APK links found on official page")

    apk_urls = select_version_group(apk_urls, site.get("versionGroup"))
    release, permissions, tv, apk_last_modified = probe_variants(
        client, apk_urls, package_name, detected_at, state=state, allowed_domains=allowed_domains
    )
    release["releaseUrl"] = page_url
    source_url = release["assets"][0]["url"]
    compatibility = build_compatibility(tv, source_url, detected_at)

    host = urlparse(page_url).netloc.lower()
    source = {
        "type": "official_website",
        "sourceId": host,
        "url": page_url,
        "repoFullName": None,
        "trustLevel": "official",
        "lastFetchedAt": detected_at,
    }
    media = build_media(site.get("media"), client, size_cache, allowed_domains)

    primary_name = str(site.get("name") or "").strip()
    if not primary_name:
        raise OfficialSiteError("site config requires name")
    pinyin, pinyin_initials = derive_pinyin_fields(primary_name)

    category_assignments = [
        {
            "id": category_id,
            "confidence": 0.9 if index == 0 else 0.8,
            "isPrimary": index == 0,
            "source": "rule" if site.get("autoDiscovered") else "manual",
        }
        for index, category_id in enumerate(categories)
    ]

    return {
        "id": site_id,
        "packageName": package_name,
        "name": primary_name,
        "nameEn": site.get("nameEn"),
        "summary": str(site.get("summary") or ""),
        "summaryEn": site.get("summaryEn"),
        "description": str(site.get("description") or ""),
        "descriptionEn": site.get("descriptionEn"),
        "developer": site.get("developer"),
        "website": site.get("website") or page_url,
        "repository": site.get("repository"),
        "license": site.get("license"),
        "versionName": release.get("versionName"),
        "categories": category_assignments,
        "tags": _as_list(site.get("tags")),
        "permissions": permissions,
        "pinyin": str(site.get("pinyin") or pinyin),
        "pinyinInitials": str(site.get("pinyinInitials") or pinyin_initials),
        "popularity": {
            "stars": None,
            "forks": None,
            "watchers": None,
            "openIssues": None,
            "downloads": None,
        },
        "compatibility": compatibility,
        "sources": [source],
        "releases": [release],
        "media": media,
        "featured": bool(site.get("featured")),
        "reviewStatus": "approved",
        "updatedAt": apk_last_modified or page_last_modified,
    }


def _known_categories(catalog: dict[str, Any]) -> set[str]:
    ids = {str(c.get("id")) for c in (catalog.get("categories") or []) if isinstance(c, dict) and c.get("id")}
    if ids:
        return ids
    try:
        data = yaml.safe_load(CATEGORIES_CONFIG.read_text(encoding="utf-8")) or []
        return {str(c.get("id")) for c in data if isinstance(c, dict) and c.get("id")}
    except (OSError, yaml.YAMLError):
        return set()


def _same_official_source(existing_sources: list[dict[str, Any]], page_url: str) -> bool:
    target_url = page_url.rstrip("/").lower()
    target_host = urlparse(page_url).netloc.lower()
    for source in existing_sources or []:
        if not isinstance(source, dict) or source.get("type") != "official_website":
            continue
        url = str(source.get("url") or "").rstrip("/").lower()
        source_id = str(source.get("sourceId") or "").lower()
        if url == target_url or (source_id and source_id == target_host):
            return True
    return False


def entry_content_signature(entry: dict[str, Any]) -> str:
    """Hash an entry while ignoring fetch/verification timestamps."""
    data = copy.deepcopy(entry)
    for source in data.get("sources") or []:
        if isinstance(source, dict):
            source.pop("lastFetchedAt", None)
    compat = data.get("compatibility")
    if isinstance(compat, dict):
        for key in ("evidence", "negativeEvidence", "unknownEvidence"):
            for item in compat.get(key) or []:
                if isinstance(item, dict):
                    item.pop("detectedAt", None)
    return json.dumps(data, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def merge_official_entries(catalog: dict[str, Any], entries: list[dict[str, Any]]) -> dict[str, list[str]]:
    """Merge entries: replace our own changed official entries, never override other sources."""
    apps = catalog.setdefault("apps", [])
    added: list[str] = []
    replaced: list[str] = []
    unchanged: list[str] = []
    skipped: list[str] = []
    for entry in entries:
        pkg = str(entry.get("packageName") or "").lower()
        page_url = next(
            (str(s.get("url")) for s in entry.get("sources") or [] if s.get("type") == "official_website" and s.get("url")),
            str(entry.get("website") or ""),
        )
        existing_index = next(
            (i for i, app in enumerate(apps) if str(app.get("packageName") or "").lower() == pkg),
            None,
        )
        if existing_index is not None:
            existing = apps[existing_index]
            if _same_official_source(existing.get("sources") or [], page_url):
                if entry_content_signature(existing) == entry_content_signature(entry):
                    unchanged.append(entry["id"])
                else:
                    apps[existing_index] = entry
                    replaced.append(entry["id"])
            else:
                skipped.append(f"{entry['id']} (package already in catalog from another source)")
            continue
        if any(app.get("id") == entry.get("id") for app in apps):
            skipped.append(f"{entry['id']} (app id already used by another package)")
            continue
        apps.append(entry)
        added.append(entry["id"])
    return {"added": added, "replaced": replaced, "unchanged": unchanged, "skipped": skipped}


def _report_item(entry: dict[str, Any], status: str, message: str | None = None) -> dict[str, Any]:
    release = (entry.get("releases") or [{}])[0]
    return {
        "id": entry.get("id"),
        "packageName": entry.get("packageName"),
        "name": entry.get("name"),
        "status": status,
        "versionName": release.get("versionName"),
        "assets": len(release.get("assets") or []),
        "compatibility": (entry.get("compatibility") or {}).get("level"),
        "sourceUrl": next(
            (s.get("url") for s in entry.get("sources") or [] if s.get("type") == "official_website"),
            entry.get("website"),
        ),
        "message": message,
    }


def build_official_report_markdown(payload: dict[str, Any]) -> str:
    summary = payload.get("summary") or {}
    lines = [
        "# Official website apps report",
        "",
        f"- Generated: {payload.get('generatedAt')}",
        f"- Attempted: {summary.get('attempted', 0)}",
        f"- Added: {summary.get('added', 0)}",
        f"- Replaced: {summary.get('replaced', 0)}",
        f"- Unchanged: {summary.get('unchanged', 0)}",
        f"- Skipped: {summary.get('skipped', 0)}",
        f"- Errors: {summary.get('errors', 0)}",
    ]
    discovery = payload.get("discovery")
    if isinstance(discovery, dict):
        lines.append(
            "- Discovery: "
            f"companies={discovery.get('companiesScanned', 0)}, pages={discovery.get('pagesFetched', 0)}, "
            f"apkLinks={discovery.get('apkLinks', 0)}, ready={discovery.get('ready', 0)}, "
            f"needsReview={discovery.get('needsReview', 0)}, rejected={discovery.get('rejected', 0)}"
        )
    items = payload.get("items") or []
    if items:
        lines += ["", "## Items", "", "| App | Package | Status | Version | APKs | Compatibility | Message |", "| --- | --- | --- | --- | --- | --- | --- |"]
        for item in items:
            message = str(item.get("message") or "").replace("|", "\\|").replace("\n", " ")
            lines.append(
                f"| {item.get('id')} | {item.get('packageName')} | {item.get('status')} | "
                f"{item.get('versionName') or ''} | {item.get('assets', 0)} | "
                f"{item.get('compatibility') or ''} | {message} |"
            )
    errors = payload.get("errors") or []
    if errors:
        lines += ["", "## Errors", ""] + [f"- {err}" for err in errors]
    candidates = payload.get("candidates")
    if isinstance(candidates, list) and candidates:
        lines += ["", "## Discovered candidates", "", "| App | Company | Package | Status | Version | APKs | Page | Reasons |", "| --- | --- | --- | --- | --- | --- | --- | --- |"]
        for cand in candidates:
            reasons = ", ".join(str(r) for r in (cand.get("reasons") or []))
            lines.append(
                f"| {cand.get('id')} | {cand.get('companyName') or cand.get('companyId')} | "
                f"{cand.get('packageName')} | {cand.get('status')} | {cand.get('versionName') or ''} | "
                f"{cand.get('assetCount', 0)} | {cand.get('pageUrl') or ''} | {reasons} |"
            )
    rejections = payload.get("rejections") or []
    if rejections:
        lines += ["", "## Rejected links / pages", ""]
        for rej in rejections[:100]:
            lines.append(f"- {rej}")
    return "\n".join(lines) + "\n"


def write_official_report(
    payload: dict[str, Any],
    report_json: Path | str | None,
    report_md: Path | str | None,
) -> None:
    if report_json:
        write_atomic(Path(report_json), json.dumps(payload, ensure_ascii=False, indent=2) + "\n")
    if report_md:
        write_atomic(Path(report_md), build_official_report_markdown(payload))


def update_catalog_with_official_sites(
    catalog: dict[str, Any],
    client: httpx.Client,
    *,
    config_path: Path | str = DEFAULT_CONFIG,
    only_ids: set[str] | None = None,
    log: Callable[[str], None] = print,
    companies_config: Path | str = DEFAULT_COMPANIES_CONFIG,
    discover: bool = False,
    candidates_path: Path | str | None = None,
    state_path: Path | str | None = DEFAULT_STATE,
    report_json: Path | str | None = None,
    report_md: Path | str | None = None,
    max_workers: int = 4,
    save_state: bool = True,
) -> dict[str, Any]:
    """Fetch and merge curated + (optionally) auto-discovered official-site apps."""
    data = yaml.safe_load(Path(config_path).read_text(encoding="utf-8")) or {}
    curated_sites = [s for s in (data.get("sites") or []) if isinstance(s, dict)]
    known = _known_categories(catalog)
    detected_at = now_iso()
    state = StateStore.load(state_path) if state_path else None
    discovery_summary: dict[str, Any] | None = None
    auto_sites: list[dict[str, Any]] = []
    discovery_rejections: list[str] = []
    discovery_candidates: list[dict[str, Any]] = []

    if not only_ids:
        candidates_file = Path(candidates_path) if candidates_path else None
        if candidates_file and candidates_file.exists():
            from official_discovery import load_candidate_sites  # lazy import avoids cycle
            auto_sites = load_candidate_sites(candidates_file)
            discovery_summary = {"source": "candidates", "ready": len(auto_sites)}
        elif discover or candidates_file:
            from official_discovery import discover_companies  # lazy import avoids cycle
            result = discover_companies(
                client,
                companies_config=companies_config,
                state=state,
                log=log,
                workers=max_workers,
            )
            if candidates_file:
                write_atomic(
                    candidates_file,
                    json.dumps(result, ensure_ascii=False, indent=2) + "\n",
                )
            discovery_summary = dict(result.get("summary") or {})
            discovery_rejections = [str(r) for r in (result.get("rejections") or [])]
            discovery_candidates = list(result.get("candidates") or [])
            auto_sites = [
                c["siteConfig"]
                for c in discovery_candidates
                if c.get("status") == "ready" and isinstance(c.get("siteConfig"), dict)
            ]
            log(
                f"[discover] candidates={discovery_summary.get('candidates', 0)} "
                f"ready={discovery_summary.get('ready', 0)} "
                f"needsReview={discovery_summary.get('needsReview', 0)} "
                f"rejected={discovery_summary.get('rejected', 0)}"
            )

    if only_ids:
        curated_filtered = [s for s in curated_sites if str(s.get("id")) in only_ids]
        auto_sites = [s for s in auto_sites if str(s.get("id")) in only_ids]
        curated_sites = curated_filtered

    curated_pkgs = {str(s.get("packageName") or "").lower() for s in curated_sites if s.get("packageName")}
    curated_ids = {str(s.get("id") or "") for s in curated_sites if s.get("id")}
    combined: list[dict[str, Any]] = list(curated_sites)
    for site in auto_sites:
        pkg = str(site.get("packageName") or "").lower()
        sid = str(site.get("id") or "")
        if pkg and pkg in curated_pkgs:
            continue
        if sid and sid in curated_ids:
            continue
        combined.append(site)

    size_cache: dict[str, tuple[int, int] | None] = {}
    lock = threading.Lock()

    def attempt(site: dict[str, Any]) -> tuple[str, dict[str, Any] | None, str | None]:
        site_id = str(site.get("id") or "?")
        try:
            entry = build_app_entry(site, client, detected_at, known, size_cache, state=state)
            return site_id, entry, None
        except OfficialSiteError as exc:
            return site_id, None, str(exc)
        except Exception as exc:  # keep other official sites going
            return site_id, None, f"{type(exc).__name__}: {exc}"

    results: list[tuple[str, dict[str, Any] | None, str | None]]
    workers = max(1, int(max_workers or 1))
    if workers > 1 and len(combined) > 1:
        with concurrent.futures.ThreadPoolExecutor(max_workers=min(workers, len(combined))) as pool:
            results = list(pool.map(attempt, combined))
    else:
        results = [attempt(site) for site in combined]

    entries: list[dict[str, Any]] = []
    errors: list[str] = []
    error_items: list[dict[str, Any]] = []
    for site, (site_id, entry, error) in zip(combined, results):
        if entry is not None:
            entries.append(entry)
            release = entry["releases"][0]
            log(
                f"[official] OK {entry['id']} | {entry['packageName']} | v{release['versionName']} | "
                f"{len(release['assets'])} APK | {len(entry['permissions'])} permissions | "
                f"{entry['compatibility']['level']}"
            )
        else:
            message = f"{site_id}: {error}"
            errors.append(message)
            error_items.append({
                "id": site_id,
                "packageName": site.get("packageName"),
                "name": site.get("name"),
                "status": "error",
                "message": error,
                "sourceUrl": site.get("pageUrl"),
            })
            log(f"[official] {'SKIP' if error and 'package ' in error else 'ERROR'} {message}")

    merged = merge_official_entries(catalog, entries)
    for item in merged["skipped"]:
        log(f"[official] KEEP existing {item}")
    log(
        f"[official] added={len(merged['added'])} replaced={len(merged['replaced'])} "
        f"unchanged={len(merged['unchanged'])} skipped={len(merged['skipped'])} errors={len(errors)}"
    )

    status_by_id: dict[str, str] = {}
    for key, status in (("added", "added"), ("replaced", "replaced"), ("unchanged", "unchanged")):
        for entry_id in merged[key]:
            status_by_id[entry_id] = status
    items: list[dict[str, Any]] = []
    for entry in entries:
        entry_id = entry["id"]
        status = status_by_id.get(entry_id, "skipped")
        message = next((s for s in merged["skipped"] if s.startswith(entry_id + " ")), None)
        if message:
            message = message[len(entry_id):].strip()
        items.append(_report_item(entry, status, message))
    items.extend(error_items)

    stats: dict[str, Any] = {
        "attempted": len(combined),
        "added": merged["added"],
        "replaced": merged["replaced"],
        "unchanged": merged["unchanged"],
        "skipped": merged["skipped"],
        "errors": errors,
        "items": items,
        "discovery": discovery_summary,
    }
    if state and save_state:
        state.save()
    if report_json or report_md:
        payload = {
            "kind": "official_build",
            "generatedAt": now_iso(),
            "summary": {
                "attempted": len(combined),
                "added": len(merged["added"]),
                "replaced": len(merged["replaced"]),
                "unchanged": len(merged["unchanged"]),
                "skipped": len(merged["skipped"]),
                "errors": len(errors),
            },
            "discovery": discovery_summary,
            "items": items,
            "errors": errors,
            "candidates": discovery_candidates,
            "rejections": discovery_rejections,
        }
        write_official_report(payload, report_json, report_md)
    return stats


def write_atomic(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix=".catalog-", suffix=".tmp", dir=str(path.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as fh:
            fh.write(text)
        os.replace(tmp_name, path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Add or update apps from official product websites")
    parser.add_argument("--config", type=Path, default=DEFAULT_CONFIG)
    parser.add_argument("--companies-config", type=Path, default=DEFAULT_COMPANIES_CONFIG)
    parser.add_argument("--catalog", type=Path, default=DEFAULT_CATALOG)
    parser.add_argument("--bootstrap", type=Path, default=DEFAULT_BOOTSTRAP)
    parser.add_argument("--only-id", default="", help="comma-separated app ids")
    parser.add_argument("--discover", action="store_true", help="Also discover ready apps from whitelisted companies")
    parser.add_argument("--candidates", type=Path, default=None, help="Use discovered candidates JSON instead of crawling")
    parser.add_argument("--state", type=Path, default=DEFAULT_STATE, help="State cache JSON path")
    parser.add_argument("--report-json", type=Path, default=None)
    parser.add_argument("--report-md", type=Path, default=None)
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--dry-run", action="store_true", help="Verify and print without writing catalog/state")
    args = parser.parse_args(argv)

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    only_ids = {part.strip() for part in args.only_id.split(",") if part.strip()}
    report_json = args.report_json or (None if args.dry_run else DEFAULT_REPORT_JSON)
    report_md = args.report_md or (None if args.dry_run else DEFAULT_REPORT_MD)
    headers = {"User-Agent": USER_AGENT, "Accept": "text/html,application/xhtml+xml,*/*;q=0.8"}
    with httpx.Client(headers=headers, follow_redirects=True, timeout=30.0) as client:
        stats = update_catalog_with_official_sites(
            catalog,
            client,
            config_path=args.config,
            only_ids=only_ids or None,
            companies_config=args.companies_config,
            discover=args.discover,
            candidates_path=args.candidates,
            state_path=args.state,
            report_json=report_json,
            report_md=report_md,
            max_workers=args.workers,
            save_state=not args.dry_run,
        )

    changed = bool(stats["added"] or stats["replaced"])
    if args.dry_run:
        print("[official] dry-run: catalog not written", flush=True)
        return 0 if (changed or not stats["errors"]) else 1

    if changed:
        now = datetime.now(timezone.utc)
        catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
        catalog["generatedAt"] = now.strftime("%Y-%m-%dT%H:%M:%SZ")
        normalize_catalog_versions(catalog)
        apply_home_feed(
            catalog,
            int(now.timestamp() * 1000),
            metrics=load_recommendation_metrics(),
        )
        catalog["contentHash"] = compute_content_hash(catalog)
        try:
            CatalogValidator().validate(catalog)
        except ValueError as exc:
            print(f"[schema] FAILED:\n{exc}", file=sys.stderr)
            return 1
        text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
        write_atomic(args.catalog, text)
        write_atomic(args.bootstrap, text)
        print(
            f"[done] catalogVersion={catalog['catalogVersion']} apps={len(catalog.get('apps') or [])} "
            f"added={len(stats['added'])} replaced={len(stats['replaced'])}",
            flush=True,
        )
    else:
        print("[done] no catalog changes", flush=True)
    return 0 if (changed or not stats["errors"]) else 1


if __name__ == "__main__":
    raise SystemExit(main())
