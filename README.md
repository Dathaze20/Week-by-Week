# Week by Week

A free Android app for tracking weekly shots, weight and daily goals. No ads, no account, nothing to buy.

**It logs and reminds. It does not give medical advice and never tells anyone to change a dose.**

## Install

Needs Android 9 or newer.

1. On the phone, open the [latest release](https://github.com/Dathaze20/Week-by-Week/releases/latest) and tap **WeekByWeek.apk**.
2. If Android asks, allow installs from your browser, then tap **Install**.

To update later, open Settings in the app and tap **Check for updates**. Your log stays.

## What it does

- **Today:** next dose, how you feel, weight and daily targets.
- **Dose:** log, edit or delete any shot, dose plan, estimated level, injection sites, supply and open pen dates.
- **Progress:** weight trend, goal, streak, measurements, patterns and a PDF summary for a doctor.
- Reminders, a home screen widget, a fingerprint lock, optional Health Connect, and backups you can lock with a password.

A shot is only ever logged when a person logs it.

## Privacy

Everything stays on the phone. The app goes online only to ask GitHub for a newer version. Data leaves only when you save a backup or share a summary.

## For developers

Kotlin and Jetpack Compose. `./gradlew testDebugUnitTest` runs every test, including a check of each screen at normal and largest text. `./gradlew assembleDebug` makes a test app that installs beside the real one.

To publish, raise `version.txt` on `main`. The release workflow needs two repository secrets, `RELEASE_KEYSTORE_BASE64` and `RELEASE_KEYSTORE_PASSWORD`, and refuses any other signing key.

Not affiliated with any drug maker. Medicine names belong to their owners. [MIT license](LICENSE).
