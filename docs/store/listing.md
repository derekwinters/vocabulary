# Store listing text

The text of the Google Play listing: its title, short description and full description. This
page is the only place it is written; `.github/scripts/store_listing.py` compiles it into
`fastlane/metadata/android/en-US/` (`title.txt`, `short_description.txt` and
`full_description.txt`), and CI fails when those files, this page and the
[specification](../spec/README.md) are out of step
([store listing specification](../spec/store-listing.md#listing-text), STORE-LIST-001 to
STORE-LIST-007).

How to write it:

- Keep exactly the three sections below, in this order. Everything above `## Title` (this
  explanation) is not part of the listing.
- The title (at most 30 characters) and the short description (at most 80) are one line each.
- The title is also the app's name on the phone: the `app_name` string in
  `app/src/main/res/values/strings.xml` must say exactly the same, and a test fails when they
  differ ([STORE-LIST-008](../spec/store-listing.md#listing-text)). Change both together.
- Every line of the full description (at most 4,000 characters) is one claim, written as plain
  text and ending with the requirement IDs it rests on as an HTML comment, e.g.
  `<!-- PRIV-001, PRIV-002 -->`. The comment does not show on this page or in the listing; view
  the page's source to see the IDs. Only claim what the cited requirements say.
- Every spec page marked `<!-- store: headline -->` needs at least one claim citing one of its
  IDs.
- After editing, run `python3 .github/scripts/store_listing.py` and commit the three files it
  writes with this page.

The category, tags, website and contact email are not part of this text; they are entered in
Play Console and recorded in [Play Console listing details](play-console.md).

## Title

Simple Vocabulary

## Short description

Learn one new word a day at your level. Offline and private.

## Full description

Simple Vocabulary keeps everything you do in it on your phone. <!-- PRIV-002 -->

- No account, no ads and no internet access: the app never goes online, so it never sends anything you record anywhere itself. <!-- PRIV-001, PRIV-002 -->
- The only permission it asks you for is to show notifications. <!-- PRIV-003 -->
