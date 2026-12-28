"""Bilingual catalog field helpers (Chinese + English, no machine translation).

Contract for AppEntry text fields:
- name / summary / description hold Chinese copy when a real Chinese source exists,
  otherwise they fall back to the English source text.
- nameEn / summaryEn / descriptionEn hold English copy when available and never
  contain Chinese characters. A missing language simply falls back on the client.
"""

from __future__ import annotations

import re
from typing import Any

import httpx

FDROID_ZH_LANGS = ("zh-CN", "zh-Hans", "zh")
FDROID_EN_LANGS = ("en-US", "en-GB", "en")

# English README candidates; README.md first, explicit English variants afterwards.
README_EN_NAMES = (
    "README.md",
    "readme.md",
    "Readme.md",
    "README.MD",
    "README.rst",
    "README_EN.md",
    "README_en.md",
    "README.en.md",
    "README-EN.md",
    "README-en.md",
)
# Chinese README candidates.
README_ZH_NAMES = (
    "README.zh.md",
    "README_zh.md",
    "README.zh-CN.md",
    "README-zh.md",
    "README_cn.md",
    "README.zh-cn.md",
    "README.zh_CN.md",
    "README_zh_CN.md",
    "README_zh-CN.md",
    "README.zh-Hans.md",
    "README.chs.md",
    "readme.zh.md",
    "readme_zh.md",
)

CJK_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff]")
HTML_TAG_RE = re.compile(r"<[^>]+>")
MARKDOWN_IMG_OR_BADGE_RE = re.compile(r"!\[.*?\]\(.*?\)|\[!\[.*?\]\(.*?\)\]\(.*?\)")

_RAW_BASE = "https://raw.githubusercontent.com"


def contains_cjk(text: str | None) -> bool:
    return bool(text and CJK_RE.search(text))


def is_chinese_text(text: str | None) -> bool:
    """Heuristic: enough CJK characters to call the copy Chinese rather than English."""
    if not text:
        return False
    cjk = len(CJK_RE.findall(text))
    compact = re.sub(r"\s+", "", text)
    return cjk >= 8 and cjk * 4 >= len(compact)


def _clean(value: Any) -> str:
    return value.strip() if isinstance(value, str) else ""


def lang_value(mapping: Any, langs: tuple[str, ...]) -> str:
    """Exact language-key lookup; never falls back to an arbitrary language."""
    if isinstance(mapping, str):
        return mapping.strip()
    if isinstance(mapping, dict):
        for lang in langs:
            val = _clean(mapping.get(lang))
            if val:
                return val
    return ""


def first_value(mapping: Any) -> str:
    if isinstance(mapping, str):
        return mapping.strip()
    if isinstance(mapping, dict):
        for val in mapping.values():
            cleaned = _clean(val)
            if cleaned:
                return cleaned
    return ""


def clean_html_text(raw: str, max_chars: int = 600) -> str:
    text = HTML_TAG_RE.sub(" ", raw or "")
    text = re.sub(r"[ \t]+", " ", text)
    text = re.sub(r"\n{3,}", "\n\n", text).strip()
    if len(text) > max_chars:
        text = text[: max_chars - 1].rstrip() + "…"
    return text


def extract_readme_intro(markdown: str, max_chars: int = 480) -> str:
    """Extract the first 2-3 clean prose paragraphs from a README.md."""
    cleaned_lines: list[str] = []
    in_code_block = False
    for raw in markdown.splitlines():
        line = raw.strip()
        if line.startswith("```"):
            in_code_block = not in_code_block
            continue
        if in_code_block or not line:
            if cleaned_lines and cleaned_lines[-1] != "":
                cleaned_lines.append("")
            continue
        if line.startswith(("#", "---", "***", "|", ">", "<!--")):
            continue
        # Markdown link-reference definitions such as "[name]: https://..." are not prose.
        if re.match(r"^\[[^\]]+\]:\s*\S+", line):
            continue
        line = MARKDOWN_IMG_OR_BADGE_RE.sub("", line)
        line = HTML_TAG_RE.sub("", line)
        line = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", line).strip()
        if len(line) < 18:
            continue
        cleaned_lines.append(line)

    paragraphs = [p.strip() for p in "\n".join(cleaned_lines).split("\n\n") if p.strip()]
    intro = "\n\n".join(paragraphs[:3]).strip()
    if len(intro) > max_chars:
        intro = intro[: max_chars - 1].rstrip() + "…"
    return intro


