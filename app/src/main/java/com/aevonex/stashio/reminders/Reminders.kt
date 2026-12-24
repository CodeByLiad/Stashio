// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.aevonex.stashio.MainActivity
import com.aevonex.stashio.R
import java.security.MessageDigest

/**
 * Reminders live outside the encrypted vault, because an alarm must fire while the vault is locked.
 * So they hold as little as possible: a one-way hash of the note id and a time. The notification never
 * shows a title or any text from the note; it only says a reminder is due.
 */
class Reminders(private val context: Context) {
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun get(noteId: String): Long? = prefs.getLong(key(noteId), 0L).takeIf { it > 0 }

    fun set(noteId: String, at: Long) {
        prefs.edit().putLong(key(noteId), at).apply()
        schedule(key(noteId), at)
    }

    fun clear(noteId: String) = clearKey(key(noteId))

    private fun clearKey(k: String) {
        prefs.edit().remove(k).apply()
        alarms.cancel(pending(k))
    }

    /** Forgets reminders of notes that no longer exist (deleted for good, or removed by a restore). */
    fun prune(existingIds: Collection<String>) {
        val live = existingIds.map(::key).toSet()
        prefs.all.keys.filter { it !in live }.forEach(::clearKey)
    }

    /** After a reboot every alarm is gone; set the ones still in the future again. */
    fun rescheduleAll() {
        val now = System.currentTimeMillis()
        for ((k, v) in prefs.all) {
            val at = v as? Long ?: continue
            if (at > now) schedule(k, at)
        }
    }

    private fun schedule(k: String, at: Long) {
        // Not exact: the system may shift it by a few minutes to save battery, and no special permission is needed.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(k))
    }

    private fun pending(k: String): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).setData(android.net.Uri.parse("stashio-reminder://$k"))
        return PendingIntent.getBroadcast(context, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val ACTION_FIRE = "com.aevonex.stashio.REMINDER"
        const val CHANNEL = "reminders"

        fun key(noteId: String): String =
            MessageDigest.getInstance("SHA-256").digest(noteId.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Tells you a reminder you set is due. It never shows what the note says."
                    lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
                },
            )
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Reminders(context).rescheduleAll()
            Reminders.ACTION_FIRE -> {
                Reminders.ensureChannel(context)
                val open = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val n = NotificationCompat.Builder(context, Reminders.CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Stashio")
                    .setContentText("A reminder you set is due. Unlock to see it.")
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                try {
                    context.getSystemService(NotificationManager::class.java).notify(intent.data?.schemeSpecificPart.hashCode(), n)
                } catch (e: Exception) {
                    android.util.Log.w("Reminders", "could not show the reminder: " + e.javaClass.simpleName)
                }
            }
        }
    }
}
