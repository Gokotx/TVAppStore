from __future__ import annotations

import unittest

from analyzer.source_tv_analyzer import scan_source_snippets


class TestPhase5SourceAnalyzer(unittest.TestCase):
    def test_detects_dpad_and_compose_for_tv(self) -> None:
        files = {
            "HomeScreen.kt": "import androidx.tv.material3.Card\n// KeyEvent.KEYCODE_DPAD_CENTER",
            "activity_main.xml": '<View android:focusable="true" android:nextFocusDown="@+id/list" />',
        }
        ev = scan_source_snippets(files)
        self.assertTrue(ev.has_dpad_evidence)
        self.assertTrue(ev.has_tv_ui_evidence)
        self.assertEqual(ev.touch_gesture_hits, [])

    def test_detects_touch_gesture_dependency(self) -> None:
        files = {"CanvasView.kt": "val detector = ScaleGestureDetector(context, listener)"}
        ev = scan_source_snippets(files)
        self.assertFalse(ev.has_dpad_evidence)
        self.assertEqual(len(ev.touch_gesture_hits), 1)