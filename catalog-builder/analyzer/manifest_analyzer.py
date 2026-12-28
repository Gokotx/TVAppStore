from __future__ import annotations

import xml.etree.ElementTree as ET
from dataclasses import dataclass, field

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


@dataclass(slots=True)
class ManifestInfo:
    package_name: str | None = None
    has_leanback_launcher: bool = False
    leanback_feature_required: bool | None = None
    touchscreen_required: bool | None = None
    has_tv_banner: bool = False
    permissions: list[str] = field(default_factory=list)
    uses_features: dict[str, bool] = field(default_factory=dict)
    activities: list[str] = field(default_factory=list)


def analyze_manifest_xml(xml_text: str) -> ManifestInfo:
    """Parse AndroidManifest.xml text and extract TV compatibility signals."""
    info = ManifestInfo()
    root = ET.fromstring(xml_text)
    info.package_name = root.attrib.get("package")

    for perm in root.findall("uses-permission"):
        name = perm.attrib.get(f"{ANDROID_NS}name")
        if name:
            info.permissions.append(name)

    for feat in root.findall("uses-feature"):
        name = feat.attrib.get(f"{ANDROID_NS}name")
        if not name:
            continue
        req_raw = feat.attrib.get(f"{ANDROID_NS}required", "true").lower()
        required = req_raw != "false"
        info.uses_features[name] = required
        if name == "android.software.leanback":
            info.leanback_feature_required = required
        elif name == "android.hardware.touchscreen":
            info.touchscreen_required = required

    app_el = root.find("application")
    if app_el is not None:
        if app_el.attrib.get(f"{ANDROID_NS}banner"):
            info.has_tv_banner = True
        for act in app_el.findall("activity") + app_el.findall("activity-alias"):
            act_name = act.attrib.get(f"{ANDROID_NS}name")
            if act_name:
                info.activities.append(act_name)
            if act.attrib.get(f"{ANDROID_NS}banner"):
                info.has_tv_banner = True
            for intent in act.findall("intent-filter"):
                for cat in intent.findall("category"):
                    if cat.attrib.get(f"{ANDROID_NS}name") == "android.intent.category.LEANBACK_LAUNCHER":
                        info.has_leanback_launcher = True
    return info