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

Bands are 0.4 Zipf wide. The lower bound is inclusive. CEFR labels are rough
orientation only; CEFR itself is defined by skills, not word lists.

Levels 1 and 2 mostly exist so the placement test can confirm a floor. The
word of the day is drawn from the levels around the learner's placement.

## Choosing words within a level

Each level has thousands of possible words. The generator ranks them by
conversational usefulness (adjectives, verbs, adverbs and abstract nouns score
higher than plant, animal or chemical names) and reserves a mix of parts of
speech: 40% adjectives, 30% verbs, 25% nouns, 5% adverbs. Writers then drop
words that are archaic, narrow jargon, spelling variants or distressing.

## Known limitations

- Frequency counts spellings, not meanings. "August" (the month) inflates
  "august" (dignified). Such words carry a caveat in the candidate files and
  were reviewed by hand.
- Frequency is not difficulty. A rare but transparent word ("unexciting")
  can be easier than its level suggests.
