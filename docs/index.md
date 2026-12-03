# Simple Vocabulary

A small Android app that teaches you one new word a day, at your level, with examples for your
own everyday conversation. Everything stays on your phone.

## Features

- **Navigation**: a bottom bar with four labelled tabs, Today, Review, Progress and Settings,
  each one tap from the others. Back on any other tab returns to Today.
- **Private by design**: no account, no ads and no internet access. The app's only permissions
  are notifications and re-arming its reminder after a restart
  ([privacy specification](spec/privacy.md), [privacy policy](privacy.md)).
- **Settings**: the daily reminder and its time, your daily contexts, retaking the placement
  test, resetting tag preferences, backup and restore, and About with the word list's credits and
  every licence ([settings specification](spec/settings.md)).
- **I already knew this**: after a correct answer, one tap says you knew the word already. It
  counts double towards your level, skips review, three in a row can lift the weekly limit on
  level changes once, and a register you keep knowing (casual, formal, written or slang) is
  aimed a level higher ([Today specification](spec/today.md), [selection](spec/selection.md)).
- **How it works**: a read-only look at every decision the app makes: why each word was chosen
  (with the full draw and its top candidates), the tag weights and the votes behind them, every
  level change, every placement question, and the rules with the numbers the code uses. A word's
  reasoning stays locked until you answer it ([transparency specification](spec/transparency.md)).
- **Backup**: "Back up to a file" in Settings saves everything (your level, words, answers,
  votes, review and settings, and optionally the reasoning behind each word) to one JSON file
  wherever you choose; "Restore from a file" shows what the file holds and, once you confirm,
  replaces everything on the phone with it. No storage permission is needed. Android's own
  device backup and phone-to-phone transfer carry the app's data too
  ([backup specification](spec/backup.md)).

Every behaviour is described in the [specification](spec/README.md).

## Word data

The word list, its definitions and its frequencies ship inside the app, built from open
datasets; see [Licences and attributions](licenses.md).

## Requirements

- Android 8.0 (API 26) or later.
- To build: JDK 17+, Android SDK with platform 36 and build-tools 36.0.0 (set `ANDROID_HOME` or
  `sdk.dir` in `local.properties`).

## Build and install

```sh
./gradlew test             # unit tests
./gradlew assembleDebug    # app/build/outputs/apk/debug/simple-vocabulary-<version>-debug.apk
adb install -r app/build/outputs/apk/debug/simple-vocabulary-*-debug.apk
```

Or copy the APK to the phone and open it (allow installs from that source when asked).

**Application ID:** `io.github.derekwinters.simple_vocabulary_android`. It can never change once
the app is uploaded to Google Play.

Every pull request's CI run also uploads its debug APK as the `simple-vocabulary-debug-apk`
workflow artifact (kept for 14 days). Pull requests from branches of this repository also upload
`simple-vocabulary-release-apk`, signed with the release key, which installs in place over a
release, so a PR can be tried before it is released without losing data. A debug APK and a
release-signed APK cannot be installed over each other. Those pull requests also upload
`simple-vocabulary-release-aab`, the release Android App Bundle signed with the same key; the AAB
is the upload format for Google Play and cannot be installed directly, so sideload the APK.

## Store listing

The Google Play screenshots are rendered from the app's screens on the JVM, not captured on a
phone ([store listing specification](spec/store-listing.md)), and committed under
`fastlane/metadata/android/en-US/images/phoneScreenshots/`; their captions are in
[store/captions.md](store/captions.md). The store icon (`images/icon.png`, drawn from the app's
launcher icon) and the feature graphic (`images/featureGraphic.png`: a headline, whose text is
also in `captions.md`, beside the Today and Review screens on two tilted phones) are rendered and
checked the same way, by the same commands. The [Store images](store/images.md) page shows them,
straight from the committed files, once they are first recorded.

```sh
./gradlew verifyRoborazziDebug   # compare with the committed store images (what CI runs)
./gradlew recordRoborazziDebug   # re-record them, deliberately, after changing a screen, caption or the launcher icon
```

Every pull request's CI run verifies them; a changed or missing image fails the run and uploads
the new and diff images as the `store-screenshot-diffs` workflow artifact. That run never records
them. Before the first recording, while no image is committed at all, the comparison is skipped
(STORE-SHOT-016). To re-record, either:

- apply the `record-store-screenshots` label to the pull request. CI records the images and pushes
  them as one commit to the branch `store-screenshots/pr-<number>` (never to the pull request's
  branch), says so in its job summary and removes the label. Bring that commit in with your own
  push (`git fetch origin store-screenshots/pr-<number> && git merge --ff-only FETCH_HEAD`), so the
  pull request's CI run verifies it; or
- run `./gradlew recordRoborazziDebug` locally, on Linux with JDK 17 as CI runs, and commit the
  images.

Either way the new images are reviewed in the pull request's diff.

The listing's text (title, short description and full description) is written by hand in
[store/listing.md](store/listing.md), one claim per line, each citing the requirement IDs it rests
on. After editing it, compile it into `fastlane/metadata/android/en-US/` and commit the result:

```sh
python3 .github/scripts/store_listing.py           # write title.txt, short_description.txt, full_description.txt
python3 .github/scripts/store_listing.py --check   # what CI runs; writes nothing
```

Every pull request's CI run fails when a claim cites a missing or retired requirement, a headline
feature page (marked `<!-- store: headline -->`) has no claim, a text is over Google Play's limit,
or the committed files differ from the listing.

## Releases

Merging to `main` runs release-please, which keeps a release PR up to date from Conventional
Commit titles. The first release is 0.1.0. Merging that PR tags a release and attaches three
files:

- `simple-vocabulary-<version>-release.apk`, for installing directly onto a phone (sideloading);
- `simple-vocabulary-<version>-release.aab`, the Android App Bundle for uploading to Google Play;
- `store-listing-<version>.zip`, the reviewed Google Play listing (text, screenshots, store icon
  and feature graphic) as committed at the release, under `fastlane/metadata/android/`. The
  release only checks and packages it; it never writes listing text.

The APK and AAB are signed with a stable release key
([ADR 0002](adr/0002-release-signing-with-a-stable-keystore.md)) and checked by the same
signature gate before they are attached, so each release upgrades the installed app in place and
keeps its data. The same key is Google Play's app signing key
([ADR 0004](adr/0004-play-app-signing-and-publishing.md)), so an install from Google Play and a
sideloaded release APK share one signature and can update each other in place to the same or a
newer version.

Each release's version code is derived from its version (0.1.0 is 100; see
[ADR 0003](adr/0003-version-code-derived-from-version-name.md)), so it rises with every release,
as Google Play and Android require. Before a release is attached, a guard checks that its code is
higher than the previous release's. The same check runs on the open release PR after every merge
to `main`: a release PR whose code is not higher than the last release's gets a failing
`release-version-code` status.

**One-time step:** debug builds (CI or local debug APKs) use a different key from releases.
Uninstall a debug build once before installing a release-signed build; after that, upgrades are
in place.

## Project layout

```
app/src/main/java/com/derekwinters/vocabulary/
  data/           Room database
  ui/             Compose screens: the bottom navigation bar, its motion and the four tabs
app/src/test/     JVM unit tests and the store image tests (store/)
app/schemas/      exported Room schemas
docs/spec/        requirements with IDs; docs/adr/ decisions; docs/store/ listing text and
                  screenshot captions
fastlane/         Google Play listing text (compiled from docs/store/listing.md) and images
```
