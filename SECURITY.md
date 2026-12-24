# Security

## Reporting a problem

Please report vulnerabilities privately through GitHub's "Report a vulnerability" on this repository
(Security tab), not in a public issue. Include steps to reproduce. There is no bounty; credit in the
fix is yours if you want it.

## Design

* **Key hierarchy.** The master password goes through Argon2id (Bouncy Castle, memory-hard) to give a
  key-encryption key. That key wraps a random 256-bit data key with AES-256-GCM. Sub-keys for the
  database and for files are derived from the data key with HKDF using fixed labels.
* **At rest.** Notes live in a SQLCipher database. Attachments are encrypted in chunks (AES-256-GCM,
  each chunk has its own counter and the last chunk is flagged, so chunks cannot be reordered or cut short).
* **Unlock.** Wrong passwords are delayed, with growing waits; an optional wipe after N failures is off
  by default. Biometric unlock stores a key in the Android Keystore that requires authentication.
* **Decoy vault.** A second password opens a separate vault with its own keys. It is not hidden from
  someone who reads the app's storage; it defends against being forced to type a password.
* **Backups.** `STBK` files: Argon2id from a separate backup password (64 MiB, 4 iterations), then the
  same chunked AEAD. A backup is built through in-memory pipes and never touches disk unencrypted.
  Restore changes nothing until the whole file has authenticated.
* **Screen and clipboard.** Release builds set `FLAG_SECURE`. Copied secrets are flagged sensitive and
  cleared after a delay if still on the clipboard.

## Known limits (read these)

* There has been **no independent cryptographic review**. The construction uses standard primitives, but
  that is not a guarantee.
* Argon2 cost was measured on an emulator; confirm the unlock time on real low-end phones.
* A rooted or compromised phone, or malware with accessibility rights, can read what you can read.
* Reminders keep a hash of the note id and a time outside the vault (see PRIVACY.md).
* The disguised icon and decoy vault stop casual inspection, not a forensic analyst.
* Real blur needs Android 12+. On older versions hidden secrets are shown as scrambled letters of the same length, never the real text.
