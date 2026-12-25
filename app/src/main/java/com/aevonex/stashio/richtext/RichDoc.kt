// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.richtext

/**
 * Rich text for notes, with no dependencies: plain text plus style ranges and per-line kinds.
 *
 * The note body is stored as a small Markdown subset (`**bold**`, `*italic*`, `~~strike~~`, `# `, `## ` and `### `
 * headings, `- ` bullets, `1. ` numbers), so exports and backups stay readable anywhere. While editing,
 * list markers are literal text in the buffer ("• " and "1. "), so the cursor math stays plain; headings
 * are stored per line without a marker. [RichDoc] is immutable: every edit returns a new document.
 * Nothing here depends on Android or Compose, so all of it is unit tested on the JVM.
 */
enum class InlineStyle { BOLD, ITALIC, STRIKE }

data class Span(val style: InlineStyle, val start: Int, val end: Int)

enum class LineType { BODY, H1, H2, H3, BULLET, NUMBERED }

/** A document after an edit, with where the selection should be. */
data class Edit(val doc: RichDoc, val selStart: Int, val selEnd: Int = selStart)

const val BULLET_PREFIX = "• "
private val NUMBER_PREFIX = Regex("^(\\d+)\\. ")

class RichDoc private constructor(
    val text: String,
    val spans: List<Span>,
    /** One entry per line: 0 body, 1 to 3 the heading level. */
    val headings: List<Int>,
) {
    private val starts: IntArray = IntArray(headings.size).also { arr ->
        var line = 0
        arr[0] = 0
        text.forEachIndexed { i, c -> if (c == '\n') arr[++line] = i + 1 }
    }

    val lineCount get() = headings.size
    fun lineStart(line: Int) = starts[line]
    fun lineEnd(line: Int) = if (line + 1 < starts.size) starts[line + 1] - 1 else text.length
    fun lineText(line: Int) = text.substring(lineStart(line), lineEnd(line))

    /** The line holding [offset]; an offset at the very end of a line belongs to that line. */
    fun lineOf(offset: Int): Int {
        val o = offset.coerceIn(0, text.length)
        var lo = 0
        var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (starts[mid] <= o) lo = mid else hi = mid - 1
        }
        return lo
    }

    fun lineType(line: Int): LineType {
        when (headings[line]) { 1 -> return LineType.H1; 2 -> return LineType.H2; 3 -> return LineType.H3 }
        val t = lineText(line)
        return when {
            t.startsWith(BULLET_PREFIX) -> LineType.BULLET
            NUMBER_PREFIX.containsMatchIn(t) -> LineType.NUMBERED
            else -> LineType.BODY
        }
    }

    private fun prefixLength(line: Int): Int = when (lineType(line)) {
        LineType.BULLET -> BULLET_PREFIX.length
        LineType.NUMBERED -> NUMBER_PREFIX.find(lineText(line))!!.value.length
        else -> 0
    }

    // ---------------------------------------------------------------- styles at a position

    /** The styles a character typed at [offset] should get: those of the character before it. */
    fun stylesBefore(offset: Int): Set<InlineStyle> =
        spans.filter { it.start < offset && offset <= it.end }.map { it.style }.toSet()

    fun isCovered(style: InlineStyle, a: Int, b: Int): Boolean {
        if (a >= b) return false
        var pos = a
        for (s in spans.filter { it.style == style }.sortedBy { it.start }) {
            if (s.end <= pos) continue
            if (s.start > pos) return false
            pos = s.end
            if (pos >= b) return true
        }
        return pos >= b
    }

    fun toggleInline(style: InlineStyle, a: Int, b: Int): RichDoc {
        val lo = minOf(a, b).coerceIn(0, text.length)
        val hi = maxOf(a, b).coerceIn(0, text.length)
        if (lo == hi) return this
        val next = if (isCovered(style, lo, hi)) subtract(spans, style, lo, hi) else spans + Span(style, lo, hi)
        return RichDoc(text, normalize(next, text.length), headings)
    }

    // ---------------------------------------------------------------- editing

    /**
     * Replaces [start, end) with [insert]. Styles outside the edit keep their place; the inserted text gets
     * exactly the styles in [inherit], so turning bold off inside a bold word really types plain text.
     */
    fun replace(start: Int, end: Int, insert: String, inherit: Set<InlineStyle> = emptySet()): RichDoc {
        require(start in 0..end && end <= text.length) { "bad range $start..$end for length ${text.length}" }
        val delta = insert.length - (end - start)
        fun mapStart(p: Int) = when { p <= start -> p; p >= end -> p + delta; else -> start + insert.length }
        fun mapEnd(p: Int) = when { p <= start -> p; p >= end -> p + delta; else -> start }
        val newText = text.substring(0, start) + insert + text.substring(end)
        var moved = spans.map { Span(it.style, mapStart(it.start), mapEnd(it.end)) }
        if (insert.isNotEmpty()) {
            for (style in InlineStyle.entries) {
                moved = if (style in inherit) moved + Span(style, start, start + insert.length)
                else subtract(moved, style, start, start + insert.length)
            }
        }
        val ls = lineOf(start)
        val le = lineOf(end)
        val newLines = insert.count { it == '\n' }
        val h = headings.subList(0, ls) + headings[ls] + List(newLines) { 0 } + headings.subList(le + 1, headings.size)
        return RichDoc(newText, normalize(moved, newText.length), h)
    }

    /**
     * Applies a change made by the keyboard: [newText] replaces the current text. The change is located by
     * comparing both texts, using [cursor] (where the caret ended up) to place it when the text is ambiguous.
     * Pressing Enter in a list continues the list; pressing Enter on an empty item ends it.
     */
    fun applyTextChange(newText: String, cursor: Int, inherit: Set<InlineStyle>): Edit {
        if (newText == text) return Edit(this, cursor)
        var pre = 0
        val maxPre = minOf(text.length, newText.length)
        while (pre < maxPre && text[pre] == newText[pre]) pre++
        var suf = 0
        while (suf < maxPre - pre && text[text.length - 1 - suf] == newText[newText.length - 1 - suf]) suf++
        var start = pre
        var oldEnd = text.length - suf
        var newEnd = newText.length - suf

        val grew = newText.length - text.length
        if (grew > 0 && oldEnd == start) { // pure insertion: trust the caret when it fits
            val cand = cursor - grew
            if (cand in 0..text.length && text.substring(0, cand) + newText.substring(cand, cand + grew) + text.substring(cand) == newText) {
                start = cand; oldEnd = cand; newEnd = cand + grew
            }
        } else if (grew < 0 && newEnd == start) { // pure deletion
            val cand = cursor
            val removed = -grew
            if (cand in 0..text.length - removed && text.substring(0, cand) + text.substring(cand + removed) == newText) {
                start = cand; oldEnd = cand + removed; newEnd = cand
            }
        }
        val inserted = newText.substring(start, newEnd)
        var doc = replace(start, oldEnd, inserted, inherit)
        var caret = start + inserted.length
        if (inserted == "\n" && oldEnd == start) {
            val e = doc.continueList(caret)
            doc = e.doc; caret = e.selStart
        }
        val renum = doc.renumbered(caret, caret)
        return Edit(renum.doc, renum.selStart)
    }

    /** After Enter at [caret] (just past the new line break), carries the list marker to the new line, or ends the list. */
    private fun continueList(caret: Int): Edit {
        val prev = lineOf(caret) - 1
        if (prev < 0) return Edit(this, caret)
        return when (lineType(prev)) {
            LineType.BULLET, LineType.NUMBERED -> {
                val len = prefixLength(prev)
                val emptyItem = lineText(prev).length == len
                if (emptyItem) {
                    // Remove the marker and the extra line break: back to a plain line.
                    val ps = lineStart(prev)
                    val d = replace(ps, caret, "")
                    Edit(d, ps)
                } else {
                    val marker = if (lineType(prev) == LineType.BULLET) BULLET_PREFIX else "${(NUMBER_PREFIX.find(lineText(prev))!!.groupValues[1].toInt()) + 1}. "
                    Edit(replace(caret, caret, marker), caret + marker.length)
                }
            }
            else -> Edit(this, caret)
        }
    }

    /** Sets the kind of every line touched by the selection. Choosing the kind the lines already have turns it off. */
    fun setLineType(type: LineType, selStart: Int, selEnd: Int): Edit {
        val a = minOf(selStart, selEnd)
        var b = maxOf(selStart, selEnd)
        val first = lineOf(a)
        if (b > a && b == lineStart(lineOf(b))) b-- // a selection ending at a line start does not include that line
        val last = lineOf(b)
        val lines = first..last
        val allSame = lines.all { lineType(it) == type }
        val target = if (allSame) LineType.BODY else type
        var doc = this
        var s0 = selStart
        var s1 = selEnd
        // Work from the last line up so earlier offsets stay valid.
        for (line in lines.reversed()) {
            val ls = doc.lineStart(line)
            val old = doc.prefixLength(line)
            val prefix = when (target) {
                LineType.BULLET -> BULLET_PREFIX
                LineType.NUMBERED -> "1. "
                else -> ""
            }
            if (old > 0 || prefix.isNotEmpty()) {
                val oldDoc = doc
                doc = doc.replace(ls, ls + old, prefix)
                s0 = shift(s0, ls, ls + old, prefix.length, oldDoc)
                s1 = shift(s1, ls, ls + old, prefix.length, oldDoc)
            }
            val level = when (target) { LineType.H1 -> 1; LineType.H2 -> 2; LineType.H3 -> 3; else -> 0 }
            doc = doc.withHeading(line, level)
        }
        val r = doc.renumbered(s0, s1)
        return Edit(r.doc, r.selStart, r.selEnd)
    }

    /** "Normal" text size: drops the heading of every selected line and leaves bullets and numbers as they are. */
    fun clearHeadings(selStart: Int, selEnd: Int): Edit {
        val a = minOf(selStart, selEnd)
        var b = maxOf(selStart, selEnd)
        if (b > a && b == lineStart(lineOf(b))) b--
        var doc = this
        for (line in lineOf(a)..lineOf(b)) doc = doc.withHeading(line, 0)
        return Edit(doc, selStart, selEnd)
    }

    private fun shift(p: Int, start: Int, end: Int, insertLen: Int, @Suppress("UNUSED_PARAMETER") before: RichDoc): Int = when {
        // A caret at the very spot where a marker is inserted ends up after it, so typing continues the line.
        p == start && start == end -> p + insertLen
        p <= start -> p
        p >= end -> p + insertLen - (end - start)
        else -> start + insertLen
    }

    private fun withHeading(line: Int, level: Int): RichDoc =
        if (headings[line] == level) this else RichDoc(text, spans, headings.toMutableList().also { it[line] = level })

    /** Rewrites the numbers of every run of numbered lines to 1, 2, 3... */
    fun renumbered(selStart: Int, selEnd: Int): Edit {
        var doc = this
        var s0 = selStart
        var s1 = selEnd
        var n = 0
        for (line in 0 until lineCount) {
            if (doc.lineType(line) != LineType.NUMBERED) { n = 0; continue }
            n++
            val ls = doc.lineStart(line)
            val old = NUMBER_PREFIX.find(doc.lineText(line))!!.value
            val want = "$n. "
            if (old != want) {
                val before = doc
                doc = doc.replace(ls, ls + old.length, want)
                s0 = shift(s0, ls, ls + old.length, want.length, before)
                s1 = shift(s1, ls, ls + old.length, want.length, before)
            }
        }
        return Edit(doc, s0, s1)
    }

    // ---------------------------------------------------------------- Markdown

    fun toMarkdown(): String {
        val out = StringBuilder()
        for (line in 0 until lineCount) {
            if (line > 0) out.append('\n')
            val type = lineType(line)
            val ls = lineStart(line)
            val le = lineEnd(line)
            val prefixLen = prefixLength(line)
            when (type) {
                LineType.H1 -> out.append("# ")
                LineType.H2 -> out.append("## ")
                LineType.H3 -> out.append("### ")
                LineType.BULLET -> out.append("- ")
                LineType.NUMBERED -> out.append(NUMBER_PREFIX.find(lineText(line))!!.value)
                LineType.BODY -> {}
            }
            appendInline(out, ls + prefixLen, le, escapeLeading = type == LineType.BODY)
        }
        return out.toString()
    }

    private fun appendInline(out: StringBuilder, from: Int, to: Int, escapeLeading: Boolean) {
        if (from >= to) return
        val cuts = sortedSetOf(from, to)
        for (s in spans) {
            if (s.end > from && s.start < to) { cuts += s.start.coerceAtLeast(from); cuts += s.end.coerceAtMost(to) }
        }
        val points = cuts.toList()
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            val active = InlineStyle.entries.filter { st -> spans.any { it.style == st && it.start <= a && it.end >= b } }
            active.forEach { out.append(marker(it)) }
            out.append(escape(text.substring(a, b), escapeLeading && a == from))
            active.reversed().forEach { out.append(marker(it)) }
        }
    }

    /** The text without any markers: list markers removed, as search and previews want it. */
    fun plainText(): String = (0 until lineCount).joinToString("\n") { lineText(it).substring(prefixLength(it)) }

    companion object {
        val EMPTY = RichDoc("", emptyList(), listOf(0))

        private fun marker(s: InlineStyle) = when (s) { InlineStyle.BOLD -> "**"; InlineStyle.ITALIC -> "*"; InlineStyle.STRIKE -> "~~" }

        private fun escape(s: String, atLineStart: Boolean): String {
            val sb = StringBuilder()
            for ((i, c) in s.withIndex()) {
                val lead = atLineStart && i == 0
                when {
                    c == '\\' || c == '*' || c == '~' -> sb.append('\\').append(c)
                    lead && c == '#' -> sb.append("\\#")
                    lead && (c == '-' || c == '+') && s.length > 1 && s[1] == ' ' -> sb.append('\\').append(c)
                    lead && c == '-' && s.length == 1 -> sb.append(c)
                    else -> sb.append(c)
                }
            }
            var r = sb.toString()
            if (atLineStart) {
                // "1. text" at the start of a plain line would read back as a list: escape the dot.
                val m = Regex("^(\\d+)\\. ").find(s)
                if (m != null) r = r.replaceFirst("${m.groupValues[1]}.", "${m.groupValues[1]}\\.")
            }
            return r
        }

        fun create(text: String, spans: List<Span>, headings: List<Int>): RichDoc {
            val lines = text.count { it == '\n' } + 1
            val h = List(lines) { headings.getOrElse(it) { 0 }.coerceIn(0, 3) }
            return RichDoc(text, normalize(spans, text.length), h)
        }

        fun fromPlain(text: String) = create(text, emptyList(), emptyList())

        fun fromMarkdown(md: String): RichDoc {
            val text = StringBuilder()
            val spans = mutableListOf<Span>()
            val headings = mutableListOf<Int>()
            for ((index, raw) in md.replace("\r\n", "\n").split('\n').withIndex()) {
                if (index > 0) text.append('\n')
                var body = raw
                var heading = 0
                when {
                    body.startsWith("### ") -> { heading = 3; body = body.substring(4) }
                    body.startsWith("## ") -> { heading = 2; body = body.substring(3) }
                    body.startsWith("# ") -> { heading = 1; body = body.substring(2) }
                    body.startsWith("- ") -> { text.append(BULLET_PREFIX); body = body.substring(2) }
                    else -> NUMBER_PREFIX.find(body)?.let { text.append(it.value); body = body.substring(it.value.length) }
                }
                headings += heading
                val open = HashMap<InlineStyle, Int>()
                fun toggle(s: InlineStyle) {
                    val st = open.remove(s)
                    if (st == null) open[s] = text.length else spans += Span(s, st, text.length)
                }
                var i = 0
                while (i < body.length) {
                    val c = body[i]
                    when {
                        c == '\\' && i + 1 < body.length -> { text.append(body[i + 1]); i += 2 }
                        body.startsWith("**", i) -> { toggle(InlineStyle.BOLD); i += 2 }
                        body.startsWith("~~", i) -> { toggle(InlineStyle.STRIKE); i += 2 }
                        c == '*' -> { toggle(InlineStyle.ITALIC); i++ }
                        else -> { text.append(c); i++ }
                    }
                }
                for ((s, st) in open) spans += Span(s, st, text.length)
            }
            return create(text.toString(), spans, headings).renumbered(0, 0).doc
        }

        /** Plain text of a stored Markdown body, for previews and search. */
        fun plainTextOf(markdown: String): String = fromMarkdown(markdown).plainText()

        private fun subtract(spans: List<Span>, style: InlineStyle, a: Int, b: Int): List<Span> = spans.flatMap {
            if (it.style != style || it.end <= a || it.start >= b) listOf(it)
            else buildList {
                if (it.start < a) add(Span(style, it.start, a))
                if (it.end > b) add(Span(style, b, it.end))
            }
        }

        /** Sorts, clips to the text, drops empty ranges and merges overlapping or touching ranges of one style. */
        private fun normalize(spans: List<Span>, length: Int): List<Span> =
            spans.mapNotNull { s ->
                val a = s.start.coerceIn(0, length); val b = s.end.coerceIn(0, length)
                if (a < b) Span(s.style, a, b) else null
            }.groupBy { it.style }.flatMap { (style, list) ->
                val merged = mutableListOf<Span>()
                for (s in list.sortedBy { it.start }) {
                    val last = merged.lastOrNull()
                    if (last != null && s.start <= last.end) merged[merged.lastIndex] = Span(style, last.start, maxOf(last.end, s.end))
                    else merged += s
                }
                merged
            }.sortedWith(compareBy({ it.start }, { it.style }))
    }
}
