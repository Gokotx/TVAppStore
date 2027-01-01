"""Generate search-friendly pinyin and initials from real app names.

The catalog stores two derived fields used by the offline client search:

- pinyin: lowercase syllables concatenated without spaces
  (e.g. 童年游戏厅 -> tongnianyouxiting), so queries like "tongnian" match.
- pinyinInitials: the first letter of every Chinese character plus the first
  letter of each ASCII word (e.g. 童年游戏厅 -> tnyxt), so "tn" matches.

Curated catalog values are never overwritten; helpers only fill missing fields.
"""

from __future__ import annotations

import re
from typing import Any

try:
    from pypinyin import Style, lazy_pinyin
except ImportError:  # pragma: no cover - requirements installs pypinyin
    Style = None  # type: ignore[assignment]
    lazy_pinyin = None  # type: ignore[assignment]

_CJK_RUN_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]+")
_TOKEN_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]+|[A-Za-z0-9]+")
_ASCII_ALNUM_RE = re.compile(r"[a-z0-9]+")


def _clean_syllable(value: Any) -> str:
    return "".join(_ASCII_ALNUM_RE.findall(str(value or "").lower()))


def derive_pinyin_fields(name: str | None) -> tuple[str, str]:
    """Return (pinyin, pinyinInitials) derived from an app display name."""
    text = str(name or "").strip()
    if not text:
        return "", ""
    pinyin_parts: list[str] = []
    initials: list[str] = []
    for match in _TOKEN_RE.finditer(text):
        token = match.group(0)
        if _CJK_RUN_RE.fullmatch(token):
            if lazy_pinyin is None:
                continue
            syllables = lazy_pinyin(token, style=Style.NORMAL, errors="default")
            for syllable in syllables:
                cleaned = _clean_syllable(syllable)
                if not cleaned:
                    continue
                pinyin_parts.append(cleaned)
                initials.append(cleaned[0])
        else:
            cleaned = token.lower()
            pinyin_parts.append(cleaned)
            initials.append(cleaned[0])
    return "".join(pinyin_parts), "".join(initials)


def ensure_pinyin_fields(app: dict[str, Any]) -> bool:
    """Fill empty pinyin/pinyinInitials on one catalog app in place."""
    name = str(app.get("name") or "").strip()
    if not name:
        return False
    pinyin = str(app.get("pinyin") or "").strip()
    initials = str(app.get("pinyinInitials") or "").strip()
    if pinyin and initials:
        return False
    derived_pinyin, derived_initials = derive_pinyin_fields(name)
    changed = False
    if not pinyin and derived_pinyin:
        app["pinyin"] = derived_pinyin
        changed = True
    if not initials and derived_initials:
        app["pinyinInitials"] = derived_initials
        changed = True
    return changed


def fill_catalog_pinyin(catalog: dict[str, Any]) -> list[str]:
    """Backfill empty pinyin fields across a catalog; return changed app ids."""
    changed_ids: list[str] = []
    for app in catalog.get("apps") or []:
        if isinstance(app, dict) and ensure_pinyin_fields(app):
            changed_ids.append(str(app.get("id") or ""))
    return changed_ids
