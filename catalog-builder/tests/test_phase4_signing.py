from __future__ import annotations

import unittest
from datetime import datetime, timezone

from generator.catalog_generator import build_catalog
from generator.signer import (
    generate_ed25519_keypair,
    sign_catalog,
    verify_catalog_signature,
)
from storage.models import ApkAsset, AppEntry, AssetSourceType, ReleaseInfo


class TestPhase4Signing(unittest.TestCase):
    def _build_sample(self):
        app = AppEntry(
            id="sig-test-app",
            package_name="com.example.sigtest",
            name="签名测试应用",
            summary="Fixture for Ed25519 signing test",
            updated_at=datetime(2026, 12, 28, tzinfo=timezone.utc),
            releases=[
                ReleaseInfo(
                    version_name="1.0",
                    assets=[
                        ApkAsset(
                            url="https://example.com/sig-test-app.apk",
                            file_name="sig-test-app.apk",
                            source_type=AssetSourceType.GITHUB_RELEASE,
                        )
                    ],
                )
            ],
        )
        return build_catalog([app], catalog_version=2)

    def test_sign_and_verify_valid_catalog(self) -> None:
        priv, pub = generate_ed25519_keypair()
        signed = sign_catalog(self._build_sample(), priv, key_id="test-key-1")
        payload = signed.model_dump(mode="json", by_alias=True)
        self.assertTrue(verify_catalog_signature(payload, pub))

    def test_tampered_app_rejected(self) -> None:
        priv, pub = generate_ed25519_keypair()
        signed = sign_catalog(self._build_sample(), priv)
        payload = signed.model_dump(mode="json", by_alias=True)
        payload["apps"][0]["name"] = "被篡改的名字"
        self.assertFalse(verify_catalog_signature(payload, pub))

    def test_wrong_public_key_rejected(self) -> None:
        priv1, _pub1 = generate_ed25519_keypair()
        _priv2, pub2 = generate_ed25519_keypair()
        signed = sign_catalog(self._build_sample(), priv1)
        payload = signed.model_dump(mode="json", by_alias=True)
        self.assertFalse(verify_catalog_signature(payload, pub2))