<!-- store: omit -->

# Selection

How the word of the day is chosen: a weighted random draw from words around one level above
the user's, where each word's weight is the product of three explainable factors. The draw is
seeded, so it can be repeated exactly, and every draw writes down why it chose what it chose
(WHY-001).

- **SELECT-001** The **target level** is *T* = clamp(*L* + 1, 1, 15), where *L* is the user's
  level (TODAY-008) at the moment of selection. The **level range** is *T* − 1 to *T* + 1,
  limited to 1..15.
- **SELECT-002** The **pool** is every word in the level range, or in its own range when its
  register is familiar (SELECT-012), that has never been shown as a word of the day or a
  practice word (TODAY-012), matched by WORD-011. Placement and review never remove a word
  from the pool.
- **SELECT-003** If the pool is empty, it is instead the 20 words in range (as SELECT-002) whose
  last showing is oldest (ties by `id`, ascending), and the trace records "pool exhausted".
- **SELECT-004** Each pool word *w* gets
  **score(*w*) = levelFit × tagFactor × noveltyFactor**:
  - **levelFit** = 1.0 if level(*w*) = *T_w*, 0.5 if it differs by 1, 0.25 if it differs by 2,
    where *T_w* is the word's own target (SELECT-012; *T* unless its register is familiar).
  - **tagFactor** = the geometric mean of the weights (TAG-003) of *w*'s tags:
    (∏ weight(*t*))^(1/*k*) over its *k* tags; 1.0 for a tag with no recorded votes.
- **SELECT-005** **noveltyFactor**:
  - 1.0 for a word never shown;
  - 0.5 for a word never shown but answered correctly in any placement test (the user
    probably knows it);
  - for a word back from an exhausted pool (SELECT-003): clamp(*d* / 180, 0.1, 1.0), where *d*
    is days since it was last shown.

  **Invariant — Tags steer, never exclude.** Every factor has a positive floor (levelFit ≥ 0.25,
  tagFactor ≥ 0.25 by TAG-003's floor, noveltyFactor ≥ 0.1), so every pool word has a score
  above zero and a chance of being drawn. No setting, vote or tag removes a word from the pool.
- **SELECT-006** The draw:
  1. **Seed** = 64-bit FNV-1a of the UTF-8 string `<installId>|<date>|<purpose>`, where
     `installId` is a random UUID made on first run and kept in backups (BACKUP-002), `date`
     is the local date `yyyy-MM-dd` from the app clock (CORE-CLOCK-001), and `purpose` is
     `daily`, or `practice-<n>` for the *n*th practice word that day (TODAY-012).
  2. The generator is SplitMix64 seeded with Seed; *r* = (first output >>> 11) × 2⁻⁵³, in
     [0, 1).
  3. Pool words are sorted by `id` (ordinal string order); the chosen word is the first whose
     running total of scores exceeds *r* × (sum of all scores).
  4. The same generator, continued, picks the question's distractors and option order
     (PLACE-004): each distractor is drawn in turn as index ⌊*r* × *n*⌋ (a fresh *r* each time)
     among the *n* qualifying words, sorted by `id`, whose definition differs from those already
     chosen; then the four options are shuffled by Fisher–Yates, *i* from 3 down to 1 swapping
     *i* with ⌊*r* × (*i* + 1)⌋.

  The same install, date, purpose, word list, level, tag weights and history always give the
  same word and the same options.
- **SELECT-007** Selection runs for a date at the first of: Today showing that date with no word
  chosen, or the reminder being delivered for it (NOTIF-004). Days the app is not used get no
  word; nothing is back-filled.
- **SELECT-008** The chosen word, its four options in shown order, and the trace are stored for
  the date in one transaction.

  **Invariant — A day's word never changes once chosen.** The date is a unique key and the
  write is insert-if-absent, so two racing selections (the reminder and the screen) keep one
  result. Later changes to the level, votes, tag weights, contexts or word list, a retake, or
  recomputing, never replace it.
- **SELECT-009** Each selection writes a **selection trace**: date, purpose, algorithm version
  (integer, 1 for this page), *L*, the level score *s*, *T*, the level range, pool size, whether
  the pool was exhausted, Seed, *r*, the score sum, the tag weights used, and the 10 highest-
  scoring pool words (ties by `id`) — each with level, its register offset (SELECT-012),
  levelFit, each tag and its weight, tagFactor, noveltyFactor, score and probability (score ÷
  sum) — plus the chosen word with the same fields even when it is not in the top 10; and, for
  every register tag, its answered count, known count and offset (SELECT-011).
- **SELECT-010** Changing any formula, constant or rule on this page bumps the algorithm
  version. Traces are kept forever and shown on the transparency screen (WHY-001). Version 2
  widened the levels from 1..10 to 1..12 (WORD-002); nothing else changed, so the same seed
  still gives the same *r*. Version 3 added register familiarity (SELECT-011, SELECT-012) and
  levelFit 0.25, on the 12-level scale; with no familiar register it draws exactly as version 2.
  Version 4, built alongside it, ran version 2's rules on the 15-level scale (WORD-002,
  WORD-014) without register familiarity. Version 5 is both: version 3's rules on the 15-level
  scale; with no familiar register it draws exactly as version 4. A trace keeps the version and
  levels it was written with, read on that version's scale, and is never remapped.

## Register familiarity

- **SELECT-011** A register the user keeps saying they already knew (TODAY-014) is treated as
  easier for them. For each register tag *g* (the tags of group `register`, WORD-003: casual,
  formal, written, slang), at the moment of selection:
  - *n_g* = the answered words of the day and practice words whose word, matched to the current
    list by WORD-011, carries *g* (records that match no word are left out);
  - *k_g* = how many of those are marked known (TODAY-014);
  - the **knew-it rate** is *k_g* / *n_g*; *g* is **familiar** when *n_g* ≥ 5 (the minimum
    sample) and the rate is at least 1/2, compared exactly (2 × *k_g* ≥ *n_g*);
  - the **register offset** *o_g* is 1 for a familiar register and 0 otherwise, so it is
    bounded to 0..1.

  A word's register offset *o*(*w*) is the largest *o_g* among its register tags, 0 with none.
  The counts are read only from stored records, so the same history always gives the same
  offsets (SELECT-006), and the trace records them (SELECT-009).
- **SELECT-012** A word's **own target** is *T_w* = min(*T* + *o*(*w*), the highest level), and its
  **own range** is *T_w* − 1 to *T_w* + 1, limited to the levels. A word is in range for the pool
  (SELECT-002, SELECT-003) when its level is in the level range (SELECT-001) or in its own range,
  so a familiar register adds its words one level above the range, and levelFit (SELECT-004)
  compares the word's level with *T_w*. Example at *T* = 7 with formal familiar: a formal word
  at 8 has levelFit 1.0, at 9 (newly in the pool) 0.5, at 7 0.5 and at 6 0.25; a casual word at
  7 still has 1.0.

  **Invariant — Familiarity shifts, never excludes.** An offset only adds words above the level
  range and lowers levelFit (never below 0.25) for that register's easier words; every word
  in the level range stays in the pool with a score above zero, whatever the knew-it history.

## Build checklist

- [x] Scoring, the draw and FNV-1a/SplitMix64 are pure Kotlin, unit tested with known vectors:
      a fixed seed gives a fixed word; recomputing gives the same word (SELECT-004, SELECT-006).
- [x] A property test over random tag weights at their floors asserts every pool word's
      probability is above zero (SELECT-005 invariant).
- [x] Pool exhaustion returns the 20 least recently shown words (SELECT-003).
- [x] The date's row is insert-if-absent; a test runs two selections for one date and finds one
      row, and a later vote leaves it unchanged (SELECT-008 invariant).
- [x] The trace's probabilities sum to 1 over the pool, and the chosen word is always in the
      trace (SELECT-009).
- [x] Register familiarity is pure and unit tested: the minimum sample, the exact 1/2 rate, the
      largest offset of a word's registers, unmatched records left out (SELECT-011).
- [x] A test with every register familiar finds every word of the level range still in the pool
      with a probability above zero, and words one level above the range added only for familiar
      registers (SELECT-012 invariant).
- [x] With no familiar register the draw, *r* and every score equal version 4's (SELECT-010).
- [ ] Store listing reviewed: this page is `store: omit`, and any claim in
      `docs/store/listing.md` that cites it is still true (STORE-LIST-002, STORE-LIST-003).
