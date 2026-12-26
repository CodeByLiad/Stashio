# Google Drive backups

Stashio can keep its encrypted backup file in the hidden app-data folder of your own Google Drive. Nothing else in
your Drive is visible to the app, and no other app can see this folder. The file is already encrypted with your
backup password, so Google can never read it.

Because Stashio is free software with no servers, **there is no shared Google client id in the source code**.
Whoever builds the app supplies their own. The releases published so far are built without one,
so Drive is switched off in them until somebody does the following (it takes about ten minutes, costs nothing):

1. Open <https://console.cloud.google.com> and create a project.
2. Enable the **Google Drive API** for it.
3. Under *APIs & Services > OAuth consent screen* choose *External*, add the scope
   `https://www.googleapis.com/auth/drive.appdata`, and add yourself as a test user (or publish the app).
4. Under *Credentials > Create credentials > OAuth client ID* choose **Android**, package name
   `com.aevonex.stashio`, and the SHA-1 fingerprint of the key that signs your APK
   (`keytool -list -v -keystore <your keystore>`; for a debug build, `~/.android/debug.keystore`).
   Then open the client's **Advanced settings** and turn on **Enable custom URI scheme**. Google leaves it off
   for new Android clients, and the sign-in fails without it.
   If the consent screen stays in *Testing*, Google ends each sign-in after seven days; publish the app to stop that.
5. Copy the client id (it ends in `.apps.googleusercontent.com`) and build with it:

   ```
   ./gradlew assembleRelease -Pstashio.googleClientId=1234-abc.apps.googleusercontent.com
   ```

   or put `stashio.googleClientId=...` in `~/.gradle/gradle.properties`.

The sign-in runs in your browser using PKCE; the refresh token is stored encrypted inside your vault and is only
readable while it is unlocked. "Sign out of Google" in Settings > Backup removes it.

F-Droid builds use the key F-Droid signs with, so the Android client id must be registered with that
fingerprint. Local file and WebDAV backups need no setup at all.
