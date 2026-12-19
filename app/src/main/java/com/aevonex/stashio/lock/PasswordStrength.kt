// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

import kotlin.math.ln

enum class Strength(val label: String, val bars: Int) {
    VERY_WEAK("Very weak", 1), WEAK("Weak", 1), FAIR("Fair", 2), STRONG("Strong", 3), EXCELLENT("Excellent", 4)
}

/**
 * A rough, offline estimate of how hard a password is to guess, in bits. It only guides the user: the rules in
 * [PasswordRules] decide what is accepted. It penalises repeated characters, simple runs (abc, 123, qwerty) and a
 * short list of very common passwords, and gives credit to several unrelated words in a row.
 */
object PasswordStrength {
    private val common = listOf(
        "password", "passw0rd", "qwerty", "letmein", "welcome", "admin", "iloveyou", "monkey", "dragon", "football",
        "baseball", "abc123", "123456", "111111", "master", "login", "starwars", "whatever", "trustno1",
    )
    private val runs = listOf("abcdefghijklmnopqrstuvwxyz", "0123456789", "qwertyuiopasdfghjklzxcvbnm")

    fun bits(password: CharArray): Double {
        if (password.isEmpty()) return 0.0
        val s = String(password)
        var pool = 0
        if (s.any { it.isLowerCase() }) pool += 26
        if (s.any { it.isUpperCase() }) pool += 26
        if (s.any { it.isDigit() }) pool += 10
        if (s.any { !it.isLetterOrDigit() && !it.isWhitespace() }) pool += 32
        if (s.any { it.isWhitespace() }) pool += 1
        if (pool == 0) pool = 26
        // Count each distinct character fully and repeats at a discount.
        val seen = HashSet<Char>()
        var effective = 0.0
        for (c in s) effective += if (seen.add(c)) 1.0 else 0.25
        var bits = effective * ln(pool.toDouble()) / ln(2.0)
        val lower = s.lowercase()
        for (w in common) if (lower.contains(w)) bits -= 30.0
        var runChars = 0
        for (r in runs) for (i in 0..r.length - 4) {
            val part = r.substring(i, i + 4)
            if (lower.contains(part) || lower.contains(part.reversed())) runChars += 4
        }
        bits -= runChars * 1.5
        return bits.coerceAtLeast(0.0)
    }

    fun rate(password: CharArray): Strength {
        val b = bits(password)
        return when {
            b < 28 -> Strength.VERY_WEAK
            b < 40 -> Strength.WEAK
            b < 56 -> Strength.FAIR
            b < 76 -> Strength.STRONG
            else -> Strength.EXCELLENT
        }
    }
}
