# Stashio

Free, open-source, offline-first encrypted notes and secrets vault for Android, by Aevonex.
Licensed under GPL-3.0-or-later. No account, no ads, no analytics.

Notes like Google Keep (rich text, checklists, photos and documents, colours, categories,
search, archive, trash), plus note types for wallet seed phrases, private keys, recovery
codes and locked notes. Everything is encrypted on the phone under a master password.

What is in the app: see [PLAN.md](PLAN.md). How it protects your data: [SECURITY.md](SECURITY.md).
What it does with your data (nothing): [PRIVACY.md](PRIVACY.md).

## Build

Needs JDK 17 and the Android SDK (platform 35). No Google services are used.

```
./gradlew testDebugUnitTest      # unit tests
./gradlew assembleDebug          # debug APK
./gradlew lintRelease assembleRelease   # release APK (unsigned unless keystore.properties exists)
./gradlew connectedDebugAndroidTest     # on-device tests; erases the app's data on that device
```

Optional build properties:

* `-Pstashio.googleClientId=<id>.apps.googleusercontent.com` turns on the Google Drive backup
  target. Without it the Drive option is switched off. See [docs/DRIVE.md](docs/DRIVE.md).
* `keystore.properties` (never committed) with `storeFile`, `storePassword`, `keyAlias`,
  `keyPassword` signs the release build.

Donation details shown in About live in `app/src/main/res/values/donate.xml`; empty entries are hidden.

## Distribution

F-Droid, IzzyOnDroid and GitHub Releases (Obtainium). Store text is in `fastlane/metadata`.
See [docs/RELEASING.md](docs/RELEASING.md).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Security problems: [SECURITY.md](SECURITY.md).
