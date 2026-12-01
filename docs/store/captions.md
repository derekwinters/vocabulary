# Store screenshot captions

The caption on each Google Play phone screenshot, one entry per shot ID of the
[store listing specification](../spec/store-listing.md), and last the text of the feature
graphic. This file is the only place the text lives: the screenshot and feature graphic tests
read it, and a caption that does not fit (at most 3 headline lines and 2 supporting lines, as
rendered) fails that test (STORE-SHOT-012, STORE-SHOT-014, STORE-GRAPHIC-004).

Each entry is a `##` heading with the shot ID, then a `Headline:` line and a `Supporting:` line.
Changing a caption changes its image, which is then re-recorded in the same pull request (the
`record-store-screenshots` label, or `./gradlew recordRoborazziDebug` locally; STORE-SHOT-009).

Every entry is a pair of claims: each of its two lines ends with the requirement IDs it rests on
as an HTML comment, e.g. `<!-- PRIV-001 -->`, as in the [listing text](listing.md). The comment
is not drawn; the test fails if a line has none or cites an ID the specification does not define
or has retired (STORE-SHOT-007, STORE-GRAPHIC-003). Only claim what the cited requirements say.

## STORE-SHOT-001

Headline: One new word every day <!-- TODAY-001 -->

Supporting: Just above your level, with examples for your day. <!-- SELECT-001, TODAY-005 -->

## STORE-SHOT-002

Headline: Guess first, then learn it <!-- TODAY-002, TODAY-003 -->

Supporting: Four definitions, one right answer. <!-- TODAY-002 -->

## STORE-SHOT-003

Headline: Start at the right level <!-- PLACE-009 -->

Supporting: A quick 20-question placement test. <!-- PLACE-005 -->

## STORE-SHOT-004

Headline: Steer the words you get <!-- TAG-001, TAG-003 -->

Supporting: Thumbs up or down, then review what's due. <!-- TAG-001, REVIEW-004 -->

## STORE-SHOT-005

Headline: Watch your vocabulary grow <!-- PROG-001 -->

Supporting: Your level over time, streak and accuracy. <!-- PROG-003, PROG-004, PROG-006 -->

## STORE-SHOT-017

Headline: See why each word was chosen <!-- WHY-002, WHY-003 -->

Supporting: Every score and tag weight, in plain words. <!-- WHY-003, WHY-004 -->

## STORE-GRAPHIC-003

Headline: A vocabulary app that stays on your phone <!-- PRIV-001, PRIV-002 -->

Supporting: No account, no ads, no internet access. <!-- PRIV-001, PRIV-002 -->
