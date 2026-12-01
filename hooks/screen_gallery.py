"""MkDocs hook for the screen gallery page (docs/spec/screenshots.md, SCREENS-007).

`docs/screens/index.md` shows each gallery image by its file name beside the page, so github.com
and the site both render the committed files and `mkdocs build --strict` fails on a missing one.
Before the gallery's first recording no image is committed at all (SCREENS-006); while the
page's folder holds no PNG, this hook replaces each image on that page with a short "not recorded
yet" note, so the site still builds. Once any image is committed it changes nothing, and a
missing image fails the strict build again. Nothing is copied or generated. Registered under
`hooks:` in mkdocs.yml.
"""

import os
import re

PAGE = "screens/index.md"
IMAGE = re.compile(r"!\[([^\]]*)\]\(([^)\s]+)\)")


def any_png(directory):
    """Whether [directory] holds any PNG file (SCREENS-006's gate)."""
    if not os.path.isdir(directory):
        return False
    return any(name.endswith(".png") for name in os.listdir(directory))


def not_recorded(markdown):
    """Each image becomes an italic note naming its file."""
    return IMAGE.sub(lambda m: "_Not recorded yet: `%s`_" % m.group(2), markdown)


def on_page_markdown(markdown, page, **kwargs):
    if page.file.src_uri != PAGE:
        return markdown
    if any_png(os.path.dirname(page.file.abs_src_path)):
        return markdown
    return not_recorded(markdown)
