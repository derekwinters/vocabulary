# Word data pipeline

Everything lives in `tools/wordlist/` and `data/`. The build is deterministic:
the same inputs always produce a byte-identical `words.json`.

```
OEWN 2024 XML + wordfreq
  + data/wiktionary-labels.tsv ──select_candidates.py──▶ data/candidates/level-XX.jsonl
                                                        │
                       original writing ──────────────▶ data/authored/level-XX.jsonl
                                                        │
                                      build_dataset.py ▼
              app/src/main/assets/vocabulary/words.json
              app/src/test/resources/vocabulary/words-fixture.json
                                                        │
                                   validate_dataset.py ▼  (CI)
```

## Running it

```sh
pip install -r tools/wordlist/requirements.txt
tools/wordlist/fetch_sources.sh                 # downloads OEWN 2024, checks sha256
python3 tools/wordlist/select_candidates.py     # regenerate candidates (rarely needed)
python3 tools/wordlist/build_dataset.py --dataset-version 2026.12.06
python3 tools/wordlist/validate_dataset.py --check-reproducible
python3 -m pytest tools/wordlist/tests
```

## Steps

1. **Candidates.** Single lowercase words from Open English WordNet that are
   nouns, verbs, adjectives or adverbs, not proper nouns, not plain
   inflections of another word, and not function words. Words with only
   animal, plant or substance senses, or with offensive usage labels, are
   removed, as is anything on `tools/wordlist/blocklist.txt`. Each candidate
   gets its Zipf frequency and level (`levels.json`), a primary definition
   that never contains the word itself, suggested tags and a placement flag.
   A transparent derivative (*dishearten*, *cheerless*) is moved two or four
   levels easier and keeps its Zipf level as `frequencyLevel`; the rule and
   its exceptions list, `tools/wordlist/opaque_derivatives.txt`, are in
   [Word levels](levels.md). A word English Wiktionary labels informal,
   colloquial or slang in its primary sense moves two levels easier (at most
   four with the derivative rule) and carries `registerLabel`
   ([Word levels](levels.md), WORD-015). Every word already in `data/authored/` is kept
   as a candidate at its current level, so re-running the selection never
   drops authored work; a word whose level changes is moved to the new
   level's authored file with its content unchanged.
   How many candidates each level offers is set in `select_candidates.py`
   (`PER_LEVEL_DEFAULT`, `PER_LEVEL_OVERRIDES`): enough that, after writers
   drop the unsuitable ones, every level publishes at least 150 words.
2. **Authoring.** `data/authored/level-XX.jsonl` holds original examples,
   usage tips and tags for each candidate, or `keep: false`. See
   `data/AUTHORING.md` for the rules.
3. **Build.** Merges kept words into the published shape described in the
   app spec, plus the fixture of 10 placement-eligible words per level.
4. **Validate.** Checks the schema, tags, levels, example counts, that every
   example uses the word, that no definition contains its own word, at least
   150 words and 30 placement-eligible words per level, that a
   `frequencyLevel` is 1 to 4 above the word's level and its Zipf lies in
   that level's band, and reproducibility.

## Wiktionary register labels

`data/wiktionary-labels.tsv` is a committed, pinned input: one row per
Wiktionary sense (`word`, `pos`, `sense`, `labels`, `gloss`) for every word
and part of speech in the candidate range (an OEWN lemma, Zipf 1.0 up to level
1's floor) that has at least one informal, colloquial, slang, formal,
literary, archaic or dated sense. Its header records the Kaikki.org URL, the
download date and the SHA-256 and size of the file it came from. The source is
several gigabytes, so it is only downloaded in GitHub Actions: apply the
`extract-wiktionary-labels` label to a pull request and
`.github/workflows/extract-wiktionary-labels.yml` runs
`tools/wordlist/extract_wiktionary_labels.py` and pushes the new file to the
side branch `wiktionary-labels/pr-<number>`; bring that commit into the pull
request with your own push, then re-run `select_candidates.py` and the build.
Never edit the file by hand.

## Tags

Tags are defined in `tools/wordlist/tags.json` in two groups. Every word has at
least one of each.

- **topic**: everyday, home, family, food, work, money, tech, health, body,
  emotions, relationships, social, communication, travel, nature, weather,
  time, shopping, entertainment, sports, school, politics, law, science, arts
- **register**: casual, formal, written, slang

Each example also lists the topic contexts it is set in, so the app can show
the example closest to what the learner cares about.

## Adding or fixing a word

Edit the word's line in `data/authored/`, rebuild, validate, and open a PR
with a `fix(data):` or `feat(data):` commit.
