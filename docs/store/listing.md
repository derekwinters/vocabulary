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

Simple Vocabulary teaches you one new English word a day, at your level, and keeps everything you do in it on your phone. <!-- TODAY-001, PLACE-009, PRIV-002 -->

- Start with a short placement test of 20 questions that finds your level on a 15-level scale built from how often words are used. You can skip it, and retake it any time from Settings. <!-- PLACE-005, PLACE-010, PLACE-012, WORD-002 -->
- Each day, guess the meaning of your word from four definitions, then see the answer with other meanings, synonyms and a tip on using it. <!-- TODAY-002, TODAY-003, TODAY-004 -->
- Want more? Practice extra words any time; practice never changes your word of the day. <!-- TODAY-012 -->
- Examples come from the everyday situations you choose, like work, family or food, so the words fit your own conversations. <!-- PLACE-002, TODAY-005 -->
- Give each word a thumbs up or down, and mark the topics that aren't relevant to you. Your votes gently steer which words come next. <!-- TAG-001, TAG-002, TAG-003 -->
- Review the words you have learned with spaced repetition, at growing intervals; a badge shows how many are due. <!-- REVIEW-003, REVIEW-004, REVIEW-005 -->
- Follow your progress: your level over time, your streak, words learned and accuracy by level. <!-- PROG-001, PROG-003, PROG-004, PROG-005 -->
- Get a daily reminder at the time you choose. It never gives the word away. <!-- NOTIF-003, NOTIF-006 -->
- Back up to a file you keep, and restore it on another phone; Android's own backup and phone-to-phone transfer work too. <!-- BACKUP-003, BACKUP-005, BACKUP-010 -->
- "How it works" shows why each word was chosen, how your votes weigh each topic, and how your level has changed. <!-- WHY-001, WHY-003, WHY-004, WHY-005 -->
- No account, no ads and no internet access: the app never goes online, so it never sends anything you record anywhere itself. <!-- PRIV-001, PRIV-002 -->
- The only permission it asks you for is to show notifications. <!-- PRIV-003 -->
