# Stashio — Project Plan

Free, open-source (GPL-3.0-or-later), offline-first encrypted vault for Android.
Publisher: Aevonex. Everything ships together in the first public release (no v1/v2 staging).
Internal milestones exist only to order the work; nothing is published until all are done.

## 1. What it is

A Google-Keep-style notes app where everything is encrypted on the device.
A note can hold text, a checklist, multiple photos and documents. Special note
types add protection for wallet secrets, recovery codes and anything else.

## 2. Features (all in the first release)

**Notes (core unit)**
- Text notes, checklists, multiple photos and documents per note
- Pin, color, labels, search, archive, trash (auto-delete after 30 days)
- Version history per note
- Reminders for checklists and "review your backup"
- Share into Stashio from other apps (photo, PDF, text)
- Document scanner (CameraX + own crop/enhance, no proprietary SDK)
- Import from plain text and Google Keep export

**Secret types**
- Wallet passphrase: all words blurred, one eye icon beside them toggles reveal;
  auto re-blur after ~30 s and when the app is backgrounded
- Wallet private key: blurred with the same eye toggle; separate fields for
  wallet name, network, public address, purpose
- Recovery codes: list of codes, per-code "used" marker, copy with auto-clear
- Locked note: any note can get its own extra password on top of the master one
- Offline BIP-39 word-list checker for typo warnings (nothing leaves the device)
- Re-authentication (biometric or password) before revealing any secret

**App protection**
- Master password unlock, optional biometrics
- Auto-lock on timeout / background
- Escalating delay after wrong passwords; optional wipe after N failures (off by default)
- Duress password opening a decoy vault
- Intruder log (time of failed attempts)
- Root/tamper warning
- Screenshots and recents preview blocked (FLAG_SECURE)
- Clipboard auto-clear
- Optional disguise (neutral launcher name and icon)
- Dark mode

**Backup and restore (manual only)**
- Separate backup password (not the master password)
- Targets: Google Drive (hidden app-data folder), local file, WebDAV/Nextcloud
- Encrypted before leaving the device; the password is never uploaded
- Test-restore button that verifies a backup decrypts without changing anything
- Backup health indicator and a printable backup-password recovery sheet
- Restore: choose merge or replace

**Appearance (Settings > Appearance, switches live, no restart)**
- Five interface styles, all shipped, user picks one and can change any time:
  Scrapbook (outlined, slightly crooked tiles), Mosaic (mixed-size tiles with a big
  count), Tonal (stock Material 3 cards), Pebble (big cropped shape per tile), Drawer
  (one column stacked like folders). Mockups: `design/style-directions.html` and `design/pastel-takes.html`.
- Six accent themes (Ocean, Meadow, Apricot, Rose, Sunbeam, Graphite), each with a
  light and a dark palette; light / dark / follow-system switch is separate.
- Per-note background: 8 swatches plus "default". The note stores a swatch index, not
  an RGB value, so the colour adapts to dark mode. Default tiles follow the accent theme.
- All notes use rich text: bold, italic, strikethrough, headings, bullet and numbered
  lists. Stored as a Markdown subset (readable in exports and backups); search uses a
  plain-text projection. Secret fields (phrase, key, codes) stay plain text on purpose.
  Built in-house (`richtext/RichDoc.kt`, no library, JVM-tested): the newest editor libraries I
  found need newer Kotlin/Compose than this project, and our own core keeps the stored format ours.
- Categories: the row under the search bar starts with built-in All, Wallets, Codes,
  Locked, then the user's own categories, in a row that scrolls sideways (slide to
  reveal more). A trailing "+" creates one; long-press renames, recolours or deletes.
  Categories reuse the existing labels table, so a note can sit in several.
- Preferences are non-secret and live in plain app preferences, not in the vault.

**Support**
- Donate screen: Patreon link plus crypto address with copy button and QR
  (plain links only, no payment SDKs; address also published in the README)

## 3. Security design

- All data encrypted at rest: encrypted database plus encrypted attachment files.
- Master password -> Argon2id -> key that wraps a random data key; data key held
  by an Android Keystore key where hardware-backed storage is available.
- Backup: separate password -> Argon2id (high cost) -> AES-256-GCM. Format is
  versioned and documented so it can be decrypted independently of the app.
- Honest limit, shown in the UI: a thief with the Google account can copy the
  encrypted backup and guess passwords offline, so a long passphrase is
  required and the strength meter enforces a minimum.
- A forgotten password means data is unrecoverable; this is warned before the
  first backup and first use.
- `allowBackup=false` so Android's own cloud backup never copies the vault.
- No analytics, ads, crash reporters or network calls except user-started backup.
- Secrets held in memory only while shown; zeroed after use where practical.

### Storage (implemented)
- Room + SQLCipher with a raw 256-bit key derived from the data key (no second
  password stretch). Whole database file, including search data, is encrypted.
- Attachments: one streaming-AES-GCM file per photo/document, named by random id,
  id bound into the authenticated data so files cannot be swapped.
- Secret note kinds keep their secrets in a separate `fields` column that search
  never reads; they are findable by title only.
- Per-note locks (milestone 6) will encrypt a note's content under its own key.
- Argon2 cost is calibrated per device (`Argon2Calibrator`): it times a 16 MiB
  probe, assumes cost scales with memory x passes, and picks the memory that hits
  a target time. UNLOCK targets 1 s at 3 passes, clamped to 19 to 64 MiB (19 MiB x 3
  is the floor, above the OWASP minimum). BACKUP targets 6 s at 4 passes, clamped
  to 64 to 128 MiB. Parameters are stored in each header, so a vault made on a fast
  phone still opens on a slow one. Callers must pass `forUnlock()` / `forBackup()`;
  `changePassword` should recalibrate.
