from __future__ import annotations

import hashlib
from pathlib import Path


def compute_local_sha256(file_path: str | Path) -> str:
    """Compute local file fingerprint (NOT a substitute for official/trusted SHA-256)."""
    h = hashlib.sha256()
    with open(file_path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def verify_against_trusted_sha256(file_path: str | Path, trusted_sha256: str | None) -> tuple[str, str]:
    """Return (status, local_sha256) where status is 'verified' | 'mismatch' | 'unverified'."""
    local = compute_local_sha256(file_path)
    if not trusted_sha256:
        return "unverified", local
    if local.lower() == trusted_sha256.lower():
        return "verified", local
    return "mismatch", local