"""Read APK manifest and native-library ABIs over HTTP Range requests.

GitHub release APKs can be tens of megabytes, but the manifest and the zip
central directory live at the end of the archive. Using Range requests we can
read the real minSdkVersion / targetSdkVersion and bundled ABIs without
downloading the whole file. No values are guessed: when a server or archive
does not support this, the caller gets None and leaves the metadata unknown.
"""

from __future__ import annotations

import struct
import zlib
from typing import Any
from urllib.parse import urlparse

import httpx

from apk_manifest import parse_axml

KNOWN_ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
EOCD_SIG = b"PK\x05\x06"
CD_SIG = b"PK\x01\x02"
LOCAL_SIG = b"PK\x03\x04"
TAIL_BYTES = 16 * 1024
MAX_MANIFEST_BYTES = 2 * 1024 * 1024


def _known_abi(name: str) -> str | None:
    return name if name in KNOWN_ABIS else None


def _domain_allowed(url: str, allowed_domains: list[str] | tuple[str, ...] | None) -> bool:
    """Check that a (possibly redirected) asset URL stays on an allowed domain."""
    if not allowed_domains:
        return True
    host = (urlparse(url).hostname or "").lower()
    if not host:
        return False
    for domain in allowed_domains:
        normalized = str(domain or "").strip().lower().lstrip(".")
        if normalized and (host == normalized or host.endswith("." + normalized)):
            return True
    return False


def _resolve_total(
    client: httpx.Client,
    url: str,
    allowed_domains: list[str] | tuple[str, ...] | None = None,
) -> tuple[int, str] | None:
    """Return (total size, final redirected URL) so later Range calls skip redirects."""
    try:
        head = client.head(url, timeout=20.0)
        final_url = str(getattr(head, "url", "") or url)
        if head.status_code == 200 and _domain_allowed(final_url, allowed_domains):
            length = head.headers.get("content-length")
            if length and length.isdigit() and int(length) > 0:
                return int(length), final_url
    except httpx.HTTPError:
        pass
    stream_method = getattr(client, "stream", None)
    try:
        if stream_method is not None:
            with stream_method("GET", url, headers={"Range": "bytes=0-0"}, timeout=20.0) as probe:
                final_url = str(getattr(probe, "url", "") or url)
                if not _domain_allowed(final_url, allowed_domains):
                    return None
                content_range = probe.headers.get("content-range", "")
                if probe.status_code == 206 and "/" in content_range:
                    total = content_range.rsplit("/", 1)[-1]
                    if total.isdigit() and int(total) > 0:
                        return int(total), final_url
                return None
        probe = client.get(url, headers={"Range": "bytes=0-0"}, timeout=20.0)
    except httpx.HTTPError:
        return None
    final_url = str(getattr(probe, "url", "") or url)
    if probe.status_code == 206 and _domain_allowed(final_url, allowed_domains):
        content_range = probe.headers.get("content-range", "")
        if "/" in content_range:
            total = content_range.rsplit("/", 1)[-1]
            if total.isdigit() and int(total) > 0:
                return int(total), final_url
    return None


def _range_get(
    client: httpx.Client,
    url: str,
    start: int,
    end: int,
    allowed_domains: list[str] | tuple[str, ...] | None = None,
) -> bytes | None:
    if end < start:
        return b""
    expected = end - start + 1
    stream_method = getattr(client, "stream", None)
    try:
        if stream_method is not None:
            with stream_method("GET", url, headers={"Range": f"bytes={start}-{end}"}, timeout=30.0) as resp:
                if resp.status_code != 206:
                    return None
                if not _domain_allowed(str(getattr(resp, "url", "") or url), allowed_domains):
                    return None
                chunks: list[bytes] = []
                total = 0
                for chunk in resp.iter_bytes():
                    total += len(chunk)
                    if total > expected + 1024:
                        return None
                    chunks.append(chunk)
                return b"".join(chunks)
        resp = client.get(url, headers={"Range": f"bytes={start}-{end}"}, timeout=30.0)
    except httpx.HTTPError:
        return None
    if resp.status_code == 206 and _domain_allowed(str(getattr(resp, "url", "") or url), allowed_domains):
        return resp.content
    return None


def _read_central_directory(
    cd: bytes, total_entries: int
) -> tuple[dict[str, tuple[int, int, int, int]], list[str]]:
    entries: dict[str, tuple[int, int, int, int]] = {}
    abis: set[str] = set()
    pos = 0
    for _ in range(total_entries):
        if pos + 46 > len(cd) or cd[pos : pos + 4] != CD_SIG:
            break
        (
            _sig, _vmade, _vneed, _flags, comp, _mtime, _mdate,
            _crc, csize, usize, nlen, elen, clen, _disk, _iattr, _eattr, offset,
        ) = struct.unpack_from("<IHHHHHHIIIHHHHHII", cd, pos)
        name = cd[pos + 46 : pos + 46 + nlen].decode("utf-8", "replace")
        entries[name] = (comp, csize, usize, offset)
        if name.startswith("lib/"):
            parts = name.split("/")
            if len(parts) >= 3:
                abi = _known_abi(parts[1])
                if abi:
                    abis.add(abi)
        pos += 46 + nlen + elen + clen
    ordered_abis = [abi for abi in KNOWN_ABIS if abi in abis]
    return entries, ordered_abis


