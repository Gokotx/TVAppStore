"""Validate and publish a candidate catalog to the Android bootstrap asset.

This is the only step that writes the client-facing bootstrap catalog in the
automation pipeline. It validates schema/contentHash, refuses version rollback
and suspicious app-count drops, and performs a no-op when the candidate content
matches the currently published catalog.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import tempfile
from pathlib import Path
from typing import Any

BUILDER_DIR = Path(__file__).resolve().parent
if str(BUILDER_DIR) not in sys.path:
    sys.path.insert(0, str(BUILDER_DIR))

from catalog_guard import (  # noqa: E402
    DEFAULT_MAX_APP_DROP_RATIO,
    catalog_content_fingerprint,
    prune_legacy_baseline_apps,
    validate_publish_candidate,
)
from download_stats import MIN_DOWNLOADS  # noqa: E402

ROOT = BUILDER_DIR.parent
DEFAULT_CANDIDATE = BUILDER_DIR / "output" / "catalog.json"
DEFAULT_BASELINE = BUILDER_DIR / "output" / "baseline_catalog.json"
DEFAULT_BOOTSTRAP = ROOT / "android-app" / "app" / "src" / "main" / "assets" / "bootstrap_catalog.json"


def write_atomic(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix="." + path.name + "-", suffix=".tmp", dir=str(path.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)
        os.replace(tmp_name, path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise


def load_json(path: Path) -> dict[str, Any] | None:
    if not path.exists():
        return None
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as exc:
        print(f"[publish] cannot read {path}: {exc}", file=sys.stderr)
        return None
    return data if isinstance(data, dict) else None


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Guarded catalog publication")
    parser.add_argument("--candidate", type=Path, default=DEFAULT_CANDIDATE)
    parser.add_argument("--baseline", type=Path, default=DEFAULT_BASELINE)
    parser.add_argument("--bootstrap", type=Path, default=DEFAULT_BOOTSTRAP)
    parser.add_argument("--max-drop-ratio", type=float, default=DEFAULT_MAX_APP_DROP_RATIO)
    parser.add_argument(
        "--allow-legacy-baseline-prune",
        action="store_true",
        help=(
            "One-time cold-start migration: remove legacy baseline apps below the "
            "download threshold before count-drop validation, allowing only that drop"
        ),
    )
    parser.add_argument("--dry-run", action="store_true", help="Validate but do not write the bootstrap catalog")
    args = parser.parse_args(argv)

    if not args.candidate.exists():
        print(f"[publish] candidate not found: {args.candidate}")
        return 1
    candidate = load_json(args.candidate)
    if candidate is None:
        return 1
    baseline: dict[str, Any] = {}
    if args.baseline.exists():
        loaded = load_json(args.baseline)
        if loaded is None:
            return 1
        baseline = loaded
    else:
        print(f"[publish] warning: baseline not found: {args.baseline}")

    published_fingerprint = catalog_content_fingerprint(baseline) if baseline else None
    if args.allow_legacy_baseline_prune and baseline:
        original_baseline_apps = len(baseline.get("apps") or [])
        baseline, legacy_pruned = prune_legacy_baseline_apps(baseline)
        cleaned_baseline_apps = len(baseline.get("apps") or [])
        if legacy_pruned:
            print(
                f"[publish] one-time migration: pruned {legacy_pruned} legacy baseline apps "
                f"below {MIN_DOWNLOADS} downloads ({original_baseline_apps} -> "
                f"{cleaned_baseline_apps}); allowing this baseline-cleanup drop only"
            )
        else:
            print("[publish] one-time migration: no legacy baseline apps below threshold to prune")

    if baseline and published_fingerprint == catalog_content_fingerprint(candidate):
        print(
            "[publish] catalog content unchanged "
            f"(baseline version={baseline.get('catalogVersion')}); skipping publication"
        )
        return 0

    issues = validate_publish_candidate(
        candidate,
        baseline,
        max_drop_ratio=args.max_drop_ratio,
    )
    if issues:
        print("[publish] refused unsafe candidate:", file=sys.stderr)
        for issue in issues[:50]:
            print(f"  - {issue}", file=sys.stderr)
        if len(issues) > 50:
            print(f"  ... and {len(issues) - 50} more", file=sys.stderr)
        return 1

    apps = candidate.get("apps") or []
    print(
        f"[publish] validated catalogVersion={candidate.get('catalogVersion')} "
        f"apps={len(apps)} baselineApps={len(baseline.get('apps') or [])} "
        f"baselineVersion={baseline.get('catalogVersion')}"
    )
    if args.dry_run:
        print("[publish] dry-run: bootstrap catalog not written")
        return 0

    text = json.dumps(candidate, ensure_ascii=False, indent=2) + "\n"
    write_atomic(args.bootstrap, text)
    print(f"[publish] wrote {args.bootstrap}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
