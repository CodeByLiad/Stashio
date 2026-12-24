# Releasing

1. Update `versionCode` and `versionName` in `app/build.gradle.kts`; add
   `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
2. `./gradlew testDebugUnitTest lintRelease assembleRelease`. With `keystore.properties` present the
   APK is signed; keep the keystore offline and backed up: losing it means users can never update.
3. Tag `v<versionName>` and attach the signed APK to a GitHub release (Obtainium and IzzyOnDroid read it).
4. **F-Droid:** open a merge request to fdroiddata with a recipe like the one below. F-Droid builds from
   source and signs with its own key unless reproducible builds are set up, so the F-Droid APK and the
   GitHub APK cannot update each other. Choose one signing story before launch (see F-Droid docs on
   "Reproducible Builds").
5. **IzzyOnDroid:** request inclusion with the repository URL; it pulls GitHub release APKs.

```yaml
Categories:
  - Security
License: GPL-3.0-or-later
SourceCode: https://github.com/CodeByLiad/Stashio
IssueTracker: https://github.com/CodeByLiad/Stashio/issues
AutoName: Stashio
RepoType: git
Repo: https://github.com/CodeByLiad/Stashio.git
Builds:
  - versionName: 1.0.0
    versionCode: 1
    commit: v1.0.0
    subdir: app
    gradle:
      - yes
AutoUpdateMode: Version
UpdateCheckMode: Tags
CurrentVersion: 1.0.0
CurrentVersionCode: 1
```

Before making the repository public: scan history for secrets, fill `donate.xml` with real addresses
(copy them from the source, check them twice), and re-check the Stashio name for trademark conflicts.

## Bundled data

`app/src/main/assets/bip39_english.txt` is the official BIP-39 English wordlist (2048 words, from
github.com/bitcoin/bips, public domain/MIT). The app refuses to use it unless its SHA-256 equals the
value pinned in `Bip39.kt`. `.gitattributes` keeps it from being rewritten to CRLF.
