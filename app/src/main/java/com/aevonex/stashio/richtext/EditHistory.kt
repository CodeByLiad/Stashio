// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.richtext

/** What a run of edits was doing. Edits of the same kind, one right after the other, undo together. */
enum class EditKind { TYPE, DELETE }

/**
 * Undo and redo for one editing session. It holds whole states, which is fine for notes, keeps at most [limit]
 * of them and lives in memory only.
 */
class EditHistory<T>(private val limit: Int = 100) {
    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()
    private var lastKind: EditKind? = null

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    /** Call with the state as it was before a change. A null [kind] is always its own undo step. */
    fun record(before: T, kind: EditKind? = null) {
        future.clear()
        if (kind != null && kind == lastKind) return
        lastKind = kind
        past.addLast(before)
        if (past.size > limit) past.removeFirst()
    }

    /** End the current run, so that the next edit starts a new step (the caret moved, for example). */
    fun breakRun() {
        lastKind = null
    }

    fun undo(current: T): T? {
        val previous = past.removeLastOrNull() ?: return null
        future.addLast(current)
        lastKind = null
        return previous
    }

    fun redo(current: T): T? {
        val next = future.removeLastOrNull() ?: return null
        past.addLast(current)
        lastKind = null
        return next
    }

    companion object {
        /**
         * The kind of a change from [old] to [new] text: one more letter or one fewer. A space, a new line, a paste
         * or an autocorrection is null, so undo steps back about a word at a time.
         */
        fun kindOf(old: String, new: String, caret: Int): EditKind? = when (new.length - old.length) {
            1 -> if (new.getOrNull(caret - 1)?.isWhitespace() == false) EditKind.TYPE else null
            -1 -> EditKind.DELETE
            else -> null
        }
    }
}
