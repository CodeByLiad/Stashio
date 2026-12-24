package com.aevonex.stashio.importing

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownImportTest {
    @Test fun firstHeadingBecomesTheTitle() {
        val (t, body) = splitMarkdownTitle("# Markdown title\n\nSome **markdown** body.\n", "file")
        assertEquals("Markdown title", t)
        assertEquals("Some **markdown** body.\n", body)
    }

    @Test fun leadingBlankLinesAndWindowsLineEndingsAreFine() {
        val (t, body) = splitMarkdownTitle("\r\n\r\n#   Trip plan  \r\nPack bags", "file")
        assertEquals("Trip plan", t)
        assertEquals("Pack bags", body)
    }

    @Test fun noHeadingKeepsTheFileNameAndAllText() {
        val (t, body) = splitMarkdownTitle("Just text\n## Sub heading", "notes")
        assertEquals("notes", t)
        assertEquals("Just text\n## Sub heading", body)
    }

    @Test fun aSecondLevelHeadingFirstIsNotATitle() {
        assertEquals("f" to "## Not a title", splitMarkdownTitle("## Not a title", "f"))
    }

    @Test fun emptyFileGivesFileName() {
        assertEquals("f" to "", splitMarkdownTitle("  \n\n", "f"))
    }
}
