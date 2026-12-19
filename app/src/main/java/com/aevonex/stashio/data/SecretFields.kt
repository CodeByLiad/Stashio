// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

/**
 * How the secret note kinds keep their content in the `fields` column. Plain text formats on purpose: simple to
 * back up, simple to test, and nothing here is ever searched or shown on the list (only counts are).
 */

/** A recovery phrase: the words separated by single spaces, case and spelling kept exactly as typed. */
object PhraseFields {
    fun words(text: String): List<String> = text.trim().split(WHITESPACE).filter { it.isNotEmpty() }

    /** Collapses pasted line breaks, tabs and double spaces into single spaces. */
    fun normalize(text: String): String = words(text).joinToString(" ")

    /** Most wallets use these lengths; anything else gets a gentle "check you have them all". */
    val usualLengths = setOf(12, 15, 18, 21, 24)

    fun lengthHint(count: Int): String? =
        if (count == 0 || count in usualLengths) null else "Most wallets use 12 or 24 words. Check that none are missing."

    private val WHITESPACE = Regex("\\s+")
}

/** A private key is kept as typed, only trimmed. */
object KeyFields {
    fun normalize(text: String): String = text.trim()
}

data class RecoveryCode(val value: String, val used: Boolean)

/** One code per line: `0 <code>` for a code still to use, `1 <code>` for one that is used up. */
object RecoveryCodes {
    /** Splits pasted text into codes at spaces, line breaks, commas and semicolons; repeats are dropped. */
    fun parse(text: String): List<String> = text.split(SEPARATORS).filter { it.isNotEmpty() }.distinct()

    fun encode(codes: List<RecoveryCode>): String = codes.joinToString("\n") { (if (it.used) "1 " else "0 ") + it.value }

    fun decode(fields: String): List<RecoveryCode> = fields.lineSequence().mapNotNull { line ->
        if (line.length < 3 || line[1] != ' ' || (line[0] != '0' && line[0] != '1')) null
        else RecoveryCode(line.substring(2), line[0] == '1')
    }.toList()

    /** After the user edits the list of codes, keep the used marks of the codes that are still there. */
    fun merge(existing: List<RecoveryCode>, entered: List<String>): List<RecoveryCode> {
        val used = existing.filter { it.used }.map { it.value }.toSet()
        return entered.map { RecoveryCode(it, it in used) }
    }

    fun remaining(codes: List<RecoveryCode>): Int = codes.count { !it.used }

    fun toggled(codes: List<RecoveryCode>, index: Int): List<RecoveryCode> =
        codes.mapIndexed { i, c -> if (i == index) c.copy(used = !c.used) else c }

    private val SEPARATORS = Regex("[\\s,;]+")
}

/** What a tile may say about a secret note without showing any of it. Null when there is nothing to count. */
fun secretCount(type: NoteType, fields: String): Pair<String, String>? = when (type) {
    NoteType.WALLET_PASSPHRASE -> PhraseFields.words(fields).size.takeIf { it > 0 }?.let { it.toString() to "words, hidden" }
    NoteType.WALLET_PRIVATE_KEY -> if (fields.isBlank()) null else "Key" to "hidden"
    NoteType.RECOVERY_CODES -> RecoveryCodes.decode(fields).takeIf { it.isNotEmpty() }?.let { RecoveryCodes.remaining(it).toString() to "codes left" }
    else -> null
}
