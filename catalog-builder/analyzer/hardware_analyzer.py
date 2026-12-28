from __future__ import annotations

from analyzer.manifest_analyzer import ManifestInfo


def find_hardware_blockers(
    manifest: ManifestInfo,
    *,
    supported_abis: list[str] | None = None,
    device_abis: list[str] | None = None,
    min_sdk: int | None = None,
    device_sdk: int = 26,
) -> list[tuple[str, str]]:
    """Return hard compatibility blockers as (code, message) pairs."""
    blockers: list[tuple[str, str]] = []

    if manifest.touchscreen_required is True:
        blockers.append(
            ("TOUCHSCREEN_REQUIRED", "Manifest declares android.hardware.touchscreen as required=true")
        )

    if manifest.uses_features.get("android.hardware.telephony") is True:
        blockers.append(
            ("TELEPHONY_REQUIRED", "Manifest requires telephony hardware unavailable on standard Android TV")
        )

    if min_sdk is not None and min_sdk > device_sdk:
        blockers.append(
            ("MIN_SDK_TOO_HIGH", f"APK minSdk ({min_sdk}) exceeds target TV baseline SDK ({device_sdk})")
        )

    if supported_abis and device_abis and "universal" not in supported_abis:
        if not (set(supported_abis) & set(device_abis)):
            blockers.append(
                ("ABI_INCOMPATIBLE", f"APK ABIs {supported_abis} do not match target device ABIs {device_abis}")
            )

    return blockers