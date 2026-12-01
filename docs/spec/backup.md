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
  | `formatVersion` | Integer, `1` for this page. |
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
  snapshot (WORD-010). Dates are `yyyy-MM-dd`, times `HH:mm`.
- **BACKUP-002** The app reads any `formatVersion` from 1 up to its own, and ignores unknown
  fields at every level, so a backup from a newer app of the same format version restores in
  an older one. `formatVersion` is raised only for a change an older reader would misread, and
  a file with a higher `formatVersion` is refused with "This backup was made by a newer version
  of Simple Vocabulary. Update the app, then try again."

## Export

- **BACKUP-003** "Back up to a file" (SETTINGS-006) opens the system save dialog
  (`ACTION_CREATE_DOCUMENT`, type `application/json`) with the name
  `simple-vocabulary-backup-<yyyy-MM-dd>.json`, and writes the file there. Success shows "Backup
  saved"; failure shows the error and leaves no partial file reported as saved.
- **BACKUP-004** Before the dialog, a checkbox "Include the reasoning behind each word (larger
  file)" decides whether `traces` is included; it is checked by default.

## Import

- **BACKUP-005** "Restore from a file" opens the system file picker (`ACTION_OPEN_DOCUMENT`,
  types `application/json` and `*/*`, since some providers mislabel JSON). The file is read and
  fully validated before anything changes: `format`, `formatVersion`, required fields and
  types, dates, and that word references have an `id` or `word`. Files over 20 MB are refused.
  An invalid file shows "This file isn't a Simple Vocabulary backup" (or the BACKUP-002 message)
  and changes nothing.
- **BACKUP-006** A valid file shows a preview: export date, app version, level, and the number
  of days, practice words, votes and review words, and how many word references do not match
  this app's word list (WORD-011). "Replace everything on this phone" asks "Replace all your
  data with this backup? This can't be undone." before restoring; Cancel changes nothing.
- **BACKUP-007** Restoring replaces all user data (everything in BACKUP-001, including
  `installId`, so the restored phone draws the same words) with the file's. Word references
  are matched to the current word list by WORD-011; unmatched ones are kept from their
  snapshot. A restore records a level event with source "restore".

  **Invariant — A restore never leaves a half-applied state.** All user data, settings
  included, lives in Room, and the restore is one transaction that deletes and inserts every
  user table; any failure rolls back to exactly the data before. Nothing user-visible is kept
  outside Room (only the reminder's last-notified date, NOTIF-010, which is not restored).
- **BACKUP-008** After a restore the reminder alarm is recomputed (NOTIF-008) and the app shows
  Today.
- **BACKUP-009** **Invariant — Export then import is lossless.** Restoring a file into an empty
  app and exporting again gives the same JSON apart from `exportedAt`.

## Android backup

- **BACKUP-010** Android Auto Backup and device-to-device transfer are enabled with no
  exclusions (`android:allowBackup="true"`, no backup rules; PRIV-004). They are handled by
  Android and Google, not the app.

## Build checklist

- [ ] Serializer and validator are pure Kotlin, unit tested with fixtures: unknown fields, a
      higher `formatVersion`, missing fields, an unmatched word (BACKUP-002, BACKUP-005).
- [ ] Round-trip test (BACKUP-009 invariant).
- [ ] A test makes the restore fail midway (e.g. a constraint violation in the last table) and
      finds every table unchanged (BACKUP-007 invariant).
- [ ] No storage permission in the manifest; SAF only (PRIV-003).
- [ ] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
