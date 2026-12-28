from __future__ import annotations

import sqlite3
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Iterator

MIGRATIONS_DIR = Path(__file__).parent / "migrations"


class Database:
    """SQLite database wrapper with ordered SQL migrations."""

    def __init__(self, db_path: str | Path) -> None:
        self.db_path = str(db_path)
        if self.db_path != ":memory:":
            Path(self.db_path).parent.mkdir(parents=True, exist_ok=True)
        self._conn = sqlite3.connect(self.db_path)
        self._conn.row_factory = sqlite3.Row
        self._conn.execute("PRAGMA foreign_keys = ON;")
        if self.db_path != ":memory:":
            self._conn.execute("PRAGMA journal_mode = WAL;")

    def close(self) -> None:
        self._conn.close()

    def __enter__(self) -> Database:
        return self

    def __exit__(self, exc_type, exc_val, exc_tb) -> None:
        self.close()

    @contextmanager
    def transaction(self) -> Iterator[sqlite3.Connection]:
        try:
            yield self._conn
            self._conn.commit()
        except Exception:
            self._conn.rollback()
            raise

    @property
    def connection(self) -> sqlite3.Connection:
        return self._conn

    def migrate(self) -> list[int]:
        self._conn.execute(
            """
            CREATE TABLE IF NOT EXISTS schema_migrations (
                version INTEGER PRIMARY KEY,
                applied_at TEXT NOT NULL
            )
            """
        )
        applied_rows = self._conn.execute(
            "SELECT version FROM schema_migrations"
        ).fetchall()
        applied = {int(row["version"]) for row in applied_rows}

        newly_applied: list[int] = []
        for path in sorted(MIGRATIONS_DIR.glob("*.sql")):
            prefix = path.stem.split("_", 1)[0]
            if not prefix.isdigit():
                continue
            version = int(prefix)
            if version in applied:
                continue
            sql = path.read_text(encoding="utf-8")
            with self.transaction() as conn:
                conn.executescript(sql)
                conn.execute(
                    "INSERT INTO schema_migrations (version, applied_at) VALUES (?, ?)",
                    (version, datetime.now(timezone.utc).isoformat()),
                )
            newly_applied.append(version)
        return newly_applied

    def list_tables(self) -> list[str]:
        rows = self._conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' ORDER BY name"
        ).fetchall()
        return [str(r["name"]) for r in rows]

    def get_stats(self) -> dict[str, int]:
        def count(table: str) -> int:
            return int(self._conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0])

        return {
            "candidates": count("candidates"),
            "apps": count("apps"),
            "releases": count("releases"),
            "apk_assets": count("apk_assets"),
            "pending_review": int(
                self._conn.execute(
                    "SELECT COUNT(*) FROM apps WHERE review_status = 'pending'"
                ).fetchone()[0]
            ),
        }