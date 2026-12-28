from __future__ import annotations

from typing import Any

import httpx

from discovery.base import DiscoveredCandidate, SourceAdapter


class FDroidAdapter(SourceAdapter):
    """F-Droid public repository index adapter (supports v2 and v1 index formats)."""

    source_type = "fdroid"

    def __init__(
        self,
        index_url: str = "https://f-droid.org/repo/index-v2.json",
        repo_base_url: str = "https://f-droid.org/repo",
        timeout_seconds: float = 30.0,
        transport: httpx.AsyncBaseTransport | None = None,
    ) -> None:
        self.index_url = index_url
        self.repo_base_url = repo_base_url.rstrip("/")
        self.timeout_seconds = timeout_seconds
        self._transport = transport
        self._cached_index: dict[str, Any] | None = None

    async def load_index(self, force: bool = False) -> dict[str, Any]:
        if self._cached_index is not None and not force:
            return self._cached_index
        async with httpx.AsyncClient(
            timeout=self.timeout_seconds,
            transport=self._transport,
            follow_redirects=True,
        ) as client:
            resp = await client.get(
                self.index_url,
                headers={"User-Agent": "TVAppStore-CatalogBuilder/0.1"},
            )
            resp.raise_for_status()
            self._cached_index = resp.json()
            return self._cached_index

    @staticmethod
    def _pick_localized(value: Any, preferred: tuple[str, ...] = ("zh-CN", "zh", "en-US", "en")) -> str | None:
        if isinstance(value, str):
            return value
        if isinstance(value, dict):
            for lang in preferred:
                if value.get(lang):
                    return str(value[lang])
            for v in value.values():
                if v:
                    return str(v)
        return None

    def parse_index_v2(self, data: dict[str, Any]) -> list[DiscoveredCandidate]:
        packages = data.get("packages") or {}
        candidates: list[DiscoveredCandidate] = []
        for pkg_name, entry in packages.items():
            meta = entry.get("metadata") or {}
            versions = entry.get("versions") or {}
            latest_ver: dict[str, Any] | None = None
            for ver in versions.values():
                if not isinstance(ver, dict):
                    continue
                if latest_ver is None:
                    latest_ver = ver
                else:
                    cur_code = int((latest_ver.get("manifest") or {}).get("versionCode") or 0)
                    new_code = int((ver.get("manifest") or {}).get("versionCode") or 0)
                    if new_code > cur_code:
                        latest_ver = ver

            icon_obj = meta.get("icon") or {}
            icon_name = None
            if isinstance(icon_obj, dict):
                picked = self._pick_localized({k: v.get("name") for k, v in icon_obj.items() if isinstance(v, dict)})
                icon_name = picked
            elif isinstance(icon_obj, str):
                icon_name = icon_obj

            icon_url = f"{self.repo_base_url}{icon_name}" if icon_name and icon_name.startswith("/") else (
                f"{self.repo_base_url}/{icon_name}" if icon_name else None
            )

            apk_url = None
            apk_sha256 = None
            apk_size = None
            file_name = None
            version_name = None
            version_code = None
            min_sdk = None
            target_sdk = None
            abis: list[str] = []
            if latest_ver:
                finfo = latest_ver.get("file") or {}
                fname = finfo.get("name")
                if fname:
                    file_name = fname.lstrip("/")
                    apk_url = f"{self.repo_base_url}{fname}" if fname.startswith("/") else f"{self.repo_base_url}/{fname}"
                sha = finfo.get("sha256")
                if isinstance(sha, str) and len(sha) == 64:
                    apk_sha256 = sha.lower()
                if isinstance(finfo.get("size"), int):
                    apk_size = finfo["size"]
                manifest = latest_ver.get("manifest") or {}
                version_name = manifest.get("versionName")
                version_code = manifest.get("versionCode")
                uses_sdk = manifest.get("usesSdk") or {}
                min_sdk = uses_sdk.get("minSdkVersion")
                target_sdk = uses_sdk.get("targetSdkVersion")
                nativecode = manifest.get("nativecode") or []
                if isinstance(nativecode, list):
                    abis = [str(a) for a in nativecode]

            raw = {
                "package_name": pkg_name,
                "name": self._pick_localized(meta.get("name")) or pkg_name,
                "summary": self._pick_localized(meta.get("summary")) or "",
                "description": self._pick_localized(meta.get("description")) or "",
                "categories": meta.get("categories") or [],
                "license": meta.get("license"),
                "author": meta.get("authorName"),
                "source_code": meta.get("sourceCode"),
                "website": meta.get("webSite"),
                "icon_url": icon_url,
                "latest_release": {
                    "version_name": version_name,
                    "version_code": version_code,
                    "min_sdk": min_sdk,
                    "target_sdk": target_sdk,
                    "file_name": file_name,
                    "apk_url": apk_url,
                    "sha256": apk_sha256,
                    "size_bytes": apk_size,
                    "abis": abis,
                }
                if latest_ver
                else None,
            }
            candidates.append(
                DiscoveredCandidate(
                    source_type=self.source_type,
                    source_id=pkg_name,
                    url=f"https://f-droid.org/packages/{pkg_name}/",
                    package_name=pkg_name,
                    raw_metadata=raw,
                )
            )
        return candidates

    def parse_index_v1(self, data: dict[str, Any]) -> list[DiscoveredCandidate]:
        apps = data.get("apps") or []
        packages = data.get("packages") or {}
        candidates: list[DiscoveredCandidate] = []
        for app in apps:
            pkg_name = app.get("packageName")
            if not pkg_name:
                continue
            pkg_list = packages.get(pkg_name) or []
            latest = max(pkg_list, key=lambda p: int(p.get("versionCode") or 0), default=None)
            apk_name = latest.get("apkName") if latest else None
            raw = {
                "package_name": pkg_name,
                "name": app.get("name") or pkg_name,
                "summary": app.get("summary") or "",
                "description": app.get("description") or "",
                "categories": app.get("categories") or [],
                "license": app.get("license"),
                "author": app.get("authorName"),
                "source_code": app.get("sourceCode"),
                "website": app.get("webSite"),
                "icon_url": f"{self.repo_base_url}/icons/{app['icon']}" if app.get("icon") else None,
                "latest_release": {
                    "version_name": latest.get("versionName"),
                    "version_code": latest.get("versionCode"),
                    "min_sdk": latest.get("minSdkVersion"),
                    "target_sdk": latest.get("targetSdkVersion"),
                    "file_name": apk_name,
                    "apk_url": f"{self.repo_base_url}/{apk_name}" if apk_name else None,
                    "sha256": latest.get("hash") if latest.get("hashType") == "sha256" else None,
                    "size_bytes": latest.get("size"),
                    "abis": latest.get("nativecode") or [],
                }
                if latest
                else None,
            }
            candidates.append(
                DiscoveredCandidate(
                    source_type=self.source_type,
                    source_id=pkg_name,
                    url=f"https://f-droid.org/packages/{pkg_name}/",
                    package_name=pkg_name,
                    raw_metadata=raw,
                )
            )
        return candidates

    async def discover(
        self, query: str = "", cursor: str | None = None
    ) -> tuple[list[DiscoveredCandidate], str | None]:
        data = await self.load_index()
        candidates = (
            self.parse_index_v2(data) if "packages" in data and isinstance(data["packages"], dict) and "apps" not in data
            else self.parse_index_v1(data)
        )
        if query:
            q = query.lower()
            candidates = [
                c
                for c in candidates
                if q in (c.package_name or "").lower()
                or q in str(c.raw_metadata.get("name", "")).lower()
                or q in str(c.raw_metadata.get("summary", "")).lower()
            ]
        return candidates, None

    async def fetch_metadata(self, source_id: str) -> dict[str, Any]:
        candidates, _ = await self.discover()
        for c in candidates:
            if c.source_id == source_id:
                return c.raw_metadata
        return {}

    async def fetch_releases(self, source_id: str) -> list[dict[str, Any]]:
        meta = await self.fetch_metadata(source_id)
        rel = meta.get("latest_release")
        return [rel] if rel else []

    async def fetch_assets(self, source_id: str) -> list[dict[str, Any]]:
        return await self.fetch_releases(source_id)