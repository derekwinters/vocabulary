# 0002: Sign release builds with a stable release keystore

Status: accepted. How this key relates to Google Play's keys is in
[ADR 0004](0004-play-app-signing-and-publishing.md).

## Context

Android only installs an update over an existing app when the new APK is signed by the same
certificate. Anything else is refused (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), and the only way
past it is to uninstall, which deletes the app's placement result, word history, reviews and tags.

Debug-signed releases are ruled out ([ADR 0001](0001-no-debug-signed-releases.md)): every CI
runner generates its own debug key, so consecutive releases could not be relied on to upgrade in
place. The owner keeps a release keystore in each sibling Android app's repository secrets
(Simple Stretch, Simple Water, Interval Trainer); this repository uses the same secret names.

## Decision

Release builds are signed with one stable, owned keystore. It reaches a build only as repository
secrets, never as a committed file or Gradle property:

| Secret | Holds | Required |
| --- | --- | --- |
| `ANDROID_KEYSTORE_BASE64` | the keystore file, base64-encoded | yes |
| `ANDROID_KEYSTORE_PASSWORD` | the keystore password | yes |
| `ANDROID_KEY_ALIAS` | the alias of the signing key | yes |
| `ANDROID_KEY_ALIAS_PASSWORD` | that key's password | yes |
| `ANDROID_KEYSTORE_SHA256` | the signing certificate's SHA-256 fingerprint | no (pin, if set) |

- `app/build.gradle.kts` reads `ANDROID_KEYSTORE_PATH` (the decoded file),
  `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_ALIAS_PASSWORD` from the
  environment and signs `release` with v1, v2 and v3 schemes stated explicitly.
- **Invariant — when any of those four is missing, the `release` build type is left unsigned,
  never debug-signed.** An unsigned APK cannot be installed, so it cannot be mistaken for a
  release; a debug-signed one would install and only fail at the next upgrade.
- `release-please.yml` fails before building if a required secret is missing (naming it, never
  printing a value), decodes the keystore into the runner temp directory with `umask 077`, builds,
  removes the keystore in an `always()` step, and runs `.github/scripts/verify_release_signature.py`
  (`apksigner verify --print-certs`) before attaching the APK. The gate rejects unsigned,
  debug-signed and multi-signer APKs and, when `ANDROID_KEYSTORE_SHA256` is set, any certificate
  other than the pinned one. A manual `workflow_dispatch` with `backfill_tag` re-signs and
  re-attaches the APK and AAB for an existing release.
- The release Android App Bundle (`simple-vocabulary-<version>-release.aab`, the Google Play upload
  format) is built in the same step, signed with the same key, and attached beside the APK. AGP
  signs an AAB with a JAR (v1) signature only, so the same gate checks it with
  `jarsigner -verify -strict` and `keytool -printcert -jarfile` and applies the same rules.
  It also rejects an AAB whose signer certificate has expired or is not yet valid, and any
  jarsigner warning outside the short allowlist in the script's docstring. The allowlist also
  accepts the POSIX-attributes warning and the JarFile/JarInputStream inconsistency notes that
  JDK 17 prints for a real AGP-built bundle, in the signed-in-JarFile direction only.
  **Invariant — an unsigned or debug-signed AAB is never attached or uploaded:** the gate runs
  before every attach or upload of an AAB, and a failure ends the job.
- `pr.yml` builds a release-signed APK (artifact `simple-vocabulary-release-apk`, 14 days) for pull
  requests from branches of this repository, so a PR build can be installed over the released app,
  and the release-signed AAB (artifact `simple-vocabulary-release-aab`, 14 days), both through the
  gate first.
  Fork PRs never receive the secrets and skip those steps.
- Debug builds keep the debug key.

## Consequences

- **The key must never change and must not be lost.** A different key means every install has to
  be uninstalled (losing its data) to take the next update. The owner keeps the keystore outside
  this repository.
- Installs of debug builds must be uninstalled **once** before the first release-signed build is
  installed. From then on, releases and same-repository PR release builds upgrade in place.
- The application ID, `io.github.derekwinters.simple_vocabulary_android`, is fixed from the first
  release: a different ID would install as a separate app, not as an update.
- The debug APK artifact and a release-signed build cannot be installed over each other (same
  application ID, different keys).
- Local `assembleRelease` or `bundleRelease` without the secrets produces an unsigned APK or AAB,
  by design.
- An AAB uploaded to Google Play with Play App Signing is re-signed by Google: what users install
  from Play carries the app-signing key Play holds. ADR 0004 enrols this key as that app-signing
  key (and keeps it as the upload key), so Play installs and the GitHub-released APK share one
  signature.
- The secret names above are the sibling repositories'; until they are set here, the release job
  fails at its first step and names the missing one, and pull requests skip their release-signed
  builds with a warning.
