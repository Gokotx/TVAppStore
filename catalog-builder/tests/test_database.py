from __future__ import annotations

import unittest

from storage.database import Database


class TestDatabase(unittest.TestCase):
    def test_migration_creates_core_tables_and_fts5(self) -> None:
        with Database(":memory:") as db:
            applied = db.migrate()
            self.assertEqual(applied, [1])

            tables = set(db.list_tables())
            expected = {
                "schema_migrations",
                "sources",
                "search_cursors",
                "candidates",
                "apps",
                "app_sources",
                "categories",
                "app_categories",
                "tags",
                "app_tags",
                "releases",
                "apk_assets",
                "screenshots",
                "compatibility_evidence",
                "review_decisions",
                "catalog_meta",
                "apps_fts",
            }
            self.assertTrue(expected.issubset(tables))

            # Migrations must be idempotent
            self.assertEqual(db.migrate(), [])

    def test_fts5_search_chinese_and_pinyin(self) -> None:
        with Database(":memory:") as db:
            db.migrate()
            with db.transaction() as conn:
                conn.execute(
                    """
                    INSERT INTO apps_fts (app_id, name, name_en, pinyin, pinyin_initials, package_name, developer, summary, tags)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        "demo-app",
                        "银河播放器",
                        "Galaxy Player",
                        "yinhebofangqi",
                        "yhbfq",
                        "com.example.galaxy",
                        "Example Dev",
                        "TV video player",
                        "video iptv",
                    ),
                )
            rows = db.connection.execute(
                "SELECT app_id FROM apps_fts WHERE apps_fts MATCH ?",
                ("yhbfq",),
            ).fetchall()
            self.assertEqual([r["app_id"] for r in rows], ["demo-app"])

            stats = db.get_stats()
            self.assertEqual(stats["apps"], 0)
            self.assertEqual(stats["candidates"], 0)