// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import com.aevonex.stashio.ui.components.maskLike
import com.aevonex.stashio.ui.home.toTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretFieldsTest {
    @Test fun phraseNormalizesAnyWhitespaceAndKeepsCase() {
        assertEquals("Abandon ability able", PhraseFields.normalize("  Abandon\tability \n\n able  "))
        assertEquals(3, PhraseFields.words("a b\nc").size)
        assertEquals("", PhraseFields.normalize("   \n "))
    }

    @Test fun phraseLengthHint() {
        assertNull(PhraseFields.lengthHint(0))
        assertNull(PhraseFields.lengthHint(12))
        assertNull(PhraseFields.lengthHint(24))
        assertTrue(PhraseFields.lengthHint(11)!!.contains("12 or 24"))
    }

    @Test fun keyIsOnlyTrimmed() = assertEquals("0xAbC 123", KeyFields.normalize("  0xAbC 123\n"))

    @Test fun codesParseSplitsOnEverySeparatorAndDropsRepeats() {
        assertEquals(listOf("a1", "b2", "c3"), RecoveryCodes.parse("a1, b2;\nc3  a1"))
        assertEquals(emptyList<String>(), RecoveryCodes.parse("  ,\n "))
    }

    @Test fun codesRoundTrip() {
        val codes = listOf(RecoveryCode("aaaa-1111", false), RecoveryCode("bbbb-2222", true))
        assertEquals(codes, RecoveryCodes.decode(RecoveryCodes.encode(codes)))
        assertEquals(1, RecoveryCodes.remaining(codes))
    }

    @Test fun decodeIgnoresDamagedLines() {
        assertEquals(listOf(RecoveryCode("ok", false)), RecoveryCodes.decode("garbage\n0 ok\n2 bad\n1"))
    }

    @Test fun editingKeepsUsedMarksOfSurvivingCodes() {
        val before = listOf(RecoveryCode("a", true), RecoveryCode("b", false), RecoveryCode("c", true))
        val after = RecoveryCodes.merge(before, listOf("c", "d", "a"))
        assertEquals(listOf(RecoveryCode("c", true), RecoveryCode("d", false), RecoveryCode("a", true)), after)
    }

    @Test fun toggling() {
        val c = listOf(RecoveryCode("a", false), RecoveryCode("b", false))
        assertEquals(listOf(false, true), RecoveryCodes.toggled(c, 1).map { it.used })
        assertEquals(c, RecoveryCodes.toggled(RecoveryCodes.toggled(c, 0), 0))
    }

    @Test fun tilesShowOnlyCounts() {
        fun tile(type: NoteType, fields: String) = NoteDetails(NoteEntity("1", type, "T", "", fields, 0, false, false, null, 1, 1), emptyList(), emptyList(), emptyList()).toTile()
        val phrase = tile(NoteType.WALLET_PASSPHRASE, "alpha beta gamma delta")
        assertEquals("4", phrase.figure?.big); assertEquals("words, hidden", phrase.figure?.small)
        assertEquals("", phrase.preview)
        val key = tile(NoteType.WALLET_PRIVATE_KEY, "5Kb8kLf9zgWQnogidDA76Mz")
        assertEquals("Key", key.figure?.big)
        assertEquals("", key.preview)
        val codes = tile(NoteType.RECOVERY_CODES, "0 aaa\n1 bbb\n0 ccc")
        assertEquals("2", codes.figure?.big); assertEquals("codes left", codes.figure?.small)
        assertNull(tile(NoteType.WALLET_PASSPHRASE, "").figure)
        listOf(phrase, key, codes).forEach { t ->
            val shown = listOf(t.title, t.preview, t.figure?.big, t.figure?.small).joinToString(" ")
            assertTrue(listOf("alpha", "5Kb8", "aaa", "ccc").none { shown.contains(it) })
        }
    }

    @Test fun maskKeepsLengthAndSpacesButHidesLetters() {
        val m = maskLike("abandon able")
        assertEquals(12, m.length)
        assertEquals(' ', m[7])
        assertNotEquals("abandon able", m)
        assertTrue(maskLike("secret").none { it.isUpperCase() || it.isDigit() })
    }
}
