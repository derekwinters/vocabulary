"""MkDocs hook for the store images page (docs/spec/store-listing.md, STORE-DOCS-001).

`docs/store/images.md` links each image by its real path, `../../fastlane/metadata/android/en-US/
images/...`, so github.com's Markdown view renders the committed files. Those paths are outside
`docs_dir`, so for the site this hook rewrites the prefix to `images/`, the committed symlink
`docs/store/images` to the same folder, in that page's Markdown only. MkDocs follows the symlink,
writes the files themselves into the built site, and `--strict` still fails on a missing image.

Before the first recording no store image is committed at all (STORE-SHOT-016); while the
symlinked folder holds no PNG, each image on the page becomes a short "not recorded yet" note
instead, so the site still builds. Once any store image is committed the note is never used, and
a missing image fails the strict build again. Nothing is copied or generated. Registered under
`hooks:` in mkdocs.yml.
"""

import os
import re

PAGE = "store/images.md"
FASTLANE_PREFIX = "../../fastlane/metadata/android/en-US/images/"
SYMLINK_PREFIX = "images/"
IMAGE = re.compile(r"!\[([^\]]*)\]\(([^)\s]+)\)")


def any_png(directory):
    """Whether any PNG is under [directory] (STORE-SHOT-016's gate)."""
    if not os.path.isdir(directory):
        return False
    for _, _, names in os.walk(directory, followlinks=True):
        if any(name.endswith(".png") for name in names):
            return True
    return False


def on_page_markdown(markdown, page, **kwargs):
    if page.file.src_uri != PAGE:
        return markdown
    markdown = markdown.replace(FASTLANE_PREFIX, SYMLINK_PREFIX)
    images_dir = os.path.join(os.path.dirname(page.file.abs_src_path), "images")
    if any_png(images_dir):
        return markdown
    return IMAGE.sub(lambda m: "_Not recorded yet: `%s`_" % m.group(2), markdown)
