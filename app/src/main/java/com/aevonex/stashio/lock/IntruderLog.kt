// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

import android.content.Context

/**
 * Remembers when a wrong master password was typed, so the owner can see someone tried. Only the time is kept:
 * no camera, no location, nothing that leaves the phone. The list lives in plain preferences (like the other
 * counters), so someone with root could erase it; it is a notice, not a lock.
 */
class IntruderLog(context: Context, private val keep: Int = 30) {
    private val prefs = context.applicationContext.getSharedPreferences("intruders", Context.MODE_PRIVATE)

    fun record(at: Long) {
        val all = (list() + at).takeLast(keep)
        prefs.edit().putString("times", all.joinToString(",")).apply()
    }

    /** Oldest first. */
    fun list(): List<Long> = prefs.getString("times", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    /** Attempts made since the owner last looked. */
    fun unseen(): List<Long> {
        val seen = prefs.getLong("seenAt", 0L)
        return list().filter { it > seen }
    }

    fun markSeen(now: Long) { prefs.edit().putLong("seenAt", now).apply() }

    fun clear() { prefs.edit().clear().apply() }
}
