"""Unit tests for the MkDocs hook that maps the store images page onto the symlink (STORE-DOCS-001).

`docs/store/images.md` links each image by its real path, `../../fastlane/metadata/android/en-US/
images/...`, so github.com renders it. On the MkDocs site the hook rewrites that prefix to
`images/`, the committed symlink to the same folder, for that page only. While no store image is
committed (STORE-SHOT-016) each image becomes a "not recorded yet" note instead.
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
    "store_images", os.path.join(REPO_ROOT, "hooks", "store_images.py")
)
store_images = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(store_images)


def page(src_uri, docs_dir):
    return SimpleNamespace(
        file=SimpleNamespace(src_uri=src_uri, abs_src_path=os.path.join(docs_dir, src_uri))
    )


class StoreImagesHookTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.docs = self._tmp.name
        self.images = os.path.join(self.docs, "store", "images")
        os.makedirs(os.path.join(self.images, "phoneScreenshots"))

    def tearDown(self):
        self._tmp.cleanup()

    def record(self, relative):
        with open(os.path.join(self.images, relative), "wb") as f:
            f.write(b"png")

    # STORE-DOCS-001: the fastlane paths become the symlinked `images/` paths on the site.
    def test_rewrites_fastlane_paths_on_the_store_images_page(self):
        self.record("phoneScreenshots/1_today.png")
        markdown = (
            "![Today](../../fastlane/metadata/android/en-US/images/phoneScreenshots/1_today.png)\n"
            "![Icon](../../fastlane/metadata/android/en-US/images/icon.png)\n"
        )
        result = store_images.on_page_markdown(markdown, page=page("store/images.md", self.docs))
        self.assertEqual(
            result,
            "![Today](images/phoneScreenshots/1_today.png)\n![Icon](images/icon.png)\n",
        )

    # STORE-DOCS-001: no other page is touched.
    def test_leaves_other_pages_unchanged(self):
        markdown = "`../../fastlane/metadata/android/en-US/images/icon.png`\n![x](a.png)\n"
        result = store_images.on_page_markdown(markdown, page=page("store/captions.md", self.docs))
        self.assertEqual(result, markdown)

    # STORE-DOCS-001 invariant: the rewrite only changes the path prefix, so a renamed or
    # missing file still reaches MkDocs' strict link check under its own name.
    def test_keeps_the_file_name(self):
        self.record("icon.png")
        markdown = "![x](../../fastlane/metadata/android/en-US/images/missing.png)"
        result = store_images.on_page_markdown(markdown, page=page("store/images.md", self.docs))
        self.assertEqual(result, "![x](images/missing.png)")

    # STORE-DOCS-001, STORE-SHOT-016: before the first recording, with no PNG in the folder,
    # every image becomes a note naming its file, so the strict build has no missing image.
    def test_notes_every_image_before_the_first_recording(self):
        markdown = "![Icon](../../fastlane/metadata/android/en-US/images/icon.png)\n"
        result = store_images.on_page_markdown(markdown, page=page("store/images.md", self.docs))
        self.assertEqual(result, "_Not recorded yet: `images/icon.png`_\n")

    # STORE-SHOT-016 invariant: the gate opens only on an empty folder, so one recorded image
    # anywhere under it keeps every link, and a missing one fails the build.
    def test_one_recorded_image_keeps_every_link(self):
        self.record("phoneScreenshots/1_today.png")
        markdown = "![Icon](../../fastlane/metadata/android/en-US/images/icon.png)"
        result = store_images.on_page_markdown(markdown, page=page("store/images.md", self.docs))
        self.assertEqual(result, "![Icon](images/icon.png)")


if __name__ == "__main__":
    unittest.main()
