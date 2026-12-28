from __future__ import annotations

import shutil
import subprocess
from dataclasses import dataclass, field
from pathlib import Path


@dataclass(slots=True)
class ApkAnalysisResult:
    apk_path: str
    tools_available: bool
    missing_tools: list[str] = field(default_factory=list)
    package_name: str | None = None
    version_name: str | None = None
    version_code: int | None = None
    min_sdk: int | None = None
    target_sdk: int | None = None
    abis: list[str] = field(default_factory=list)
    is_split_apk: bool = False
    has_leanback_launcher: bool | None = None
    touchscreen_required: bool | None = None
    signing_cert_sha256: str | None = None
    raw_errors: list[str] = field(default_factory=list)


def detect_android_sdk_tools() -> dict[str, str | None]:
    return {
        "aapt2": shutil.which("aapt2"),
        "apkanalyzer": shutil.which("apkanalyzer"),
        "apksigner": shutil.which("apksigner"),
    }


def analyze_apk(apk_path: str | Path) -> ApkAnalysisResult:
    """Analyze an APK using official Android SDK tools when available.

    Never fabricates metadata when SDK tools are missing.
    """
    path = Path(apk_path)
    tools = detect_android_sdk_tools()
    missing = [name for name, bin_path in tools.items() if bin_path is None]

    if path.suffix.lower() in (".apks", ".xapk", ".aab"):
        return ApkAnalysisResult(
            apk_path=str(path),
            tools_available=len(missing) == 0,
            missing_tools=missing,
            is_split_apk=True,
        )

    if tools["aapt2"] is None:
        return ApkAnalysisResult(
            apk_path=str(path),
            tools_available=False,
            missing_tools=missing,
            raw_errors=["Android SDK tool 'aapt2' is not installed on PATH; skipping deep APK inspection."],
        )

    result = ApkAnalysisResult(
        apk_path=str(path),
        tools_available=True,
        missing_tools=missing,
    )
    proc = subprocess.run(
        [tools["aapt2"], "dump", "badging", str(path)],
        capture_output=True,
        text=True,
        timeout=30,
    )
    if proc.returncode != 0:
        result.raw_errors.append(proc.stderr.strip() or f"aapt2 exited with code {proc.returncode}")
        return result

    for line in proc.stdout.splitlines():
        if line.startswith("package:"):
            for token in line.split():
                if token.startswith("name="):
                    result.package_name = token.split("=", 1)[1].strip("'")
                elif token.startswith("versionName="):
                    result.version_name = token.split("=", 1)[1].strip("'")
                elif token.startswith("versionCode="):
                    vc = token.split("=", 1)[1].strip("'")
                    result.version_code = int(vc) if vc.isdigit() else None
        elif line.startswith(("sdkVersion:", "minSdkVersion:")):
            val = line.split(":", 1)[1].strip("'")
            result.min_sdk = int(val) if val.isdigit() else None
        elif line.startswith("targetSdkVersion:"):
            val = line.split(":", 1)[1].strip("'")
            result.target_sdk = int(val) if val.isdigit() else None
        elif line.startswith("native-code:"):
            result.abis = [tok.strip("'") for tok in line.split()[1:] if tok.strip("'")]
        elif line.startswith("leanback-launchable-activity:") or "LEANBACK_LAUNCHER" in line:
            result.has_leanback_launcher = True
        elif "uses-feature-not-required:" in line and "android.hardware.touchscreen" in line:
            result.touchscreen_required = False
        elif "uses-feature:" in line and "android.hardware.touchscreen" in line and "not-required" not in line:
            result.touchscreen_required = True
    return result