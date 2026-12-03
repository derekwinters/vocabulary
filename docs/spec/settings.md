<!-- store: omit -->

# Settings

The Settings tab, titled "Settings": a list of labelled items in sections. Every setting is
stored in Room (BACKUP-007) and applies at once; there is no Save button.

- **SETTINGS-001** Sections and items, in order:
  - **Reminder**: "Daily reminder" switch (NOTIF-002); "Reminder time" (NOTIF-003), shown
    and enabled only while the switch is on; the blocked-notifications row (NOTIF-009).
  - **Learning**: "Daily contexts" (SETTINGS-003); "Retake placement test" (PLACE-012);
    "Reset tag preferences" (TAG-005).
  - **Your data**: "Back up to a file" (BACKUP-003); "Restore from a file" (BACKUP-005).
  - **Advanced**: "How it works" — "See why each word was chosen" (WHY-001).
  - **About**: "About and licences" (SETTINGS-009).

  Each item has a title and a one-line subtitle showing its current value where it has one
  (e.g. "9:00 AM", "Work, Family, Food", "Level 6 · B2").
- **SETTINGS-002** Turning the reminder on from Settings on Android 13+ asks for
  `POST_NOTIFICATIONS` if it is not granted and the system will still show the prompt;
  otherwise it shows the NOTIF-009 row.
- **SETTINGS-003** "Daily contexts" opens the PLACE-002 chip picker as a full-window screen
  with the current choice selected; changes save on each tap. A change affects only which
  examples are shown (TODAY-005), including for words already revealed.
- **SETTINGS-004** Retake and reset each confirm first, with the texts in PLACE-012 and TAG-005.
- **SETTINGS-005** The reminder time uses the Material 3 time picker in the device's 12/24-hour
  format.
- **SETTINGS-006** Backup and restore follow BACKUP-003 to BACKUP-008.
- **SETTINGS-007** The theme follows the system light/dark setting, with Material 3 dynamic
  colour on Android 12+ and the app's own palette below; there is no theme setting.
- **SETTINGS-008** Times and dates are shown in the device's locale format.
- **SETTINGS-009** "About and licences" (full-window) shows: the app's name and version
  (`versionName`); "Words: dataset *datasetVersion*, *license*" followed by each `attribution`
  line verbatim (WORD-001); the statement "Word frequencies from wordfreq 3.1 by Robyn Speer
  (CC BY-SA 4.0), which includes data derived from SUBTLEX and OpenSubtitles. Definitions from
  Open English WordNet 2024 (CC BY 4.0), based on Princeton WordNet 3.0 (WordNet License).
  Informal, colloquial and slang labels from English Wiktionary (CC BY-SA 4.0), extracted by
  Kaikki.org. The word list is shared under CC BY-SA 4.0."; the app's own licence (no open-source licence is
  granted for the app's own code, docs/licenses.md); and the licences of the bundled open-source libraries. Links
  open in the user's browser; the app itself makes no connection (PRIV-001).

  **Invariant — The dataset credit is always reachable in the app.** It is read from the
  bundled file, not typed into a screen, so a new dataset's attribution shows without a code
  change.

## Build checklist

- [x] Robolectric test: every SETTINGS-001 item is present, labelled, in order, and opens its
      screen or dialog (`SettingsScreenTest`).
- [x] Reminder time hidden while the reminder is off (SETTINGS-001).
- [x] About shows the bundled file's `attribution` lines (SETTINGS-009 invariant;
      `AboutScreenTest` loads a word list whose credit no code knows).
- [x] Store listing reviewed: this page is `store: omit`, and any claim in
      `docs/store/listing.md` that cites it is still true (STORE-LIST-002, STORE-LIST-003).
