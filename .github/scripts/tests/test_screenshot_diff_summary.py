"""Unit tests for the screenshot verify's job summary (docs/spec/screenshots.md, SCREENS-004)."""

import importlib.util
import os
import tempfile
import unittest

REPO_ROOT = os.path.dirname(
    os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
)
_spec = importlib.util.spec_from_file_location(
    "screenshot_diff_summary",
    os.path.join(REPO_ROOT, ".github", "scripts", "screenshot_diff_summary.py"),
)
summary_module = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(summary_module)


class ScreenshotDiffSummaryTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = self._tmp.name

    def tearDown(self):
        self._tmp.cleanup()

    def touch(self, *names):
        for name in names:
            with open(os.path.join(self.dir, name), "wb") as f:
                f.write(b"png")

    # SCREENS-004: store images and gallery images are listed apart, each once, by name.
    def test_lists_store_and_gallery_images_apart(self):
        self.touch(
            "1_today_actual.png",
            "1_today_compare.png",
            "featureGraphic_actual.png",
            "today-quiz-dark_actual.png",
            "today-quiz-dark_compare.png",
        )
        text = summary_module.summary(self.dir)
        self.assertIn("### Store images (`fastlane/metadata/android/en-US/images/`)", text)
        self.assertIn("- `1_today`\n", text)
        self.assertIn("- `featureGraphic` (rendered image only)", text)
        self.assertIn("### Screen gallery (`docs/screens/`)", text)
        self.assertIn("- `today-quiz-dark`\n", text)
        self.assertEqual(1, text.count("`today-quiz-dark`"))
        self.assertLess(text.index("Store images"), text.index("Screen gallery"))

    # SCREENS-004: a failure with no image output says the cause is elsewhere.
    def test_says_so_when_no_image_changed(self):
        self.touch("report.json")
        self.assertIn("No store or screen gallery image differs", summary_module.summary(self.dir))
        missing = os.path.join(self.dir, "missing")
        self.assertIn("No store or screen gallery image differs", summary_module.summary(missing))

    # SCREENS-004: a section with no changed image is left out.
    def test_leaves_out_an_empty_section(self):
        self.touch("progress-tab-light_actual.png")
        text = summary_module.summary(self.dir)
        self.assertNotIn("Store images (", text)
        self.assertIn("- `progress-tab-light` (rendered image only)", text)


if __name__ == "__main__":
    unittest.main()
