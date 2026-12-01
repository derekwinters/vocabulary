<!-- store: omit -->

# Screens

The app has four top-level screens, reached from a bottom navigation bar: Today, Review,
Progress and Settings. Everything else is a full-window screen opened from one of them, or the
first-run onboarding. Colours, type and icons follow the app's theme (SETTINGS-007), as in the
owner's other Simple apps.

- **HOME-001** A bottom navigation bar (Material 3 `NavigationBar`) is shown on each of the four
  top-level screens, with four items in this order: **Today**, **Review**, **Progress**,
  **Settings**. Every item has an icon and its text label, always shown; the selected item is
  highlighted. Review's item carries the due badge (REVIEW-005).

  **Invariant — Every bar item is labelled.** No tab is an unlabelled icon, and the labels show
  whether or not the item is selected.
- **HOME-002** Back on any top-level screen other than Today returns to Today; Back on Today
  leaves the app. Switching tabs keeps each tab's own state (such as scroll position) and
  never stacks one tab on another.
- **HOME-003** The top bar has no icon actions and no overflow menu. Today's title is the app's
  name, "Simple Vocabulary", read from `app_name` (STORE-LIST-008); each other tab's title is its
  name, with no back arrow.
- **HOME-004** Full-window screens cover the whole window with no bar and a back arrow: word
  detail (REVIEW-002), review session (REVIEW-004), practice (TODAY-012), daily contexts
  (SETTINGS-003), placement retake (PLACE-012), back up to a file (BACKUP-004), restore from a
  file and its preview (BACKUP-005, BACKUP-006), How it works and its pages (WHY-001 to
  WHY-006), About (SETTINGS-009). Back returns to the tab that opened them.
- **HOME-005** Navigation motion matches Simple Stretch: 300 ms in all, the outgoing
  fade taking the first 35% (105 ms) and the incoming fade the rest (195 ms):
  - **Tab to tab**: Material **fade through** (outgoing fades out; incoming fades in while
    scaling from 92% to 100%). The bar does not move; only its selected item changes.
  - **Tab to a full-window screen**, including one opened from the notification: Material
    **shared axis X**, forward: the tab and its bar slide 30 dp left and fade out, the new
    screen slides in from 30 dp right.
  - **Back**: the same in reverse, driven by the predictive back gesture where supported.

  **Invariant — No navigation uses the library's default cross-fade, and no two screens are
  ever shown part-transparent at the same time.** Every destination sets its own enter, exit,
  pop-enter and pop-exit motion from one shared definition.

  **Invariant — The bar never moves during a tab switch,** and leaves and returns only with its
  tab screen.
- **HOME-006** On every start the app routes by state: while onboarding is not complete
  (PLACE-011, then the reminder step, PLACE-001), it opens onboarding at the step reached, with
  no bar, and a notification tap or deep link also lands there; once complete, it opens Today
  (or the screen the notification names, NOTIF-007). Onboarding screens move between each
  other with shared axis X.

  **Invariant — No tab is reachable before onboarding is complete,** and onboarding is never
  shown again after it is complete (a retake is PLACE-012, not onboarding). The one exception is
  a restore that replaces the data with a backup whose onboarding is not done (BACKUP-008):
  routing follows the restored step at once, with no cold start.
- **HOME-007** Every screen works in portrait at phone width with system font scale up to 200%
  without clipped text, and every interactive element has a content description or label.

## Build checklist

- [ ] Robolectric test: four labelled items in order; every tab reachable from every other;
      Back from each tab returns to Today; Back on Today leaves (HOME-001, HOME-002).
- [x] The Today top bar title is `stringResource(R.string.app_name)` (HOME-003, STORE-LIST-008).
- [ ] Every destination sets explicit transitions from one shared definition; the bar is drawn
      outside the navigation host (HOME-005 invariants).
- [x] Start routing is a pure function of the onboarding state, unit tested (HOME-006
      invariant).
- [ ] Store listing reviewed: this page is `store: omit`, and any claim in
      `docs/store/listing.md` that cites it is still true (STORE-LIST-002, STORE-LIST-003).
