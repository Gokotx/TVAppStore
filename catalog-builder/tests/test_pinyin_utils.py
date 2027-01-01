from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from pinyin_utils import derive_pinyin_fields, ensure_pinyin_fields, fill_catalog_pinyin  # noqa: E402


class TestPinyinUtils(unittest.TestCase):
    def test_chinese_name_generates_concatenated_pinyin_and_initials(self) -> None:
        self.assertEqual(derive_pinyin_fields("童年游戏厅"), ("tongnianyouxiting", "tnyxt"))

    def test_mixed_chinese_and_ascii_preserves_word_initials(self) -> None:
        self.assertEqual(derive_pinyin_fields("哔哩哔哩TV版"), ("bilibilitvban", "blbltb"))
        self.assertEqual(derive_pinyin_fields("TV Bro"), ("tvbro", "tb"))

    def test_empty_name_stays_empty(self) -> None:
        self.assertEqual(derive_pinyin_fields(""), ("", ""))
        self.assertEqual(derive_pinyin_fields(None), ("", ""))

    def test_ensure_only_fills_missing_fields(self) -> None:
        curated = {"id": "bilibili-tv", "name": "哔哩哔哩TV版", "pinyin": "bilibili tv ban", "pinyinInitials": "blbltv"}
        self.assertFalse(ensure_pinyin_fields(curated))
        self.assertEqual(curated["pinyin"], "bilibili tv ban")
        self.assertEqual(curated["pinyinInitials"], "blbltv")

        missing = {"id": "childhood-arcade", "name": "童年游戏厅", "pinyin": "", "pinyinInitials": ""}
        self.assertTrue(ensure_pinyin_fields(missing))
        self.assertEqual(missing["pinyin"], "tongnianyouxiting")
        self.assertEqual(missing["pinyinInitials"], "tnyxt")

        partial = {"id": "x", "name": "电视直播", "pinyin": "", "pinyinInitials": "dszb"}
        self.assertTrue(ensure_pinyin_fields(partial))
        self.assertEqual(partial["pinyin"], "dianshizhibo")
        self.assertEqual(partial["pinyinInitials"], "dszb")

    def test_fill_catalog_reports_changed_ids(self) -> None:
        catalog = {
            "apps": [
                {"id": "ok", "name": "Kodi", "pinyin": "kodi", "pinyinInitials": "kd"},
                {"id": "childhood-arcade", "name": "童年游戏厅", "pinyin": "", "pinyinInitials": ""},
            ]
        }
        self.assertEqual(fill_catalog_pinyin(catalog), ["childhood-arcade"])
        self.assertEqual(catalog["apps"][1]["pinyin"], "tongnianyouxiting")
        self.assertEqual(catalog["apps"][1]["pinyinInitials"], "tnyxt")
        self.assertEqual(fill_catalog_pinyin(catalog), [])


if __name__ == "__main__":
    unittest.main()
