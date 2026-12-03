<!-- store: omit -->

# Screen gallery

Every screen of the app, in every state worth seeing, drawn in the light and the dark theme and
committed as images, so a pull request that changes how any screen looks shows that change as an
image diff, and the documentation shows every screen as it is now ([Screens](../screens/index.md)).
The gallery is drawn the way the store screenshots are ([store listing](store-listing.md)): on the
JVM (Robolectric, through Roborazzi), from the app's own stateless content composables, with the
showcase data, and it is verified, recorded and gated by the same runs. It is not part of the
Google Play listing.

## The images

- **SCREENS-001** The gallery is one image per screen state and theme, as the list below says,
  each a PNG in `docs/screens/` named `<screen>-light.png` or `<screen>-dark.png`. The list is
  the `GalleryScreen` enum of the test (`ScreenGalleryTest`), grouped by area:
  - **Onboarding and placement:** `onboarding-welcome`, `onboarding-contexts` (PLACE-001,
    PLACE-002), `placement-intro`, `placement-question`, `placement-stop-dialog` (the stop
    dialog over a question, PLACE-008), `placement-result` (PLACE-009), `onboarding-reminder`
    (NOTIF-002).
  - **Today and practice:** `today-quiz` (TODAY-002), `today-revealed` and `today-revealed-end`
    (TODAY-003, TODAY-004, with "I already knew this", TODAY-014, and the thumbs, TAG-001), `today-unavailable` (TODAY-007),
    `practice-quiz`, `practice-revealed` and `practice-revealed-end` (TODAY-012, a wrong answer
    with a thumbs down and "Not for me"), `practice-tag-picker` (the TAG-002 sheet over the
    card).
  - **Review:** `review-tab` (REVIEW-001, with the due badge, REVIEW-005), `review-empty`,
    `review-session-question`, `review-session-answered` and `review-session-done` (REVIEW-004),
    `word-detail` and `word-detail-end` (REVIEW-002).
  - **Progress:** `progress-tab` and `progress-tab-end` (PROG-001 to PROG-006).
  - **Settings:** `settings-tab` and `settings-tab-end` (SETTINGS-001),
    `settings-retake-dialog` (PLACE-012, SETTINGS-004), `settings-reset-tags-dialog` (TAG-005,
    SETTINGS-004), `about` (SETTINGS-009).
  - **Backup and restore:** `backup-export` (BACKUP-003, BACKUP-004), `restore-preview`
    (BACKUP-006), `restore-confirm-dialog` (BACKUP-007), `restore-refused` (BACKUP-005).
  - **How it works:** `how-it-works` (WHY-001), `why-trace` (WHY-003), `why-tag-weights`
    (WHY-004), `why-rules` (WHY-006).

  A screen whose content runs below the fold has a second image, `<screen>-end`, with its
  vertical scroll at its end. A screen built later adds its states here, to the enum and to the
  docs page (SCREENS-007) in the pull request that builds it.
- **SCREENS-002** Every image is drawn with the store shots' frozen inputs (STORE-SHOT-006): the
  fixed clock and zone, en-US with the 12-hour clock, the pinned SDK, native graphics, the app's
  fixed light or dark colour scheme with dynamic colour off, and no animations. The device is
  411 x 891 dp, as the store shots', at density 2 (xhdpi), so each image is 822 x 1782 px. Each
  image is the whole window as the app draws it, with no frame, caption, status bar or
  navigation bar: a tab with its bottom bar (HOME-001), a full-window screen without one
  (HOME-004), and a dialog or bottom sheet over its screen.

  **Invariant — The gallery is deterministic.** No image reads the system clock, a random
  source, the network or a font from outside the app and the test runtime, so the same commit
  always draws the same pixels.
- **SCREENS-003** Every screen is its stateless content composable fed by the showcase fixture
  (`ShowcaseFixture`, STORE-SHOT-006), the same data as the store shots.

  **Invariant — The gallery never touches a database, the app object or the scheduler.** As for
  the store shots: no Room, no `VocabularyApp`, no alarm; a screen that only takes a ViewModel
  is drawn through its stateless content.

## Verifying and recording

- **SCREENS-004** Every pull request's build (`pr.yml`) verifies the gallery in the same
  `./gradlew verifyRoborazziDebug` run as the store images (STORE-SHOT-008): it compares each
  image pixel for pixel with the committed one and fails on any change or on a missing image.
  When the run fails, the rendered and diff images are in the same `store-screenshot-diffs`
  artifact, and `.github/scripts/screenshot_diff_summary.py` writes the job summary, listing
  which store images and which gallery images differ. It never records.
- **SCREENS-005** The gallery is recorded only when a person asks, exactly as the store images
  are (STORE-SHOT-009): the `record-store-screenshots` label, whose run also commits the PNGs in
  `docs/screens/` (never its page) to the side branch `store-screenshots/pr-<number>`, or
  `./gradlew recordRoborazziDebug` locally. The images reach the default branch only through
  the pull request's diff.
- **SCREENS-006** Before the gallery's first recording no image is committed, so a verify has
  nothing to compare with. While no PNG at all is in `docs/screens/`, the gallery still renders
  every image and then skips only the comparison (a skipped test, never a pass). A recording is
  never skipped. Once any gallery image is committed, every image must exist and match. A PNG
  in `docs/screens/` that no gallery screen draws fails a test, so a renamed or removed screen's
  images are deleted in the same pull request.

  **Invariant — The gate opens only on an empty gallery.** It is never a per-image exemption:
  deleting one committed image fails the verify.

## Shown in the docs

- **SCREENS-007** The documentation has a "Screens" page in the site's nav,
  `docs/screens/index.md`, that shows every gallery image, light beside dark, by its file name
  beside the page, under its area's heading, in the order of SCREENS-001. A test fails unless
  the page shows exactly the gallery's images, each once, in that order and under that area.
  An image the page names that does not exist fails `mkdocs build --strict`, except before the
  first recording: while `docs/screens/` holds no PNG, the MkDocs hook `hooks/screen_gallery.py`
  replaces each image on that page with a short "not recorded yet" note naming the file.

## Build checklist

- [x] `ScreenGalleryTest` draws every `GalleryScreen` in both themes, through the stateless
      content composables and `ShowcaseFixture`, on the pinned device (SCREENS-001 to
      SCREENS-003 and the invariants).
- [x] The capture is the whole window (`captureScreenRoboImage`), so dialogs and sheets show
      (SCREENS-002).
- [x] `verifyRoborazziDebug` in `pr.yml` compares the gallery; a failed run uploads its diffs
      and writes the job summary with `screenshot_diff_summary.py`, which has unit tests
      (SCREENS-004).
- [x] `record-store-screenshots.yml` commits `docs/screens/*.png` with the store images
      (SCREENS-005).
- [x] The comparison is skipped only while no PNG is in `docs/screens/`, never in a recording
      run; a stray PNG fails `ScreenGalleryPageTest` (SCREENS-006).
- [x] `docs/screens/index.md` is in the nav, checked against the gallery by
      `ScreenGalleryPageTest`; `hooks/screen_gallery.py` has unit tests (SCREENS-007).
- [ ] The gallery is recorded and committed, and `verifyRoborazziDebug` passes against it
      (SCREENS-004).
