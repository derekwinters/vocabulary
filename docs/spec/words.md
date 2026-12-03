<!-- store: headline -->

# Words

The app ships one word list, built outside the app from public, openly licensed sources and
bundled as an asset. Nothing is downloaded. This page is the contract between that file and the
app: what the file must contain, how the app checks it, and how it gets into the database
without ever touching the user's history.

## The bundled file

- **WORD-001** The word list is the asset `app/src/main/assets/vocabulary/words.json`, UTF-8
  JSON, one object:

  | Field | Type | Rule |
  | --- | --- | --- |
  | `schemaVersion` | integer | `1`. Any other value is a load failure (WORD-006). |
  | `datasetVersion` | string | Non-empty. Any change means "re-seed" (WORD-010); it is compared for equality, never ordered. |
  | `license` | string | The dataset's licence, `CC BY-SA 4.0`. |
  | `attribution` | (string or object)[] | At least one entry, each a line of text or an object `{name, license, note, url}` (only `name` required). Shown in About (SETTINGS-009): a string verbatim, an object as one line "name · license · note · url" with absent parts left out. |
  | `levels` | object[] | Exactly 15, see WORD-002. |
  | `tags` | object[] | `{id, label, group}`, see WORD-003. |
  | `words` | object[] | See WORD-004. |

- **WORD-002** `levels` holds levels 1 to 15, each `{level, name, cefr, zipfMin, zipfMax}`.
  `level` is 1..15, each once. Bands are on the Zipf scale (log10 of frequency per billion
  words, as published by wordfreq), `zipfMin` inclusive and `zipfMax` exclusive, and
  contiguous (`zipfMax` of level *n*+1 = `zipfMin` of level *n*). The scale is for adult native
  speakers: level 1 is everything from Zipf 4.2 up, levels 2 and 3 are 0.4 wide, and levels 4
  to 15 are 0.2 wide, because the rare end is where adults differ and wordfreq lists nothing
  below Zipf 1.0:

  | Level | Zipf band | | Level | Zipf band | | Level | Zipf band |
  | --- | --- | --- | --- | --- | --- | --- | --- |
  | 1 | 4.2 – 8.0 | | 6 | 2.8 – 3.0 | | 11 | 1.8 – 2.0 |
  | 2 | 3.8 – 4.2 | | 7 | 2.6 – 2.8 | | 12 | 1.6 – 1.8 |
  | 3 | 3.4 – 3.8 | | 8 | 2.4 – 2.6 | | 13 | 1.4 – 1.6 |
  | 4 | 3.2 – 3.4 | | 9 | 2.2 – 2.4 | | 14 | 1.2 – 1.4 |
  | 5 | 3.0 – 3.2 | | 10 | 2.0 – 2.2 | | 15 | 1.0 – 1.2 |

  Level 1's upper bound is the cap 8.0 (above any real word). `name` (e.g. "Everyday") and
  `cefr` (a CEFR-style label such as "B2" or "C2+") are display text chosen by the dataset; the
  app shows them as given and never hard-codes them. Level 1 is the most common words, level 15
  the rarest. The app's level bound (`Rules.MAX_LEVEL`) is the level count, and a file with any
  other number of levels is a load failure.
- **WORD-003** Each tag is `{id, label, group}`: `id` matches `[a-z][a-z0-9-]*` and is unique;
  `group` is `topic` (work, family, food, tech, money, health, travel, social, emotions,
  school, …) or `register` (`casual`, `formal`, `written`, `slang`). The four register tags
  always exist with those ids.
