from __future__ import annotations

from discovery.base import DiscoveredCandidate
from discovery.github_search import GitHubSearchAdapter


async def discover_by_topic(
    adapter: GitHubSearchAdapter, topic: str, cursor: str | None = None
) -> tuple[list[DiscoveredCandidate], str | None]:
    """Discover repositories using a GitHub topic filter."""
    clean_topic = topic.strip().lstrip("#")
    return await adapter.discover(f"topic:{clean_topic} language:Kotlin OR language:Java", cursor=cursor)