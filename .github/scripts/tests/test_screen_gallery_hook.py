"""Unit tests for the MkDocs hook of the screen gallery page (docs/spec/screenshots.md).

The page shows each image by its file name beside it. While the gallery's folder holds no PNG
(SCREENS-006), each image becomes a "not recorded yet" note, so `mkdocs build --strict` passes;
once any image is committed the page is left alone (SCREENS-007).
"""

import importlib.util
import os
import tempfile
import unittest
from types import SimpleNamespace

REPO_ROOT = os.path.dirname(
    os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
)
_spec = importlib.util.spec_from_file_location(
    "screen_gallery", os.path.join(REPO_ROOT, "hooks", "screen_gallery.py")
)
screen_gallery = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(screen_gallery)

MARKDOWN = "| ![Today, light](today-quiz-light.png) | ![Today, dark](today-quiz-dark.png) |\n"


class ScreenGalleryHookTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.docs = self._tmp.name
        os.makedirs(os.path.join(self.docs, "screens"))

    def tearDown(self):
        self._tmp.cleanup()

    def page(self, src_uri):
        return SimpleNamespace(
            file=SimpleNamespace(src_uri=src_uri, abs_src_path=os.path.join(self.docs, src_uri))
        )

    # SCREENS-006, SCREENS-007: before the first recording each image becomes a note.
    def test_notes_every_image_before_the_first_recording(self):
        result = screen_gallery.on_page_markdown(MARKDOWN, page=self.page("screens/index.md"))
        self.assertEqual(
            result,
            "| _Not recorded yet: `today-quiz-light.png`_ | _Not recorded yet: `today-quiz-dark.png`_ |\n",
        )

    # SCREENS-006 invariant: one committed image keeps every link, so a missing one fails the
    # strict build.
    def test_one_recorded_image_keeps_every_link(self):
        with open(os.path.join(self.docs, "screens", "today-quiz-light.png"), "wb") as f:
            f.write(b"png")
        result = screen_gallery.on_page_markdown(MARKDOWN, page=self.page("screens/index.md"))
        self.assertEqual(result, MARKDOWN)

    # SCREENS-007: no other page is touched.
    def test_leaves_other_pages_unchanged(self):
        result = screen_gallery.on_page_markdown(MARKDOWN, page=self.page("index.md"))
        self.assertEqual(result, MARKDOWN)


if __name__ == "__main__":
    unittest.main()
