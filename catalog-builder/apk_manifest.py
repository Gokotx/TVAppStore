"""Read package name, permissions and TV flags from a release APK's binary manifest.

Some TV apps (for example myDV) publish only documentation and release APKs in
their GitHub repository: there is no AndroidManifest.xml in the source tree.
The compiled AndroidManifest.xml inside the published APK is the authoritative
declaration of what the app asks for, so we parse its binary XML (AXML) format
directly with no third-party dependency and no guesswork.
"""

from __future__ import annotations

import io
import struct
import zipfile

CHUNK_STRING_POOL = 0x0001
CHUNK_XML = 0x0003
CHUNK_START_ELEMENT = 0x0102
NO_ENTRY = 0xFFFFFFFF
TYPE_STRING = 0x03
TYPE_INT_DEC = 0x10
TYPE_INT_HEX = 0x11
TYPE_INT_BOOLEAN = 0x12


def _read_string_pool(data: bytes, offset: int) -> list[str]:
    header_size, chunk_size = struct.unpack_from("<HI", data, offset + 2)
    string_count, _style_count, flags, strings_start, _styles_start = struct.unpack_from("<IIIII", data, offset + 8)
    offsets = struct.unpack_from(f"<{string_count}I", data, offset + header_size)
    base = offset + strings_start
    utf8 = bool(flags & 0x100)
    strings: list[str] = []
    for rel in offsets:
        pos = base + rel
        if utf8:
            # two varint lengths (character count, then byte count)
            for _ in range(2):
                if data[pos] & 0x80:
                    pos += 2
                else:
                    pos += 1
            end = data.index(b"\x00", pos)
            strings.append(data[pos:end].decode("utf-8", errors="replace"))
        else:
            length = struct.unpack_from("<H", data, pos)[0]
            pos += 2
            if length & 0x8000:
                length = ((length & 0x7FFF) << 16) | struct.unpack_from("<H", data, pos)[0]
                pos += 2
            strings.append(data[pos : pos + length * 2].decode("utf-16-le", errors="replace"))
    return strings


def parse_axml(data: bytes) -> dict[str, object]:
    """Parse a compiled AndroidManifest.xml into its declared surface."""
    if len(data) < 8:
        raise ValueError("empty binary manifest")
    file_type, _header_size, total_size = struct.unpack_from("<HHI", data, 0)
    if file_type != CHUNK_XML:
        raise ValueError("not a binary XML document")
    end = min(len(data), total_size)

    strings: list[str] = []
    package: str | None = None
    permissions: list[str] = []
    features: list[tuple[str, bool]] = []
    categories: list[str] = []
    has_banner = False
    application_label: str | None = None
    min_sdk: int | None = None
    target_sdk: int | None = None
    version_name: str | None = None
    version_code: int | None = None
    namespace_stack: list[int] = []
    depth = 0
    application_depth: int | None = None

    offset = 8
    while offset + 8 <= end:
        ctype, cheader, csize = struct.unpack_from("<HHI", data, offset)
        if csize < 8:
            break
        if ctype == CHUNK_STRING_POOL:
            strings = _read_string_pool(data, offset)
        elif ctype == CHUNK_START_ELEMENT:
            body = offset + cheader
            _ns, name_idx = struct.unpack_from("<II", data, body)
            attr_start, attr_size, attr_count = struct.unpack_from("<HHH", data, body + 8)
            tag = strings[name_idx] if 0 <= name_idx < len(strings) else ""
            depth += 1
            if tag == "application":
                application_depth = depth
            attrs: dict[str, object] = {}
            attr_base = body + attr_start
            for i in range(attr_count):
                a_off = attr_base + i * attr_size
                if a_off + 20 > end:
                    break
                a_ns, a_name, a_raw, _vsize, _res0, a_type, a_data = struct.unpack_from("<IIIHBBI", data, a_off)
                attr_name = strings[a_name] if 0 <= a_name < len(strings) else ""
                if attr_name in attrs:
                    continue
                key = ("ns:" + attr_name) if a_ns != NO_ENTRY else attr_name
                if a_type == TYPE_STRING:
                    value: object = strings[a_data] if 0 <= a_data < len(strings) else None
                elif a_type == TYPE_INT_BOOLEAN:
                    value = a_data != 0
                elif a_type in (TYPE_INT_DEC, TYPE_INT_HEX):
                    value = a_data
                elif 0 <= a_raw < len(strings):
                    value = strings[a_raw]
                else:
                    value = a_data
                attrs[key] = value
                attrs.setdefault(attr_name, value)
            if tag == "manifest":
                pkg = attrs.get("package")
                if isinstance(pkg, str) and not package:
                    package = pkg.strip()
                if version_name is None:
                    raw_name = attrs.get("versionName")
                    if isinstance(raw_name, str) and raw_name.strip():
                        version_name = raw_name.strip()
                if version_code is None:
                    raw_code = attrs.get("versionCode")
                    if isinstance(raw_code, int) and not isinstance(raw_code, bool):
                        version_code = raw_code
            elif tag == "uses-sdk":
                def _api_level(raw: object) -> int | None:
                    if isinstance(raw, bool):
                        return None
                    if isinstance(raw, int):
                        return raw if raw > 0 else None
                    if isinstance(raw, str) and raw.strip().isdigit():
                        value = int(raw.strip())
                        return value if value > 0 else None
                    return None

                if min_sdk is None:
                    min_sdk = _api_level(attrs.get("minSdkVersion"))
                if target_sdk is None:
                    target_sdk = _api_level(attrs.get("targetSdkVersion"))
            elif tag in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
                perm = attrs.get("name")
                if isinstance(perm, str) and perm and perm not in permissions:
                    permissions.append(perm)
            elif tag == "uses-feature":
                feat = attrs.get("name")
                if isinstance(feat, str) and feat:
                    required = attrs.get("required")
                    features.append((feat, required is not False))
            elif tag == "category":
                cat = attrs.get("name")
                if isinstance(cat, str) and cat and cat not in categories:
                    categories.append(cat)
            elif tag == "application":
                if "banner" in attrs or "ns:banner" in attrs:
                    has_banner = True
                raw_label = attrs.get("label")
                if application_label is None and isinstance(raw_label, str) and raw_label.strip():
                    application_label = raw_label.strip()
                elif application_label is None:
                    raw_label = attrs.get("ns:label")
                    if isinstance(raw_label, str) and raw_label.strip():
                        application_label = raw_label.strip()
        elif ctype == 0x0103:  # END_ELEMENT
            if application_depth == depth:
                application_depth = None
            depth = max(0, depth - 1)
        offset += csize
    return {
        "packageName": package,
        "permissions": permissions,
        "features": features,
        "categories": categories,
        "hasBanner": has_banner,
        "applicationLabel": application_label,
        "minSdkVersion": min_sdk,
        "targetSdkVersion": target_sdk,
        "versionName": version_name,
        "versionCode": version_code,
    }


def read_apk_manifest(apk_bytes: bytes) -> dict[str, object]:
    with zipfile.ZipFile(io.BytesIO(apk_bytes)) as archive:
        return parse_axml(archive.read("AndroidManifest.xml"))


def tv_evidence(parsed: dict[str, object]) -> dict[str, bool]:
    categories = [str(c) for c in parsed.get("categories") or []]
    features = [str(f) for f, _req in parsed.get("features") or []]
    return {
        "hasLeanbackLauncher": any(c.endswith("LEANBACK_LAUNCHER") for c in categories),
        "hasLeanbackFeature": "android.software.leanback" in features,
        "hasBanner": bool(parsed.get("hasBanner")),
    }
