package com.aevonex.stashio.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Bip39Test {
    private val bip39 = Bip39.fromStream(File("src/main/assets/${Bip39.ASSET}").inputStream())
    private fun check(phrase: String) = bip39.check(PhraseFields.words(phrase))

    @Test fun officialVectorsAreValid() {
        // From the BIP-39 reference test vectors (english).
        assertEquals(Bip39.Result.Valid, check("abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"))
        assertEquals(Bip39.Result.Valid, check("legal winner thank year wave sausage worth useful legal winner thank yellow"))
        assertEquals(Bip39.Result.Valid, check("letter advice cage absurd amount doctor acoustic avoid letter advice cage above"))
        assertEquals(Bip39.Result.Valid, check("zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo wrong"))
        assertEquals(Bip39.Result.Valid, check("abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon art"))
        assertEquals(Bip39.Result.Valid, check("abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon agent"))
    }

    @Test fun caseDoesNotMatter() {
        assertEquals(Bip39.Result.Valid, check("Abandon ABANDON abandon abandon abandon abandon abandon abandon abandon abandon abandon About"))
    }

    @Test fun wrongChecksumIsCaught() {
        assertEquals(Bip39.Result.BadChecksum, check("abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon"))
        // Two valid words swapped.
        assertEquals(Bip39.Result.BadChecksum, check("legal winner thank year wave sausage worth useful legal winner yellow thank"))
    }

    @Test fun unknownWordsAreFoundWithSuggestions() {
        val r = check("abandon abandn abandon abandon abandon abandon abandon abandon abandon abandon abandon about") as Bip39.Result.UnknownWords
        assertEquals(1, r.unknown.size)
        assertEquals(2, r.unknown[0].position)
        assertEquals("abandon", r.unknown[0].suggestion)
        val nonsense = check("abandon qqqqqq") as Bip39.Result.UnknownWords
        assertNull(nonsense.unknown[0].suggestion)
    }

    @Test fun oddLengthIsReported() {
        assertEquals(Bip39.Result.BadLength(11), check("abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"))
        assertEquals(Bip39.Result.BadLength(1), check("abandon"))
    }

    @Test fun listIsTheOfficialOne() {
        assertTrue(bip39.isListWord("zoo"))
        assertTrue(bip39.isListWord("abandon"))
        assertTrue(!bip39.isListWord("bitcoin"))
    }

    @Test fun damagedListIsRefused() {
        val bad = File("src/main/assets/${Bip39.ASSET}").readText().replaceFirst("abandon", "abandxn").byteInputStream()
        val failed = runCatching { Bip39.fromStream(bad) }.isFailure
        assertTrue(failed)
    }
}
