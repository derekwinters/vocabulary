<!-- store: omit -->

# Core

Rules that hold across the whole app rather than for one feature.

- **CORE-CLOCK-001** Every current date, time and time zone the app uses comes from the one
  injected app clock: `AppClock`, created once by `VocabularyApp` and handed to every screen,
  ViewModel, repository, scheduler and receiver that needs it. "Today" is the local date in the
  device's current time zone, read from that clock at the moment it is needed. Tests and the
  store screenshots replace it with `Clock.fixed(instant, zone)`.

  **Invariant — Nothing under `app/src/main` reads the system clock except `AppClock.kt`:** no
  no-argument `now()`, no `System.currentTimeMillis()` and no `Clock.system*` anywhere else.
  `pr.yml` fails a pull request that breaks this.

  **Invariant — The clock's zone is read on every call, never saved when the clock was built,**
  so a time-zone change is seen at once by a clock built at process start.

- **CORE-SCHEMA-001** The Room database schema the build exports to `app/schemas/` (Room's
  `schemaDirectory`) is committed, so every schema change shows in a pull request's diff.

  **Invariant — The committed Room schema matches the one the build exports.** `pr.yml` fails a
  pull request whose build exports a schema under `app/schemas/` that differs from the committed
  one or is not committed, and its error says how to fix it: apply the `record-store-screenshots`
  label, whose run commits the exported schema to the side branch
  `store-screenshots/pr-<number>` with the store images (STORE-SHOT-009), and bring that commit in
  with your own push. While no schema file is committed at all, the check only warns, until the
  first recording commits one.

## Build checklist

- [x] `AppClock` reads the default zone on every call; `AppClockTest` changes the default zone
      after building the clock and sees the new zone (CORE-CLOCK-001 second invariant).
- [x] `pr.yml` greps `app/src/main` for the forbidden reads outside `AppClock.kt`
      (CORE-CLOCK-001 first invariant).
- [x] `VocabularyApp.clock` is the one instance, open for tests to override.
- [x] `pr.yml` compares `app/schemas/` with the committed copy after the build (`git status
      --porcelain`), failing on a difference and only warning while none is committed;
      `record-store-screenshots.yml` commits the exported schema with the store images
      (CORE-SCHEMA-001 and its invariant).
- [ ] The first exported schema is committed under `app/schemas/` (CORE-SCHEMA-001).
- [x] Store listing reviewed: this page is `store: omit`, and any claim in
      `docs/store/listing.md` that cites it is still true (STORE-LIST-002, STORE-LIST-003).
