// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

import android.content.Context
import android.content.pm.PackageManager
import android.content.ComponentName
import android.os.Build
import java.io.File

/** Small app-wide choices that are not security-critical secrets. */
class AppPrefs(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** How long a copied secret stays on the clipboard. 0 means never clear it. */
    var clipboardSeconds: Int
        get() = prefs.getInt("clipboardSeconds", 30)
        set(v) = prefs.edit().putInt("clipboardSeconds", v).apply()

    var rootWarned: Boolean
        get() = prefs.getBoolean("rootWarned", false)
        set(v) = prefs.edit().putBoolean("rootWarned", v).apply()

    private val defaultAlias get() = ComponentName(context, "com.aevonex.stashio.LauncherDefault")
    private val disguiseAlias get() = ComponentName(context, "com.aevonex.stashio.LauncherDisguise")

    /** The launcher shows a plain grey "Notes" icon instead of the Stashio one. */
    var disguised: Boolean
        get() = context.packageManager.getComponentEnabledSetting(disguiseAlias) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        set(v) {
            val pm = context.packageManager
            // Enable the new one first so the app never has no launcher entry at all.
            pm.setComponentEnabledSetting(if (v) disguiseAlias else defaultAlias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            pm.setComponentEnabledSetting(if (v) defaultAlias else disguiseAlias, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }

    companion object {
        val CLIPBOARD_CHOICES = listOf(15 to "After 15 seconds", 30 to "After 30 seconds", 60 to "After 1 minute", 0 to "Never")
    }
}

/** A hint, not proof: a rooted phone can read app memory, so Stashio tells the owner once. */
object RootCheck {
    private val paths = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/su", "/su/bin/su", "/data/local/xbin/su",
        "/data/local/bin/su", "/system/sd/xbin/su", "/system/app/Superuser.apk", "/system/bin/.ext/.su",
    )

    fun looksRooted(): Boolean =
        (Build.TAGS?.contains("test-keys") == true && !Build.FINGERPRINT.startsWith("generic") && !Build.FINGERPRINT.contains("emulator")) ||
            paths.any { File(it).exists() }
}