- **WORD-004** Each word is:

  | Field | Rule |
  | --- | --- |
  | `id` | Unique, stable string (e.g. `ubiquitous-adj`). Kept across dataset versions even if the word's level, text casing or definition changes. |
  | `word` | Non-empty headword. `word` + `pos` is unique (case-insensitive). |
  | `level` | 1..15, and `zipf` lies in the band of `frequencyLevel` if present, otherwise of `level`. |
  | `frequencyLevel` | Optional; omitted (or `null`) or an integer 1 to 4 above `level`: the level the word's Zipf value alone gives it, kept when the dataset moves a word easier as a transparent derivative (WORD-013), a spoken-register word (WORD-015), or both. Why a word moved is recorded in the pipeline's candidate files, not in this file. |
  | `zipf` | Number, 1.0 ≤ zipf < 8.0. |
  | `pos` | `noun`, `verb`, `adjective` or `adverb`. |
  | `ipa` | Optional; omitted (or `null`) or a non-empty string. |
  | `definition` | Non-empty. Does not contain the headword as a whole word (case-insensitive), so a quiz option never gives the answer away. |
  | `otherDefinitions` | 0 to 5 strings. |
  | `forms` | Optional; 0 or more strings, the word's irregular inflected forms (e.g. `speak` → `["spoke", "spoken"]`). Regular inflections (-s, -es, -ed, -ing, -er, -est and their spelling changes) are not listed. |
  | `examples` | 1 to 5 `{text, contexts}`; `text` contains the headword, a regular inflection of it, or one of its `forms`; `contexts` are tag ids (topic or register), possibly empty. Where an example is shown, that occurrence of the word is highlighted, found the same way. |
  | `usageTip` | Non-empty, one or two sentences on using the word in casual conversation. |
  | `synonyms` | 0 to 8 strings. |
  | `tags` | 1 or more tag ids. |
  | `placementEligible` | Boolean; true for words clear enough to test without context (one dominant sense). |

- **WORD-005** Every level has at least 150 words and at least 30 placement-eligible words
  (enough for 20 placement questions at one level, PLACE-005, with room to spare), so a learner
  who stays on one level for months still meets new words.

