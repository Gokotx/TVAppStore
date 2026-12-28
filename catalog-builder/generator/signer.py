from __future__ import annotations

import base64
from pathlib import Path
from typing import Any

from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import (
    Ed25519PrivateKey,
    Ed25519PublicKey,
)

from generator.catalog_generator import compute_content_hash
from storage.models import Catalog, CatalogSignature


def generate_ed25519_keypair() -> tuple[bytes, bytes]:
    """Return (private_pem, public_pem). Never commit private_pem to the repository."""
    private_key = Ed25519PrivateKey.generate()
    private_pem = private_key.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.NoEncryption(),
    )
    public_pem = private_key.public_key().public_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PublicFormat.SubjectPublicKeyInfo,
    )
    return private_pem, public_pem


def load_private_key(pem_bytes: bytes) -> Ed25519PrivateKey:
    key = serialization.load_pem_private_key(pem_bytes, password=None)
    if not isinstance(key, Ed25519PrivateKey):
        raise TypeError("Expected Ed25519 private key")
    return key


def load_public_key(pem_bytes: bytes) -> Ed25519PublicKey:
    key = serialization.load_pem_public_key(pem_bytes)
    if not isinstance(key, Ed25519PublicKey):
        raise TypeError("Expected Ed25519 public key")
    return key


def sign_catalog(catalog: Catalog, private_pem: bytes, key_id: str = "default-ed25519") -> Catalog:
    payload = catalog.model_dump(mode="json", by_alias=True)
    content_hash = compute_content_hash(payload)
    private_key = load_private_key(private_pem)
    raw_sig = private_key.sign(content_hash.encode("utf-8"))
    sig = CatalogSignature(
        algorithm="ed25519",
        key_id=key_id,
        value=base64.b64encode(raw_sig).decode("ascii"),
    )
    return catalog.model_copy(update={"content_hash": content_hash, "signature": sig})


def verify_catalog_signature(payload: dict[str, Any], public_pem: bytes) -> bool:
    sig_obj = payload.get("signature")
    if not isinstance(sig_obj, dict) or sig_obj.get("algorithm") != "ed25519":
        return False
    sig_b64 = sig_obj.get("value")
    if not isinstance(sig_b64, str):
        return False
    expected_hash = compute_content_hash(payload)
    if payload.get("contentHash") != expected_hash:
        return False
    try:
        public_key = load_public_key(public_pem)
        raw_sig = base64.b64decode(sig_b64, validate=True)
        public_key.verify(raw_sig, expected_hash.encode("utf-8"))
        return True
    except (InvalidSignature, ValueError, TypeError):
        return False


def write_key_file(data: bytes, path: str | Path) -> Path:
    p = Path(path)
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_bytes(data)
    return p