def read_remote_apk_metadata(
    url: str,
    client: httpx.Client | None = None,
    *,
    include_manifest: bool = False,
    allowed_domains: list[str] | tuple[str, ...] | None = None,
) -> dict[str, Any] | None:
    """Return {minSdk, targetSdk, abis} read from a remote APK, or None.

    With include_manifest=True the parsed declarations (packageName, permissions, features,
    categories, hasBanner) are included as well, so callers can verify TV flags without
    downloading the whole APK (important for 100 MB+ release assets).
    """
    owns_client = client is None
    if client is None:
        client = httpx.Client(
            headers={"User-Agent": "TVAppStore-CatalogBuilder/1.0"},
            follow_redirects=True,
            timeout=30.0,
        )
    try:
        resolved = _resolve_total(client, url, allowed_domains)
        if resolved is None:
            return None
        total, url = resolved
        if total < 22:
            return None
        tail_start = max(0, total - TAIL_BYTES)
        tail = _range_get(client, url, tail_start, total - 1, allowed_domains)
        if tail is None:
            return None
        eocd_pos = tail.rfind(EOCD_SIG)
        if (eocd_pos < 0 or eocd_pos + 22 > len(tail)) and tail_start > 0:
            # Long zip comment / huge tail metadata: retry with a larger tail window.
            tail_start = max(0, total - 128 * 1024)
            tail = _range_get(client, url, tail_start, total - 1, allowed_domains)
            if tail is None:
                return None
            eocd_pos = tail.rfind(EOCD_SIG)
        if eocd_pos < 0 or eocd_pos + 22 > len(tail):
            return None
        (
            _sig, _disk, _cd_disk, _entries_disk, total_entries,
            cd_size, cd_offset, _comment_len,
        ) = struct.unpack_from("<IHHHHIIH", tail, eocd_pos)
        if total_entries == 0xFFFF or cd_size == 0xFFFFFFFF or cd_offset == 0xFFFFFFFF:
            return None
        if cd_offset + cd_size > total:
            return None
        if cd_offset >= tail_start:
            rel = cd_offset - tail_start
            cd = tail[rel : rel + cd_size]
        else:
            cd = _range_get(client, url, cd_offset, cd_offset + cd_size - 1, allowed_domains)
        if not cd or len(cd) < cd_size:
            return None
        entries, abis = _read_central_directory(cd, total_entries)
        manifest_entry = entries.get("AndroidManifest.xml")
        if manifest_entry is None:
            return None
        comp, csize, _usize, offset = manifest_entry
        if comp not in (0, 8) or csize <= 0:
            return None
        # Local header + manifest bytes in one Range request (extra field is tiny).
        span_end = min(total - 1, offset + 30 + 4096 + csize - 1)
        local_and_data = _range_get(client, url, offset, span_end, allowed_domains)
        if not local_and_data or len(local_and_data) < 30 or local_and_data[:4] != LOCAL_SIG:
            return None
        nlen, elen = struct.unpack_from("<HH", local_and_data, 26)
        rel = 30 + nlen + elen
        compressed = local_and_data[rel : rel + csize]
        if len(compressed) != csize:
            compressed = _range_get(client, url, offset + rel, offset + rel + csize - 1, allowed_domains)
        if compressed is None or len(compressed) != csize:
            return None
        try:
            if comp == 8:
                raw = zlib.decompress(compressed, -15)
            else:
                raw = compressed
        except zlib.error:
            return None
        if len(raw) > MAX_MANIFEST_BYTES:
            return None
        parsed = parse_axml(raw)
        result: dict[str, Any] = {
            "minSdk": parsed.get("minSdkVersion"),
            "targetSdk": parsed.get("targetSdkVersion"),
            "abis": abis,
        }
        if include_manifest:
            result.update({
                "packageName": parsed.get("packageName"),
                "permissions": parsed.get("permissions"),
                "features": parsed.get("features"),
                "categories": parsed.get("categories"),
                "hasBanner": parsed.get("hasBanner"),
                "applicationLabel": parsed.get("applicationLabel"),
                "versionName": parsed.get("versionName"),
                "versionCode": parsed.get("versionCode"),
                "sizeBytes": total,
            })
        return result
    except (httpx.HTTPError, KeyError, ValueError, struct.error):
        return None
    finally:
        if owns_client:
            client.close()
