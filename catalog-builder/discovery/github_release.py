from __future__ import annotations

from typing import Any

from discovery.github_client import GitHubClient


async def fetch_repo_releases(
    client: GitHubClient, repo_full_name: str, per_page: int = 10
) -> list[dict[str, Any]]:
    data, _headers, _status = await client.get_json(
        f"/repos/{repo_full_name}/releases", params={"per_page": per_page}
    )
    return data if isinstance(data, list) else []