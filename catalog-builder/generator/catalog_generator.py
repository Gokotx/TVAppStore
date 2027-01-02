from __future__ import annotations

import hashlib
import json
import os
import tempfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from deduplication.deduplicator import deduplicate_apps
from generator.validator import CatalogValidator
from home_feed import build_home_feed, has_downloadable_apk
from metadata.category_classifier import CategoryClassifier
from storage.models import AppEntry, Catalog, HomeFeed


def compute_content_hash(payload: dict[str, Any]) -> str:
    """Compute canonical SHA-256 over catalog body excluding signature and contentHash."""
    body = {k: v for k, v in payload.items() if k not in ("contentHash", "signature")}
    canonical = json.dumps(body, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    return f"sha256:{hashlib.sha256(canonical).hexdigest()}"


def build_catalog(
    apps: list[AppEntry],
    *,
    catalog_version: int = 1,
    include_t5: bool = False,
    validator: CatalogValidator | None = None,
    classifier: CategoryClassifier | None = None,
    metrics: dict[str, Any] | None = None,
) -> Catalog:
    deduped = deduplicate_apps(apps)
    if not include_t5:
        deduped = [a for a in deduped if a.compatibility.level.value != "T5"]
    # Apps without any downloadable APK asset are not published.
    deduped = [
        app
        for app in deduped
        if has_downloadable_apk(app.model_dump(mode="json", by_alias=True))
    ]

    cats = (classifier or CategoryClassifier()).definitions
    now = datetime.now(timezone.utc)

    app_dicts = [app.model_dump(mode="json", by_alias=True) for app in deduped]
    home_feed = HomeFeed.model_validate(
        build_home_feed(app_dicts, int(now.timestamp() * 1000), metrics=metrics)
    )
    hero_ids = set(home_feed.hero)
    for app in deduped:
        app.featured = app.id in hero_ids
    deduped.sort(key=lambda a: (not a.featured, a.compatibility.level.value, -a.compatibility.score, a.id))

    placeholder = Catalog(
        catalog_version=catalog_version,
        generated_at=now,
        content_hash="sha256:" + "0" * 64,
        categories=cats,
        home_feed=home_feed,
        apps=deduped,
    )
    payload = placeholder.model_dump(mode="json", by_alias=True)
    digest = compute_content_hash(payload)
    catalog = placeholder.model_copy(update={"content_hash": digest})

    final_payload = catalog.model_dump(mode="json", by_alias=True)
    (validator or CatalogValidator()).validate(final_payload)
    return catalog


def write_catalog_atomic(catalog: Catalog, output_path: Path | str) -> Path:
    dest = Path(output_path)
    dest.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(catalog.model_dump(mode="json", by_alias=True), ensure_ascii=False, indent=2)

    fd, tmp_name = tempfile.mkstemp(prefix=".catalog-", suffix=".tmp", dir=str(dest.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(text)
        os.replace(tmp_name, dest)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise
    return dest