def fdroid_text(mapping: Any, fallback: str = "") -> tuple[str, str | None]:
    """Return (base, english) from an F-Droid metadata language map.

    base prefers a real Chinese entry, then English, then any other language as a
    last-resort fallback. english is returned only when an English entry exists and
    contains no CJK characters.
    """
    zh = lang_value(mapping, FDROID_ZH_LANGS)
    en = lang_value(mapping, FDROID_EN_LANGS)
    if zh:
        base = zh
    elif en:
        base = en
    else:
        base = first_value(mapping)
    base = base or fallback
    en_out = en if en and not contains_cjk(en) else None
    return base, en_out


def fdroid_lang_pair(mapping: Any) -> tuple[str, str]:
    """Return (zh, en) candidates from an F-Droid metadata map, each possibly empty."""
    zh = lang_value(mapping, FDROID_ZH_LANGS)
    en = lang_value(mapping, FDROID_EN_LANGS)
    if not zh and not en:
        # Unknown-only entry: keep it as a base-language candidate, never as English.
        return first_value(mapping), ""
    if en and contains_cjk(en):
        en = ""
    return zh, en


def resolve_fields(zh: str = "", en: str = "", fallback: str = "") -> tuple[str, str | None]:
    """Resolve (base, en) where base is Chinese if a real Chinese text exists, else English."""
    zh = (zh or "").strip()
    en = (en or "").strip()
    fallback = (fallback or "").strip()
    base = zh or en or fallback
    if not base:
        return "", None
    if en and not contains_cjk(en):
        return base, en
    if not zh and not contains_cjk(base):
        return base, base
    return base, None


def english_companion(base: str, en: str | None) -> str | None:
    """English field value: the English source when present, else base if it is not Chinese."""
    if en and not contains_cjk(en):
        return en.strip()
    if base and not contains_cjk(base):
        return base.strip()
    return None


def intro_summary(intro: str, max_chars: int = 160) -> str:
    """Shorten the first paragraph of an English README intro into a summary line.

    Used only when no real English summary exists; returns "" for Chinese text.
    """
    text = (intro or "").strip()
    if not text:
        return ""
    para = re.sub(r"\s+", " ", text.split("\n\n")[0]).replace("**", "").strip()
    if not para or contains_cjk(para):
        return ""
    if len(para) <= max_chars:
        return para
    cut = para[: max_chars - 1]
    if " " in cut:
        cut = cut.rsplit(" ", 1)[0]
    return cut.rstrip(" ,;:-") + "…"


def _pick_first(*candidates: str) -> str:
    for cand in candidates:
        if cand and cand.strip():
            return cand.strip()
    return ""


def existing_language_pair(app: dict[str, Any], field: str) -> tuple[str, str]:
    """Classify the existing base/En field pair into (zh, en) candidates."""
    en_key = {"name": "nameEn", "summary": "summaryEn", "description": "descriptionEn"}[field]
    base = (app.get(field) or "").strip()
    en_existing = (app.get(en_key) or "").strip()
    zh = ""
    en = ""
    if base:
        if contains_cjk(base):
            zh = base
        else:
            en = base
    if en_existing:
        if contains_cjk(en_existing):
            if not zh:
                zh = en_existing
        elif not en:
            en = en_existing
    return zh, en


