<!-- store: omit -->

# Privacy

The app stores its data on the phone and never goes online, so it sends nothing anywhere itself.
The user-facing [privacy policy](../privacy.md) says so in plain words and records the answers
given in Google Play's data safety form; this page is the contract that keeps the policy true.

**Invariant — The policy states only what the app does.** A pull request that changes what can
leave the device (network access, analytics, crash reporting, any SDK that sends data) or the
declared permission set must update the [privacy policy](../privacy.md), including its "Play
data safety form" answers, in the same pull request.

- **PRIV-001** The app declares no `INTERNET` permission. Nothing the app stores can be sent
  anywhere by the app itself. The word list, its definitions and its frequencies ship inside the
  app; nothing is downloaded.
- **PRIV-002** App data is stored only on the device: the Room database (the placement result,
  the words shown and when, the user's answers, thumbs up or down and tag choices, and the
  reasons recorded for each word choice) and the app's preferences (settings such as the
  reminder time). There are no accounts, analytics, ads, crash reporting or third-party SDKs that
  collect data.
- **PRIV-003** The declared permission set is exactly:
  - `POST_NOTIFICATIONS`: show the daily word reminder;
  - `RECEIVE_BOOT_COMPLETED`: re-arm the reminder after a restart.

  Adding or removing a permission is a change to this requirement and to the policy.

  **Invariant — The set is checked on the built APK, not only the source manifest.** Libraries
  merge their own manifest entries in; androidx.core adds a signature permission,
  `<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (declared and used), needed only
  by `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)` on Android 12L and older,
  which the app never calls. The manifest removes both with `tools:node="remove"`, and the
  APK declares no `<permission>` of its own.
- **PRIV-004** The privacy policy page covers PRIV-001 to PRIV-003 in plain words, and also:
  that Android's device backup may copy all of the app's data to the user's Google account,
  and device-to-device transfer may copy it to a new phone, both handled by Android and Google
  rather than the developer; that an export file the user makes is written only where the user
  chooses and is theirs to keep, move or delete; how to delete the data (clear the app's
  storage, or uninstall); that the app is not directed at children under 13; how the policy
  changes and how to get in touch; and the answers recorded for Play's data safety form.
  Because the backup wording says "all of the app's data", the manifest keeps
  `android:allowBackup="true"` on `<application>` with no `android:fullBackupContent` and no
  `android:dataExtractionRules`; `ManifestPermissionsTest` checks this.

## Build checklist

- [x] `ManifestPermissionsTest` reads the source manifest and asserts no `INTERNET` (PRIV-001),
      exactly the two permissions above (PRIV-003), and `allowBackup="true"` with no backup
      rules (PRIV-004).
- [x] The policy page lists what is stored, each permission, backup, the export file,
      deletion, children, changes and contact, and the data safety answers (PRIV-002, PRIV-004).
- [x] `ManifestPermissionsTest` also asserts the manifest removes androidx.core's
      `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (both entries) and declares no `<permission>`
      (PRIV-003).
- [x] `pr.yml` reads the built debug APK with `aapt2 dump permissions` and fails unless it uses
      exactly the two permissions above and declares none (PRIV-003). The debug build's
      dependencies are the release ones plus tooling that adds no permissions, so a library
      permission in a release build fails here too.
- [x] Store listing reviewed: this page is `store: omit`, and any claim in
      `docs/store/listing.md` that cites it is still true (STORE-LIST-002, STORE-LIST-003).
