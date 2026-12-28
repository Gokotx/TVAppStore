from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any


@dataclass(slots=True)
class DiscoveredCandidate:
    source_type: str
    source_id: str
    url: str
    repo_full_name: str | None = None
    package_name: str | None = None
    raw_metadata: dict[str, Any] = field(default_factory=dict)


class SourceAdapter(ABC):
    """Unified interface for independent catalog discovery sources."""

    source_type: str

    @abstractmethod
    async def discover(self, query: str, cursor: str | None = None) -> tuple[list[DiscoveredCandidate], str | None]:
        """Return discovered candidates and the next pagination cursor (if any)."""

    @abstractmethod
    async def fetch_metadata(self, source_id: str) -> dict[str, Any]:
        """Fetch normalized metadata for a single source entry."""

    @abstractmethod
    async def fetch_releases(self, source_id: str) -> list[dict[str, Any]]:
        """Fetch release history for a single source entry."""

    @abstractmethod
    async def fetch_assets(self, source_id: str) -> list[dict[str, Any]]:
        """Fetch APK asset descriptors for a single source entry."""