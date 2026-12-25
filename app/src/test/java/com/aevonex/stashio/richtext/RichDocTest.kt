// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.richtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RichDocTest {
    private fun roundTrip(md: String) = RichDoc.fromMarkdown(md).toMarkdown()

    @Test fun plainTextRoundTrips() {
        assertEquals("hello world", roundTrip("hello world"))
        assertEquals("", roundTrip(""))
        assertEquals("a\n\nb", roundTrip("a\n\nb"))
    }

    @Test fun inlineStylesRoundTrip() {
        assertEquals("a **bold** and *italic* and ~~gone~~", roundTrip("a **bold** and *italic* and ~~gone~~"))
        val d = RichDoc.fromMarkdown("**bold**")
        assertEquals("bold", d.text)
        assertEquals(listOf(Span(InlineStyle.BOLD, 0, 4)), d.spans)
    }

    @Test fun headingsAndListsRoundTrip() {
        val md = "# Title\n## Sub\n- one\n- two\n1. first\n2. second\nplain"
        assertEquals(md, roundTrip(md))
        val d = RichDoc.fromMarkdown(md)
        assertEquals(LineType.H1, d.lineType(0))
        assertEquals(LineType.H2, d.lineType(1))
        assertEquals(LineType.BULLET, d.lineType(2))
        assertEquals(LineType.NUMBERED, d.lineType(4))
        assertEquals(LineType.BODY, d.lineType(6))
    }

    @Test fun literalMarkdownCharactersAreEscaped() {
        for (raw in listOf("2 * 3 * 4", "# not a heading", "- not a bullet", "a ~~b~~ c", "back\\slash", "**x**")) {
            val d = RichDoc.fromPlain(raw)
            val back = RichDoc.fromMarkdown(d.toMarkdown())
            assertEquals("text survives: $raw", raw, back.text)
            assertTrue("no styles invented: $raw", back.spans.isEmpty())
            assertEquals("still plain: $raw", LineType.BODY, back.lineType(0))
        }
    }

    @Test fun plainTextProjectionDropsMarkersForSearch() {
        assertEquals("Title\nbuy milk\nbold", RichDoc.plainTextOf("# Title\n- buy milk\n**bold**"))
        assertEquals("one\ntwo", RichDoc.plainTextOf("1. one\n2. two"))
    }

    @Test fun toggleBoldOnAndOff() {
        val d = RichDoc.fromPlain("hello world")
        val on = d.toggleInline(InlineStyle.BOLD, 0, 5)
        assertEquals("**hello** world", on.toMarkdown())
        assertTrue(on.isCovered(InlineStyle.BOLD, 0, 5))
        assertEquals("hello world", on.toggleInline(InlineStyle.BOLD, 0, 5).toMarkdown())
        // Partly covered selection turns bold on for all of it.
        assertEquals("**hello world**", on.toggleInline(InlineStyle.BOLD, 0, 11).toMarkdown())
        // Removing from the middle splits the span.
        assertEquals("**he**llo** world**", on.toggleInline(InlineStyle.BOLD, 0, 11).toggleInline(InlineStyle.BOLD, 2, 5).toMarkdown())
    }

    @Test fun typingInheritsOnlyRequestedStyles() {
        val d = RichDoc.fromPlain("ab").toggleInline(InlineStyle.BOLD, 0, 2)
        assertEquals(setOf(InlineStyle.BOLD), d.stylesBefore(2))
        assertEquals("**abc**", d.replace(2, 2, "c", setOf(InlineStyle.BOLD)).toMarkdown())
        assertEquals("**ab**c", d.replace(2, 2, "c", emptySet()).toMarkdown())
        // Typing in the middle of a bold word without bold splits it.
        assertEquals("**a**x**b**", d.replace(1, 1, "x", emptySet()).toMarkdown())
    }

    @Test fun deletingTextKeepsStylesAligned() {
        val d = RichDoc.fromPlain("one two three").toggleInline(InlineStyle.ITALIC, 4, 7)
        val cut = d.replace(0, 4, "")
        assertEquals("*two* three", cut.toMarkdown())
        assertEquals("one  three", d.replace(4, 7, "").text.let { it })
        assertTrue(d.replace(4, 7, "").spans.isEmpty())
    }

    @Test fun enterContinuesBulletList() {
        val d = RichDoc.fromMarkdown("- one")
        val typed = d.text + "\n"
        val e = d.applyTextChange(typed, typed.length, emptySet())
        assertEquals("- one\n- ", e.doc.toMarkdown())
        assertEquals(e.doc.text.length, e.selStart)
    }

    @Test fun enterOnEmptyItemEndsList() {
        val d = RichDoc.fromMarkdown("- one\n- ")
        val typed = d.text + "\n"
        val e = d.applyTextChange(typed, typed.length, emptySet())
        assertEquals(LineType.BODY, e.doc.lineType(e.doc.lineCount - 1))
        assertEquals("- one\n", e.doc.toMarkdown())
    }

    @Test fun enterContinuesAndRenumbersNumberedList() {
        val d = RichDoc.fromMarkdown("1. a\n2. b")
        val typed = d.text + "\n"
        val e = d.applyTextChange(typed, typed.length, emptySet())
        assertEquals("1. a\n2. b\n3. ", e.doc.toMarkdown())
    }

    @Test fun enterInMiddleOfNumberedListRenumbersLater() {
        val d = RichDoc.fromMarkdown("1. a\n2. b\n3. c")
        val at = d.lineEnd(0)
        val typed = d.text.substring(0, at) + "\n" + d.text.substring(at)
        val e = d.applyTextChange(typed, at + 1, emptySet())
        assertEquals("1. a\n2. \n3. b\n4. c", e.doc.toMarkdown())
    }

    @Test fun bulletToggleOnSelectedLinesAndOff() {
        val d = RichDoc.fromPlain("a\nb\nc")
        val on = d.setLineType(LineType.BULLET, 0, d.text.length)
        assertEquals("- a\n- b\n- c", on.doc.toMarkdown())
        assertEquals("a\nb\nc", on.doc.setLineType(LineType.BULLET, 0, on.doc.text.length).doc.toMarkdown())
    }

    @Test fun switchingBetweenListKindsReplacesMarkers() {
        val d = RichDoc.fromMarkdown("- a\n- b")
        val numbered = d.setLineType(LineType.NUMBERED, 0, d.text.length).doc
        assertEquals("1. a\n2. b", numbered.toMarkdown())
        assertEquals("a\nb", numbered.setLineType(LineType.NUMBERED, 0, numbered.text.length).doc.toMarkdown())
    }

    @Test fun headingToggleHasNoMarkerInText() {
        val d = RichDoc.fromPlain("Title\nbody")
        val h = d.setLineType(LineType.H1, 0, 0).doc
        assertEquals("Title\nbody", h.text)
        assertEquals("# Title\nbody", h.toMarkdown())
        assertEquals("Title\nbody", h.setLineType(LineType.H1, 0, 0).doc.toMarkdown())
        assertEquals("## Title\nbody", h.setLineType(LineType.H2, 0, 0).doc.toMarkdown())
    }

    @Test fun selectionFollowsMarkerInsertion() {
        val d = RichDoc.fromPlain("hello")
        val e = d.setLineType(LineType.BULLET, 3, 3)
        assertEquals("• hello", e.doc.text)
        assertEquals(5, e.selStart)
    }

    @Test fun caretOnEmptyLineMovesPastNewMarker() {
        val d = RichDoc.fromPlain("a\n")
        val e = d.setLineType(LineType.BULLET, 2, 2)
        assertEquals("a\n• ", e.doc.text)
        assertEquals(4, e.selStart)
        val n = d.setLineType(LineType.NUMBERED, 2, 2)
        assertEquals(5, n.selStart)
    }

    @Test fun keyboardDeletionIsLocatedByCaret() {
        // "aaa" -> "aa" with the caret at 1: the first character was deleted, styles must follow.
        val d = RichDoc.fromPlain("aaa").toggleInline(InlineStyle.BOLD, 2, 3)
        val e = d.applyTextChange("aa", 1, emptySet())
        assertEquals("a**a**", e.doc.toMarkdown())
    }

    @Test fun thirdHeadingRoundTripsAndNormalClearsOnlyHeadings() {
        val d = RichDoc.fromMarkdown("### Small\n- item")
        assertEquals(LineType.H3, d.lineType(0))
        assertEquals("### Small\n- item", d.toMarkdown())
        assertEquals("Small\n- item", d.clearHeadings(0, d.text.length).doc.toMarkdown())
    }

    @Test fun headingsFollowLineBreaks() {
        val d = RichDoc.fromPlain("Title\nbody").setLineType(LineType.H1, 0, 0).doc
        val typed = "Titlex\nbody"
        val e = d.applyTextChange(typed, 6, emptySet())
        assertEquals("# Titlex\nbody", e.doc.toMarkdown())
        // Splitting the heading line gives the new line body style.
        val split = d.applyTextChange("Ti\ntle\nbody", 3, emptySet())
        assertEquals(LineType.H1, split.doc.lineType(0))
        assertEquals(LineType.BODY, split.doc.lineType(1))
    }

    @Test fun spansNeverOutliveText() {
        var d = RichDoc.fromPlain("abcdef").toggleInline(InlineStyle.BOLD, 0, 6)
        d = d.replace(0, 6, "")
        assertTrue(d.spans.isEmpty())
        assertFalse(d.isCovered(InlineStyle.BOLD, 0, 1))
    }

    @Test fun unterminatedMarkersDoNotCrash() {
        val d = RichDoc.fromMarkdown("**open and *also\n- x ~~y")
        assertEquals("open and also\n• x y", d.text)
    }
}
