<!-- store: headline -->

# Progress

The Progress tab shows where the user stands and how they got there: their level, how it has
moved, their streak, how many words they have met, and how well they do at each level.

- **PROG-001** The Progress tab, titled "Progress", shows from the top: the current level card
  (PROG-002), the level chart (PROG-003), streak (PROG-004), word counts (PROG-005) and accuracy
  by level (PROG-006).
- **PROG-002** The level card: "Level *n*" with CEFR label and name (WORD-012), the level score
  to one decimal ("score 6.3"), and the next possible change, "Level can change from *date*"
  when the weekly limit holds (TODAY-009).
- **PROG-003** The level chart is a step line of the level *L* over time, one point per level
  event that changed *L* or came from placement, a retake, a skip or a restore, plus today, y axis 1 to 10, x axis dates, with "30 days / 90 days /
  All" (default 90 days). Placement and retake points are marked. With one point it shows the
  single level and "Your level history starts here."
- **PROG-004** **Streak** = the number of consecutive local dates, ending today if today's word
  of the day is answered, otherwise ending yesterday, on which the word of the day was
  answered. Practice words do not count. Also shown: the longest streak ever.

  **Invariant — The streak is derived from stored answers and the app clock (CORE-CLOCK-001),
  never stored as a counter**, so a restore, a time-zone change or a missed day can never leave
  it wrong.
- **PROG-005** Counts: **words learned** = distinct words answered as word of the day or
  practice (placement does not count, PLACE-011); **mastered** = words in Leitner box 5
  (REVIEW-003); **due for review** (REVIEW-005).
- **PROG-006** Accuracy by level: a row per level 1 to 10 that has answers, with answered,
  correct and % for word-of-the-day and practice answers (first answers only, not review),
  grouped by the word's level when it was answered.

## Build checklist

- [x] Streak and longest streak are pure functions of answered dates and today, unit tested for
      today unanswered, gaps and a single day (PROG-004 invariant).
- [x] Level chart points come from level events only (PROG-003).
- [x] Accuracy groups by the snapshot level (PROG-006).
- [ ] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
