// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.components.ChecklistLine
import com.aevonex.stashio.ui.components.Figure
import com.aevonex.stashio.ui.components.NoteTileModel

/**
 * Sample notes for the appearance preview. Nothing here is real or secret: the wallet and code notes are
 * placeholders showing only their counts. Replaced by the real vault once the notes screens exist.
 */
object SampleNotes {
    val categories = listOf("Home", "Documents", "Travel")

    val notes = listOf(
        NoteTileModel("s1", "Ledger Nano X", NoteType.WALLET_PASSPHRASE, color = 0, pinned = true, locked = false, categories = emptyList(), preview = "", figure = Figure("12", "words, hidden")),
        NoteTileModel(
            "s2", "Groceries", NoteType.CHECKLIST, color = 2, pinned = false, locked = false, categories = listOf("Home"), preview = "",
            checklist = listOf(ChecklistLine("Oat milk", true), ChecklistLine("Rice, 2 kg", false), ChecklistLine("Lemons", false), ChecklistLine("Coffee filters", false)),
            figure = Figure("1/4", "done"),
        ),
        NoteTileModel("s3", "Exchange recovery codes", NoteType.RECOVERY_CODES, color = 4, pinned = false, locked = false, categories = emptyList(), preview = "", figure = Figure("6", "codes left")),
        NoteTileModel("s4", "Passport scan", NoteType.TEXT, color = 3, pinned = false, locked = false, categories = listOf("Documents"), preview = "Two photos, updated Tuesday.", figure = Figure("2", "photos")),
        NoteTileModel("s5", "Boiler", NoteType.TEXT, color = 5, pinned = false, locked = false, categories = listOf("Home"), preview = "Hold reset for 5 seconds, then press ignite. Service is due in March."),
        NoteTileModel("s6", "Tax papers 2025", NoteType.TEXT, color = 0, pinned = false, locked = true, categories = listOf("Documents"), preview = "Payslips, rent receipts and health insurance.", figure = Figure("3", "PDFs")),
        NoteTileModel("s7", "Lisbon trip", NoteType.TEXT, color = 7, pinned = false, locked = false, categories = listOf("Travel"), preview = "Flight Friday 07:40. Check in online the evening before."),
    )
}