def apply_bilingual_sources(
    app: dict[str, Any],
    *,
    fd_meta: dict[str, Any] | None = None,
    zh_readme: str = "",
    en_readme: str = "",
) -> None:
    """Recompute the six localized text fields on an app dict from real sources.

    Sources, in priority order per language:
    - summary: existing same-language copy, then F-Droid metadata (zh-CN/en-US maps).
    - description: Chinese README intro, existing same-language copy, F-Droid description;
      English README intro, existing same-language copy, F-Droid description.
    - name: existing Chinese name, F-Droid zh-CN name for the Chinese side; existing
      English name, F-Droid en-US name for the English side.
    """
    meta = fd_meta or {}

    fd_name_zh, fd_name_en = fdroid_lang_pair(meta.get("name"))
    fd_summary_zh, fd_summary_en = fdroid_lang_pair(meta.get("summary"))
    fd_summary_zh = clean_html_text(fd_summary_zh, 600) if fd_summary_zh else ""
    fd_summary_en = clean_html_text(fd_summary_en, 600) if fd_summary_en else ""
    fd_desc_zh_raw, fd_desc_en_raw = fdroid_lang_pair(meta.get("description"))
    fd_desc_zh = clean_html_text(fd_desc_zh_raw, 520) if fd_desc_zh_raw else ""
    fd_desc_en = clean_html_text(fd_desc_en_raw, 520) if fd_desc_en_raw else ""
    if fd_desc_en and contains_cjk(fd_desc_en):
        fd_desc_en = ""

    # --- Name (keep whatever order the app already has; add the missing language) ---
    name_zh_old, name_en_old = existing_language_pair(app, "name")
    name_zh = _pick_first(name_zh_old, fd_name_zh if contains_cjk(fd_name_zh) else "")
    name_en = _pick_first(name_en_old, fd_name_en, fd_name_zh if fd_name_zh and not contains_cjk(fd_name_zh) else "")
    base_name = name_zh or name_en
    app["name"] = base_name or app.get("name") or ""
    app["nameEn"] = name_en or (app["name"] if app["name"] and not contains_cjk(app["name"]) else None)

    # --- Summary ---
    sum_zh_old, sum_en_old = existing_language_pair(app, "summary")
    sum_zh = _pick_first(sum_zh_old, fd_summary_zh)
    sum_en = _pick_first(sum_en_old, fd_summary_en, intro_summary(en_readme))
    base_sum, out_sum_en = resolve_fields(sum_zh, sum_en, app.get("summary") or "")
    app["summary"] = base_sum
    app["summaryEn"] = out_sum_en

    # --- Description ---
    desc_zh_old, desc_en_old = existing_language_pair(app, "description")
    desc_zh = _pick_first(zh_readme, desc_zh_old, fd_desc_zh)
    desc_en = _pick_first(en_readme, desc_en_old, fd_desc_en)
    fallback_desc = desc_en or desc_zh or app.get("description") or ""
    base_desc, out_desc_en = resolve_fields(desc_zh, desc_en, fallback_desc)
    if not base_desc and base_sum:
        base_desc = base_sum
    app["description"] = base_desc
    app["descriptionEn"] = out_desc_en


def github_readme_intros(en_text: str | None, zh_text: str | None, max_chars: int = 520) -> tuple[str, str]:
    """Return (zh_intro, en_intro) extracted from README texts, rejecting wrong-language text."""
    zh_intro = ""
    en_intro = ""
    if en_text:
        cand = extract_readme_intro(en_text, max_chars=max_chars)
        if cand and is_chinese_text(cand):
            # README.md itself is written in Chinese: use it as the Chinese source.
            if len(cand) >= 20:
                zh_intro = cand
        elif len(cand) >= 40:
            en_intro = cand
    if zh_text:
        cand = extract_readme_intro(zh_text, max_chars=max_chars)
        if len(cand) >= 20 and is_chinese_text(cand):
            zh_intro = zh_intro or cand
        elif len(cand) >= 40 and not en_intro and not contains_cjk(cand):
            en_intro = cand
    return zh_intro, en_intro


