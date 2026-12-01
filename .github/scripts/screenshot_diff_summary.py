#!/usr/bin/env python3
"""Writes the job summary of a failed screenshot verify (docs/spec/screenshots.md, SCREENS-004).

`./gradlew verifyRoborazziDebug` writes, for every image that differs from the committed one, the
rendered image as `<name>_actual.png` and (for Roborazzi's own captures) a side-by-side diff as
`<name>_compare.png` into `app/build/outputs/roborazzi/` (STORE-SHOT-008, STORE-ICON-004). This
script lists them as Markdown, so a reviewer sees which store images and screen gallery images
changed without opening the artifact:

    python3 .github/scripts/screenshot_diff_summary.py app/build/outputs/roborazzi >> "$GITHUB_STEP_SUMMARY"

Gallery images are named `<screen>-light` or `<screen>-dark` (docs/screens/); every other name is
a store image (fastlane/metadata/android/en-US/images/). Standard library only; writes nothing
but standard output.
"""

import os
import sys

ACTUAL = "_actual.png"
COMPARE = "_compare.png"


def changed_images(directory):
    """The names of the images the verify wrote output for, sorted, with whether a diff exists."""
    if not os.path.isdir(directory):
        return []
    names = {}
    for entry in sorted(os.listdir(directory)):
        for suffix in (ACTUAL, COMPARE):
            if entry.endswith(suffix):
                name = entry[: -len(suffix)]
                names.setdefault(name, False)
                if suffix == COMPARE:
                    names[name] = True
    return sorted(names.items())


def is_gallery(name):
    return name.endswith("-light") or name.endswith("-dark")


def summary(directory):
    images = changed_images(directory)
    lines = ["## Screenshot changes", ""]
    if not images:
        lines.append(
            "No store or screen gallery image differs from the committed one; the failure is "
            "elsewhere (see the test log)."
        )
        return "\n".join(lines) + "\n"
    store = [(n, d) for n, d in images if not is_gallery(n)]
    gallery = [(n, d) for n, d in images if is_gallery(n)]
    lines.append(
        "These images differ from the committed ones, or have no committed image. The rendered "
        "(`_actual`) and diff (`_compare`) images are in the `store-screenshot-diffs` artifact. If "
        "the change is intended, apply the `record-store-screenshots` label to re-record them."
    )
    for title, where, group in (
        ("Store images", "fastlane/metadata/android/en-US/images/", store),
        ("Screen gallery", "docs/screens/", gallery),
    ):
        if not group:
            continue
        lines += ["", "### %s (`%s`)" % (title, where), ""]
        for name, has_diff in group:
            lines.append("- `%s`%s" % (name, "" if has_diff else " (rendered image only)"))
    return "\n".join(lines) + "\n"


def main(argv):
    if len(argv) != 2:
        sys.stderr.write("usage: screenshot_diff_summary.py <roborazzi output directory>\n")
        return 2
    sys.stdout.write(summary(argv[1]))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
