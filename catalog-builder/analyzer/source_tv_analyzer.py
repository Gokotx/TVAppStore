from __future__ import annotations

import re
from dataclasses import dataclass, field

_DPAD_PATTERNS = [
    re.compile(r"\bKEYCODE_DPAD_(UP|DOWN|LEFT|RIGHT|CENTER)\b"),
    re.compile(r"\bKeyEvent\.KEYCODE_DPAD"),
    re.compile(r"\bonKeyDown\b|\bonKeyEvent\b"),
    re.compile(r"\bnextFocus(Up|Down|Left|Right)\b"),
    re.compile(r"""android:focusable\s*=\s*["']true["']"""),
]

_TV_UI_PATTERNS = [
    re.compile(r"androidx\.tv\.(material3|foundation)"),
    re.compile(r"androidx\.leanback"),
    re.compile(r"android\.software\.leanback"),
    re.compile(r"CATEGORY_LEANBACK_LAUNCHER"),
    re.compile(r"\bLeanback\b"),
]

_TOUCH_DEP_PATTERNS = [
    re.compile(r"\bScaleGestureDetector\b"),
    re.compile(r"\bVelocityTracker\b"),
    re.compile(r"\bMotionEvent\.ACTION_MOVE\b"),
]


@dataclass(slots=True)
class SourceTvEvidence:
    dpad_hits: list[str] = field(default_factory=list)
    tv_ui_hits: list[str] = field(default_factory=list)
    touch_gesture_hits: list[str] = field(default_factory=list)

    @property
    def has_dpad_evidence(self) -> bool:
        return len(self.dpad_hits) > 0

    @property
    def has_tv_ui_evidence(self) -> bool:
        return len(self.tv_ui_hits) > 0


def scan_source_snippets(files: dict[str, str]) -> SourceTvEvidence:
    """Scan Kotlin/Java/XML source files for D-pad, TV UI, and touch-gesture evidence.

    Static evidence only — does NOT prove physical-device runtime behavior.
    """
    evidence = SourceTvEvidence()
    for rel_path, content in files.items():
        for pat in _DPAD_PATTERNS:
            if pat.search(content):
                evidence.dpad_hits.append(f"{rel_path}: {pat.pattern}")
        for pat in _TV_UI_PATTERNS:
            if pat.search(content):
                evidence.tv_ui_hits.append(f"{rel_path}: {pat.pattern}")
        for pat in _TOUCH_DEP_PATTERNS:
            if pat.search(content):
                evidence.touch_gesture_hits.append(f"{rel_path}: {pat.pattern}")
    return evidence