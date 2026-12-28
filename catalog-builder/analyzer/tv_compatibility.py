from __future__ import annotations

from analyzer.hardware_analyzer import find_hardware_blockers
from analyzer.manifest_analyzer import ManifestInfo
from metadata.readme_parser import ParsedReadme
from scoring.compatibility_scorer import CompatibilityScorer
from storage.models import BlockingReason, CompatibilityReport, EvidenceMethod


def evaluate_tv_compatibility(
    *,
    scorer: CompatibilityScorer,
    manifest: ManifestInfo | None = None,
    readme: ParsedReadme | None = None,
    has_apk_asset: bool = False,
    apk_abis: list[str] | None = None,
    min_sdk: int | None = None,
    source_name: str = "static",
) -> CompatibilityReport:
    blockers: list[BlockingReason] = []
    if manifest is not None:
        for code, msg in find_hardware_blockers(manifest, supported_abis=apk_abis, min_sdk=min_sdk):
            blockers.append(BlockingReason(code=code, message=msg, source=source_name))

    leanback_launcher = manifest.has_leanback_launcher if manifest else None
    leanback_feature = (
        True if (manifest and manifest.leanback_feature_required is not None) else None
    )
    no_req_touch = (
        (not manifest.touchscreen_required)
        if (manifest and manifest.touchscreen_required is not None)
        else (False if (readme and readme.touch_warning_found) else None)
    )
    dpad = True if (readme and readme.dpad_keywords_found) else None
    tv_ui = (
        True
        if ((manifest and manifest.has_tv_banner) or (readme and readme.tv_keywords_found))
        else None
    )
    hardware_compat = (not blockers) if manifest else None
    apk_compat = True if has_apk_asset else None

    method = EvidenceMethod.MANIFEST if manifest else (EvidenceMethod.README if readme else EvidenceMethod.METADATA)
    return scorer.score(
        leanback_launcher=leanback_launcher,
        leanback_feature=leanback_feature,
        dpad_evidence=dpad,
        tv_ui_evidence=tv_ui,
        no_required_touchscreen=no_req_touch,
        hardware_compatible=hardware_compat,
        apk_install_compatible=apk_compat,
        runtime_verified=None,  # Phase 1 does not run physical-device verification
        evidence_source=source_name,
        method=method,
        blocking_reasons=blockers,
    )