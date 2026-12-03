# Word data: sources and licenses

Simple Vocabulary ships an offline word dataset
(`app/src/main/assets/vocabulary/words.json`). The app makes no network
connections, so everything it shows comes from this file.

## Sources

| Source | Used for | License |
|---|---|---|
| [wordfreq](https://github.com/rspeer/wordfreq) 3.1.1 by Robyn Speer | Word frequency (Zipf scale), which sets each word's level | Code Apache 2.0, data [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| [Open English WordNet](https://en-word.net/) 2024 edition | Definitions, part of speech, pronunciation (IPA), synonyms, irregular forms, topic hints | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [Princeton WordNet](https://wordnet.princeton.edu/) 3.0 (basis of Open English WordNet) | As above | [WordNet License](https://wordnet.princeton.edu/license-and-commercial-use) (permissive, attribution) |
| [English Wiktionary](https://en.wiktionary.org/), via the [Kaikki.org](https://kaikki.org/) wiktextract extract (snapshot pinned in `data/wiktionary-labels.tsv`) | Informal, colloquial and slang labels that move spoken words to easier levels (WORD-015) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), Wiktionary contributors |
| Original writing for this project | Casual example sentences, usage tips, tags, definition overrides | Part of the dataset, CC BY-SA 4.0 |

wordfreq's data is built from Wikipedia, OpenSubtitles 2018, SUBTLEX
(redistributed with permission from Marc Brysbaert), NewsCrawl, GlobalVoices,
Google Books Ngrams, OSCAR, Twitter, Reddit and other sources; see its README
for full credits.

## Dataset license

Because the frequency data is CC BY-SA 4.0, the generated `words.json` (and the
test fixture) are released under **CC BY-SA 4.0**. The file carries its own
`license` and `attribution` fields, and the app's About screen shows the same
credits. The app source code keeps the repository's code license; the
share-alike term applies to the dataset, not the code.

## What we do not use

- **WordNet example sentences** are kept in the candidate files for reference
  only. They are never shipped; every example in the app is original.
- **Wiktionary** text is not shipped: only its register labels are used, to
  set levels (its glosses stay in `data/wiktionary-labels.tsv` for matching
  and are never shown in the app). Commercial dictionaries are not used.
- **SUBTLEX** is not downloaded directly; it reaches us only through wordfreq,
  which has permission to redistribute it.
- No text is copied from books, films, song lyrics or websites.
