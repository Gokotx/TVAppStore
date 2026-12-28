from __future__ import annotations

import re
from dataclasses import dataclass, field


@dataclass(slots=True)
class ParsedReadme:
    title: str | None = None
    summary: str = ""
    screenshots: list[str] = field(default_factory=list)
    tv_keywords_found: list[str] = field(default_factory=list)
    dpad_keywords_found: list[str] = field(default_factory=list)
    touch_warning_found: bool = False


_IMG_MD_RE = re.compile(r"!\[[^\]]*\]\((https?://[^)\s]+)\)")
_IMG_HTML_RE = re.compile(r"""<img[^>]+src=["'](https?://[^"']+)["']""", re.I)
_BADGE_HOST_RE = re.compile(r"(shields\.io|badgen\.net|github\.com/.+/workflows/.+/badge|codecov\.io)", re.I)
_TV_KW_RE = re.compile(r"\b(android\s*tv|google\s*tv|leanback|fire\s*tv|nvidia\s*shield|television|tv\s+box|tv\s+remote)\b", re.I)
_DPAD_KW_RE = re.compile(r"\b(d-?pad|remote\s*control|directional\s*pad|gamepad|controller\s*support|遥控器)\b", re.I)
_TOUCH_RE = re.compile(r"\b(touch\s*only|requires\s*touchscreen|mouse\s*required)\b", re.I)


def parse_readme(markdown: str) -> ParsedReadme:
    result = ParsedReadme()
    if not markdown:
        return result

    lines = [line.strip() for line in markdown.splitlines()]
    for line in lines:
        if line.startswith("# ") and not result.title:
            result.title = line[2:].strip()
            break

    # First meaningful non-heading, non-badge paragraph as summary
    for line in lines:
        if not line or line.startswith("#") or line.startswith("[![") or line.startswith("![") or line.startswith("<"):
            continue
        clean = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", line)
        clean = re.sub(r"[`*_]", "", clean).strip()
        if len(clean) >= 12:
            result.summary = clean[:240]
            break

    urls: list[str] = []
    for pat in (_IMG_MD_RE, _IMG_HTML_RE):
        for m in pat.finditer(markdown):
            url = m.group(1)
            if not _BADGE_HOST_RE.search(url) and url not in urls:
                urls.append(url)
    result.screenshots = urls[:10]

    result.tv_keywords_found = sorted({m.group(0).lower() for m in _TV_KW_RE.finditer(markdown)})
    result.dpad_keywords_found = sorted({m.group(0).lower() for m in _DPAD_KW_RE.finditer(markdown)})
    result.touch_warning_found = bool(_TOUCH_RE.search(markdown))
    return result