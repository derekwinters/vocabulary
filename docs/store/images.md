# Store images

The images of the Google Play listing, as committed: the four phone screenshots in listing order,
the store icon and the feature graphic. They are the files under
`fastlane/metadata/android/en-US/images/` themselves, linked by their real paths (on the docs
site, through a symlink to the same folder), so a re-recording updates this page with no extra
step (STORE-DOCS-001). How each image is made is in the
[store listing specification](../spec/store-listing.md); the screenshot captions and the feature
graphic's text are in [Store screenshot captions](captions.md).

**No image is recorded yet.** The images are rendered by the store screenshot tests and committed
the first time a person asks for a recording (the `record-store-screenshots` label on a pull
request, or `./gradlew recordRoborazziDebug`; STORE-SHOT-009). Until then CI renders every image
but has nothing to compare it with (STORE-SHOT-016). The pull request that commits the first
images adds them to this page:

1. Today (STORE-SHOT-001): `phoneScreenshots/1_today.png`
2. Review (STORE-SHOT-002): `phoneScreenshots/2_review.png`
3. Progress (STORE-SHOT-003): `phoneScreenshots/3_progress.png`
4. Settings (STORE-SHOT-004): `phoneScreenshots/4_settings.png`
5. Store icon (STORE-ICON-001): `icon.png`
6. Feature graphic (STORE-GRAPHIC-001): `featureGraphic.png`
