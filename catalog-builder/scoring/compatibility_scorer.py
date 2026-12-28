from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path

import yaml

from storage.models import (
    BlockingReason,
    CompatibilityEvidence,
    CompatibilityLevel,
    CompatibilityReport,
    EvidenceMethod,
)

DEFAULT_SCORING_PATH = Path(__file__).resolve().parents[1] / "config" / "scoring.yaml"


class CompatibilityScorer:
    """Evidence-based T1–T5 TV compatibility scorer driven by config/scoring.yaml.

    UNKNOWN signals never subtract score; hard blocking reasons always force T5.
    """

    def __init__(self, config_path: Path | str = DEFAULT_SCORING_PATH) -> None:
        cfg = yaml.safe_load(Path(config_path).read_text(encoding="utf-8"))
        self.weights: dict[str, int] = dict(cfg["weights"])
        self.thresholds: dict[str, int] = dict(cfg["thresholds"])
        self.rules: dict = dict(cfg.get("rules") or {})

    def score(
        self,
        *,
        leanback_launcher: bool | None = None,
        leanback_feature: bool | None = None,
        dpad_evidence: bool | None = None,
        tv_ui_evidence: bool | None = None,
        no_required_touchscreen: bool | None = None,
        hardware_compatible: bool | None = None,
        apk_install_compatible: bool | None = None,
        runtime_verified: bool | None = None,
        evidence_source: str = "analyzer",
        method: EvidenceMethod = EvidenceMethod.METADATA,
        blocking_reasons: list[BlockingReason] | None = None,
        extra_evidence: list[CompatibilityEvidence] | None = None,
        extra_unknown: list[CompatibilityEvidence] | None = None,
    ) -> CompatibilityReport:
        now = datetime.now(timezone.utc)
        signals: list[tuple[str, bool | None, str]] = [
            ("leanback_launcher", leanback_launcher, "LEANBACK_LAUNCHER"),
            ("leanback_feature", leanback_feature, "LEANBACK_FEATURE"),
            ("dpad_evidence", dpad_evidence, "DPAD_SUPPORT"),
            ("tv_ui_evidence", tv_ui_evidence, "TV_UI_ADAPTATION"),
            ("no_required_touchscreen", no_required_touchscreen, "NO_REQUIRED_TOUCHSCREEN"),
            ("hardware_compatibility", hardware_compatible, "HARDWARE_COMPAT"),
            ("apk_install_compatibility", apk_install_compatible, "APK_INSTALL_COMPAT"),
            ("runtime_verification", runtime_verified, "RUNTIME_VERIFICATION"),
        ]

        total_weight = sum(self.weights.values()) or 100
        earned = 0
        known_weight = 0
        evidence: list[CompatibilityEvidence] = list(extra_evidence or [])
        negative: list[CompatibilityEvidence] = []
        unknown: list[CompatibilityEvidence] = list(extra_unknown or [])
        blockers = list(blocking_reasons or [])

        for key, value, code in signals:
            w = self.weights.get(key, 0)
            if value is True:
                earned += w
                known_weight += w
                evidence.append(
                    CompatibilityEvidence(
                        code=code,
                        content=f"Positive signal for {key}",
                        source=evidence_source,
                        method=method,
                        confidence=0.85,
                        detected_at=now,
                    )
                )
            elif value is False:
                known_weight += w
                negative.append(
                    CompatibilityEvidence(
                        code=code,
                        content=f"Negative signal for {key}",
                        source=evidence_source,
                        method=method,
                        confidence=0.85,
                        detected_at=now,
                    )
                )
            else:
                unknown.append(
                    CompatibilityEvidence(
                        code=code,
                        content=f"Unknown signal for {key} (not penalized)",
                        source=evidence_source,
                        method=method,
                        confidence=0.0,
                        detected_at=now,
                    )
                )

        score_val = int(round(earned * 100 / total_weight))
        confidence = round(known_weight / total_weight, 2)

        if blockers and self.rules.get("blocking_forces_t5", True):
            level = CompatibilityLevel.T5
            summary = "当前设备存在硬性不兼容阻断条件，不建议安装。"
        elif confidence < 0.25:
            level = CompatibilityLevel.T4
            summary = "信息不足，尚未经过验证。"
        elif score_val >= self.thresholds.get("T1", 85):
            level = CompatibilityLevel.T1
            summary = "专为 Android TV 设计。"
        elif score_val >= self.thresholds.get("T2", 65):
            level = CompatibilityLevel.T2
            summary = "已针对电视界面和遥控器优化。"
        elif score_val >= self.thresholds.get("T3", 45):
            level = CompatibilityLevel.T3
            summary = "可以在电视上运行，但部分操作可能依赖鼠标或触摸。"
        else:
            level = CompatibilityLevel.T4
            summary = "信息不足或尚未验证。"

        return CompatibilityReport(
            level=level,
            score=score_val,
            confidence=confidence,
            summary=summary,
            evidence=evidence,
            negative_evidence=negative,
            unknown_evidence=unknown,
            blocking_reasons=blockers,
            verified_on_device=bool(runtime_verified is True),
        )