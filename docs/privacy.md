# Privacy policy

**Effective date: 1 December 2026**

Simple Vocabulary stores what you do in it on your phone and never goes online, so it sends
nothing anywhere itself. It has no accounts, no analytics and no ads, and it does not ask for
internet permission. Nothing is collected by, or shared with, the developer.

## What the app stores

The app stores the following, on your device only:

- your placement test answers and the level they placed you at;
- the words the app has shown you and when, your answers to each day's word, and your thumbs up
  or down and the tags you marked as not relevant to you;
- the reasons recorded for each word the app chose, which you can read in its settings;
- your settings, such as the time of your daily reminder.

The word list itself, with its definitions and how common each word is, is part of the app; it
is not downloaded.

This data stays in the app's private storage on your phone. Android keeps it private to the
app; other apps on the phone do not have access to it. (Android's device backup and an export
file you make, below, are separate copies.)

## What the app does not do

- It has no internet permission, so it does not send anything anywhere itself.
- It has no accounts or sign-in.
- It contains no analytics, advertising, crash reporting or other third-party software
  development kits (SDKs).
- Nothing is collected by, or shared with, the developer or anyone else.

## Permissions

The app asks Android for two permissions, and uses them only for its daily reminder:

- **Notifications**: to show your daily word reminder.
- **Run at startup**: to set your reminder again after the phone restarts.

## Device backup

The app allows Android's own device backup and sets no limits on it, so all of the app's data
is included. If backup is turned on in your phone's settings, Android may copy all of the app's
data to your Google account and restore it later. When you move to a new phone, Android can
also copy it directly from the old phone to the new one. That backup and transfer are handled
by Android and Google under your Google account's settings, not by the developer, who has no
access to it.

## Export files

You can also export your data to a file, for example to move it to another phone yourself. The
app writes the file only where you choose, through Android's own file picker, and reads one back
only when you pick it to import. The file is yours: the app does not send it anywhere, and you
decide where it is kept, who it is given to and when it is deleted.

## Deleting your data

To delete everything the app has stored, clear its storage (in Android's settings, open Apps,
choose Simple Vocabulary, then Storage, then Clear storage; the exact names vary between phones)
or uninstall the app. A copy in your Google account's device backup is managed in your Google
account, and an export file you made is deleted like any other file.

## Children

The app is not directed at children under 13.

## Changes to this policy

Changes to this policy are made in the app's public repository, and the effective date above
changes with them. The history of every change is kept there.

## Contact

Questions or concerns: open an issue at
<https://github.com/derekwinters/vocabulary/issues>.

## Play data safety form

The answers to give in Google Play Console's data safety form:

| Question | Answer |
| --- | --- |
| Does your app collect or share any of the required user data types? | No (assumption below). |
| Is all of the user data collected by your app encrypted in transit? | Not shown: Play asks this only when the first answer is "Yes". |
| Do you provide a way for users to request that their data is deleted? | Not shown: Play asks this only when the first answer is "Yes". |
| Data types collected | None (assumption below). |
| Data types shared | None (assumption below). |

Basis: Play Console Help, "Provide information for Google Play's Data safety section"
(<https://support.google.com/googleplay/android-developer/answer/10787469>), defines "collect"
as transmitting data from your app off a user's device, and says user data processed only
locally on the device need not be disclosed. That page does not mention Android Auto Backup or
device-to-device transfer. The "No" and "None" answers therefore rest on an assumption: that
Android's own Auto Backup and device-to-device transfer, system services run by Android and
Google under the user's account rather than transmission by the app, are not "collection" by
the app. The page does not confirm this, and the owner must confirm it before entering these
answers in Play Console. If the assumption is wrong, the answers change: the first answer
becomes "Yes", the stored data types are listed as collected, and the deletion answer becomes
"Yes: clear the app's storage or uninstall".

<!--
Maintainer note: these answers are copied into Play Console by hand. They must change, in the
same pull request, whenever this policy or the app's permissions or network access change
(PRIV-004 in the privacy specification, docs/spec/privacy.md).
-->
