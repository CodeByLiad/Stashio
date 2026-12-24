// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.qr

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeTest {
    private val samples = listOf(
        "HELLO",
        "0x52908400098527886E0F7030069857D2E4169EE7",
        "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
        "bitcoin:bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq?label=Stashio",
        "https://www.patreon.com/c/aevonex/membership?utm_source=a-long-link-to-force-a-bigger-version-of-the-code-abcdefghijklmnopqrstuvwxyz",
        "x".repeat(300),
    )

    @Test fun sizesAndFinderPatterns() {
        for (s in samples) {
            val q = QrCode.encode(s)
            assertEquals(q.version * 4 + 17, q.size)
            // The top left finder pattern: a dark ring, a light ring, a dark centre.
            assertTrue(q[0, 0] && q[6, 0] && q[0, 6] && q[3, 3] && !q[1, 1] && !q[5, 5])
        }
    }

    @Test fun tooLongIsRejected() {
        try { QrCode.encode("x".repeat(2000)); throw AssertionError("expected failure") } catch (_: IllegalArgumentException) { }
    }

    /** Writes the codes to a text file so a separate decoder can check that they scan (see docs/QR-CHECK.md). */
    @Test fun dumpForExternalDecoder() {
        val dir = File("build/qrdump")
        dir.mkdirs()
        samples.forEachIndexed { i, s ->
            val q = QrCode.encode(s)
            File(dir, "qr$i.txt").writeText(s + "\n" + (0 until q.size).joinToString("\n") { y -> (0 until q.size).joinToString("") { x -> if (q[x, y]) "1" else "0" } })
        }
    }
}
