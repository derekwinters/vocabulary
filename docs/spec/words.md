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
  | `levels` | object[] | Exactly 10, see WORD-002. |
  | `tags` | object[] | `{id, label, group}`, see WORD-003. |
  | `words` | object[] | See WORD-004. |

- **WORD-002** `levels` holds levels 1 to 10, each `{level, name, cefr, zipfMin, zipfMax}`.
  `level` is 1..10, each once. Bands are on the Zipf scale (log10 of frequency per billion
  words, as published by wordfreq), `zipfMin` inclusive and `zipfMax` exclusive, 0.4 wide and
  contiguous (`zipfMax` of level *n*+1 = `zipfMin` of level *n*):

  | Level | Zipf band | | Level | Zipf band |
  | --- | --- | --- | --- | --- |
  | 1 | 5.0 – 8.0 | | 6 | 3.0 – 3.4 |
  | 2 | 4.6 – 5.0 | | 7 | 2.6 – 3.0 |
  | 3 | 4.2 – 4.6 | | 8 | 2.2 – 2.6 |
  | 4 | 3.8 – 4.2 | | 9 | 1.8 – 2.2 |
  | 5 | 3.4 – 3.8 | | 10 | 1.4 – 1.8 |

  Level 1's upper bound is the cap 8.0 (above any real word). `name` (e.g. "Everyday") and
  `cefr` (a CEFR-style label such as "A1" or "C2") are display text chosen by the dataset; the
  app shows them as given and never hard-codes them. Level 1 is the most common words, level 10
  the rarest.
- **WORD-003** Each tag is `{id, label, group}`: `id` matches `[a-z][a-z0-9-]*` and is unique;
  `group` is `topic` (work, family, food, tech, money, health, travel, social, emotions,
  school, …) or `register` (`casual`, `formal`, `written`, `slang`). The four register tags
  always exist with those ids.
- **WORD-004** Each word is:

  | Field | Rule |
  | --- | --- |
  | `id` | Unique, stable string (e.g. `ubiquitous-adj`). Kept across dataset versions even if the word's level, text casing or definition changes. |
  | `word` | Non-empty headword. `word` + `pos` is unique (case-insensitive). |
  | `level` | 1..10, and `zipf` lies in that level's band. |
  | `zipf` | Number, 1.4 ≤ zipf < 8.0. |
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

- **WORD-005** Every level has at least 100 words and at least 30 placement-eligible words
  (enough for 20 placement questions at one level, PLACE-005, with room to spare).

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

  **Invariant — Re-seeding never deletes or rewrites user data.** History, the word of the day,
  votes, review state, placement records, selection traces and level events reference words by
  `id` plus a snapshot of `word`, `pos`, `level` and `definition` taken when they were written,
  with no foreign key to the dataset tables, so a word removed or changed by a new dataset still
  shows as it was in history.
- **WORD-011** A user record whose word id is missing from the current dataset is matched by
  `word` + `pos` (case-insensitive), then by `word` alone if exactly one word has that text;
  a match is used as that word from then on (review, selection exclusion). An unmatched record
  stays in history from its snapshot, is never chosen again, and is left out of review quizzes
  (REVIEW-006).
- **WORD-012** A level is shown everywhere as "Level *n*" with its CEFR label and name, e.g.
  "Level 6 · B2 · Advanced".

## Build checklist

- [x] Parser and validator are pure Kotlin (no Android types), unit tested with fixture files
      for each rule, unknown fields, and a dropped word (WORD-006, WORD-007).
- [x] The real asset passes strict validation in a unit test (WORD-008 invariant).
- [x] Re-seed is one `@Transaction`; a test seeds version A with history rows, re-seeds version B
      that removes and changes words, and checks every history row is unchanged (WORD-010
      invariant).
- [x] Id → text+pos → text matching is a pure, unit-tested function (WORD-011).
- [ ] The dataset's licence and attribution are shown in About (SETTINGS-009).
- [ ] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
