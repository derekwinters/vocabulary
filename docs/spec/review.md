<!-- store: headline -->

# Review

The Review tab lists every word the user has met and brings past words back as short quizzes
on a Leitner schedule: a word answered right waits longer before it comes back, a word missed
comes back tomorrow.

## History

- **REVIEW-001** The Review tab, titled "Review", shows at the top a "Review *n* due words"
  button (REVIEW-004), disabled with "Nothing due — next review *date*" when none are due
  ("Nothing to review yet" before any word was answered). Below it, the history: every
  answered word of the day and practice word, newest first, grouped by date. Each row shows
  the word, its level, "Practice" for a practice word, the result (✓ correct, ✗ wrong, ? I
  don't know) and the current vote (thumbs up, thumbs down or none). With no history it says
  "Words you meet will appear here." Each date heading is the full local date ("Friday,
  December 4, 2026"); the level is shown as WORD-012 says.
- **REVIEW-002** Tapping a row opens the word's detail as a full-window screen: the TODAY-004
  card (without "Practice another word"), its date and original answer, its Leitner box and
  next due date, every review answer with its date, the vote controls (TAG-001), and
  "Why this word?" (WHY-002). A word whose id no longer matches the word list (WORD-011) shows
  its snapshot word, part of speech, level and definition only. The card is the one Today and
  practice show: the original answer is its TODAY-003 answer, and "Why this word?" shows
  whenever the record has a trace, as on Today. The vote controls are TAG-001's, with
  TAG-002's sheet, and a vote cast here is stored as cast from history (TAG-004).

## Leitner review

- **REVIEW-003** Each answered word of the day or practice word enters review in **box 1**, due
  the day after it was answered. Boxes 1 to 5 have intervals of **1, 3, 7, 14 and 30 days**.
  A word met again (a recycled pool word, SELECT-003) keeps its existing review state. A word
  marked known (TODAY-014) leaves review at once (REVIEW-008).
- **REVIEW-004** A review session asks every due word (due date ≤ today), oldest due date first
  (ties by word), one at a time, as the PLACE-003 question with fresh distractors. After each
  answer it shows the right definition and the result, and "Next". A correct answer moves the
  word to the next box (box 5 stays 5); a wrong answer or "I don't know" moves it to box 1. The
  word is then due on the answer date plus its new box's interval. The user may stop at any
  time with Back; answered words keep their new state, unanswered ones stay due, and no summary
  is shown. After the last due word the session ends with "*n* of *m* right", where *m* is the
  number of words asked in the session and *n* those answered right, and "Done" returns to the
  Review tab. The due words are fixed when the session starts.

  **Invariant — Review never changes the level or tag weights.** Review answers are stored
  only in the review log.
- **REVIEW-005** The Review tab's bar item shows a badge with the due count when it is above 0
  (capped at "99+"), recomputed when the date changes (the app clock is read again at least
  once a minute while the app is shown) and whenever a word is answered or reviewed.
- **REVIEW-006** Words that do not match the current word list (WORD-011) are not due and are
  never asked; their state is kept and resumes if a later word list matches them again.
- **REVIEW-007** Due dates are local dates from the app clock (CORE-CLOCK-001), not instants,
  so travel across time zones does not make words due early or late by a day.
- **REVIEW-008** "I already knew this" (TODAY-014) skips review: in the same transaction as the
  mark, the word's review state is deleted, so it is never due, never counted in the badge
  (REVIEW-005) and never asked. Its review answers from an earlier meeting (REVIEW-003) are
  kept, with their state set to box 5, due 30 days after the mark (the last box and its
  interval), so a backup still carries them (BACKUP-001) and the word only returns rarely; a
  word with no review answers has its state deleted. The word detail page (REVIEW-002) then
  shows "Skipped review: you already knew this word" in place of a deleted box and due date.
  The word enters review again only if it is met and answered again (a recycled pool word)
  without being marked known.

  **Invariant — Marking a word known never deletes a review answer.** Review answers are the
  user's history (REVIEW-002); only a state with none is removed.

## Build checklist

- [x] `Leitner.next(box, correct, date)` is pure and unit tested for every box, both outcomes
      and box 5 (REVIEW-003, REVIEW-004).
- [x] Due list ordering and count with a fixed clock (REVIEW-004, REVIEW-005).
- [x] A test answers a review session and finds the level score and tag weights unchanged
      (REVIEW-004 invariant).
- [x] Robolectric test: the word detail shows the shared card and vote row, and a thumbs down
      there is stored with source history (REVIEW-002, TAG-001, TAG-004).
- [x] A repository test marks a correct word known and finds it not due and not counted; a word
      with earlier review answers keeps them, in box 5 (REVIEW-008 and its invariant).
- [x] Robolectric test: history rows show result and vote; the badge shows the due count
      (REVIEW-001, REVIEW-005).
- [x] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
