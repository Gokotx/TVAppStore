from __future__ import annotations

from typing import Any

from discovery.base import DiscoveredCandidate, SourceAdapter
from discovery.github_client import GitHubClient


class GitHubSearchAdapter(SourceAdapter):
    source_type = "github"

    def __init__(self, client: GitHubClient, per_page: int = 30) -> None:
        self.client = client
        self.per_page = min(max(per_page, 1), 100)

    async def discover(
        self, query: str, cursor: str | None = None
    ) -> tuple[list[DiscoveredCandidate], str | None]:
        page = int(cursor) if cursor and cursor.isdigit() else 1
        data, _headers, status = await self.client.get_json(
            "/search/repositories",
            params={
                "q": query,
                "sort": "stars",
                "order": "desc",
                "per_page": self.per_page,
                "page": page,
            },
        )
        if status == 304 or not data:
            return [], None

        items = data.get("items") or []
        candidates: list[DiscoveredCandidate] = []
        for item in items:
            if item.get("archived") or item.get("disabled"):
                continue
            repo_id = str(item["id"])
            candidates.append(
                DiscoveredCandidate(
                    source_type=self.source_type,
                    source_id=repo_id,
                    url=item["html_url"],
                    repo_full_name=item.get("full_name"),
                    raw_metadata={
                        "id": item["id"],
                        "full_name": item.get("full_name"),
                        "name": item.get("name"),
                        "description": item.get("description"),
                        "homepage": item.get("homepage"),
                        "html_url": item.get("html_url"),
                        "language": item.get("language"),
                        "topics": item.get("topics") or [],
                        "license": (item.get("license") or {}).get("spdx_id"),
                        "stargazers_count": item.get("stargazers_count"),
                        "forks_count": item.get("forks_count"),
                        "watchers_count": item.get("watchers_count"),
                        "open_issues_count": item.get("open_issues_count"),
                        "pushed_at": item.get("pushed_at"),
                        "default_branch": item.get("default_branch"),
                        "owner": (item.get("owner") or {}).get("login"),
                    },
                )
            )

        total_count = int(data.get("total_count") or 0)
        # GitHub Search API caps results at 1000
        next_cursor = (
            str(page + 1)
            if items and page * self.per_page < min(total_count, 1000)
            else None
        )
        return candidates, next_cursor

    async def fetch_metadata(self, source_id: str) -> dict[str, Any]:
        path = f"/repos/{source_id}" if "/" in source_id else f"/repositories/{source_id}"
        data, _headers, _status = await self.client.get_json(path)
        return data or {}

    async def fetch_releases(self, source_id: str) -> list[dict[str, Any]]:
        path = (
            f"/repos/{source_id}/releases"
            if "/" in source_id
            else f"/repositories/{source_id}/releases"
        )
        data, _headers, _status = await self.client.get_json(path, params={"per_page": 10})
        return data if isinstance(data, list) else []

    async def fetch_assets(self, source_id: str) -> list[dict[str, Any]]:
        releases = await self.fetch_releases(source_id)
        assets: list[dict[str, Any]] = []
        for rel in releases:
            for asset in rel.get("assets") or []:
                assets.append(
                    {
                        "release_tag": rel.get("tag_name"),
                        "release_name": rel.get("name"),
                        "published_at": rel.get("published_at"),
                        "prerelease": bool(rel.get("prerelease", False)),
                        "html_url": rel.get("html_url"),
                        "body": rel.get("body"),
                        "name": asset.get("name"),
                        "size": asset.get("size"),
                        "browser_download_url": asset.get("browser_download_url"),
                        "content_type": asset.get("content_type"),
                        "digest": asset.get("digest"),
                    }
                )
        return assets