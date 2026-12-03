<!-- store: headline -->

# How it works

A read-only "How it works" screen shows the reasoning behind everything the app decides: why
each word was chosen, what the tag weights are and which votes made them, how the level moved,
and every placement question. It is there so the user, and whoever tunes the algorithm next,
can see exactly what happened.

- **WHY-001** "How it works" (Settings → Advanced) is a full-window screen with five entries:
  **Word choices** (WHY-003), **Tag weights** (WHY-004), **Level history** (WHY-005),
  **Placement tests** (WHY-005) and **The rules** (WHY-006).
- **WHY-002** "Why this word?" on a revealed word (TODAY-004, REVIEW-002) opens that word's
  trace (WHY-003). It is never shown before the word is answered.

  **Invariant — The transparency screens never spoil an unanswered word.** While today's word
  of the day, or an open practice word, is unanswered, its trace is listed as "Answer today's
  word to see why it was chosen" and cannot be opened. A word left unanswered on an earlier
  day stays locked the same way: a trace opens only once its word is answered.
- **WHY-003** **Word choices** lists every selection trace (SELECT-009), newest first, with date,
  purpose and chosen word. A trace shows, with each value labelled in plain words:
  - your level *L* and score *s*; target level *T* and the level range;
  - pool size, and "pool exhausted" if so;
  - the seed, *r* and the score sum;
  - a table of the top 10 candidates and the chosen word (highlighted): word, level,
    levelFit, tagFactor, noveltyFactor, score and probability %, each row expandable to its
    tags and their weights;
  - one sentence, e.g. "*word* was drawn with a 3.1% chance. It is one level above your target
    (levelFit 0.5) and its tags weigh slightly above average (tagFactor 1.08).";
  - the algorithm version.

  The sentence compares the word's level with *T* ("at your target level", "one level above
  your target"), describes tagFactor as average (exactly 1), slightly above or below average
  (within 0.1 of 1) or above or below average, and adds a clause when noveltyFactor is below 1
  (answered right in a placement test, or back from an exhausted pool). When the word's register
  offset is above 0 the sentence compares its level with its own target instead, and says why
  (WHY-008).
- **WHY-004** **Tag weights**: a table of every tag with group, current weight (TAG-003),
  counted ups *u* and downs *d*, sorted by weight; tapping a tag lists the votes that produced
  it (word, date, up/down), with votes before the last reset shown as "not counted (before
  reset on *date*)".
- **WHY-005** **Level history**: every level event (TODAY-010), newest first, showing source,
  word and level, outcome, *p*, *s* before → after, *L* before → after, and "held by the weekly
  limit" where it applies. A knew-it top-up (TODAY-015) shows the outcome "I already knew this"
  and its step, and a lifted move (TODAY-016) shows "weekly limit lifted by 3 knew-it answers in
  a row". **Placement tests**: every placement record (PLACE-013); a record
  shows the per-level table and every question with the word, level asked at, the four
  options, the answer chosen, correct or not, and the placed level with the rule that gave it
  (highest level at ≥ 2/3, or the fallback).
- **WHY-006** **The rules** shows the current formulas and constants in words, generated from
  the same constants the code uses: SELECT-001 to SELECT-006, SELECT-011, SELECT-012, TAG-003,
  TODAY-008, TODAY-009, TODAY-014 to TODAY-016, PLACE-005, PLACE-009, REVIEW-003 and REVIEW-008,
  with the selection and placement algorithm versions. Its "I already knew this" section says
  what the button on a correctly answered word does.

  **Invariant — The rules page cannot drift from the code.** Its numbers are read from the
  constants the algorithms use, never typed into strings.
- **WHY-007** Every screen here is read-only: nothing on it changes data.
- **WHY-008** A trace (WHY-003) lists, for each register tag, the answered count *n*, the known
  count *k* and the offset it had in the draw (SELECT-011), and each candidate's register
  offset. When the chosen word's offset is above 0, "Why this word?" adds: "You already knew
  *k* of the *n* *register* words you answered, so *register* words are aimed one level higher
  for you (target *T_w*)." naming the register that gave the offset (the first by tag id when
  several tie), and the level clause reads "at your target level for *register* words" (or
  "one level above/below …"). Traces of a version without register familiarity (before 3, and
  4) have no register data and read as before.

  **Invariant — The register explanation is built only from what the trace stored.** It never
  recomputes counts from today's history, so an old trace explains the draw it recorded.

## Build checklist

- [x] Trace and rules text are built by pure functions from stored traces and the algorithm
      constants, unit tested (WHY-003, WHY-006 invariant; `WhyTextTest`).
- [x] The register sentence and facts are unit tested from a stored trace, and the rules page
      names "I already knew this" with numbers from `Rules` (WHY-008, WHY-006).
- [x] Robolectric test: an unanswered day's trace cannot be opened; after answering it can
      (WHY-002 invariant; `WhyScreensTest`).
- [x] The screens' ViewModels expose no write methods (WHY-007; `WhyViewModelsTest`).
- [x] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
