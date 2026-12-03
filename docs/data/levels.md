# Word levels

Levels come from how often a word appears in real English, measured on the
[Zipf scale](https://github.com/rspeer/wordfreq#usage): the base-10 log of
occurrences per billion words. Zipf 6 is once per thousand words, Zipf 3 is
once per million.

| Level | Name | Approx. CEFR | Zipf range | Example words |
|---|---|---|---|---|
| 1 | Everyday | A1–B1 | 4.2 and up | remember, prevent, consistent |
| 2 | Solid | B1 | 3.8 to 4.2 | ambitious, examine |
| 3 | Confident | B2 | 3.4 to 3.8 | despise, embarrass |
| 4 | Articulate | B2 | 3.2 to 3.4 | affectionate |
| 5 | Expressive | B2 | 3.0 to 3.2 | vouch, zest |
| 6 | Eloquent | C1 | 2.8 to 3.0 | apologetic, ambivalence |
| 7 | Polished | C1 | 2.6 to 2.8 | quash |
| 8 | Refined | C1 | 2.4 to 2.6 | sardonic, fallible |
| 9 | Cultivated | C1 | 2.2 to 2.4 | extol |
| 10 | Erudite | C2 | 2.0 to 2.2 | nitpick, scraggly, obsequious |
| 11 | Literary | C2 | 1.8 to 2.0 | castigate |
| 12 | Rare gems | C2 | 1.6 to 1.8 | abashed, punctilious, cockamamie |
| 13 | Arcane | C2 | 1.4 to 1.6 | jeremiad, peroration |
| 14 | Scholarly | C2+ | 1.2 to 1.4 | sesquipedalian, otiose, kibitz |
| 15 | Lexicographer | C2+ | 1.0 to 1.2 | captious, opprobrious, bloviate |

The scale is built for adult native speakers. Level 1 takes in everything from
Zipf 4.2 up (the old levels 1 to 3, which a native adult knows), levels 2 and
3 are 0.4 Zipf wide, and levels 4 to 15 are 0.2 wide, so the hard end, where
adults actually differ, has fine steps. wordfreq's large English list stops at
Zipf 1.0, so there is no rarer band to take. The lower bound is inclusive.
CEFR labels are rough orientation only; CEFR itself is defined by skills, not
word lists.

Until December 2026 the scale had 12 levels (1 to 3 as 0.4-wide bands from
Zipf 5.0 down, 4 to 10 also 0.4 wide, 11 and 12 0.2 wide). Each old level maps
to a new one (WORD-014): 1 to 3 → 1, 4 → 2, 5 → 3, 6 to 10 → the easier half of
their split (6 → 4, 7 → 6, 8 → 8, 9 → 10, 10 → 12), 11 → 14 and 12 → 15.

Level 1 mostly exists so the placement test can confirm a floor. The word of
the day is drawn from the levels around the learner's placement.

## Choosing words within a level

Each level has thousands of possible words, and every level publishes at least
150 (WORD-005). The hard levels have been grown to about 300 published words
each, a few levels at a time: levels 4 to 7 publish 307, 304, 293 and 297,
levels 8 to 11 publish 305, 307, 297 and 302, and levels 12 to 15 publish 304,
302, 298 and 274. Levels 14 and 15 offer writers every word in their band, and
most of the rarest words are technical, archaic or spelling variants, so level
15 stops short of 300 rather than publish unsuitable words.
The generator ranks them by
conversational usefulness (adjectives, verbs, adverbs and abstract nouns score
higher than plant, animal or chemical names) and reserves a mix of parts of
speech: 40% adjectives, 30% verbs, 25% nouns, 5% adverbs. Writers then drop
words that are archaic, narrow jargon, spelling variants or distressing.

## Easier than their frequency: transparent derivatives

Frequency over-rates words built from a common word. *Dishearten* (Zipf 1.63)
is rare in print, yet anyone who knows *heart* and *dis-* can work it out. So
`select_candidates.py` (rule 8) moves such a word down:

- **Covered affixes.** Prefixes dis-, un-, re-, mis-, over-, under-, out-,
  en- (em- before b, m, p); suffixes -ness, -less, -ful, -ish, -ly, -ment,
  -able, -ity, -ize, -er, -en. Also compounds of two common words
  (*barehanded*, *backdate*), each part at least 4 letters and Zipf 3.5.
- **The base must be real and much more common.** After undoing the usual
  spelling changes (*happiness* → *happy*, *reddish* → *red*, *curiosity* →
  *curious*), the base must be a WordNet lemma of a part of speech the affix
  takes (dis- makes a verb from a verb or noun, -ness a noun from an
  adjective, and so on), at least Zipf 2.5, and at least a whole Zipf point
  more common than the word.
- **The meaning must follow.** re- counts only when the first definition says
  "again" or "anew", en- only when it says "make", "put" or "cause to", and
  -er only when it names a person or a device. So *repose*, *remiss* and
  *liver* stay where they are.
- **Chains.** Up to two steps are followed (*dishearten* → *hearten* →
  *heart*, *fearfulness* → *fearful* → *fear*), and the most common base wins.
- **How far.** Two levels down (0.4 Zipf in levels 4 to 15), or four when the
  base is very common (Zipf 4.5 or more), never below level 1.
- **Exceptions.** `tools/wordlist/opaque_derivatives.txt` lists words that
  pass every check but whose meaning does not follow from the parts
  (*bashful*, *hoodwink*, *underwrite*). Add to it when a false positive turns
  up; never edit `words.json`.

A demoted word keeps its Zipf value and carries `frequencyLevel`, the level
that value alone gives, so the band check (WORD-004) still holds: it is one to
four levels above `level` (fewer than two only where level 1 stops it). About
610 published words are demoted, for example *dishearten* and *fearfulness*
(12 → 8), *cheerless* and *filthiness* (12 → 10) and *unexciting* (10 → 6).
Rare words with no common base, such as *finagle* and *obsequious*, keep their
level.

## Easier than their frequency: spoken-register words

Frequency also under-rates words people mostly hear rather than read. Written
corpora dominate wordfreq, so a word that is common in conversation but rare in
print looks harder than it is. So `select_candidates.py` (rule 9, WORD-015)
uses the register labels of English Wiktionary:

- **Which labels.** Only *informal*, *colloquial* and *slang* move a word.
  The labels file also records *formal*, *literary*, *archaic* and *dated*;
  they move nothing.
- **Which sense.** The labels must belong to the word's primary sense: the
  Wiktionary sense, of the word's primary part of speech, whose gloss matches
  the word's primary WordNet definition (with its synonyms). A gloss matches
  when it shares at least two content words with it, the Dice overlap is at
  least 0.25, and no other gloss scores as high. When no gloss matches that
  clearly, more than half of that part of speech's senses must carry such a
  label (half is not enough). A matched sense without such a label means no
  move, however many other senses have one.
- **How far.** Two levels easier, never below level 1. It stacks with the
  derivative rule, but the two together move a word at most four levels
  (*gutless*: derivative of *gut* and informal, 8 → 4), so `frequencyLevel`
  stays one to four above `level`.
- **Never harder, never removed.** A label only ever lowers a level. A word
  Wiktionary does not label, or does not have, keeps its other levels, and no
  label adds or drops a candidate.

The labels are a pinned input, `data/wiktionary-labels.tsv`, extracted from
Kaikki.org's wiktextract dump of English Wiktionary (CC BY-SA 4.0); its
header records the source URL, the download date and the SHA-256 of the
extract (see [the pipeline](pipeline.md)). Each candidate row records why it
moved: `derivedFrom` for the derivative rule and `registerLabel` (`labels`,
`match` = `sense` or `majority`, and the matched `gloss`) for this one. The
published `words.json` keeps only `frequencyLevel`.

50 published words moved with the December 2026 extract, for example
*pricey* and *freaky* (4 → 2), *faze* and *peeve* (6 → 4), *bamboozle* and
*kibosh* (10 → 8), *copacetic* (12 → 10) and *mingy* (15 → 13). Wiktionary
does not label every spoken word: *nitpick*, *scraggly*, *kibitz* and
*finagle* carry no informal, colloquial or slang label in its primary sense
(or none at all), so they keep their frequency level, as does *castigate*,
which is labelled formal.

## Known limitations

- Frequency counts spellings, not meanings. "August" (the month) inflates
  "august" (dignified). Such words carry a caveat in the candidate files and
  were reviewed by hand.
- Frequency is not difficulty. Transparent derivatives and words Wiktionary
  labels informal, colloquial or slang are now moved easier (see above), but
  both checks are deliberately conservative: a derivative they miss, a spoken
  word Wiktionary does not label (*nitpick*, *kibitz*), or a word whose
  meaning is easy for another reason, can still be easier than its level
  suggests.
- The sense match is a word-overlap heuristic. It can pick the wrong
  Wiktionary sense when glosses are short or worded very differently from
  WordNet's; the majority fallback then decides.
- Frequency counts a lemma's own spelling only. A word mostly met in an
  inflected form (*abash* beside the far more common *abashed*) looks rarer
  than it is; writers drop such words rather than the pipeline adjusting
  them.
