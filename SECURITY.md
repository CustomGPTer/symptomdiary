# Security

Symptom Diary holds a private record of someone's health, so reports of security
problems are very welcome.

## Reporting a problem

Email **hello@torusapps.com** with "Symptom Diary security" in the subject.
Please include the version (Settings › About), what you found and how to
reproduce it. Please don't open a public issue for a security problem until it
has been fixed.

## What to look at

In `SymptomDiary/app/src/main/java/uk/jj/symptomdiary/`:

- `data/Store.kt` – the diary file and the photos, sealed with AES-256-GCM under
  a key held in Android's keystore.
- `logic/Backup.kt` and `logic/BackupFiles.kt` – backups, sealed with AES-256-GCM
  under a key made from the person's own password.
- `logic/Pin.kt` and `ui/Lock.kt` – the app lock.
- `logic/Reminders.kt` and `logic/Widget.kt` – what can be seen outside the app.

The app has no internet permission. Tests are in `SymptomDiary/app/src/test`.

## Supported versions

Only the latest release gets fixes. Updates are on
https://torusapps.com/symptomdiary/ and in the Torus Apps app.