def raw_github_url(repo: str, branch: str, path: str) -> str:
    return f"{_RAW_BASE}/{repo}/{branch}/{path}"


def _get_readme_text(client: httpx.Client, url: str, timeout: float) -> str | None:
    try:
        resp = client.get(url, timeout=timeout)
    except httpx.HTTPError:
        return None
    if resp.status_code != 200:
        return None
    text = resp.text or ""
    return text if len(text) > 40 else None


def _root_blob_names(api_client: httpx.Client, repo: str, branch: str, timeout: float) -> list[str] | None:
    """List blob file names at the repository root, or None when the tree cannot be read."""
    try:
        resp = api_client.get(f"https://api.github.com/repos/{repo}/git/trees/{branch}", timeout=timeout)
    except httpx.HTTPError:
        return None
    if resp.status_code == 404:
        # The branch itself does not exist: no READMEs here, try the next branch.
        return []
    if resp.status_code != 200:
        return None
    try:
        tree = resp.json().get("tree") or []
    except ValueError:
        return None
    return [str(item.get("path") or "") for item in tree if item.get("type") == "blob"]


def _ordered_readme_candidates(tree_names: list[str]) -> list[str]:
    """Existing README files at the repo root, explicit language variants first, README.md last."""
    lower = {name.lower(): name for name in tree_names}
    ordered: list[str] = []
    for group in (README_EN_NAMES, README_ZH_NAMES):
        for name in group:
            real = lower.get(name.lower())
            if real and real.lower() != "readme.md" and real not in ordered:
                ordered.append(real)
    if "readme.md" in lower:
        ordered.append(lower["readme.md"])
    return ordered


def fetch_github_readme_texts(
    client: httpx.Client,
    repo: str,
    branches: tuple[str, ...] | list[str] = ("main", "master"),
    timeout: float = 8.0,
    api_client: httpx.Client | None = None,
) -> dict[str, str | None]:
    """Fetch English + Chinese README texts for a GitHub repo via raw.githubusercontent.com.

    Returns {"en": text|None, "zh": text|None, "branch": branch|None}. The first branch
    that yields any README wins. When an api_client is given, the repo root is listed
    once with the git-trees API so only README files that actually exist are fetched
    (a couple of requests instead of probing every candidate name and hitting 404s).
    A README.md written in Chinese is used as the Chinese candidate, never as English.
    """
    for branch in branches:
        en_text: str | None = None
        zh_text: str | None = None
        if api_client is not None:
            tree_names = _root_blob_names(api_client, repo, branch, timeout=max(timeout, 10.0))
            if tree_names is not None:
                for name in _ordered_readme_candidates(tree_names)[:6]:
                    text = _get_readme_text(client, raw_github_url(repo, branch, name), timeout)
                    if not text:
                        continue
                    intro = extract_readme_intro(text, max_chars=800)
                    if is_chinese_text(intro):
                        zh_text = zh_text or text
                    elif en_text is None:
                        en_text = text
                    if en_text and zh_text:
                        break
                if en_text or zh_text:
                    return {"en": en_text, "zh": zh_text, "branch": branch}
                continue
        for name in README_EN_NAMES:
            text = _get_readme_text(client, raw_github_url(repo, branch, name), timeout)
            if not text:
                continue
            intro = extract_readme_intro(text, max_chars=800)
            if is_chinese_text(intro):
                if zh_text is None:
                    zh_text = text
                continue
            en_text = text
            break
        for name in README_ZH_NAMES:
            text = _get_readme_text(client, raw_github_url(repo, branch, name), timeout)
            if text:
                intro = extract_readme_intro(text, max_chars=800)
                if is_chinese_text(intro):
                    zh_text = text
                    break
        if en_text or zh_text:
            return {"en": en_text, "zh": zh_text, "branch": branch}
    return {"en": None, "zh": None, "branch": None}
