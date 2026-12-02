# Word levels

Levels come from how often a word appears in real English, measured on the
[Zipf scale](https://github.com/rspeer/wordfreq#usage): the base-10 log of
occurrences per billion words. Zipf 6 is once per thousand words, Zipf 3 is
once per million.

| Level | Name | Approx. CEFR | Zipf range | Example words |
|---|---|---|---|---|
| 1 | Everyday | A1 | 5.0 and up | remember, enjoy, whole |
| 2 | Familiar | A2 | 4.6 to 5.0 | prevent, recommend, blame |
| 3 | Common | B1 | 4.2 to 4.6 | consistent, pretend, lazy |
| 4 | Solid | B1 | 3.8 to 4.2 | ambitious, compassion, examine |
| 5 | Confident | B2 | 3.4 to 3.8 | despise, embarrass, attain |
| 6 | Articulate | B2 | 3.0 to 3.4 | affectionate, vouch, zest |
| 7 | Eloquent | C1 | 2.6 to 3.0 | apologetic, quash, ambivalence |
| 8 | Refined | C1 | 2.2 to 2.6 | sardonic, fallible, extol |
| 9 | Erudite | C2 | 1.8 to 2.2 | nitpick, castigate, scraggly |
| 10 | Rare gems | C2 | 1.4 to 1.8 | abashed, punctilious, cockamamie |
| 11 | Scholarly | C2+ | 1.2 to 1.4 | sesquipedalian, otiose, kibitz |
| 12 | Lexicographer | C2+ | 1.0 to 1.2 | captious, opprobrious, bloviate |

Bands 2 to 10 are 0.4 Zipf wide. Levels 11 and 12 are 0.2 wide: wordfreq's
large English list stops at Zipf 1.0, so there is no rarer band to take, and
a narrower band keeps each level a real step up. The lower bound is inclusive. CEFR labels are rough
orientation only; CEFR itself is defined by skills, not word lists.

Levels 1 and 2 mostly exist so the placement test can confirm a floor. The
word of the day is drawn from the levels around the learner's placement.

## Choosing words within a level

Each level has thousands of possible words. The generator ranks them by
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
- **How far.** One level down, or two when the base is very common (Zipf 4.5
  or more), never below level 1.
- **Exceptions.** `tools/wordlist/opaque_derivatives.txt` lists words that
  pass every check but whose meaning does not follow from the parts
  (*bashful*, *hoodwink*, *underwrite*). Add to it when a false positive turns
  up; never edit `words.json`.

A demoted word keeps its Zipf value and carries `frequencyLevel`, the level
that value alone gives, so the band check (WORD-004) still holds. About 390
published words are demoted, for example *dishearten* and *fearfulness* (10 →
8), *cheerless* and *filthiness* (10 → 9) and *unexciting* (9 → 7). Rare words
with no common base, such as *finagle*, *obsequious* and *pusillanimous*, keep
their level.

## Known limitations

- Frequency counts spellings, not meanings. "August" (the month) inflates
  "august" (dignified). Such words carry a caveat in the candidate files and
  were reviewed by hand.
- Frequency is not difficulty. Transparent derivatives are now demoted (see
  above), but the check is deliberately conservative: a derivative it misses,
  or a word whose meaning is easy for another reason, can still be easier
  than its level suggests.
- Frequency counts a lemma's own spelling only. A word mostly met in an
  inflected form (*abash* beside the far more common *abashed*) looks rarer
  than it is; writers drop such words rather than the pipeline adjusting
  them.
