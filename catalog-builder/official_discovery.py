"""Bounded discovery of Android TV APKs on whitelisted mainstream company websites.

Only official domains listed in config/official_companies.yaml are crawled, at a
small configurable depth. The discovery step never writes the catalog: it emits
candidates plus an evidence report, and only candidates that pass the strict APK
Manifest checks and metadata gates are marked ready for official_site_apps.py.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import copy
import hashlib
import json
import re
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable
from urllib.parse import urlparse

import httpx
import yaml

BUILDER_DIR = Path(__file__).resolve().parent
if str(BUILDER_DIR) not in sys.path:
    sys.path.insert(0, str(BUILDER_DIR))

import official_site_apps as osa  # noqa: E402
from official_site_apps import (  # noqa: E402
    OfficialSiteError,
    StateStore,
    _as_list,
    _version_sort_key,
    filter_apk_urls,
    now_iso,
    read_apk_metadata_cached,
    select_version_group,
    tv_manifest_evidence,
    url_matches_domains,
    write_atomic,
    write_official_report,
)

ROOT = BUILDER_DIR.parent
DEFAULT_COMPANIES_CONFIG = BUILDER_DIR / "config" / "official_companies.yaml"
DEFAULT_SITES_CONFIG = BUILDER_DIR / "config" / "official_sites.yaml"
DEFAULT_CATALOG = BUILDER_DIR / "output" / "catalog.json"
DEFAULT_STATE = BUILDER_DIR / "output" / "official_site_state.json"
DEFAULT_CANDIDATES = BUILDER_DIR / "output" / "official_candidates.json"
DEFAULT_REPORT_JSON = BUILDER_DIR / "output" / "official_report.json"
DEFAULT_REPORT_MD = BUILDER_DIR / "output" / "official_report.md"
USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) TVAppStore-CatalogBuilder/1.0"
CHINESE_RE = re.compile(r"[\u4e00-\u9fff]")
SKIP_PAGE_EXTENSIONS = {
    ".apk", ".zip", ".rar", ".7z", ".gz", ".tar", ".png", ".jpg", ".jpeg", ".webp", ".gif",
    ".svg", ".ico", ".css", ".js", ".json", ".xml", ".txt", ".pdf", ".exe", ".dmg", ".msi",
    ".deb", ".rpm", ".mp4", ".mkv", ".m3u8", ".sha256", ".md5", ".woff", ".woff2", ".ttf",
    ".appinstaller", ".msix", ".msixbundle", ".pkg", ".apkm", ".xapk", ".ipa",
}
DEFAULT_SETTINGS: dict[str, Any] = {
    "maxDepth": 2,
    "maxPagesPerCompany": 8,
    "maxApkUrlsPerCompany": 24,
    "maxSitemapUrls": 30,
    "maxScriptsPerCompany": 12,
    "maxScriptBytes": 2 * 1024 * 1024,
    "concurrency": 4,
    "apkConcurrency": 4,
    "requestTimeoutSeconds": 20,
    "followPathPatterns": [
        r"(?i)(download|downloads|android|/tv|tv-|tv/|-tv|app|apps|product|release|client|mobile)"
    ],
}


def _load_yaml(path: Path | str) -> dict[str, Any]:
    loaded = yaml.safe_load(Path(path).read_text(encoding="utf-8")) or {}
    return loaded if isinstance(loaded, dict) else {}


def load_companies(config_path: Path | str = DEFAULT_COMPANIES_CONFIG) -> tuple[dict[str, Any], list[dict[str, Any]]]:
    data = _load_yaml(config_path)
    settings = dict(DEFAULT_SETTINGS)
    if isinstance(data.get("settings"), dict):
        settings.update(data["settings"])
    companies = [c for c in (data.get("companies") or []) if isinstance(c, dict) and c.get("enabled", True) is not False]
    return settings, companies


def load_curated_sites(sites_config: Path | str = DEFAULT_SITES_CONFIG) -> dict[str, dict[str, Any]]:
    data = _load_yaml(sites_config)
    curated: dict[str, dict[str, Any]] = {}
    for site in data.get("sites") or []:
        if isinstance(site, dict) and site.get("packageName"):
            curated[str(site["packageName"]).lower()] = site
    return curated


def _load_category_keywords(catalog: dict[str, Any] | None = None) -> dict[str, list[str]]:
    try:
        loaded = yaml.safe_load((BUILDER_DIR / "config" / "categories.yaml").read_text(encoding="utf-8")) or []
    except (OSError, yaml.YAMLError):
        loaded = []
    if isinstance(loaded, dict):
        data = loaded.get("categories") or []
    else:
        data = loaded
    result: dict[str, list[str]] = {}
    for item in data if isinstance(data, list) else []:
        if isinstance(item, dict) and item.get("id"):
            result[str(item["id"])] = [str(k).lower() for k in (item.get("keywords") or []) if str(k).strip()]
    return result


def _known_categories(catalog: dict[str, Any] | None = None) -> set[str]:
    if catalog:
        ids = {str(c.get("id")) for c in (catalog.get("categories") or []) if isinstance(c, dict) and c.get("id")}
        if ids:
            return ids
    return set(_load_category_keywords().keys())


def _infer_categories(
    company: dict[str, Any],
    text: str,
    known_categories: set[str],
    keyword_map: dict[str, list[str]],
) -> list[str]:
    defaults = [c for c in _as_list(company.get("defaultCategories")) if c in known_categories]
    if defaults:
        return defaults[:2]
    haystack = (text or "").lower()
    scores: list[tuple[int, int, str]] = []
    for order, (cat_id, keywords) in enumerate(keyword_map.items()):
        if cat_id not in known_categories or not keywords:
            continue
        hits = sum(1 for kw in keywords if kw and kw in haystack)
        if hits:
            scores.append((hits, -order, cat_id))
    if scores:
        scores.sort(reverse=True)
        return [cat_id for _hits, _order, cat_id in scores[:2]]
    if "other" in known_categories:
        return ["other"]
    return sorted(known_categories)[:1]


def _slugify_package(package_name: str) -> str:
    raw = re.sub(r"[^a-z0-9._-]+", "-", package_name.lower()).strip("-")
    if len(raw) > 100:
        digest = hashlib.sha1(package_name.encode("utf-8")).hexdigest()[:8]
        raw = raw[:90].rstrip("-") + "-" + digest
    if not raw or not raw[0].isalnum():
        raw = "app-" + raw
    if len(raw) < 2:
        raw = raw + "-tv"
    return raw


def _is_same_official_domain(url: str, domains: list[str]) -> bool:
    host = (urlparse(url).hostname or "").lower()
    return any(osa.domain_matches(host, str(domain)) for domain in domains if domain)


def _should_follow_page(url: str, domains: list[str], path_patterns: list[str], base_url: str) -> bool:
    if not _is_same_official_domain(url, domains):
        return False
    parsed = urlparse(url)
    if parsed.scheme not in ("http", "https"):
        return False
    if parsed.scheme == "http" and urlparse(base_url).scheme == "https":
        return False
    path = parsed.path or "/"
    suffix = Path(path).suffix.lower()
    if suffix and suffix in SKIP_PAGE_EXTENSIONS:
        return False
    if any(part in path.lower() for part in ("logout", "login", "signin", "signup", "cart", "checkout")):
        return False
    # Query-string download triggers (e.g. /download?platform=windows) often
    # redirect to desktop installers, not HTML pages. APK links are collected
    # directly from the page HTML instead of following these triggers.
    if parsed.query:
        query_keys = {part.split("=", 1)[0].lower() for part in parsed.query.split("&") if part}
        if query_keys & {"platform", "os", "file", "download", "format", "type", "arch", "abi"}:
            return False
    if path_patterns:
        if not any(re.search(pattern, path, re.IGNORECASE) for pattern in path_patterns):
            return False
    return True


def _sitemap_urls(client: httpx.Client, company: dict[str, Any], domains: list[str], settings: dict[str, Any]) -> list[str]:
    raw = company.get("sitemapUrls") or company.get("sitemap")
    if not raw:
        return []
    sitemap_urls = _as_list(raw) if not isinstance(raw, bool) else []
    if not sitemap_urls:
        for entry in _as_list(company.get("entryPages")):
            parsed = urlparse(entry)
            if parsed.scheme and parsed.netloc:
                sitemap_urls.append(f"{parsed.scheme}://{parsed.netloc}/sitemap.xml")
                break
    found: list[str] = []
    patterns = _as_list(settings.get("followPathPatterns"))
    limit = int(settings.get("maxSitemapUrls", 30))
    for sitemap in sitemap_urls:
        try:
            resp = client.get(sitemap, timeout=20.0)
            if resp.status_code >= 400:
                continue
        except httpx.HTTPError:
            continue
        for loc in re.findall(r"<loc>\s*([^<]+?)\s*</loc>", resp.text or "", re.IGNORECASE):
            url = osa.normalize_url(sitemap, loc)
            if not url or url in found:
                continue
            if not _should_follow_page(url, domains, patterns, sitemap):
                continue
            found.append(url)
            if len(found) >= limit:
                return found
    return found


TEXT_SCRIPT_TYPES = ("javascript", "ecmascript", "json", "text/plain", "octet-stream")


def _fetch_script_text(
    client: httpx.Client,
    url: str,
    *,
    allowed_domains: list[str],
    max_bytes: int,
    timeout: float = 20.0,
) -> str | None:
    """Fetch a same-site JS bundle used to render an official download page.

    Only official/asset allowlisted hosts are requested, redirects must stay on
    those hosts, binary content and oversized bundles are skipped.
    """
    if not url_matches_domains(url, allowed_domains):
        return None
    stream_method = getattr(client, "stream", None)
    if stream_method is None:
        try:
            resp = client.get(url, headers={"Accept": "*/*"}, timeout=timeout)
        except Exception:  # noqa: BLE001 - a broken bundle must not abort crawl
            return None
        if int(getattr(resp, "status_code", 0) or 0) >= 400:
            return None
        text = getattr(resp, "text", "") or ""
        return text if text and len(text.encode("utf-8", errors="ignore")) <= max_bytes else None
    try:
        with stream_method("GET", url, headers={"Accept": "*/*"}, timeout=timeout) as resp:
            status = int(getattr(resp, "status_code", 0) or 0)
            if status >= 400:
                return None
            final_url = str(getattr(resp, "url", "") or url)
            if not url_matches_domains(final_url, allowed_domains):
                return None
            content_type = str(resp.headers.get("content-type") or "").lower()
            if content_type and not any(token in content_type for token in TEXT_SCRIPT_TYPES):
                return None
            length_header = str(resp.headers.get("content-length") or "")
            if length_header.isdigit() and int(length_header) > max_bytes:
                return None
            chunks: list[bytes] = []
            total = 0
            for chunk in resp.iter_bytes():
                total += len(chunk)
                if total > max_bytes:
                    return None
                chunks.append(chunk)
            raw = b"".join(chunks)
            encoding = getattr(resp, "encoding", None) or "utf-8"
            try:
                return raw.decode(encoding, errors="replace")
            except LookupError:
                return raw.decode("utf-8", errors="replace")
    except Exception:  # noqa: BLE001
        return None


def _clean_text(value: Any, limit: int | None = None) -> str:
    text = re.sub(r"\s+", " ", str(value or "")).strip()
    if limit and len(text) > limit:
        text = text[: limit - 1].rstrip() + "…"
    return text


def _title_from_page(meta: dict[str, Any]) -> str:
    for key in ("ogTitle", "h1", "title"):
        raw = _clean_text(meta.get(key))
        if not raw:
            continue
        for sep in (" | ", " - ", " — ", " – ", "｜", " -"):
            if sep in raw:
                first = raw.split(sep, 1)[0].strip()
                if len(first) >= 2:
                    raw = first
                    break
        return _clean_text(raw, 80)
    return ""


def _extract_copy(meta: dict[str, Any]) -> tuple[str, str]:
    summary = _clean_text(meta.get("ogDescription") or meta.get("description"), 300)
    paragraphs: list[str] = []
    for raw in meta.get("paragraphs") or []:
        text = _clean_text(raw, 600)
        low = text.lower()
        if len(text) < 20:
            continue
        if any(skip in low for skip in ("cookie", "隐私政策", "版权所有", "all rights reserved", "newsletter")):
            continue
        if text not in paragraphs:
            paragraphs.append(text)
        if len(paragraphs) >= 5:
            break
    description = "\n\n".join(paragraphs)[:1500]
    if not description:
        description = summary
    if not summary and paragraphs:
        summary = _clean_text(paragraphs[0], 300)
    return summary, description


def _application_label(variants: list[dict[str, Any]]) -> str:
    labels = []
    for variant in variants:
        label = _clean_text((variant.get("meta") or {}).get("applicationLabel"), 80)
        if label:
            labels.append(label)
    if not labels:
        return ""
    # Prefer the most common literal label across ABI variants.
    return max(dict.fromkeys(labels), key=labels.count)


def _build_auto_site(
    company: dict[str, Any],
    package_name: str,
    variants: list[dict[str, Any]],
    page_record: dict[str, Any],
    page_url: str,
    known_categories: set[str],
    keyword_map: dict[str, list[str]],
) -> tuple[dict[str, Any], list[str]]:
    reasons: list[str] = []
    meta = page_record.get("metadata") or {}
    id_base = _slugify_package(package_name)
    name = _application_label(variants) or _title_from_page(meta)
    summary, description = _extract_copy(meta)
    if not name:
        reasons.append("missing_name")
        name = package_name.split(".")[-1].replace("_", " ").title()
    if len(summary) < 6:
        reasons.append("weak_summary")
    if len(description) < 8:
        reasons.append("weak_description")
    text_for_category = " ".join(filter(None, [name, summary, description, _title_from_page(meta)]))
    categories = _infer_categories(company, text_for_category, known_categories, keyword_map)
    if not categories:
        reasons.append("missing_category")
    host = (urlparse(page_url).hostname or "").lower()
    website = _as_list(company.get("website"))
    has_chinese = bool(CHINESE_RE.search(" ".join([name, summary, description])))
    if has_chinese:
        name_en = summary_en = description_en = None
    else:
        name_en, summary_en, description_en = name, summary or None, description or None
    tags: list[str] = []
    for tag in _as_list(company.get("tags")) + _as_list(company.get("defaultTags")):
        if tag and tag not in tags:
            tags.append(tag)
    if not tags and company.get("id"):
        tags = [str(company["id"])]
    media_meta = meta
    icons = [u for u in _as_list(media_meta.get("icons")) if u]
    og_image = media_meta.get("ogImage")
    images = [u for u in _as_list(media_meta.get("images")) if u]
    screenshots: list[str] = []
    for url in images:
        if url == og_image or url in icons:
            continue
        if url not in screenshots:
            screenshots.append(url)
        if len(screenshots) >= 6:
            break
    apk_urls = [v["url"] for v in variants]
    site: dict[str, Any] = {
        "id": id_base,
        "packageName": package_name,
        "name": name,
        "nameEn": name_en,
        "summary": summary,
        "summaryEn": summary_en,
        "description": description,
        "descriptionEn": description_en,
        "developer": company.get("developer") or company.get("name"),
        "website": (website[0] if website else page_url),
        "repository": None,
        "license": None,
        "categories": categories,
        "tags": tags,
        "pinyin": re.sub(r"[^a-z0-9]", "", name.lower()) if not has_chinese else "",
        "pinyinInitials": "".join(w[0] for w in re.findall(r"[a-zA-Z0-9]+", name.lower()) if w)[:8] if not has_chinese else "",
        "featured": False,
        "pageUrl": page_url,
        "allowedAssetDomains": _as_list(company.get("allowedAssetDomains")) or _as_list(company.get("officialDomains")),
        "apkInclude": [re.escape(url) for url in apk_urls],
        "apkExclude": _as_list(company.get("excludeUrlPatterns") or company.get("apkExclude")),
        "fallbackApkUrls": apk_urls,
        "media": {
            "icon": icons[0] if icons else None,
            "banner": og_image,
            "hero": og_image,
            "screenshots": screenshots,
        },
        "autoDiscovered": True,
        "companyId": company.get("id"),
        "discoveredHost": host,
    }
    return site, reasons


def discover_company(
    client: httpx.Client,
    company: dict[str, Any],
    *,
    settings: dict[str, Any],
    curated_by_pkg: dict[str, dict[str, Any]],
    known_categories: set[str],
    keyword_map: dict[str, list[str]],
    state: StateStore | None = None,
    log: Callable[[str], None] = print,
) -> dict[str, Any]:
    company_id = str(company.get("id") or "").strip() or "company"
    company_name = str(company.get("name") or company_id)
    official_domains = _as_list(company.get("officialDomains"))
    asset_domains = _as_list(company.get("allowedAssetDomains")) or official_domains
    include_patterns = _as_list(company.get("includeUrlPatterns") or company.get("apkInclude"))
    extra_url_patterns = _as_list(company.get("downloadUrlPatterns"))
    version_group = company.get("versionGroup")
    exclude_patterns = _as_list(company.get("excludeUrlPatterns") or company.get("apkExclude"))
    path_patterns = _as_list(settings.get("followPathPatterns"))
    max_depth = int(company.get("maxDepth", settings.get("maxDepth", 2)))
    max_pages = int(company.get("maxPagesPerCompany", settings.get("maxPagesPerCompany", 8)))
    max_apks = int(company.get("maxApkUrlsPerCompany", settings.get("maxApkUrlsPerCompany", 24)))

    rejections: list[str] = []
    errors: list[str] = []
    pages_crawled = 0
    scripts_scanned = 0
    raw_apk_urls: list[str] = []
    apk_page: dict[str, str] = {}
    page_records: dict[str, dict[str, Any]] = {}
    raw_apks_count = 0
    max_scripts = int(company.get("maxScriptsPerCompany", settings.get("maxScriptsPerCompany", 12)))
    max_script_bytes = int(settings.get("maxScriptBytes", 2 * 1024 * 1024))
    script_urls: list[str] = []
    script_pages: dict[str, str] = {}
    script_seen: set[str] = set()

    entry_pages: list[str] = []
    for entry in _as_list(company.get("entryPages")):
        normalized = osa.normalize_url(entry, entry)
        if not normalized:
            errors.append(f"{company_id}: invalid entry page {entry}")
            continue
        if not _is_same_official_domain(normalized, official_domains):
            errors.append(f"{company_id}: entry page not on official domain: {normalized}")
            rejections.append(f"{company_id}: entry page not on official domain: {normalized}")
            continue
        entry_pages.append(normalized)
    if not entry_pages:
        errors.append(f"{company_id}: no official entry pages configured")

    queue: list[tuple[str, int]] = [(url, 0) for url in entry_pages]
    queued = {url for url in entry_pages}
    if company.get("sitemap") or company.get("sitemapUrls"):
        for url in _sitemap_urls(client, company, official_domains, settings):
            if url not in queued:
                queue.append((url, 1))
                queued.add(url)
    visited: set[str] = set()

    def add_apk_url(apk: str, page_url: str) -> None:
        nonlocal raw_apks_count
        raw_apks_count += 1
        if apk not in raw_apk_urls:
            raw_apk_urls.append(apk)
            apk_page[apk] = page_url

    def collect_page_apks(record: dict[str, Any], page_url: str) -> None:
        for apk in record.get("apkUrls") or []:
            add_apk_url(apk, page_url)
        # Explicit non-.apk download endpoints (validated against the real APK
        # manifest later); only URLs matching the company allow-pattern count.
        for url in record.get("resourceUrls") or []:
            if extra_url_patterns and any(
                re.search(pattern, url, re.IGNORECASE) for pattern in extra_url_patterns
            ):
                add_apk_url(url, page_url)

    while queue and pages_crawled < max_pages:
        url, depth = queue.pop(0)
        if url in visited:
            continue
        visited.add(url)
        try:
            record = osa.fetch_page_record(client, url, state=state)
        except OfficialSiteError as exc:
            message = f"{company_id}: {exc}"
            errors.append(message)
            rejections.append(message)
            continue
        pages_crawled += 1
        final_url = str(record.get("finalUrl") or url)
        page_records[url] = record
        page_records[final_url] = record
        collect_page_apks(record, final_url)
        for script_url in record.get("scriptUrls") or []:
            if len(script_urls) >= max_scripts:
                break
            if script_url in script_seen:
                continue
            if not url_matches_domains(script_url, official_domains + asset_domains):
                continue
            script_seen.add(script_url)
            script_urls.append(script_url)
            script_pages[script_url] = final_url
        if depth < max_depth:
            for link in record.get("pageUrls") or []:
                if link in visited or link in queued:
                    continue
                if _should_follow_page(link, official_domains, path_patterns, final_url):
                    queue.append((link, depth + 1))
                    queued.add(link)
                    if len(queued) > max_pages * 8:
                        # Keep the BFS frontier bounded even on link-heavy pages.
                        break

    # Download links are frequently rendered by same-site JS bundles rather than
    # present in the initial HTML (e.g. React/Vue download pages). Scan a small
    # bounded set of allowlisted scripts for literal .apk URLs.
    for script_url in script_urls:
        script_text = _fetch_script_text(
            client,
            script_url,
            allowed_domains=official_domains + asset_domains,
            max_bytes=max_script_bytes,
        )
        if not script_text:
            continue
        scripts_scanned += 1
        attributed_page = script_pages.get(script_url, script_url)
        for apk in osa.extract_apk_urls(script_text, script_url):
            add_apk_url(apk, attributed_page)
        for url in osa.extract_download_urls(script_text, script_url, extra_url_patterns):
            add_apk_url(url, attributed_page)

    for manual_url in _as_list(company.get("apkUrls") or company.get("fallbackApkUrls")):
        normalized = osa.normalize_url(entry_pages[0] if entry_pages else "https://localhost/", manual_url)
        if normalized and normalized not in raw_apk_urls:
            raw_apk_urls.append(normalized)
            apk_page[normalized] = entry_pages[0] if entry_pages else normalized
            raw_apks_count += 1

    # Domain allowlist first, then include/exclude and version group selection.
    allowed_raw: list[str] = []
    for url in raw_apk_urls:
        if not url_matches_domains(url, asset_domains):
            rejections.append(f"{company_id}: asset domain not allowed: {url}")
            continue
        allowed_raw.append(url)
    base_url = entry_pages[0] if entry_pages else "https://localhost/"
    filtered = filter_apk_urls(
        allowed_raw, base_url, include_patterns, exclude_patterns, None, extra_url_patterns
    )
    if not allowed_raw and not raw_apk_urls:
        rejections.append(f"{company_id}: no APK links found on crawled pages")
    elif not filtered and allowed_raw:
        rejections.append(f"{company_id}: all APK links excluded by include/exclude rules")
    filtered = select_version_group(filtered, version_group)
    if len(filtered) > max_apks:
        rejections.append(f"{company_id}: capped APK links at {max_apks} (had {len(filtered)})")
        filtered = filtered[:max_apks]

    def verify_apk(url: str) -> tuple[str, dict[str, Any] | None, str | None]:
        try:
            return url, read_apk_metadata_cached(client, url, state, allowed_domains=asset_domains), None
        except Exception as exc:  # noqa: BLE001 - one bad APK must not abort discovery
            return url, None, f"{type(exc).__name__}: {exc}"

    apk_workers = max(1, int(settings.get("apkConcurrency", 4) or 1))
    if len(filtered) > 1 and apk_workers > 1:
        with concurrent.futures.ThreadPoolExecutor(max_workers=min(apk_workers, len(filtered))) as pool:
            probe_results = list(pool.map(verify_apk, filtered))
    else:
        probe_results = [verify_apk(url) for url in filtered]

    verified: list[dict[str, Any]] = []
    for url, meta, probe_error in probe_results:
        if probe_error:
            errors.append(f"{company_id}: APK probe failed: {url} ({probe_error})")
            rejections.append(f"{company_id}: APK manifest unreadable: {url}")
            continue
        if not meta:
            rejections.append(f"{company_id}: APK manifest unreadable: {url}")
            continue
        pkg = str(meta.get("packageName") or "").strip()
        if not pkg:
            rejections.append(f"{company_id}: manifest package missing: {url}")
            continue
        tv = tv_manifest_evidence(meta)
        if not (tv["hasLeanbackLauncher"] or tv["hasTelevisionFeature"]):
            rejections.append(f"{company_id}: {pkg} missing LEANBACK_LAUNCHER/television feature: {url}")
            continue
        if not (tv["hasLeanbackFeature"] or tv["touchscreenNotRequired"] or tv["hasTelevisionFeature"] or tv["hasBanner"]):
            rejections.append(f"{company_id}: {pkg} missing TV feature/touchscreen/banner evidence: {url}")
            continue
        version_name = str(meta.get("versionName") or "").strip()
        if not version_name:
            rejections.append(f"{company_id}: {pkg} manifest versionName missing: {url}")
            continue
        raw_code = meta.get("versionCode")
        verified.append({
            "url": url,
            "meta": meta,
            "tv": tv,
            "packageName": pkg,
            "versionName": version_name,
            "versionCode": int(raw_code) if isinstance(raw_code, int) and not isinstance(raw_code, bool) else None,
            "pageUrl": apk_page.get(url) or base_url,
        })

    by_pkg: dict[str, list[dict[str, Any]]] = {}
    for variant in verified:
        by_pkg.setdefault(variant["packageName"].lower(), []).append(variant)

    candidates: list[dict[str, Any]] = []
    for pkg_lower, variants in by_pkg.items():
        newest = max((v["versionName"] for v in variants), key=_version_sort_key)
        chosen = [v for v in variants if v["versionName"] == newest]
        package_name = chosen[0]["packageName"]
        primary_page = chosen[0]["pageUrl"]
        page_record = page_records.get(primary_page) or {}
        curated = curated_by_pkg.get(pkg_lower)
        reasons: list[str] = []
        if curated:
            site = copy.deepcopy(curated)
            status = "ready"
            reasons.append("curated_override")
        else:
            site, reasons = _build_auto_site(
                company, package_name, chosen, page_record, primary_page, known_categories, keyword_map
            )
            status = "needs_review" if reasons else "ready"
        candidate = {
            "id": site.get("id") or _slugify_package(package_name),
            "companyId": company_id,
            "companyName": company_name,
            "packageName": package_name,
            "name": site.get("name"),
            "status": status,
            "curated": bool(curated),
            "reasons": reasons,
            "pageUrl": site.get("pageUrl") or primary_page,
            "apkUrls": [v["url"] for v in chosen],
            "versionName": newest,
            "versionCode": next(
                iter({v["versionCode"] for v in chosen if v["versionCode"] is not None})
            ) if len({v["versionCode"] for v in chosen if v["versionCode"] is not None}) == 1 else None,
            "assetCount": len(chosen),
            "categoryLevel": (
                "T1"
                if chosen[0]["tv"].get("hasLeanbackLauncher")
                and (
                    chosen[0]["tv"].get("hasLeanbackFeature")
                    or chosen[0]["tv"].get("touchscreenNotRequired")
                    or chosen[0]["tv"].get("hasTelevisionFeature")
                )
                else "T2"
            ),
            "siteConfig": site if status == "ready" else None,
        }
        candidates.append(candidate)
        log(
            f"[discover] {company_id} -> {candidate['status'].upper()} {candidate['id']} | "
            f"{package_name} | v{newest} | {len(chosen)} APK"
            + (f" | {', '.join(reasons)}" if reasons else "")
        )

    return {
        "id": company_id,
        "name": company_name,
        "pagesCrawled": pages_crawled,
        "scriptsScanned": scripts_scanned,
        "apkLinks": raw_apks_count,
        "candidates": candidates,
        "errors": errors,
        "rejections": rejections,
    }


def discover_companies(
    client: httpx.Client,
    *,
    companies_config: Path | str = DEFAULT_COMPANIES_CONFIG,
    sites_config: Path | str = DEFAULT_SITES_CONFIG,
    state: StateStore | None = None,
    only_companies: set[str] | None = None,
    log: Callable[[str], None] = print,
    workers: int | None = None,
) -> dict[str, Any]:
    settings, companies = load_companies(companies_config)
    if only_companies:
        companies = [
            c for c in companies
            if str(c.get("id")) in only_companies or str(c.get("name")) in only_companies
        ]
    curated_by_pkg = load_curated_sites(sites_config)
    known = _known_categories()
    keyword_map = _load_category_keywords()

    def run(company: dict[str, Any]) -> dict[str, Any]:
        return discover_company(
            client,
            company,
            settings=settings,
            curated_by_pkg=curated_by_pkg,
            known_categories=known,
            keyword_map=keyword_map,
            state=state,
            log=log,
        )

    if len(companies) > 1:
        count = int(workers or settings.get("concurrency", 4) or 1)
        count = max(1, min(count, len(companies)))
        if count > 1:
            with concurrent.futures.ThreadPoolExecutor(max_workers=count) as pool:
                company_results = list(pool.map(run, companies))
        else:
            company_results = [run(c) for c in companies]
    else:
        company_results = [run(c) for c in companies]

    all_candidates: list[dict[str, Any]] = []
    all_rejections: list[str] = []
    all_errors: list[str] = []
    pages_fetched = 0
    scripts_scanned = 0
    apk_links = 0
    for result in company_results:
        all_candidates.extend(result.get("candidates") or [])
        all_rejections.extend(result.get("rejections") or [])
        all_errors.extend(result.get("errors") or [])
        pages_fetched += int(result.get("pagesCrawled") or 0)
        scripts_scanned += int(result.get("scriptsScanned") or 0)
        apk_links += int(result.get("apkLinks") or 0)
    ready = sum(1 for c in all_candidates if c.get("status") == "ready")
    needs_review = sum(1 for c in all_candidates if c.get("status") == "needs_review")
    return {
        "generatedAt": now_iso(),
        "summary": {
            "companiesScanned": len(company_results),
            "pagesFetched": pages_fetched,
            "scriptsScanned": scripts_scanned,
            "apkLinks": apk_links,
            "candidates": len(all_candidates),
            "ready": ready,
            "needsReview": needs_review,
            "rejected": len(all_rejections),
            "errors": len(all_errors),
        },
        "companies": company_results,
        "candidates": all_candidates,
        "rejections": all_rejections,
        "errors": all_errors,
    }


def load_candidate_sites(path: Path | str) -> list[dict[str, Any]]:
    raw = json.loads(Path(path).read_text(encoding="utf-8"))
    candidates = raw.get("candidates") if isinstance(raw, dict) else raw
    sites: list[dict[str, Any]] = []
    for candidate in candidates or []:
        if not isinstance(candidate, dict):
            continue
        if candidate.get("status") != "ready":
            continue
        site = candidate.get("siteConfig")
        if isinstance(site, dict):
            sites.append(site)
    return sites


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Discover Android TV APKs on whitelisted company websites")
    parser.add_argument("--config", type=Path, default=DEFAULT_COMPANIES_CONFIG)
    parser.add_argument("--sites-config", type=Path, default=DEFAULT_SITES_CONFIG)
    parser.add_argument("--state", type=Path, default=DEFAULT_STATE)
    parser.add_argument("--candidates", type=Path, default=DEFAULT_CANDIDATES)
    parser.add_argument("--report-json", type=Path, default=DEFAULT_REPORT_JSON)
    parser.add_argument("--report-md", type=Path, default=DEFAULT_REPORT_MD)
    parser.add_argument("--company", default="", help="comma-separated company ids")
    parser.add_argument("--only-id", default="", help="comma-separated candidate app ids")
    parser.add_argument("--workers", type=int, default=None)
    parser.add_argument("--dry-run", action="store_true", help="Print results without writing candidates/state")
    args = parser.parse_args(argv)

    only_companies = {p.strip() for p in args.company.split(",") if p.strip()} or None
    only_ids = {p.strip() for p in args.only_id.split(",") if p.strip()}
    headers = {"User-Agent": USER_AGENT, "Accept": "text/html,application/xhtml+xml,*/*;q=0.8"}
    state = StateStore.load(args.state)
    with httpx.Client(headers=headers, follow_redirects=True, timeout=20.0) as client:
        result = discover_companies(
            client,
            companies_config=args.config,
            sites_config=args.sites_config,
            state=state,
            only_companies=only_companies,
            workers=args.workers,
        )
    if only_ids:
        result["candidates"] = [c for c in result["candidates"] if str(c.get("id")) in only_ids]
        result["summary"]["candidates"] = len(result["candidates"])
        result["summary"]["ready"] = sum(1 for c in result["candidates"] if c.get("status") == "ready")
        result["summary"]["needsReview"] = sum(1 for c in result["candidates"] if c.get("status") == "needs_review")
    summary = result["summary"]
    print(
        f"[discover] companies={summary['companiesScanned']} pages={summary['pagesFetched']} "
        f"apkLinks={summary['apkLinks']} candidates={summary['candidates']} "
        f"ready={summary['ready']} needsReview={summary['needsReview']} "
        f"rejected={summary['rejected']} errors={summary['errors']}",
        flush=True,
    )
    for cand in result["candidates"]:
        print(
            f"  {cand['status'].upper():12s} {cand['id']} | {cand['companyId']} | {cand['packageName']} | "
            f"v{cand['versionName']} | {cand['assetCount']} APK | "
            f"{cand['pageUrl']} | {', '.join(cand.get('reasons') or [])}",
            flush=True,
        )
    for err in result["errors"][:30]:
        print(f"  ERROR {err}", flush=True)

    if args.dry_run:
        write_official_report(result, args.report_json, args.report_md)
        print("[discover] dry-run: report written, candidates/state not written", flush=True)
        return 0

    # JSON-written report/candidates only after a complete run.
    write_atomic(args.candidates, json.dumps(result, ensure_ascii=False, indent=2) + "\n")
    write_official_report(result, args.report_json, args.report_md)
    if state:
        state.save()
    print(f"[discover] wrote {args.candidates} and {args.report_json}", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
