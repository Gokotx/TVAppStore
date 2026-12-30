from __future__ import annotations

import asyncio
import os
from typing import Any
from urllib.parse import urlsplit

import httpx


class GitHubRateLimitError(RuntimeError):
    def __init__(self, message: str, reset_at: int | None = None) -> None:
        super().__init__(message)
        self.reset_at = reset_at


class GitHubClient:
    """Thin async HTTP client for GitHub REST API with timeout, retry, and rate-limit awareness."""

    def __init__(
        self,
        api_base: str = "https://api.github.com",
        token: str | None = None,
        timeout_seconds: float = 15.0,
        max_retries: int = 3,
        transport: httpx.AsyncBaseTransport | None = None,
    ) -> None:
        self.api_base = api_base.rstrip("/")
        self.token = token or os.getenv("GH_TOKEN") or os.getenv("GITHUB_TOKEN")
        self.timeout_seconds = timeout_seconds
        self.max_retries = max_retries
        self._transport = transport

    def _headers(self, etag: str | None = None) -> dict[str, str]:
        headers = {
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "TVAppStore-CatalogBuilder/0.1",
        }
        if self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        if etag:
            headers["If-None-Match"] = etag
        return headers

    def _resolve_url(self, path: str) -> str:
        """Resolve [path] against the configured API base and reject foreign hosts.

        Authorization is attached to every request, so absolute URLs are only
        allowed when they target the same HTTPS API host as api_base.
        """
        raw = str(path or "").strip()
        if raw.lower().startswith(("http://", "https://")):
            candidate = urlsplit(raw)
            base = urlsplit(self.api_base)
            if candidate.scheme.lower() != "https" or candidate.hostname != base.hostname:
                raise ValueError(
                    "GitHubClient refuses to send credentials to a non-API host: "
                    f"{candidate.scheme}://{candidate.hostname}"
                )
            return raw
        return f"{self.api_base}{raw if raw.startswith('/') else '/' + raw}"

    async def get_json(
        self,
        path: str,
        params: dict[str, Any] | None = None,
        etag: str | None = None,
    ) -> tuple[Any | None, dict[str, str], int]:
        url = self._resolve_url(path)
        last_exc: Exception | None = None

        async with httpx.AsyncClient(
            timeout=self.timeout_seconds,
            transport=self._transport,
            follow_redirects=True,
        ) as client:
            for attempt in range(self.max_retries):
                try:
                    resp = await client.get(url, params=params, headers=self._headers(etag=etag))
                    headers = dict(resp.headers)
                    if resp.status_code == 304:
                        return None, headers, 304
                    if resp.status_code in (403, 429):
                        remaining = resp.headers.get("x-ratelimit-remaining")
                        reset_raw = resp.headers.get("x-ratelimit-reset")
                        reset_at = int(reset_raw) if reset_raw and reset_raw.isdigit() else None
                        if remaining == "0" or resp.status_code == 429:
                            raise GitHubRateLimitError(
                                f"GitHub rate limit reached (status={resp.status_code}, reset={reset_at})",
                                reset_at=reset_at,
                            )
                    if resp.status_code >= 500:
                        last_exc = httpx.HTTPStatusError(
                            f"GitHub server error {resp.status_code}",
                            request=resp.request,
                            response=resp,
                        )
                        if attempt < self.max_retries - 1:
                            await asyncio.sleep(0.5 * (2**attempt))
                            continue
                    resp.raise_for_status()
                    return resp.json(), headers, resp.status_code
                except GitHubRateLimitError:
                    raise
                except (httpx.TimeoutException, httpx.NetworkError) as exc:
                    last_exc = exc
                    if attempt < self.max_retries - 1:
                        await asyncio.sleep(0.5 * (2**attempt))
                        continue
            if last_exc:
                raise last_exc
            raise RuntimeError(f"Failed to fetch {url}")