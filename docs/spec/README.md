# Specification

Behaviour of the app, one page per area. Every requirement has an ID; code comments and unit
tests reference these IDs. Change the spec before the code.

| Page | IDs | Covers |
| --- | --- | --- |
| [words.md](words.md) | WORD-001 … WORD-012 | The bundled word list's contract, levels on the Zipf scale, validation, seeding and re-seeding without touching history |
| [placement.md](placement.md) | PLACE-001 … PLACE-013 | Onboarding, daily contexts, the question form and distractors, the adaptive placement test, its estimator, skip and retake |
| [selection.md](selection.md) | SELECT-001 … SELECT-012 | Target level, pool, the score factors, the seeded weighted draw, one word per day, selection traces, register familiarity from "I already knew this" |
| [steering.md](steering.md) | TAG-001 … TAG-006 | Thumbs up/down, "not relevant" tags, tag weights recomputed from the vote log, reset |
| [today.md](today.md) | TODAY-001 … TODAY-016 | The Today tab: quiz then reveal, example choice, level adaptation and its weekly limit, midnight, practice words, re-reading after a restore, "I already knew this" and its streak |
| [review.md](review.md) | REVIEW-001 … REVIEW-008 | History list, word detail, Leitner review quizzes, due badge, known words skipping review |
| [progress.md](progress.md) | PROG-001 … PROG-006 | Level card and chart, streak, words learned, accuracy by level |
| [notifications.md](notifications.md) | NOTIF-001 … NOTIF-010 | The daily reminder: permission, inexact alarm, rescheduling, content that never reveals the word, suppression |
| [backup.md](backup.md) | BACKUP-001 … BACKUP-011 | Backup file format, export and import through the system file picker, atomic restore, Android backup |
| [settings.md](settings.md) | SETTINGS-001 … SETTINGS-009 | Settings tab items, theme, About and the dataset's licence and attribution |
| [transparency.md](transparency.md) | WHY-001 … WHY-008 | "How it works": selection traces, tag weights and their votes, level history, placement records, the rules, register familiarity in a trace |
| [screens.md](screens.md) | HOME-001 … HOME-007 | Bottom navigation bar, full-window screens, navigation motion, first-run routing |
| [core.md](core.md) | CORE-CLOCK-001, CORE-SCHEMA-001 | The one injected app clock, and the check that nothing else reads the system clock; the committed Room schema and the check that it matches the exported one |
| [privacy.md](privacy.md) | PRIV-001 … PRIV-004 | No internet access, on-device data, the permission set, the privacy policy |
| [store-listing.md](store-listing.md) | STORE-SHOT-001 … STORE-SHOT-017, STORE-ICON-001 … STORE-ICON-005, STORE-GRAPHIC-001 … STORE-GRAPHIC-007, STORE-LIST-001 … STORE-LIST-008, STORE-DOCS-001 | Google Play phone screenshots: the shots, their frozen inputs, layout, recording (on a deliberate label) and verifying; the store icon rendered from the launcher icon and the feature graphic's text and two showcase phones; the listing text, its claims' requirement IDs, the drift check and the release's listing zip; the app's launcher label matching the store title |
| [screenshots.md](screenshots.md) | SCREENS-001 … SCREENS-007 | The screen gallery: every screen and state in light and dark, drawn from the showcase data, verified on every pull request with a job summary of what changed, recorded on the same label as the store images, and shown on the Screens docs page |

Dates and times everywhere come from the one injected app clock ([CORE-CLOCK-001](core.md)); "today" is the
local date in the device's current time zone.

Every page except this one starts with a store marker line, `<!-- store: headline -->` or
`<!-- store: omit -->`, saying whether the Google Play listing must mention it
([STORE-LIST-002](store-listing.md#listing-text)).

A bold **Invariant — …** sentence marks a rule a technically-correct implementation could still
break; treat it as a hard constraint on *how* the behaviour is built, not only what it outputs.
