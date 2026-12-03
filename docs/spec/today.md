<!-- store: headline -->

# Today

The Today tab holds the word of the day. It starts as a question, so the user finds out whether
they already know it; then the word is revealed with its meaning, examples close to the user's
own life, and a tip for using it in conversation. Each answer nudges the user's level.

## The word of the day

- **TODAY-001** Today shows the word chosen for the current local date (SELECT-007), read from
  the app clock (CORE-CLOCK-001). Its states are **quiz** (not yet answered) and **revealed**
  (answered). Re-opening the app after answering shows the revealed card, never the quiz again.
- **TODAY-002** The quiz is the PLACE-003 question with the options stored for the date
  (SELECT-008), under "Word of the day · Level *n*". Choosing an option or "I don't know"
  answers at once; there is no separate submit. The answer is stored once and cannot be
  changed.
- **TODAY-003** The answer is shown at the top of the revealed card: "Correct" with the chosen
  definition, or "Not quite" with the chosen definition struck through (or "You didn't know
  this one" for "I don't know"); the right definition is highlighted.
- **TODAY-004** The revealed card shows, in order: the word; IPA (if any); part of speech;
  level with CEFR label and name (WORD-012); definition; other definitions (if any, under
  "Also means"); examples (TODAY-005); usage tip, under "Use it today"; synonyms (if any);
  thumbs up and down (TAG-001); "Why this word?" (WHY-002); and "Practice another word"
  (TODAY-012).
- **TODAY-005** Up to 3 of the word's examples are shown, ranked by: 2 points per context tag
  the user chose (PLACE-002), plus 1 point if it has the `casual` tag; ties keep the dataset's
  order. Each shown example lists the user's contexts it matched as small labels.

  **Invariant — Contexts choose examples, never words.** The user's contexts are read only
  here; selection (SELECT-004) never reads them.
- **TODAY-006** Answering cancels the day's reminder notification if it is showing (NOTIF-005).
- **TODAY-007** If no word can be chosen (the word list failed to load, WORD-007) Today shows
  that message and nothing else.

## Level adaptation

- **TODAY-008** The user has a whole level *L* (1..15, shown everywhere) and a level score *s*
  (a real number). Each answered word of the day or practice word *w* updates *s*:
  1. expected chance of a correct answer: *p* = 1 / (1 + e^(level(*w*) − *s* − 1)), so a word
     one level above *s* is a 50% chance;
  2. outcome *o* = 1 if correct, 0 if wrong or "I don't know";
  3. *s*′ = *s* + 0.3 × (*o* − *p*), then clamped to [max(1, *L* − 1), min(15, *L* + 1)].

  So an answer one level above *s* moves *s* by ±0.15; a surprise (right at two above, wrong at
  the user's own level) by about ±0.22. Examples from *s* = 6.0: right at level 7 → 6.15; wrong
  at 7 → 5.85; right at 8 → 6.22; wrong at 6 → 5.78. Review answers (REVIEW-004) never change
  *s*.
- **TODAY-009** After each update, if round-half-up(*s*′) ≠ *L*, *L* moves one step toward it,
  but only when no adaptive change happened in the last 7 days (the last change date is unset,
  or at least 7 days before today). Otherwise *L* stays, the event is recorded as "held by the
  weekly limit", and *s* keeps its clamped value. Placement, a retake or a skip (PLACE-011) sets
  *L* and *s* = *L* and unsets the last change date.

  **Invariant — The shown level changes by at most one step per 7 days through answers.** Only
  placement can move it further. Because *s* never leaves *L* ± 1, a held change can never
  later turn into a jump of two.
- **TODAY-010** Every update is stored as a level event: date-time, source (daily, practice,
  placement, retake, skipped, restore), word id + snapshot and its level, *o*, *p*, *s* before
  and after, *L* before and after, and whether the weekly limit held a change.

## Day change and practice

- **TODAY-011** A new word of the day is available from local midnight. Today re-reads the
  date on resume and once a minute while shown. A quiz still unanswered when the date changes
  stays on screen and its answer is recorded for its own date; after its reveal, the next
  re-read shows the new day's quiz.
- **TODAY-012** "Practice another word" opens a full-window practice screen: a word chosen by
  SELECT with purpose `practice-<n>`, as a quiz then the TODAY-004 card (without "Practice
  another word"), with "Another word" and "Done". Practice never changes the word of the day.
  A practice word is stored like the word of the day (kind "practice"): it counts for level
  adaptation, votes, review and words learned, and not for the streak (PROG-003). Practice
  words have no daily limit.

- **TODAY-013** Today reads the word of the day by its date from the database, never by a
  record it remembered, so whatever replaces the day's record (a restore, BACKUP-008) shows at
  once. If the shown date has no word, today's is chosen (SELECT-007); a quiz kept from a past
  date (TODAY-011) whose record is gone moves on to today, and no word is chosen for a past
  date. Answering a record that no longer exists stores nothing and does not fail; Today then
  shows the day's current word.

  **Invariant — Today never holds a word record id across a restore.** The id answered is
  always the one of the record shown now for the date.

## Build checklist

- [x] Example ranking is pure and unit tested (TODAY-005); `SelectionEngine` has no reference
      to the user's contexts (TODAY-005 invariant).
- [x] `LevelModel.update` is pure and unit tested with the TODAY-008 examples, clamping at 1
      and 15 (a user at 12 can now move up), and the 7-day hold (TODAY-008, TODAY-009
      invariant).
- [x] A test feeds 30 correct answers on consecutive days and finds no 7-day window with two
      changes of *L* (TODAY-009 invariant).
- [x] Robolectric test with a fixed clock: quiz, answer, reveal, re-open shows reveal; advancing
      the clock past midnight shows a new quiz (TODAY-001, TODAY-011).
- [x] The answer row is written once; a second answer for the same date is rejected
      (TODAY-002).
- [x] Robolectric test: a restore removes the shown quiz's record; Today chooses again and the
      answer is stored, with no crash; answering a missing record changes nothing (TODAY-013).
- [x] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
