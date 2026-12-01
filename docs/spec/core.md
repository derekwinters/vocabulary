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

## Build checklist

- [x] `AppClock` reads the default zone on every call; `AppClockTest` changes the default zone
      after building the clock and sees the new zone (CORE-CLOCK-001 second invariant).
- [x] `pr.yml` greps `app/src/main` for the forbidden reads outside `AppClock.kt`
      (CORE-CLOCK-001 first invariant).
- [x] `VocabularyApp.clock` is the one instance, open for tests to override.
- [x] Store listing reviewed: this page is `store: omit`, and any claim in
      `docs/store/listing.md` that cites it is still true (STORE-LIST-002, STORE-LIST-003).
