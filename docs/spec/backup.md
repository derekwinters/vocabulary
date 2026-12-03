<!-- store: headline -->

# Backup

The user can save everything to one file and restore it on another phone, with no storage
permission and no network: the system file picker chooses where the file goes. Android's own
device backup and phone-to-phone transfer also carry the app's data.

## The file

- **BACKUP-001** A backup is one UTF-8 JSON object:

  | Field | Content |
  | --- | --- |
  | `format` | Always `"simple-vocabulary-backup"`. |
  | `formatVersion` | Integer, `2` for this page (BACKUP-012). |
  | `exportedAt` | ISO-8601 instant with offset. |
  | `appVersion`, `datasetVersion` | Of the exporting app. |
  | `installId` | SELECT-006. |
  | `settings` | Reminder on/off and time, contexts, onboarding done, tag reset time. |
  | `level` | *L*, *s*, last change date (TODAY-008, TODAY-009). |
  | `levelEvents` | TODAY-010. |
  | `placements` | PLACE-013. |
  | `days` | Each date's word of the day with its options and answer (SELECT-008, TODAY-002). |
  | `practice` | Practice words with options and answers (TODAY-012). |
  | `votes` | TAG-004. |
  | `review` | Each word's box, due date and review answers (REVIEW-003, REVIEW-004). |
  | `traces` | Selection traces (SELECT-009); present only if included (BACKUP-004). |

  Every reference to a word is `{"id", "word", "pos", "level", "definition"}`: its id plus its
  snapshot (WORD-010). Dates are `yyyy-MM-dd`, times `HH:mm`, and every date-time (`exportedAt`
  and the others below) is ISO-8601 with the exporting phone's offset, e.g.
  `2026-12-04T09:40:00-05:00`. A null value is left out.

  The fields of each part, in the order they are written:

  | Part | Fields |
  | --- | --- |
  | top level | also `createdAt`, the date-time the install was first made |
  | `settings` | `reminderEnabled`, `reminderTime` (`HH:mm`), `contexts` (tag ids), `onboardingDone`, `tagResetAt` |
  | `level` | `level` (*L*), `score` (*s*), `lastChangeDate` |
  | `levelEvents[]` | `at`, `date`, `source`, `word`, `outcome`, `expected`, `scoreBefore`, `scoreAfter`, `levelBefore`, `levelAfter`, `heldByWeeklyLimit`, `knewIt` (a TODAY-015 top-up), `weeklyLimitLifted` (TODAY-016) |
  | `placements[]` | `at`, `date`, `source`, `algorithmVersion`, `placedLevel`, `rule`, `questions[]`: `number`, `word`, `askedLevel`, `options`, `correctOption`, `chosenOption`, `correct` |
  | `days[]` | `date`, `word`, `options`, `correctOption`, `chosenAt`, `answeredAt`, `chosenOption`, `correct`, `expected` (the answer's *p*, TODAY-008), `knewItAt` (TODAY-014) |
  | `practice[]` | `date`, `purpose` (`practice-<n>`), then as `days[]` |
  | `votes[]` | `word`, `up`, `notRelevantTags`, `firstCastAt`, `lastChangedAt`, `source` |
  | `review[]` | `word`, `box`, `dueDate`, `enteredDate`, `answers[]`: `date`, `answeredAt`, `options`, `correctOption`, `chosenOption`, `correct`, `boxBefore`, `boxAfter`, `dueAfter` |
  | `traces[]` | `date`, `purpose`, `at`, `algorithmVersion`, `level`, `levelScore`, `targetLevel`, `rangeMin`, `rangeMax`, `poolSize`, `poolExhausted`, `seed`, `r`, `scoreSum`, `tagWeights` (tag id to weight), `chosen`, `candidates[]`: `poolRank`, `word`, `levelFit`, `tags` (`tag`, `weight`), `tagFactor`, `noveltyFactor`, `score`, `probability`, `chosen`, `registerOffset`; then `registers[]`: `tag`, `answered`, `known`, `offset` (SELECT-011) |

  `word`, `chosen` (in a trace) and each entry of `options` are word references. `chosenOption`
  is the index into `options`, left out for "I don't know"; an answer is `answeredAt` present. A
  word of the day is linked to its trace by `date` and `purpose` (`daily` for `days[]`).
  Database row ids are never written.
- **BACKUP-002** The app reads any `formatVersion` from 1 up to its own, and ignores unknown
  fields at every level, so a backup from a newer app of the same format version restores in
  an older one. `formatVersion` is raised only for a change an older reader would misread, and
  a file with a higher `formatVersion` is refused with "This backup was made by a newer version
  of Simple Vocabulary. Update the app, then try again."

- **BACKUP-011** The fields TODAY-014 to TODAY-016 and SELECT-011 added (`expected`, `knewItAt`,
  `knewIt`, `weeklyLimitLifted`, `registerOffset`, `registers`) are optional and do not change
  `formatVersion`: an app that reads `formatVersion` 2 but predates them ignores them
  (BACKUP-002) and misreads nothing it uses. A file without them, whether `formatVersion` 1
  (BACKUP-012) or a version 2 file written before they existed, restores as before they
  existed: no record marked known and no stored *p* (so "I already knew this" is not offered for
  those records, TODAY-014), no event a top-up or lifted, every candidate's register offset 0,
  and no register rows. The full check (BACKUP-005) also refuses a `knewItAt` that does not
  parse or that is on a record not answered correctly, and an `expected` outside 0 to 1.

- **BACKUP-012** `formatVersion` 2 is the 15-level scale (WORD-002); version 1 files were written
  on the 12-level scale. An older app would read a version 2 level as an old level, so it is
  refused there (BACKUP-002). Restoring a version 1 file remaps it as the re-seed does (WORD-014):
  `level.level` and `level.score`, and each level event's `levelBefore`, `levelAfter`,
  `scoreBefore` and `scoreAfter`. Word references, placements and traces are restored as
  written. Its preview (BACKUP-006) shows the remapped level.

  **Invariant — A file is remapped only when its `formatVersion` says it is on the old scale.**
  The decision never looks at the values, so a version 2 file with a level of 3 is never
  mistaken for an old one, and remapping is never applied twice.

## Export

- **BACKUP-003** "Back up to a file" (SETTINGS-006) opens the system save dialog
  (`ACTION_CREATE_DOCUMENT`, type `application/json`) with the name
  `simple-vocabulary-backup-<yyyy-MM-dd>.json`, and writes the file there. Success shows "Backup
  saved"; failure shows the error and leaves no partial file reported as saved. The whole file
  is built before the document is opened, and a document whose write failed is deleted where
  its provider allows.
- **BACKUP-004** Before the dialog, a full-window "Back up to a file" screen (HOME-004) shows a
  checkbox "Include the reasoning behind each word (larger file)" that decides whether `traces`
  is included; it is checked by default. Its "Save backup" button opens the dialog.

## Import

- **BACKUP-005** "Restore from a file" opens a full-window "Restore from a file" screen
  (HOME-004) that opens the system file picker at once (`ACTION_OPEN_DOCUMENT`, types
  `application/json` and `*/*`, since some providers mislabel JSON); cancelling the picker goes
  back. The file is read and fully validated before anything changes: `format`,
  `formatVersion`, required fields and types, dates, and that word references have an `id` or
  `word`. Files over 20 MB are refused.
  An invalid file shows "This file isn't a Simple Vocabulary backup" (or the BACKUP-002 message)
  and changes nothing.

  The full check also refuses: a date, time or date-time that does not parse; text that is not
  UTF-8; a word reference with neither `id` nor `word`, or without `pos`, `level` or
  `definition`; an option index outside its `options`; *L* outside 1 to 15 (1 to 12 in a
  `formatVersion` 1 file) or a review box
  outside 1 to 5; and two entries the database keeps one of (two `days` on one date, two
  `practice` or two `traces` with one `date` and `purpose`, two `votes` or two `review` entries
  for one word). An oversize file shows the invalid-file message.
- **BACKUP-006** A valid file shows a preview: export date, app version, level, and the number
  of days, practice words, votes and review words, and how many word references do not match
  this app's word list (WORD-011), counted once per word over every reference in the file.
  "Replace everything on this phone" asks "Replace all your data with this backup? This can't
  be undone." before restoring; Cancel changes nothing.
- **BACKUP-007** Restoring replaces all user data (everything in BACKUP-001, including
  `installId`, so the restored phone draws the same words) with the file's. Word references
  are matched to the current word list by WORD-011; unmatched ones are kept from their
  snapshot. A reference without an `id` takes the id of its WORD-011 match (or its `word` when
  none matches); one without a `word` takes the text of the word with its `id` (or empty text).
  `onboardingDone` false restores onboarding at its first step. A restore records a level event
  with source "restore", after the file's events: the date-time of the restore, *s* and *L*
  before from this phone just before it, and after from the file.

  **Invariant — A restore never leaves a half-applied state.** All user data, settings
  included, lives in Room, and the restore is one transaction that deletes and inserts every
  user table; any failure rolls back to exactly the data before. Nothing user-visible is kept
  outside Room (only the reminder's last-notified date, NOTIF-010, which is not restored).
- **BACKUP-008** After a restore the reminder alarm is recomputed (NOTIF-008) and the app shows
  Today, read again from the restored data (TODAY-013). When the file's onboarding is not done,
  onboarding opens at its first step at once instead (HOME-006), with no restart of the app.

  **Invariant — Today never holds a word record id across a restore.** A restore gives every
  word record a new row id, so no screen may answer or show a record by an id it read before
  the restore; Today observes its word by date, and answering a record that no longer exists
  changes nothing and never crashes.
- **BACKUP-009** **Invariant — Export then import is lossless.** Restoring a file into an empty
  app and exporting again gives the same JSON apart from `exportedAt` and the one level event
  the restore itself records (BACKUP-007).

## Android backup

- **BACKUP-010** Android Auto Backup and device-to-device transfer are enabled with no
  exclusions (`android:allowBackup="true"`, no backup rules; PRIV-004). They are handled by
  Android and Google, not the app.

## Build checklist

- [x] Serializer and validator are pure Kotlin, unit tested with fixtures: unknown fields, a
      higher `formatVersion`, missing fields, an unmatched word (BACKUP-002, BACKUP-005).
- [x] Round-trip test (BACKUP-009 invariant), with a record marked known, a top-up and a lifted
      event, and a trace with register rows.
- [x] A fixture without the knew-it and register fields, as `formatVersion` 2 and as
      `formatVersion` 1, restores with their defaults; a `knewItAt` on a wrong answer is refused
      (BACKUP-011).
- [x] Round-trip test (BACKUP-009 invariant).
- [ ] A `formatVersion` 1 fixture restores with its level, score and level events remapped and
      everything else as written; a version 2 file is not remapped (BACKUP-012 invariant).
- [x] A test makes the restore fail midway (e.g. a constraint violation in the last table) and
      finds every table unchanged (BACKUP-007 invariant).
- [x] No storage permission in the manifest; SAF only (PRIV-003).
- [x] Robolectric test: a restore with no word for today, while Today's quiz is shown, chooses
      today's word again and answering it is stored (BACKUP-008 invariant, TODAY-013).
- [x] Start routing reopens onboarding when a restore stores a step below done (BACKUP-008,
      HOME-006).
- [x] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
