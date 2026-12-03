# Screens

Every screen of the app, light beside dark, as the code on the default branch draws it. The
images are rendered from the app's own screens with fixed showcase data, on the JVM, and checked
on every pull request: a change to how a screen looks shows up there as an image diff, and these
images are re-recorded with it. How the gallery is made, verified and recorded is in the
[screen gallery specification](../spec/screenshots.md) (SCREENS-001 to SCREENS-007); the Google
Play images are on [Store images](../store/images.md).

The showcase user is at level 5 and talks about family, social life and entertainment day to
day; it is Friday 4 December 2026, 9:40 AM. Words, definitions and examples come from the
bundled word list ([licences](../licenses.md)).

## Onboarding and placement

The first run (PLACE-001): welcome, daily contexts, the placement test and its result, then the reminder offer. Each step is a full-window screen without the bar.

### Welcome

The first step (PLACE-001).

| Light | Dark |
| --- | --- |
| ![Welcome, light](onboarding-welcome-light.png) | ![Welcome, dark](onboarding-welcome-dark.png) |

### Daily contexts

The topics you talk about day to day, chosen as chips (PLACE-002).

| Light | Dark |
| --- | --- |
| ![Daily contexts, light](onboarding-contexts-light.png) | ![Daily contexts, dark](onboarding-contexts-dark.png) |

### Placement test

Before the test, with the option to skip it (PLACE-010).

| Light | Dark |
| --- | --- |
| ![Placement test, light](placement-intro-light.png) | ![Placement test, dark](placement-intro-dark.png) |

### Placement question

Question 8 of 20 (PLACE-003, PLACE-008).

| Light | Dark |
| --- | --- |
| ![Placement question, light](placement-question-light.png) | ![Placement question, dark](placement-question-dark.png) |

### Stopping the test

The confirmation shown when leaving the test (PLACE-008).

| Light | Dark |
| --- | --- |
| ![Stopping the test, light](placement-stop-dialog-light.png) | ![Stopping the test, dark](placement-stop-dialog-dark.png) |

### Placement result

The placed level and the per-level table (PLACE-009).

| Light | Dark |
| --- | --- |
| ![Placement result, light](placement-result-light.png) | ![Placement result, dark](placement-result-dark.png) |

### Reminder

The offer of a daily reminder (NOTIF-002).

| Light | Dark |
| --- | --- |
| ![Reminder, light](onboarding-reminder-light.png) | ![Reminder, dark](onboarding-reminder-dark.png) |

## Today and practice

The Today tab and the practice screen above it (TODAY-001 to TODAY-012).

### Today: quiz

The word of the day as a question (TODAY-002).

| Light | Dark |
| --- | --- |
| ![Today: quiz, light](today-quiz-light.png) | ![Today: quiz, dark](today-quiz-dark.png) |

### Today: revealed

The answer, with "I already knew this" under it, and the word's card (TODAY-003, TODAY-004, TODAY-014).

| Light | Dark |
| --- | --- |
| ![Today: revealed, light](today-revealed-light.png) | ![Today: revealed, dark](today-revealed-dark.png) |

### Today: revealed, end of the card

The examples, tip, thumbs and "Practice another word" (TODAY-005, TAG-001, TODAY-012).

| Light | Dark |
| --- | --- |
| ![Today: revealed, end of the card, light](today-revealed-end-light.png) | ![Today: revealed, end of the card, dark](today-revealed-end-dark.png) |

### Today: word list unavailable

What Today shows when the word list cannot be loaded (TODAY-007).

| Light | Dark |
| --- | --- |
| ![Today: word list unavailable, light](today-unavailable-light.png) | ![Today: word list unavailable, dark](today-unavailable-dark.png) |

### Practice: quiz

A practice word as a question (TODAY-012).

| Light | Dark |
| --- | --- |
| ![Practice: quiz, light](practice-quiz-light.png) | ![Practice: quiz, dark](practice-quiz-dark.png) |

### Practice: revealed

A wrong answer, the choice struck through (TODAY-003).

| Light | Dark |
| --- | --- |
| ![Practice: revealed, light](practice-revealed-light.png) | ![Practice: revealed, dark](practice-revealed-dark.png) |

### Practice: revealed, end of the card

A thumbs down with its tags not relevant, "Another word" and "Done" (TAG-001, TAG-002).

| Light | Dark |
| --- | --- |
| ![Practice: revealed, end of the card, light](practice-revealed-end-light.png) | ![Practice: revealed, end of the card, dark](practice-revealed-end-dark.png) |

### Practice: tags not relevant

The sheet a thumbs down opens (TAG-002).

| Light | Dark |
| --- | --- |
| ![Practice: tags not relevant, light](practice-tag-picker-light.png) | ![Practice: tags not relevant, dark](practice-tag-picker-dark.png) |

## Review

The Review tab, review sessions and a word's detail (REVIEW-001 to REVIEW-005).

### Review tab

The due words and the history, with the badge on the bar (REVIEW-001, REVIEW-005).

| Light | Dark |
| --- | --- |
| ![Review tab, light](review-tab-light.png) | ![Review tab, dark](review-tab-dark.png) |

### Review tab: nothing yet

Before any word is answered (REVIEW-001).

