// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepParserTest {
    @Test fun parsesTextNote() {
        val k = KeepParser.parse("""{"color":"RED","isTrashed":false,"isPinned":true,"isArchived":false,"textContent":"hello\nworld","title":"T","labels":[{"name":"Work"}],"attachments":[{"filePath":"a.jpg","mimetype":"image/jpeg"}]}""")!!
        assertEquals("T", k.title); assertEquals("hello\nworld", k.text); assertTrue(k.pinned)
        assertEquals(listOf("Work"), k.labels); assertEquals("a.jpg", k.attachments[0].filePath)
    }

    @Test fun parsesChecklist() {
        val k = KeepParser.parse("""{"title":"L","listContent":[{"text":"a","isChecked":false},{"text":"b","isChecked":true}],"isTrashed":true}""")!!
        assertEquals(listOf("a" to false, "b" to true), k.items!!.map { it.text to it.checked })
        assertTrue(k.trashed)
    }

    @Test fun ignoresOtherJson() {
        assertNull(KeepParser.parse("""{"something":"else"}"""))
        assertNull(KeepParser.parse("not json"))
        assertNotNull(KeepParser.parse("""{"textContent":""}"""))
    }
}
