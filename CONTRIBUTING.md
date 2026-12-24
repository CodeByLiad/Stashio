# Contributing

Thanks for helping. Stashio keeps people's secrets, so the bar for changes is high.

* Open an issue before a large change.
* Kotlin, Jetpack Compose, Material 3. minSdk 26.
* **Dependencies:** free software only, no tracking, no Google Play services, no network libraries that
  phone home. Say why a new dependency is needed. Every library is a risk to the vault.
* **No new network traffic** beyond the user-started backups.
* Keep secrets out of logs, notifications, the clipboard (beyond the timed copy) and plain preferences.
* Run `./gradlew testDebugUnitTest lintRelease` before you open a pull request. Add tests for crypto,
  parsing and data changes. Database changes need a migration and the exported schema in `app/schemas`.
* Commit messages: short, say what and why. By contributing you agree to license your work under
  GPL-3.0-or-later.
