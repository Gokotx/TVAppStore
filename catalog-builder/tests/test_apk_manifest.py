from __future__ import annotations

import struct
import sys
import unittest
import zipfile
import io
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from apk_manifest import parse_axml, read_apk_manifest, tv_evidence  # noqa: E402


def _pool(strings: list[str]) -> bytes:
    data = b""
    offsets = []
    for s in strings:
        raw = s.encode("utf-8")
        offsets.append(len(data))
        data += bytes([len(raw), len(raw)]) + raw + b"\x00"
    header_size = 28
    strings_start = header_size + 4 * len(strings)
    size = strings_start + len(data)
    head = struct.pack("<HHIIIIII", 0x0001, header_size, size, len(strings), 0, 0x100, strings_start, 0)
    return head + struct.pack(f"<{len(strings)}I", *offsets) + data


def _start(index: dict[str, int], tag: str, attrs: dict[str, str | int]) -> bytes:
    body = struct.pack("<IIHHHHHH", 0xFFFFFFFF, index[tag], 20, 20, len(attrs), 0, 0, 0)
    for name, value in attrs.items():
        if isinstance(value, int):
            body += struct.pack("<IIIHBBI", 0xFFFFFFFF, index[name], 0xFFFFFFFF, 8, 0, 0x10, value)
        else:
            body += struct.pack("<IIIHBBI", 0xFFFFFFFF, index[name], index[value], 8, 0, 0x03, index[value])
    return struct.pack("<HHIII", 0x0102, 16, 16 + len(body), 1, 0xFFFFFFFF) + body


def _end(index: dict[str, int], tag: str) -> bytes:
    return struct.pack("<HHIIIII", 0x0103, 16, 24, 1, 0xFFFFFFFF, 0xFFFFFFFF, index[tag])


def build_axml() -> bytes:
    tags = [
        ("manifest", {"package": "com.example.tv", "versionCode": 42, "versionName": "1.2.3"}),
        ("uses-permission", {"name": "android.permission.INTERNET"}),
        ("uses-permission", {"name": "android.permission.RECORD_AUDIO"}),
        ("application", {"banner": "@drawable/banner"}),
        ("activity", {}),
        ("intent-filter", {}),
        ("category", {"name": "android.intent.category.LEANBACK_LAUNCHER"}),
    ]
    strings: list[str] = []
    for tag, attrs in tags:
        for s in [tag, *attrs.keys(), *attrs.values()]:
            if isinstance(s, int):
                continue
            if s not in strings:
                strings.append(s)
    index = {s: i for i, s in enumerate(strings)}
    chunks = _pool(strings)
    chunks += _start(index, "manifest", {"package": "com.example.tv", "versionCode": 42, "versionName": "1.2.3"})
    chunks += _start(index, "uses-permission", {"name": "android.permission.INTERNET"})
    chunks += _start(index, "uses-permission", {"name": "android.permission.RECORD_AUDIO"})
    chunks += _end(index, "uses-permission")
    chunks += _start(index, "application", {"banner": "@drawable/banner"})
    chunks += _start(index, "activity", {})
    chunks += _start(index, "intent-filter", {})
    chunks += _start(index, "category", {"name": "android.intent.category.LEANBACK_LAUNCHER"})
    chunks += _end(index, "category")
    chunks += _end(index, "intent-filter")
    chunks += _end(index, "activity")
    chunks += _end(index, "application")
    chunks += _end(index, "manifest")
    return struct.pack("<HHI", 0x0003, 8, 8 + len(chunks)) + chunks


class TestAxml(unittest.TestCase):
    def test_parse_manifest_declarations(self) -> None:
        parsed = parse_axml(build_axml())
        self.assertEqual(parsed["packageName"], "com.example.tv")
        self.assertEqual(parsed["versionName"], "1.2.3")
        self.assertEqual(parsed["versionCode"], 42)
        self.assertEqual(parsed["permissions"], ["android.permission.INTERNET", "android.permission.RECORD_AUDIO"])
        self.assertTrue(parsed["hasBanner"])
        ev = tv_evidence(parsed)
        self.assertTrue(ev["hasLeanbackLauncher"])
        self.assertFalse(ev["hasLeanbackFeature"])

    def test_read_apk_manifest_from_zip(self) -> None:
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as zf:
            zf.writestr("AndroidManifest.xml", build_axml())
        parsed = read_apk_manifest(buf.getvalue())
        self.assertEqual(parsed["packageName"], "com.example.tv")

    def test_rejects_garbage(self) -> None:
        with self.assertRaises(ValueError):
            parse_axml(b"not-an-axml-file")
        with self.assertRaises(ValueError):
            parse_axml(b"")
