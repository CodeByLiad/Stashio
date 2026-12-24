package com.aevonex.stashio.data

import android.content.Context
import java.io.InputStream
import java.security.MessageDigest

/**
 * Checks a recovery phrase against the BIP-39 English wordlist and its built-in checksum.
 *
 * This only helps catch typing mistakes. A phrase that fails is not necessarily wrong: some wallets
 * (Electrum, Monero and others) use their own word schemes. Nothing here leaves the phone.
 */
class Bip39(private val list: List<String>) {
    sealed interface Result {
        /** Every word is on the list and the checksum matches. */
        data object Valid : Result
        /** Wrong number of words for BIP-39 (it needs 12, 15, 18, 21 or 24). */
        data class BadLength(val count: Int) : Result
        /** Words not on the list. [position] is 1-based; [suggestion] is a close list word or null. */
        data class UnknownWords(val unknown: List<Unknown>) : Result
        /** All words are valid but the checksum does not match: a word is wrong or out of order. */
        data object BadChecksum : Result
    }

    data class Unknown(val position: Int, val word: String, val suggestion: String?)

    private val index: Map<String, Int> = list.withIndex().associate { (i, w) -> w to i }

    init { require(list.size == 2048) { "BIP-39 list must have 2048 words" } }

    fun isListWord(word: String): Boolean = word.lowercase() in index

    fun check(words: List<String>): Result {
        val w = words.map { it.lowercase() }
        val unknown = w.mapIndexedNotNull { i, word -> if (word in index) null else Unknown(i + 1, word, suggest(word)) }
        if (unknown.isNotEmpty()) return Result.UnknownWords(unknown)
        if (w.size !in PhraseFields.usualLengths) return Result.BadLength(w.size)

        // 11 bits per word: entropy bits followed by checksum bits (one checksum bit per 32 entropy bits).
        val totalBits = w.size * 11
        val checksumBits = totalBits / 33
        val entropyBits = totalBits - checksumBits
        val bits = BooleanArray(totalBits)
        w.forEachIndexed { i, word ->
            val v = index.getValue(word)
            for (b in 0 until 11) bits[i * 11 + b] = (v shr (10 - b)) and 1 == 1
        }
        val entropy = ByteArray(entropyBits / 8)
        for (i in 0 until entropyBits) if (bits[i]) entropy[i / 8] = (entropy[i / 8].toInt() or (1 shl (7 - i % 8))).toByte()
        val hash = MessageDigest.getInstance("SHA-256").digest(entropy)
        for (i in 0 until checksumBits) {
            val expected = (hash[i / 8].toInt() shr (7 - i % 8)) and 1 == 1
            if (bits[entropyBits + i] != expected) return Result.BadChecksum
        }
        return Result.Valid
    }

    /** A list word one edit away (typo, missing or extra letter), preferring the same first letter. */
    private fun suggest(word: String): String? {
        if (word.length < 3) return null
        val near = list.filter { kotlin.math.abs(it.length - word.length) <= 1 && editDistanceAtMostOne(it, word) }
        return near.firstOrNull { it[0] == word[0] } ?: near.firstOrNull()
    }

    private fun editDistanceAtMostOne(a: String, b: String): Boolean {
        if (a == b) return true
        val (s, l) = if (a.length <= b.length) a to b else b to a
        if (l.length - s.length > 1) return false
        var i = 0
        while (i < s.length && s[i] == l[i]) i++
        return if (s.length == l.length) s.substring(i + 1) == l.substring(i + 1) else s.substring(i) == l.substring(i + 1)
    }

    companion object {
        const val ASSET = "bip39_english.txt"
        /** SHA-256 of the official `english.txt`; a test and the loader both pin it so a damaged list is never used. */
        const val LIST_SHA256 = "2f5eed53a4727b4bf8880d8f3f199efc90e58503646d9ff8eff3a2ed3b24dbda"

        @Volatile private var cached: Bip39? = null

        /** Loads the bundled list once. Returns null if it is missing or does not match the pinned hash. */
        fun get(context: Context): Bip39? = cached ?: synchronized(this) {
            cached ?: runCatching { fromStream(context.applicationContext.assets.open(ASSET)) }.getOrNull().also { cached = it }
        }

        fun fromStream(input: InputStream): Bip39 {
            // Line endings may differ after a checkout on Windows; the pinned hash is of the LF version.
            val bytes = input.use { it.readBytes() }.filter { it != 13.toByte() }.toByteArray()
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(sha == LIST_SHA256) { "BIP-39 list does not match the official one" }
            return Bip39(String(bytes, Charsets.UTF_8).split('\n').map { it.trim() }.filter { it.isNotEmpty() })
        }
    }
}
