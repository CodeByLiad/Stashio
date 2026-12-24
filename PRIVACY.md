# Privacy

Stashio collects nothing. There is no account, no analytics, no crash reporting and no advertising.

* **Where your data lives:** only on your phone, in an encrypted database and encrypted files.
  The key is derived from your master password and never stored in the clear.
* **Network use:** the app has the internet permission for one reason: a backup you start by hand to
  your own WebDAV server or your own Google Drive. That sends one encrypted file. Nothing else is
  ever sent, and nothing is sent automatically.
* **Backups:** encrypted on the phone with a separate backup password before they leave it. Google,
  your server or anyone who gets the file cannot read it without that password.
* **Camera:** used only while the page scanner is open. Pictures stay on the phone and are encrypted
  when added to a note.
* **Notifications:** a reminder shows only that a reminder is due, never the note's title or text.
  Reminders are the one piece of data kept outside the vault (a one-way hash of the note id and a time),
  because an alarm must work while the vault is locked.
* **Clipboard:** secrets you copy are marked sensitive and wiped after the time you choose.
* **Google Drive:** if you turn it on, the app asks Google for access to its own hidden app folder only
  (`drive.appdata`). It cannot see your other Drive files.
