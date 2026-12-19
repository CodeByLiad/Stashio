// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.components.NoteTileModel

/**
 * One chip in the row under the search bar. The first four are built in; the rest are the user's own categories
 * (stored as labels, so a note can be in several).
 */
sealed interface NoteFilter {
    val label: String

    data object All : NoteFilter { override val label = "All" }
    data object Wallets : NoteFilter { override val label = "Wallets" }
    data object Codes : NoteFilter { override val label = "Codes" }
    data object Locked : NoteFilter { override val label = "Locked" }
    data class Category(val name: String) : NoteFilter { override val label get() = name }

    companion object {
        val builtIn: List<NoteFilter> = listOf(All, Wallets, Codes, Locked)
    }
}

fun NoteFilter.matches(note: NoteTileModel): Boolean = when (this) {
    NoteFilter.All -> true
    NoteFilter.Wallets -> note.type == NoteType.WALLET_PASSPHRASE || note.type == NoteType.WALLET_PRIVATE_KEY
    NoteFilter.Codes -> note.type == NoteType.RECOVERY_CODES
    NoteFilter.Locked -> note.locked
    is NoteFilter.Category -> note.categories.any { it.equals(name, ignoreCase = true) }
}

/** Title always matches; the preview matches only for notes that have one (secret notes never expose content to search). */
fun matchesQuery(note: NoteTileModel, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return note.title.contains(q, ignoreCase = true) || (!note.isSecret && note.preview.contains(q, ignoreCase = true))
}

/** Pinned notes first, otherwise the original order. */
fun visibleNotes(all: List<NoteTileModel>, filter: NoteFilter, query: String): List<NoteTileModel> =
    all.filter { filter.matches(it) && matchesQuery(it, query) }.sortedByDescending { it.pinned }

/** A new category name is valid when it is not blank and not already taken, ignoring case and built-in names. */
fun categoryNameError(name: String, existing: List<String>, ignore: String? = null): String? {
    val n = name.trim()
    if (n.isEmpty()) return "Give the category a name"
    if (n.length > 24) return "Use 24 characters or fewer"
    val taken = (existing + NoteFilter.builtIn.map { it.label }).filter { !it.equals(ignore, ignoreCase = true) }
    if (taken.any { it.equals(n, ignoreCase = true) }) return "That name is already used"
    return null
}
