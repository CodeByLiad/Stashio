// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.LabelEntity
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.ui.home.CategoryNameDialog
import com.aevonex.stashio.ui.theme.LocalPalette
import kotlinx.coroutines.launch

/** Every category in one place: make one, or tap one to rename or delete it. */
@Composable
fun CategoriesScreen(repo: NoteRepository, labels: List<LabelEntity>, onBack: () -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val names = labels.map { it.name }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LabelEntity?>(null) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState())) {
        Header("Categories", onBack)
        HubRow("New category", "Group notes your way", Icons.Rounded.Add) { creating = true }
        if (labels.isNotEmpty()) {
            GroupCaption("Your categories")
            SettingsGroup {
                labels.forEachIndexed { i, l -> SettingsRow(l.name, { editing = l }, "Tap to rename or delete", Icons.Rounded.Label, divider = i > 0) }
            }
        }
        Text("Deleting a category keeps its notes.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
    }
    if (creating) CategoryNameDialog(
        title = "New category", initial = "", existing = names, confirmLabel = "Create",
        onConfirm = { name -> scope.launch { runCatching { repo.createLabel(name.trim()) } }; creating = false },
        onDismiss = { creating = false },
    )
    editing?.let { label ->
        CategoryNameDialog(
            title = "Edit category", initial = label.name, existing = names, ignore = label.name, confirmLabel = "Rename",
            onConfirm = { name -> scope.launch { runCatching { repo.renameLabel(label.id, name.trim()) } }; editing = null },
            onDismiss = { editing = null },
            onDelete = { scope.launch { repo.deleteLabel(label.id) }; editing = null },
        )
    }
}
