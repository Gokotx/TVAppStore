from __future__ import annotations

import argparse
import asyncio
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

import yaml

from discovery.fdroid_discovery import FDroidAdapter
from discovery.github_client import GitHubClient, GitHubRateLimitError
from discovery.github_search import GitHubSearchAdapter
from storage.database import Database

DEFAULT_DB_PATH = Path(__file__).parent / "data" / "tvappstore.db"
DEFAULT_OUTPUT_PATH = Path(__file__).parent / "output" / "catalog.json"
CONFIG_DIR = Path(__file__).parent / "config"


def build_parser() -> argparse.ArgumentParser:
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--db", type=Path, default=DEFAULT_DB_PATH, help="SQLite database path")
    common.add_argument("--dry-run", action="store_true", help="Print planned actions without writing")

    parser = argparse.ArgumentParser(
        prog="tvappstore-builder",
        description="TVAppStore Catalog Builder CLI",
        parents=[common],
    )

    sub = parser.add_subparsers(dest="command", required=True)

    p_discover = sub.add_parser("discover", parents=[common], help="Discover candidate Android TV apps")
    mode = p_discover.add_mutually_exclusive_group()
    mode.add_argument("--full", action="store_true", help="Run full discovery")
    mode.add_argument("--incremental", action="store_true", help="Run incremental discovery")
    p_discover.add_argument("--source", choices=["all", "github", "fdroid"], default="all")
    p_discover.add_argument("--limit-keywords", type=int, default=2, help="Max keywords per run")

    sub.add_parser("analyze", parents=[common], help="Analyze discovered candidates and APKs")
    sub.add_parser("verify", parents=[common], help="Verify app metadata, links, and checksums")
    sub.add_parser("collect-assets", parents=[common], help="Collect icons, banners, and screenshots")

    p_build = sub.add_parser("build", parents=[common], help="Generate and validate catalog.json")
    p_build.add_argument("--output", type=Path, default=DEFAULT_OUTPUT_PATH)

    p_run = sub.add_parser("run", parents=[common], help="Run full or incremental pipeline")
    rmode = p_run.add_mutually_exclusive_group()
    rmode.add_argument("--full", action="store_true")
    rmode.add_argument("--incremental", action="store_true")

    sub.add_parser("stats", parents=[common], help="Show SQLite database statistics")

    p_review = sub.add_parser("review", parents=[common], help="Inspect or manage review queue")
    p_review.add_argument("--pending", action="store_true", help="List pending apps")

    sub.add_parser("init-db", parents=[common], help="Initialize and migrate the SQLite database")
    return parser


def _save_candidates(db: Database, candidates: list) -> int:
    now = datetime.now(timezone.utc).isoformat()
    inserted = 0
    with db.transaction() as conn:
        for c in candidates:
            cid = f"{c.source_type}:{c.source_id}"
            cur = conn.execute(
                """
                INSERT INTO candidates (id, source_type, source_id, repo_full_name, package_name, url, raw_metadata_json, discovered_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(source_type, source_id) DO UPDATE SET
                    raw_metadata_json = excluded.raw_metadata_json,
                    updated_at = excluded.updated_at
                """,
                (
                    cid,
                    c.source_type,
                    c.source_id,
                    c.repo_full_name,
                    c.package_name,
                    c.url,
                    json.dumps(c.raw_metadata, ensure_ascii=False),
                    now,
                    now,
                ),
            )
            inserted += cur.rowcount
    return inserted


async def _run_discover(db: Database, source: str, limit_keywords: int, dry_run: bool) -> dict:
    keywords_cfg = yaml.safe_load((CONFIG_DIR / "keywords.yaml").read_text(encoding="utf-8"))
    kws = list(keywords_cfg.get("keywords") or [])[: max(1, limit_keywords)]
    summary: dict = {"github": 0, "fdroid": 0, "errors": []}

    if dry_run:
        return {"dryRun": True, "source": source, "plannedKeywords": kws}

    if source in ("all", "github"):
        adapter = GitHubSearchAdapter(GitHubClient())
        for kw in kws:
            try:
                cands, _next_cursor = await adapter.discover(kw)
                _save_candidates(db, cands)
                summary["github"] += len(cands)
            except GitHubRateLimitError as exc:
                summary["errors"].append(str(exc))
                break
            except Exception as exc:
                summary["errors"].append(f"github[{kw}]: {exc}")

    if source in ("all", "fdroid"):
        try:
            fdroid = FDroidAdapter()
            cands, _ = await fdroid.discover("tv")
            _save_candidates(db, cands)
            summary["fdroid"] += len(cands)
        except Exception as exc:
            summary["errors"].append(f"fdroid: {exc}")

    return summary


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)

    if args.command == "init-db":
        if args.dry_run:
            print(f"[dry-run] Would initialize SQLite database at {args.db}")
            return 0
        with Database(args.db) as db:
            applied = db.migrate()
            print(json.dumps({"db": str(args.db), "appliedMigrations": applied}, ensure_ascii=False))
        return 0

    if args.command == "stats":
        with Database(args.db) as db:
            db.migrate()
            print(json.dumps(db.get_stats(), ensure_ascii=False, indent=2))
        return 0

    if args.command == "review":
        with Database(args.db) as db:
            db.migrate()
            rows = db.connection.execute(
                "SELECT id, package_name, name, compat_level, compat_score, review_status FROM apps WHERE review_status = 'pending' ORDER BY compat_score DESC"
            ).fetchall()
            print(json.dumps([dict(r) for r in rows], ensure_ascii=False, indent=2))
        return 0

    if args.command == "discover":
        with Database(args.db) as db:
            db.migrate()
            result = asyncio.run(_run_discover(db, args.source, args.limit_keywords, args.dry_run))
            print(json.dumps(result, ensure_ascii=False, indent=2))
        return 0

    print(
        f"Command '{args.command}' is wired for Phase 1 library modules; run tests or supply analyzed apps via catalog_generator.",
        file=sys.stdout,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())