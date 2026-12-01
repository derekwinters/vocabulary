# 0001: Never debug-sign a release

Status: accepted

## Context

The sibling Android apps started out debug-signing their release builds until a release keystore
existed (`release` used `signingConfig = signingConfigs.debug`, and the release workflow attached
that APK to each GitHub Release without any secret). That deferred key custody until there was a
store listing to install against, but it had a cost every one of them paid later:

- CI runners each generate their own debug key, so two releases may be signed by different keys,
  and updating in place fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. The fix is to uninstall
  and reinstall, which deletes the app's data.
- Moving to a stable keystore afterwards forced every existing install through one more
  uninstall and reinstall.

Simple Vocabulary is meant for daily use from its first release, with a placement result and a
history of words that should survive every update, and the owner already keeps release keystores
for the sibling apps as repository secrets.

## Decision

Simple Vocabulary has no debug-signed release phase. Release builds are signed with the stable
release keystore from the first release on ([ADR 0002](0002-release-signing-with-a-stable-keystore.md)),
read from environment variables (never a committed file), as the sibling Android repos do, and a
release build without the keystore is left unsigned rather than debug-signed.

## Consequences

- The release keystore secrets must exist before the first release is published; the release job
  fails, naming the missing secret, until they do (ADR 0002).
- Debug builds keep the debug key, and a debug build cannot be updated in place by a release build
  (or the other way round): uninstall it once first.
