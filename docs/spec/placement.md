<!-- store: headline -->

# Placement

First run walks the user through a short onboarding that ends with a placement test: twenty
"which definition fits this word?" questions that move up a level after each right answer and
down after each wrong one. The result is the user's starting level. The test can be skipped,
and retaken from Settings.

## Onboarding

- **PLACE-001** Until onboarding is complete (PLACE-011), the app opens on onboarding instead of
  the tabs (HOME-006). Onboarding's steps, each a full-window screen with a Next button:
  1. **Welcome**: the app's name, one sentence on what it does ("One new word a day, just above
     your level, with ways to use it in everyday conversation."), and "No account, no internet:
     everything stays on this phone."
  2. **Daily contexts** (PLACE-002).
  3. **Placement intro**: "20 quick questions, about 3 minutes", a "Start test" button and a
     "Skip — start at level 4" text button (PLACE-010).
  4. The **test** (PLACE-003 to PLACE-008), then its **result** (PLACE-009).
  5. **Daily reminder** (NOTIF-002).

  Back moves to the previous step; Back on Welcome leaves the app. The previous step of the
  result is the placement intro, and of the reminder the result (after a test) or the
  placement intro (after a skip); Back during the test asks first (PLACE-008). The step shown
  is stored as it changes, Back included, so leaving mid-onboarding and reopening the app
  resumes at the step reached, except that an unfinished test restarts at the placement intro.
- **PLACE-002** Daily contexts: every `topic` tag (WORD-003) as a multi-select chip, in label
  order, under "Where do you talk most? Pick any." Zero or more may be chosen. The choice is
  saved as the user's contexts on each tap and only decides which example sentences are shown
  (TODAY-005); it never changes which word is chosen. It can be changed later (SETTINGS-003).

## The question

- **PLACE-003** A question shows the word (with its part of speech) and four definitions, in
  random order: the word's `definition` and three distractors' definitions, plus an "I don't
  know" button below them. Placement, the word of the day (TODAY-002), practice and review
  (REVIEW-004) all use this one question form.
- **PLACE-004** Distractors are three other words chosen at random from those with:
  the same `pos`; level within ±1 of the word's level; a different `id`; different `word` text
  (case-insensitive); a different `definition` text; and neither word listed in the other's
  `synonyms`. If fewer than three qualify, the level window widens to ±2, then ±3, up to all
  levels; if still fewer, the `pos` rule is dropped. The four options' definitions are always
  four distinct texts.

## The test

- **PLACE-005** The test has exactly 20 questions. The first is at level 4. After a correct
  answer the next question is one level up, after a wrong answer or "I don't know" one level
  down, bounded to 1..15 (a correct answer at 15 stays at 15, a wrong one at 1 stays at 1).
- **PLACE-006** The word for a question at level *L* is drawn uniformly from placement-eligible
  words at *L* not yet asked in this test, preferring words never asked in an earlier
  placement test (falling back to any unasked word at *L*). The random source is injected, so
  tests and screenshots are repeatable. (A list meeting WORD-005 never runs out of words at a
  level; for a smaller one the pick falls back to any unasked word at *L*, then to the nearest
  level with one, and the question counts as asked at that level.)

  **Invariant — No word appears twice in one test**, either as the asked word or as a correct
  answer; distractors may repeat.
- **PLACE-007** "I don't know" is scored exactly as a wrong answer and nothing more: no extra
  penalty, and a wrong option is not treated worse than "I don't know".
- **PLACE-008** No right/wrong feedback is shown during the test; the next question follows
  at once. The header shows "Question *n* of 20" and a progress bar. Back during the test asks
  "Stop the test? Your answers will be discarded." and, if confirmed, discards it and shows the
  placement intro again.

## The result

- **PLACE-009** The placed level is computed from the 20 answers, each with the level it was
  asked at:
  1. For each level *L*, *n(L)* = questions asked at *L*, *c(L)* = correct ones.
  2. **Placed level** = the highest *L* with *n(L)* ≥ 2 and *c(L)* / *n(L)* ≥ 2/3.
  3. If no level qualifies, the placed level is the mean of the levels the **last 12**
     questions were asked at, rounded half up, clamped to 1..15.

  Example: asked at 4✓ 5✓ 6✓ 7✗ 6✓ 7✓ 8✗ 7✗ 6✓ 7✓ 8✗ 7✓ 8✓ 9✗ 8✗ 7✓ 8✗ 7✓ 8✗ 7✓ gives
  level 7 (6/8 at 7; 1/6 at 8; 0/1 at 9). The result screen shows: "Level *n*" with its CEFR label and
  name (WORD-012), one sentence ("Your daily words will be one level above this."), a table of
  every level asked with asked, correct and accuracy %, a "See every question" link to the
  placement record (WHY-005), and Continue.

  **Invariant — The placed level is a pure function of the (level, correct) pairs.** The same
  answers always give the same level; the estimator is shown in words on the transparency
  screen (WHY-006) and changing it bumps the placement algorithm version stored with each
  record. Version 2 widened the bounds from 1..10 to 1..12 when the word list gained levels 11
  and 12; version 3 runs on the 15-level scale (WORD-002) with the same start (level 4) and
  rules. Records keep the version and levels they were made with, each read on its own scale
  (version 2: the 12-level scale of WORD-014), and are never remapped.
- **PLACE-010** Skipping the test places the user at level 4. It is recorded as a placement
  record with no questions and source "skipped".
- **PLACE-011** Completing or skipping the test sets the user's level *L* and level score
  *s* = *L* (TODAY-008), records a level event with source "placement" or "skipped"
  (PROG-002), and marks onboarding's test step done.

  **Invariant — Placement never touches learning history.** Placement words are not word-of-the-
  day history, are not "learned", do not enter review, and do not change tag weights; a
  correct placement answer only lowers the word's novelty (SELECT-005).

## Retake

- **PLACE-012** "Retake placement test" in Settings asks "Retake the placement test? Your level
  will be replaced by the new result. Your history, votes and review are kept." On confirm it
  runs the placement intro (without the Skip button), test and result (not Welcome, contexts or
  reminder) as one full-window screen, then returns to Settings; Back on the intro or the result
  returns to Settings too. The new result replaces *L* and *s* and resets the weekly
  guard (TODAY-009). Stopping a retake changes nothing. A retake never changes a word of the
  day already chosen (SELECT-008).
- **PLACE-013** Every placement record is kept: date-time, source (placement, skipped,
  retake), algorithm version, the placed level and each question (word id + snapshot, level
  asked at, the four option word ids in shown order, the option chosen or "I don't know",
  correct or not).

## Build checklist

- [x] Distractor choice is a pure function of the word list, the word and an injected random
      source, unit tested for every rule and each fallback step (PLACE-004).
- [x] The staircase and the estimator are pure and unit tested, including the PLACE-009 example,
      the bounds at 1 and 15, and the fallback (PLACE-005, PLACE-009 invariant).
- [x] A test of a 20-question run asserts no repeated word (PLACE-006 invariant).
- [x] A test asserts a finished placement writes no history, review or vote rows (PLACE-011
      invariant).
- [x] Robolectric test: onboarding resumes at the step reached; Skip gives level 4 (PLACE-001,
      PLACE-010).
- [x] Robolectric test: stopping a retake changes nothing (PLACE-012).
- [ ] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
