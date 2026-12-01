<!-- store: headline -->

# Steering

After each word is revealed the user can give it a thumbs up or down. A thumbs down asks which
of the word's tags are not relevant to them. Votes nudge per-tag weights, and the weights nudge
which words are drawn (SELECT-004), slowly and never to zero.

- **TAG-001** A revealed word (word of the day, practice word, or a history detail page)
  shows thumbs up and thumbs down. At most one vote per word is current. Tapping the selected
  thumb again clears the vote; tapping the other one replaces it.
- **TAG-002** Thumbs down opens a bottom sheet, "Which of these aren't relevant to you?", with
  each of the word's tags as an unselected filter chip (topic tags first, then register tags,
  each by label), and Done. Done saves the down vote with the tapped tags (zero or more);
  dismissing the sheet saves it with none. Tapping a current down vote's tag list (shown as
  "Not for me: work, formal", labels in the sheet's order and lower case, or "Not for me: no
  tags chosen") reopens the sheet to change the tags, with the current ones selected; dismissing
  a reopened sheet keeps them. The down vote itself is saved, with no tags, when the thumb is
  tapped; Done then sets its tags. Tags of the vote that the word no longer carries
  (TAG-006) are not shown and are kept when Done saves.
- **TAG-003** A tag's weight is computed from the current votes cast after the last reset
  (TAG-005):

  **weight(*t*) = clamp(1.05^*u* × 0.85^*d*, 0.25, 1.5)**

  where *u* = up votes on words carrying *t*, and *d* = down votes whose chosen tags include
  *t*. A tag with no counted votes weighs 1.0. A down vote with no tags chosen is recorded and
  changes no weight. Examples: 5 ups → 1.276; 8 ups → 1.477; 9 ups → 1.5 (cap); 3 downs → 0.614;
  9 downs → 0.25 (floor; 0.85⁹ = 0.232).

  **Invariant — Weights are recomputed from the vote log, never adjusted in place.** Storing a
  running weight and multiplying it on each vote would make changing or clearing a vote
  inexact once a clamp is hit. The formula depends only on the counts, so the order of votes
  does not matter and undoing a vote restores exactly the weight before it.
- **TAG-004** Each vote stores word id + snapshot, up or down, the chosen tags, first-cast and
  last-changed date-times, and where it was cast (today, practice, history). Clearing a vote
  deletes it. Votes never change the level (TODAY-008) or review state.
- **TAG-005** "Reset tag preferences" in Settings asks "Reset all tag preferences? Every tag goes
  back to equal weight. Your votes stay in history." (buttons "Reset" and "Cancel") and on
  confirm stores the reset date-time.
  Votes whose last-changed time is at or before it are kept and shown, but not counted; a vote
  changed after the reset counts again.
- **TAG-006** Tag ids in a vote that no longer exist in the word list are kept in the log and
  ignored by selection; they count again if the tag returns.

## Build checklist

- [x] `TagWeights.compute(votes, resetAt)` is pure and unit tested: the TAG-003 examples, cap,
      floor, untagged down vote, reset cut-off (TAG-003, TAG-005).
- [x] A test casts, changes and clears votes in random orders and checks the weights equal a
      fresh computation from the final votes (TAG-003 invariant).
- [x] No stored column holds a tag weight; weights are derived on read (TAG-003 invariant).
- [x] Robolectric test: thumbs down opens the sheet with the word's tags; Done saves the chosen
      tags (TAG-002).
- [x] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