| Light | Dark |
| --- | --- |
| ![Review tab: nothing yet, light](review-empty-light.png) | ![Review tab: nothing yet, dark](review-empty-dark.png) |

### Review session: question

A due word with fresh options (REVIEW-004).

| Light | Dark |
| --- | --- |
| ![Review session: question, light](review-session-question-light.png) | ![Review session: question, dark](review-session-question-dark.png) |

### Review session: answered

The result and the word's next box (REVIEW-004).

| Light | Dark |
| --- | --- |
| ![Review session: answered, light](review-session-answered-light.png) | ![Review session: answered, dark](review-session-answered-dark.png) |

### Review session: done

The session's end (REVIEW-004).

| Light | Dark |
| --- | --- |
| ![Review session: done, light](review-session-done-light.png) | ![Review session: done, dark](review-session-done-dark.png) |

### Word detail

A history word's card (REVIEW-002).

| Light | Dark |
| --- | --- |
| ![Word detail, light](word-detail-light.png) | ![Word detail, dark](word-detail-dark.png) |

### Word detail, end

The original answer and the review history (REVIEW-002).

| Light | Dark |
| --- | --- |
| ![Word detail, end, light](word-detail-end-light.png) | ![Word detail, end, dark](word-detail-end-dark.png) |

## Progress

The Progress tab (PROG-001 to PROG-006).

### Progress tab

The level card and the level history chart (PROG-001 to PROG-003).

| Light | Dark |
| --- | --- |
| ![Progress tab, light](progress-tab-light.png) | ![Progress tab, dark](progress-tab-dark.png) |

### Progress tab, end

Streak, counts and accuracy by level (PROG-004 to PROG-006).

| Light | Dark |
| --- | --- |
| ![Progress tab, end, light](progress-tab-end-light.png) | ![Progress tab, end, dark](progress-tab-end-dark.png) |

## Settings

The Settings tab and the screens it opens (SETTINGS-001 to SETTINGS-009).

### Settings tab

Every setting with its current value (SETTINGS-001).

| Light | Dark |
| --- | --- |
| ![Settings tab, light](settings-tab-light.png) | ![Settings tab, dark](settings-tab-dark.png) |

### Settings tab, end

Your data, How it works and About (SETTINGS-001).

| Light | Dark |
| --- | --- |
| ![Settings tab, end, light](settings-tab-end-light.png) | ![Settings tab, end, dark](settings-tab-end-dark.png) |

### Retaking the placement test

The confirmation before a retake (PLACE-012, SETTINGS-004).

| Light | Dark |
| --- | --- |
| ![Retaking the placement test, light](settings-retake-dialog-light.png) | ![Retaking the placement test, dark](settings-retake-dialog-dark.png) |

### Resetting tag preferences

The confirmation before a reset (TAG-005, SETTINGS-004).

| Light | Dark |
| --- | --- |
| ![Resetting tag preferences, light](settings-reset-tags-dialog-light.png) | ![Resetting tag preferences, dark](settings-reset-tags-dialog-dark.png) |

### About and licences

The version, the word list's licence and attribution, and the libraries (SETTINGS-009).

| Light | Dark |
| --- | --- |
| ![About and licences, light](about-light.png) | ![About and licences, dark](about-dark.png) |

## Backup and restore

Moving your data to another phone through a file you keep (BACKUP-003 to BACKUP-008).

### Back up to a file

The export screen, the reasoning included by default (BACKUP-003, BACKUP-004).

| Light | Dark |
| --- | --- |
| ![Back up to a file, light](backup-export-light.png) | ![Back up to a file, dark](backup-export-dark.png) |

### Restore: preview

What a chosen backup holds, before anything is replaced (BACKUP-006).

| Light | Dark |
| --- | --- |
| ![Restore: preview, light](restore-preview-light.png) | ![Restore: preview, dark](restore-preview-dark.png) |

### Restore: confirmation

The question before everything is replaced (BACKUP-007).

| Light | Dark |
| --- | --- |
| ![Restore: confirmation, light](restore-confirm-dialog-light.png) | ![Restore: confirmation, dark](restore-confirm-dialog-dark.png) |

### Restore: refused file

A file that is not a backup (BACKUP-005).

| Light | Dark |
| --- | --- |
| ![Restore: refused file, light](restore-refused-light.png) | ![Restore: refused file, dark](restore-refused-dark.png) |

## How it works

The transparency screens (WHY-001 to WHY-006).

### How it works

The five entries (WHY-001).

| Light | Dark |
| --- | --- |
| ![How it works, light](how-it-works-light.png) | ![How it works, dark](how-it-works-dark.png) |

### Why this word?

Today's selection trace: the facts and the top candidates (WHY-003).

| Light | Dark |
| --- | --- |
| ![Why this word?, light](why-trace-light.png) | ![Why this word?, dark](why-trace-dark.png) |

### Tag weights

Every tag's weight from the counted votes (WHY-004).

| Light | Dark |
| --- | --- |
| ![Tag weights, light](why-tag-weights-light.png) | ![Tag weights, dark](why-tag-weights-dark.png) |

### The rules

The formulas and constants in use (WHY-006).

| Light | Dark |
| --- | --- |
| ![The rules, light](why-rules-light.png) | ![The rules, dark](why-rules-dark.png) |