- **WORD-013** A **transparent derivative** is a word built from a much more common English
  word by a covered affix (prefixes dis-, un-, re-, mis-, over-, under-, out-, en-/em-;
  suffixes -ness, -less, -ful, -ish, -ly, -ment, -able, -ity, -ize, -er, -en) or by joining two
  common words. The dataset places it two levels easier than its Zipf value gives (0.4 Zipf in
  levels 4 to 15), or four when the base is very common (Zipf ≥ 4.5), never below level 1, and
  records the Zipf level as `frequencyLevel` (docs/data/levels.md has the exact checks).

  **Invariant — Demotion only ever makes a word easier, by two or four levels (fewer only where
  level 1 stops it, or WORD-015's cap), and only when the base is a real word much more common
  than the derivative**, so an opaque rare word with no spoken-register label (*obsequious*)
  keeps the level its frequency gives it.

- **WORD-015** A **spoken-register word** is one that English Wiktionary labels *informal*,
  *colloquial* or *slang* in its primary sense: the Wiktionary sense, of the word's primary part
  of speech, whose gloss matches the word's primary definition, or, when no sense matches
  reliably, more than half of its senses of that part of speech. Written frequency underrates
  such words (*nitpick*, *kibitz*), so the dataset places one two levels easier than its Zipf
  value gives, never below level 1, and records the Zipf level as `frequencyLevel`. It stacks
  with WORD-013, but a word moves at most **four** levels in all, so `frequencyLevel` stays one
  to four above `level` (WORD-004). The labels come from a pinned extract of English Wiktionary
  (CC BY-SA 4.0, via Kaikki.org) committed with the pipeline; other labels it records (*formal*,
  *literary*, *archaic*, *dated*) move no word (docs/data/levels.md has the exact checks).

  **Invariant — Labels make words easier, never harder, and never remove a word.** A label only
  ever lowers a word's level, by two (fewer where level 1 or the four-level cap stops it); a
  word with no matching label, or with no Wiktionary entry, keeps the level the other rules give
  it, and no label adds or drops a candidate.

## Loading and validation

- **WORD-006** The file is parsed and validated once per process, before anything reads words.
  Validation checks every rule in WORD-001 to WORD-005, every tag id referenced by a word or an
  example exists, and ids are unique.

  **Invariant — Unknown fields are ignored, never an error**, at every level of the file, so a
  newer dataset with extra fields loads in this app unchanged.
- **WORD-007** In a debug build any validation failure throws at startup with a message naming
  every failing word id and rule. In a release build a word that fails is dropped and the rest
  load; a failure of the top-level fields, `levels`, `tags` or WORD-005 shows a full-window
  "The word list could not be loaded" screen with no navigation, and nothing is seeded.
- **WORD-008** **Invariant — The shipped file passes strict validation.** A unit test loads the
  real bundled asset with the debug rules, so a release never relies on WORD-007's dropping.

## Seeding

- **WORD-009** On first run the levels, tags and words are copied into Room in one transaction,
  and the `datasetVersion` is stored with them. Screens and selection read words from Room only.
- **WORD-010** At each app start, if the bundled `datasetVersion` differs from the stored one,
  the dataset tables are re-seeded in one transaction: words are upserted by `id`, words no
  longer in the file are deleted from the dataset tables, levels and tags are replaced, and the
  new version is stored.

  **Invariant — Re-seeding never deletes or rewrites user data,** except the one level-scale
  remap of WORD-014. History, the word of the day,
  votes, review state, placement records, selection traces and level events reference words by
  `id` plus a snapshot of `word`, `pos`, `level` and `definition` taken when they were written,
  with no foreign key to the dataset tables, so a word removed or changed by a new dataset still
  shows as it was in history. A word whose `level` changes keeps its `id`, so it is upserted
  with the new level while every snapshot keeps the level it was written with.
- **WORD-011** A user record whose word id is missing from the current dataset is matched by
  `word` + `pos` (case-insensitive), then by `word` alone if exactly one word has that text;
  a match is used as that word from then on (review, selection exclusion). An unmatched record
  stays in history from its snapshot, is never chosen again, and is left out of review quizzes
  (REVIEW-006).
- **WORD-012** A level is shown everywhere as "Level *n*" with its CEFR label and name, e.g.
  "Level 6 · B2 · Advanced".

## Level scale change

- **WORD-014** Until dataset 2026.12.03 the list had 12 levels (old bands: 1 = Zipf 5.0 up, then
  0.4 wide down to level 10 at 1.4 – 1.8, then 11 and 12 at 0.2 wide). An old level *k* maps to
  a new level *m*(*k*):

  | Old *k* | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 |
  | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
  | New *m*(*k*) | 1 | 1 | 1 | 2 | 3 | 4 | 6 | 8 | 10 | 12 | 14 | 15 |

  Old levels 6 to 10 were each split in two and map to the easier half (*m*(*k*) = 2*k* − 8).
  A level score *s* maps by the same rule: piecewise linear between those points (*s* = 7.5 →
  7.0, *s* = 4.5 → 2.5, *s* = 2.0 → 1.0), then clamped to [max(1, *L*′ − 1), min(15, *L*′ + 1)]
  for the mapped level *L*′, so the TODAY-008 band still holds.

  When the dataset tables hold 12 levels and the bundled file 15, the re-seed (WORD-010)
  remaps, in the same transaction: the profile's *L* and *s*, and every level event's *L*
  before and after and *s* before and after (so the level chart, PROG-003, stays on one
  scale). Nothing else changes: word snapshots keep the level they were written with, and
  placement records and selection traces keep theirs, read on the scale their algorithm version
  names (PLACE-009, SELECT-009). A backup of `formatVersion` 1 is remapped the same way on
  restore (BACKUP-012).

  **Invariant — The remap runs exactly once per install.** It is keyed on the stored level
  count, not a flag: the re-seed that stores 15 levels is the same transaction that remaps, so a
  crash leaves either both or neither, and no later start remaps again.

## Build checklist

- [x] Parser and validator are pure Kotlin (no Android types), unit tested with fixture files
      for each rule, unknown fields, and a dropped word (WORD-006, WORD-007).
- [x] The real asset passes strict validation in a unit test (WORD-008 invariant).
- [x] Re-seed is one `@Transaction`; a test seeds version A with history rows, re-seeds version B
      that removes and changes words, and checks every history row is unchanged (WORD-010
      invariant).
- [x] `frequencyLevel` is parsed and band-checked, and a word with a bad one is dropped
      (WORD-004); the derivative rule is tested in `tools/wordlist/tests/test_derivatives.py`
      with *dishearten*, *cheerless* and *fearfulness* demoted and *finagle*, *obsequious* and
      *pusillanimous* not (WORD-013 invariant).
- [x] A re-seed that changes a word's level keeps every snapshot's level (WORD-010).
- [x] The register rule is tested in `tools/wordlist/tests/test_register.py`: a matched informal
      sense moves a word two levels, an unmatched one falls back to the majority of senses,
      formal, literary, archaic and dated labels move nothing, the total move stops at four and
      at level 1, and no label ever raises or removes a word (WORD-015 invariant).
- [ ] The level map and score map are pure functions, unit tested with every old level, a
      score between levels, and the clamp (WORD-014).
- [ ] A re-seed from a 12-level dataset to the 15-level one remaps the profile and level events
      and nothing else; a second start does not remap again (WORD-014 invariant).
- [x] Id → text+pos → text matching is a pure, unit-tested function (WORD-011).
- [ ] The dataset's licence and attribution are shown in About (SETTINGS-009).
- [ ] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
