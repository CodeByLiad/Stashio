// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.backup

import android.content.Context
import android.util.Base64
import com.aevonex.stashio.crypto.Aead

/** WebDAV settings. The password is sealed under the vault's data key, so it is only readable while unlocked. */
data class WebDavConfig(val url: String, val user: String, val password: String) {
    val isComplete: Boolean get() = url.startsWith("https://")
}

/** Remembers when the last backup happened and where, for the health indicator, plus the WebDAV settings. */
class BackupPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)

    var lastBackupAt: Long
        get() = prefs.getLong("lastBackupAt", 0L)
        set(v) = prefs.edit().putLong("lastBackupAt", v).apply()

    var lastBackupWhere: String
        get() = prefs.getString("lastBackupWhere", "") ?: ""
        set(v) = prefs.edit().putString("lastBackupWhere", v).apply()

    var lastVerifiedAt: Long
        get() = prefs.getLong("lastVerifiedAt", 0L)
        set(v) = prefs.edit().putLong("lastVerifiedAt", v).apply()

    fun webDav(dataKey: ByteArray): WebDavConfig? {
        val url = prefs.getString("davUrl", null) ?: return null
        val user = prefs.getString("davUser", "") ?: ""
        val sealed = prefs.getString("davPass", null)
        val pass = if (sealed == null) "" else runCatching {
            String(Aead.open(dataKey, Base64.decode(sealed, Base64.NO_WRAP), AAD), Charsets.UTF_8)
        }.getOrDefault("")
        return WebDavConfig(url, user, pass)
    }

    fun saveWebDav(config: WebDavConfig, dataKey: ByteArray) {
        prefs.edit()
            .putString("davUrl", config.url.trim())
            .putString("davUser", config.user.trim())
            .putString("davPass", Base64.encodeToString(Aead.seal(dataKey, config.password.toByteArray(Charsets.UTF_8), AAD), Base64.NO_WRAP))
            .apply()
    }

    fun clearWebDav() {
        prefs.edit().remove("davUrl").remove("davUser").remove("davPass").apply()
    }

    fun driveState(dataKey: ByteArray): String? {
        val sealed = prefs.getString("driveState", null) ?: return null
        return runCatching { String(Aead.open(dataKey, Base64.decode(sealed, Base64.NO_WRAP), AAD_DRIVE), Charsets.UTF_8) }.getOrNull()
    }

    fun saveDriveState(json: String, dataKey: ByteArray) {
        prefs.edit().putString("driveState", Base64.encodeToString(Aead.seal(dataKey, json.toByteArray(Charsets.UTF_8), AAD_DRIVE), Base64.NO_WRAP)).apply()
    }

    fun clearDrive() {
        prefs.edit().remove("driveState").apply()
    }

    fun clearAll() = prefs.edit().clear().apply()

    private companion object {
        val AAD = "stashio/backup/webdav/v1".toByteArray(Charsets.US_ASCII)
        val AAD_DRIVE = "stashio/backup/drive/v1".toByteArray(Charsets.US_ASCII)
    }
}
