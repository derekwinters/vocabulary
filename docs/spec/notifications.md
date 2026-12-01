<!-- store: headline -->

# Notifications

One reminder a day, at a time the user picks, saying the word of the day is ready. It never
gives the word away, and it is not shown once the day's word is answered. Alarms are inexact,
so the app needs no exact-alarm permission.

- **NOTIF-001** One notification channel, id `daily_word`, name "Daily word", default
  importance, created at app start.
- **NOTIF-002** Onboarding's last step (PLACE-001) shows "Get a reminder for your daily word"
  with the time (default 09:00, changeable with a time picker), "Turn on" and "Not now". "Turn
  on" enables the reminder and, on Android 13+, then asks for `POST_NOTIFICATIONS`; the
  reminder stays enabled whatever the answer (NOTIF-009), and onboarding completes once it is
  given. "Not now" leaves it disabled and does not save the time. The
  permission is asked nowhere else automatically.
- **NOTIF-003** While the reminder is enabled one alarm is armed, with
  `AlarmManager.setAndAllowWhileIdle(RTC_WAKEUP, …)`, at the next local date-time strictly
  after now at the reminder time (minute precision). A time that does not exist that day
  (daylight saving gap) fires at the first instant after the gap; a repeated time fires at its
  first occurrence. The time is local wall-clock: 09:00 stays 09:00 across zone changes.

  **Invariant — The app never uses or declares exact alarms.** No `setExact*`, no
  `SCHEDULE_EXACT_ALARM`, no `USE_EXACT_ALARM`; Android may deliver the reminder some minutes
  late, which is accepted.
- **NOTIF-004** When the alarm is delivered the app re-arms the next one first, then, for the
  current local date: chooses the word of the day if none is chosen yet (SELECT-007), and posts
  the notification unless NOTIF-005 or NOTIF-010 says not to.
- **NOTIF-005** No notification is posted for a date whose word of the day is answered, and a
  posted one is cancelled when the word is answered (TODAY-006).

  **Invariant — Answering suppresses the notification, never the schedule.** Tomorrow's alarm
  is armed either way.
- **NOTIF-006** The notification's title is "Word of the day" and its text is "Your word of the
  day is ready — level *n*", *n* being the chosen word's level.

  **Invariant — The notification never reveals the word.** No word, definition, example or
  synonym appears in the title, text, sub-text, ticker or public version; the lock-screen
  version is the same as the full one.
- **NOTIF-007** Tapping it opens the app on Today and dismisses it (auto-cancel). While
  onboarding is incomplete it opens onboarding instead (HOME-006). It has no action buttons.
  Its PendingIntent is `FLAG_IMMUTABLE`.
- **NOTIF-008** The alarm is recomputed at app start, when the reminder is turned on or off or
  its time changes, after a restore (BACKUP-008), after each delivery, and on
  `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED` and `MY_PACKAGE_REPLACED`. Turning the
  reminder off cancels the alarm; a delivery that still arrives after that posts nothing.
- **NOTIF-009** When notifications are blocked (permission denied on Android 13+, or turned off
  for the app or the channel) while the reminder is enabled, Settings shows under the reminder
  "Notifications are blocked for this app" with "Open settings", which opens the app's system
  notification settings. Settings re-checks on resume.
- **NOTIF-010** A delivery more than 2 hours after its scheduled time (e.g. held while the phone
  was off) is not shown, and at most one notification is posted per date: the last notified
  date is remembered locally, and a second delivery for the same date is ignored.

## Build checklist

- [x] Next trigger time is a pure function of now, zone and reminder time, unit tested for
      "strictly after now", the DST gap and overlap, and a zone change (NOTIF-003).
- [x] A unit test parses the manifest: no `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`; and a grep
      step in CI finds no `setExact` under `app/src/main` (NOTIF-003 invariant).
- [x] The notification text is built by a pure function from the level only; its signature
      takes no word (NOTIF-006 invariant).
- [x] Receiver checks answered, staleness and last-notified date, and always re-arms first
      (NOTIF-004, NOTIF-005 invariant, NOTIF-010).
- [x] Robolectric test for notification content, channel and tap intent (NOTIF-001, NOTIF-006,
      NOTIF-007).
- [x] Store listing reviewed: every claim in `docs/store/listing.md` that cites this page is
      still true, and at least one does (`store: headline`; STORE-LIST-003, STORE-LIST-004).
