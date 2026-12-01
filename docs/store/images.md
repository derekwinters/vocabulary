# Store images

The images of the Google Play listing, as committed: the six phone screenshots in listing order,
the store icon and the feature graphic. They are the files under
`fastlane/metadata/android/en-US/images/` themselves, linked by their real paths (on the docs
site, through a symlink to the same folder), so a re-recording updates this page with no extra
step (STORE-DOCS-001). How each image is made is in the
[store listing specification](../spec/store-listing.md); the screenshot captions and the feature
graphic's text are in [Store screenshot captions](captions.md). Every screen of the app, beyond
these six, is on [Screens](../screens/index.md).

The images are rendered by the store screenshot tests and committed when a person asks for a
recording (the `record-store-screenshots` label on a pull request, or
`./gradlew recordRoborazziDebug`; STORE-SHOT-009). Until the first recording the site shows a
note in place of each image (STORE-SHOT-016).

## Phone screenshots

### 1. Today (STORE-SHOT-001)

![Today screenshot](../../fastlane/metadata/android/en-US/images/phoneScreenshots/1_today.png)

### 2. Word of the day quiz (STORE-SHOT-002)

![Quiz screenshot](../../fastlane/metadata/android/en-US/images/phoneScreenshots/2_quiz.png)

### 3. Placement test (STORE-SHOT-003)

![Placement test screenshot](../../fastlane/metadata/android/en-US/images/phoneScreenshots/3_placement.png)

### 4. Review (STORE-SHOT-004)

![Review screenshot](../../fastlane/metadata/android/en-US/images/phoneScreenshots/4_review.png)

### 5. Progress (STORE-SHOT-005)

![Progress screenshot](../../fastlane/metadata/android/en-US/images/phoneScreenshots/5_progress.png)

### 6. How it works (STORE-SHOT-017)

![How it works screenshot](../../fastlane/metadata/android/en-US/images/phoneScreenshots/6_how_it_works.png)

## Store icon (STORE-ICON-001)

![Store icon](../../fastlane/metadata/android/en-US/images/icon.png)

## Feature graphic (STORE-GRAPHIC-001)

![Feature graphic](../../fastlane/metadata/android/en-US/images/featureGraphic.png)
