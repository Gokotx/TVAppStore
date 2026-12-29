from __future__ import annotations

import hashlib
import json
import unittest
from datetime import datetime, timezone
from pathlib import Path

import yaml

from generator.validator import CatalogValidator
from storage.models import (
    ApkAsset,
    AppEntry,
    AssetSourceType,
    Catalog,
    CategoryAssignment,
    CompatibilityEvidence,
    CompatibilityLevel,
    CompatibilityReport,
    EvidenceMethod,
    ReleaseInfo,
    SourceRef,
    SourceType,
    TrustLevel,
)


class TestSchemaAndModels(unittest.TestCase):
    def setUp(self) -> None:
        self.validator = CatalogValidator()

    def _sample_catalog(self) -> Catalog:
        now = datetime(2026, 12, 28, 0, 0, 0, tzinfo=timezone.utc)
        # Explicit test fixture (NOT real crawled data)
        app = AppEntry(
            id="example-tv-player",
            package_name="com.example.tvplayer",
            name="示例电视播放器",
            name_en="Example TV Player",
            summary="测试夹具：用于校验目录 Schema 与模型序列化",
            pinyin="shilidianshibofangqi",
            pinyin_initials="sldsbfq",
            categories=[
                CategoryAssignment(id="video-player", confidence=0.95, is_primary=True, source="rule")
            ],
            tags=["test-fixture", "video"],
            compatibility=CompatibilityReport(
                level=CompatibilityLevel.T2,
                score=78,
                confidence=0.75,
                evidence=[
                    CompatibilityEvidence(
                        code="LEANBACK_LAUNCHER",
                        content="Manifest declares CATEGORY_LEANBACK_LAUNCHER (fixture)",
                        source="fixture",
                        method=EvidenceMethod.MANIFEST,
                        confidence=0.9,
                        detected_at=now,
                    )
                ],
                unknown_evidence=[
                    CompatibilityEvidence(
                        code="RUNTIME_NOT_VERIFIED",
                        content="Not yet verified on physical Android TV hardware",
                        source="fixture",
                        method=EvidenceMethod.RUNTIME_TEST,
                        confidence=1.0,
                        detected_at=now,
                    )
                ],
            ),
            sources=[
                SourceRef(
                    type=SourceType.GITHUB,
                    source_id="12345",
                    url="https://github.com/example/tvplayer",
                    repo_full_name="example/tvplayer",
                    trust_level=TrustLevel.VERIFIED_REPO,
                    last_fetched_at=now,
                )
            ],
            releases=[
                ReleaseInfo(
                    version_name="1.0.0",
                    version_code=100,
                    published_at=now,
                    assets=[
                        ApkAsset(
                            url="https://github.com/example/tvplayer/releases/download/v1.0.0/app-arm64.apk",
                            file_name="app-arm64.apk",
                            size_bytes=12345678,
                            abis=["arm64-v8a"],
                            min_sdk=26,
                            target_sdk=34,
                            sha256=None,  # Must stay null when source does not provide it
                            is_split_apk=False,
                            source_type=AssetSourceType.GITHUB_RELEASE,
                        )
                    ],
                )
            ],
            featured=True,
            updated_at=now,
        )
        digest = hashlib.sha256(b"fixture").hexdigest()
        return Catalog(
            catalog_version=1,
            generated_at=now,
            content_hash=f"sha256:{digest}",
            apps=[app],
        )

    def test_valid_catalog_passes_schema(self) -> None:
        catalog = self._sample_catalog()
        payload = catalog.model_dump(mode="json", by_alias=True)
        self.assertIsNone(payload["apps"][0]["releases"][0]["assets"][0]["sha256"])
        self.validator.validate(payload)

    def test_download_fields_validate_and_reject_negative(self) -> None:
        payload = self._sample_catalog().model_dump(mode="json", by_alias=True)
        payload["apps"][0]["popularity"]["downloads"] = 123
        payload["apps"][0]["releases"][0]["assets"][0]["downloadCount"] = 45
        self.validator.validate(payload)
        payload["apps"][0]["popularity"]["downloads"] = -1
        self.assertTrue(len(self.validator.iter_errors(payload)) > 0)

    def test_invalid_compatibility_level_rejected(self) -> None:
        payload = self._sample_catalog().model_dump(mode="json", by_alias=True)
        payload["apps"][0]["compatibility"]["level"] = "T9"
        errors = self.validator.iter_errors(payload)
        self.assertTrue(len(errors) > 0)

    def test_invalid_content_hash_rejected(self) -> None:
        payload = self._sample_catalog().model_dump(mode="json", by_alias=True)
        payload["contentHash"] = "md5:1234"
        with self.assertRaises(ValueError):
            self.validator.validate(payload)

    def test_config_yaml_files_load(self) -> None:
        config_dir = Path(__file__).resolve().parents[1] / "config"
        for name in ("keywords.yaml", "categories.yaml", "sources.yaml", "scoring.yaml"):
            data = yaml.safe_load((config_dir / name).read_text(encoding="utf-8"))
            self.assertIsInstance(data, dict)
            self.assertTrue(len(data) > 0)

        scoring = yaml.safe_load((config_dir / "scoring.yaml").read_text(encoding="utf-8"))
        self.assertEqual(sum(scoring["weights"].values()), 100)