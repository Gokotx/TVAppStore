from __future__ import annotations

from datetime import datetime
from enum import Enum
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field


def to_camel(snake: str) -> str:
    parts = snake.split("_")
    return parts[0] + "".join(word.capitalize() for word in parts[1:])


class CamelModel(BaseModel):
    model_config = ConfigDict(
        alias_generator=to_camel,
        populate_by_name=True,
        extra="forbid",
    )


class CompatibilityLevel(str, Enum):
    T1 = "T1"  # Native TV
    T2 = "T2"  # TV Optimized
    T3 = "T3"  # TV Runnable
    T4 = "T4"  # Unverified
    T5 = "T5"  # Incompatible


class ReviewStatus(str, Enum):
    PENDING = "pending"
    APPROVED = "approved"
    REJECTED = "rejected"
    DEFERRED = "deferred"


class EvidenceMethod(str, Enum):
    MANIFEST = "manifest"
    STATIC_SOURCE = "static_source"
    APK_ANALYSIS = "apk_analysis"
    README = "readme"
    METADATA = "metadata"
    RUNTIME_TEST = "runtime_test"
    MANUAL_REVIEW = "manual_review"


class SourceType(str, Enum):
    GITHUB = "github"
    FDROID = "fdroid"
    OFFICIAL_WEBSITE = "official_website"
    OTHER = "other"


class TrustLevel(str, Enum):
    OFFICIAL = "official"
    VERIFIED_REPO = "verified_repo"
    COMMUNITY = "community"
    MIRROR = "mirror"


class AssetSourceType(str, Enum):
    GITHUB_RELEASE = "github_release"
    FDROID = "fdroid"
    OFFICIAL_WEBSITE = "official_website"
    MIRROR = "mirror"
    OTHER = "other"


class CategoryDefinition(CamelModel):
    id: str = Field(min_length=1)
    name: str = Field(min_length=1)
    name_en: str = Field(min_length=1)
    order: int = 0


class Collection(CamelModel):
    id: str = Field(min_length=1)
    title: str = Field(min_length=1)
    subtitle: str | None = None
    app_ids: list[str] = Field(default_factory=list)


class CategoryAssignment(CamelModel):
    id: str = Field(min_length=1)
    confidence: float = Field(ge=0.0, le=1.0)
    is_primary: bool = False
    source: Literal["rule", "fdroid", "manual"] = "rule"


class PopularityInfo(CamelModel):
    stars: int | None = Field(default=None, ge=0)
    forks: int | None = Field(default=None, ge=0)
    watchers: int | None = Field(default=None, ge=0)
    open_issues: int | None = Field(default=None, ge=0)
    downloads: int | None = Field(default=None, ge=0)


class CompatibilityEvidence(CamelModel):
    code: str | None = None
    content: str = Field(min_length=1)
    source: str = Field(min_length=1)
    method: EvidenceMethod
    confidence: float = Field(ge=0.0, le=1.0)
    detected_at: datetime


class BlockingReason(CamelModel):
    code: str = Field(min_length=1)
    message: str = Field(min_length=1)
    source: str | None = None


class CompatibilityReport(CamelModel):
    level: CompatibilityLevel = CompatibilityLevel.T4
    score: int = Field(default=0, ge=0, le=100)
    confidence: float = Field(default=0.0, ge=0.0, le=1.0)
    summary: str | None = None
    evidence: list[CompatibilityEvidence] = Field(default_factory=list)
    negative_evidence: list[CompatibilityEvidence] = Field(default_factory=list)
    unknown_evidence: list[CompatibilityEvidence] = Field(default_factory=list)
    blocking_reasons: list[BlockingReason] = Field(default_factory=list)
    verified_on_device: bool = False


class SourceRef(CamelModel):
    type: SourceType
    source_id: str = Field(min_length=1)
    url: str = Field(min_length=1)
    repo_full_name: str | None = None
    trust_level: TrustLevel
    last_fetched_at: datetime | None = None


class ApkAsset(CamelModel):
    url: str = Field(min_length=1)
    file_name: str = Field(min_length=1)
    size_bytes: int | None = Field(default=None, ge=0)
    download_count: int | None = Field(default=None, ge=0)
    abis: list[Literal["arm64-v8a", "armeabi-v7a", "x86_64", "x86", "universal"]] = Field(
        default_factory=list
    )
    min_sdk: int | None = Field(default=None, ge=1)
    target_sdk: int | None = Field(default=None, ge=1)
    sha256: str | None = None
    local_sha256: str | None = None
    signing_cert_sha256: str | None = None
    is_split_apk: bool = False
    has_tv_banner: bool | None = None
    source_type: AssetSourceType


class ReleaseInfo(CamelModel):
    version_name: str = Field(min_length=1)
    version_code: int | None = Field(default=None, ge=0)
    published_at: datetime | None = None
    changelog: str | None = None
    prerelease: bool = False
    release_url: str | None = None
    assets: list[ApkAsset] = Field(default_factory=list)


class MediaAsset(CamelModel):
    url: str = Field(min_length=1)
    source: str | None = None
    license: str | None = None
    width: int | None = Field(default=None, ge=1)
    height: int | None = Field(default=None, ge=1)


class MediaAssets(CamelModel):
    icon: str | None = None
    tile: str | None = None
    banner: str | None = None
    hero: str | None = None
    screenshots: list[MediaAsset] = Field(default_factory=list)


class AppEntry(CamelModel):
    id: str = Field(min_length=2, max_length=128)
    package_name: str = Field(min_length=3)
    name: str = Field(min_length=1)
    name_en: str | None = None
    summary: str = ""
    summary_en: str | None = None
    description: str = ""
    description_en: str | None = None
    developer: str | None = None
    website: str | None = None
    repository: str | None = None
    license: str | None = None
    version_name: str | None = None
    categories: list[CategoryAssignment] = Field(default_factory=list)
    tags: list[str] = Field(default_factory=list)
    pinyin: str = ""
    pinyin_initials: str = ""
    popularity: PopularityInfo = Field(default_factory=PopularityInfo)
    compatibility: CompatibilityReport = Field(default_factory=CompatibilityReport)
    sources: list[SourceRef] = Field(default_factory=list)
    releases: list[ReleaseInfo] = Field(default_factory=list)
    media: MediaAssets = Field(default_factory=MediaAssets)
    featured: bool = False
    review_status: ReviewStatus = ReviewStatus.PENDING
    updated_at: datetime | None = None


class HomeFeed(CamelModel):
    algorithm: str | None = None
    generated_at: datetime | None = None
    hero: list[str] = Field(default_factory=list)
    editorial: list[str] = Field(default_factory=list)
    charts: list[str] = Field(default_factory=list)
    media: list[str] = Field(default_factory=list)
    tools: list[str] = Field(default_factory=list)
    all: list[str] = Field(default_factory=list)


class CatalogSignature(CamelModel):
    algorithm: Literal["ed25519", "ecdsa-p256-sha256"]
    key_id: str = Field(min_length=1)
    value: str = Field(min_length=1)


class Catalog(CamelModel):
    schema_version: Literal[1] = 1
    catalog_version: int = Field(ge=1)
    generated_at: datetime
    content_hash: str = Field(pattern=r"^sha256:[a-fA-F0-9]{64}$")
    signature: CatalogSignature | None = None
    categories: list[CategoryDefinition] = Field(default_factory=list)
    featured_collections: list[Collection] = Field(default_factory=list)
    home_feed: HomeFeed | None = None
    apps: list[AppEntry] = Field(default_factory=list)