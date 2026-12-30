"""Recompute the server-side home feed for an existing catalog.

The home page shelves are produced here (catalog-builder) and stored in
`catalog.homeFeed` as ordered app IDs. The Android app only loads that order.
Run this after changing recommendation rules, or as part of refresh/expand:

    python generate_home_feed.py
    python generate_home_feed.py --catalog output/catalog.json --dry-run

It bumps catalogVersion, updates generatedAt/contentHash, validates against
schema/catalog.schema.json and atomically writes catalog.json + bootstrap.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import tempfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

BUILDER_DIR = Path(__file__).resolve().parent
ROOT = BUILDER_DIR.parent
DEFAULT_CATALOG = BUILDER_DIR / "output" / "catalog.json"
DEFAULT_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"

sys.path.insert(0, str(BUILDER_DIR))
from generator.catalog_generator import compute_content_hash  # noqa: E402
from generator.validator import CatalogValidator  # noqa: E402
from home_feed import SHELF_FIELDS, apply_home_feed  # noqa: E402
from recommendation_metrics import DEFAULT_METRICS_PATH, load_recommendation_metrics  # noqa: E402


def write_atomic(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix="." + path.name + "-", suffix=".tmp", dir=str(path.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            handle.write(text)
        os.replace(tmp_name, path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise


def recompute_home_feed(
    catalog: dict[str, Any],
    now: datetime,
    metrics: dict[str, Any] | None = None,
) -> dict[str, Any]:
    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = now.strftime("%Y-%m-%dT%H:%M:%SZ")
    apply_home_feed(catalog, int(now.timestamp() * 1000), metrics=metrics)
    catalog["contentHash"] = compute_content_hash(catalog)
    return catalog


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Recompute catalog homeFeed recommendation shelves")
    parser.add_argument("--catalog", type=Path, default=DEFAULT_CATALOG)
    parser.add_argument("--bootstrap", type=Path, default=DEFAULT_BOOTSTRAP)
    parser.add_argument("--metrics", type=Path, default=DEFAULT_METRICS_PATH, help="Scheme C recommendation metrics sidecar")
    parser.add_argument("--dry-run", action="store_true", help="Validate only; do not write files")
    args = parser.parse_args(argv)

    if not args.catalog.exists():
        print(f"[error] catalog not found: {args.catalog}", file=sys.stderr)
        return 1
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    metrics = load_recommendation_metrics(args.metrics)
    now = datetime.now(timezone.utc)
    recompute_home_feed(catalog, now, metrics)

    try:
        CatalogValidator().validate(catalog)
    except ValueError as exc:
        print(f"[schema] FAILED:\n{exc}", file=sys.stderr)
        return 1

    feed = catalog["homeFeed"]
    shelf_counts = " ".join(f"{field}={len(feed.get(field) or [])}" for field in SHELF_FIELDS)
    if args.dry_run:
        print(f"[dry-run] catalogVersion={catalog['catalogVersion']} {shelf_counts}")
        return 0

    text = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    write_atomic(args.catalog, text)
    write_atomic(args.bootstrap, text)
    print(f"[done] catalogVersion={catalog['catalogVersion']} apps={len(catalog.get('apps') or [])} {shelf_counts}")
    print(f"[done] wrote {args.catalog} and {args.bootstrap}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
