# Stashio

Free, open-source, offline-first encrypted notes and secrets vault for Android, by Aevonex.
Licensed under GPL-3.0-or-later. No account, no ads, no analytics.

Notes like Google Keep (rich text, checklists, photos and documents, colours, categories,
search, archive, trash), plus note types for wallet seed phrases, private keys, recovery
codes and locked notes. Everything is encrypted on the phone under a master password.

## Screenshots

Made-up sample notes. The recovery phrase is the public BIP-39 test phrase, not a real wallet.

| | | | |
|:--:|:--:|:--:|:--:|
| <img src="docs/screenshots/home.png" width="200" alt="Home screen in the Mosaic style"> | <img src="docs/screenshots/scrapbook-style.png" width="200" alt="Home screen in the Scrapbook style"> | <img src="docs/screenshots/dark-pebble-style.png" width="200" alt="Home screen in the Pebble style, dark mode"> | <img src="docs/screenshots/appearance.png" width="200" alt="Appearance settings with five styles"> |
| Home, Mosaic style | Scrapbook style | Pebble style, dark mode | Five styles, six colour themes |
| <img src="docs/screenshots/wallet-phrase-hidden.png" width="200" alt="Recovery phrase with every word blurred"> | <img src="docs/screenshots/wallet-phrase-shown.png" width="200" alt="Recovery phrase revealed with the eye icon"> | <img src="docs/screenshots/recovery-codes.png" width="200" alt="Recovery codes, hidden"> | <img src="docs/screenshots/checklist.png" width="200" alt="Checklist note"> |
| Recovery phrase, all words blurred | One eye icon reveals them | Recovery codes | Checklists |
| <img src="docs/screenshots/settings.png" width="200" alt="Settings in grouped sections"> | <img src="docs/screenshots/security.png" width="200" alt="Security sub-pages"> | <img src="docs/screenshots/backup.png" width="200" alt="Backup and import"> | |
| Settings, grouped | Security | Backup and import | |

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