- Measured on an x86_64 emulator only (NOT a phone): UNLOCK chose 34 MiB x 3 and a
  real run took 925 ms (target 1000). BACKUP hit its 64 MiB floor and took 6.9 s
  (target 6 s; the floor wins over speed). Before the fix: 64 MiB x 3 took 2.3 to
  4.8 s and 128 MiB x 4 took 38 s without `largeHeap` (7.8 s with it). Still to
  measure on real mid-range and low-end phones.

## 4. Technology

- Kotlin + Jetpack Compose, Material 3, min SDK 26 (Android 8)
- Room with SQLCipher (or equivalent encrypted storage), WorkManager for reminders
- Argon2id: Bouncy Castle `bcprov` lightweight API (pure Java, no native code, so
  nothing prebuilt to verify for F-Droid). DECIDED and implemented; checked against
  the RFC 9106 test vector. Cost on real phones still to be measured (see crypto notes).
- Crypto: AES-256-GCM via platform providers / libsodium
- Biometrics: androidx.biometric
- Google Drive: AppAuth (open source, browser login) + Drive REST, scope
  `drive.appdata` only. No Google Play Services anywhere.
- WebDAV: small open-source client (OkHttp based)
- Camera/scanner: CameraX plus our own edge detection
- Rule: every dependency must be FOSS-licensed and free of tracking, or it is out.

## 5. Identity

- App name: Stashio
- Package ID: `com.aevonex.stashio` (DECIDED). Same convention as Pursio
  (`com.aevonex.pursio`). F-Droid and other stores do not verify the domain.
  Permanent once published.
- License: GPL-3.0-or-later
- Known name risks (not legal advice): an iOS budgeting app named Stashio exists;
  US trademarks "STASHIO" (bag pouches) and "STASHIOS" (pet treats) are unrelated
  classes. Re-check USPTO TSDR before public launch.

## 6. Internal milestones (no separate public releases)

1. Project setup: Gradle, CI, lint, reproducible-build config, license headers
2. Crypto core and key management, with unit tests and test vectors
3. Encrypted storage, note model, attachments
4. Notes UI: list, editor, checklists, photos/documents, search, labels, pin, trash
   Done: Home reads the encrypted database (no sample data); text notes are created, edited and saved as you
   type (also when the vault locks); categories are labels (create, rename, delete, tick per note); colour, pin,
   archive, trash with 30-day purge and restore.
   Secret notes done: wallet recovery phrase (numbered words, all blurred, one eye), private key, recovery codes
   (tick used, copy one). Reveal lasts 30 s and ends when the app is left; copies are marked sensitive and cleared
   after 30 s; tiles show only counts; secret fields are never searched.
   Still to do: checklist editor, photos and documents in notes, locked notes (per-note password), reminders,
   version history.
5. Unlock flow: master password, biometrics, auto-lock, failed-attempt handling
   Done: master password setup/unlock, escalating delay, optional wipe, auto-lock, Security settings.
   Biometrics done: the data key is wrapped by a Keystore AES-GCM key (StrongBox when present) that needs a
   strong fingerprint/face check for every use and is destroyed by Android when fingerprints change;
   password still required every 7 days. Still to do: duress password and intruder log,
   password-strength meter. The counters live in app storage, so they slow guessing on the phone
   only; the Argon2id password is what protects copied files.
6. Secret types: blurred/eye reveal, re-auth, recovery codes, locked notes, BIP-39 checker
7. Backup format, local file target, test-restore
8. Google Drive (AppAuth) and WebDAV targets
9. Extras: share-into, scanner, reminders, version history, imports, duress vault,
   intruder log, disguise, donate screen
10. Hardening and QA: security review, device matrix, accessibility, translations
11. Release prep: F-Droid metadata, reproducible build verification, signing,
    README, privacy statement, store listings

## 7. Distribution (all free)

- F-Droid (needs reproducible/source build, no proprietary deps)
- IzzyOnDroid, GitHub Releases (for Obtainium users)
- Accrescent: check current fees before committing
- Google Play is excluded (one-time developer fee)

Open item: Google OAuth ties login to the app signing key. F-Droid signs with
its own key unless builds are reproducible, so the OAuth client setup for
Drive must be settled at milestone 8 and re-verified at milestone 11.

## 8. Repository

- Private GitHub repository during development; made public right before
  publishing to the FOSS stores.
- Before going public: secrets scan, license headers, README, SECURITY.md
  (how to report vulnerabilities), CONTRIBUTING.md, donation addresses verified.

## 9. Status (end of the build phase)

Built and working on an emulator: notes (rich text, checklists, photos and documents, colours, categories, search,
archive, trash), the four secret types, locked notes, master password with biometrics, auto-lock, escalating delay,
optional wipe, decoy vault, wrong-password log, password-strength meter, encrypted backup to a file, WebDAV and
Google Drive with a separate backup password, test-restore, recovery sheet, backup health, privacy settings
(clipboard timer, disguised icon, root warning), five interface styles with six colour themes and dark mode,
share-into-Stashio, import (Google Keep Takeout, text, Markdown), version history, reminders (generic
notification), document scanner, donation screen with QR codes, store metadata and documents.

Not done or not verified:

* BIP-39 word checker for seed phrases (the milestone 6 idea) is not built.
* Google Drive and WebDAV network paths have not been run against real services.
* Argon2 timing has only been measured on an emulator; the release build has been smoke-tested there only.
* No independent security review. No translations. No accessibility audit beyond Compose defaults.
* Reminders are not part of a backup (by design) and are removed if a restore deletes their note.
* Donation addresses and Patreon link are empty until the owner fills `donate.xml`.
