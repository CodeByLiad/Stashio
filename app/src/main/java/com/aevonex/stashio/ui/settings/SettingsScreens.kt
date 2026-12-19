// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.lock.AutoLockOption
import com.aevonex.stashio.lock.BiometricPolicy
import com.aevonex.stashio.lock.LockPolicy
import com.aevonex.stashio.lock.LockStore
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.lock.PasswordRules
import kotlinx.coroutines.launch

@Composable
internal fun Header(title: String, onBack: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = p.ink) }
        Text(title, color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SettingsHub(
    onAppearance: () -> Unit, onSecurity: () -> Unit, onBackup: (() -> Unit)?, onPrivacy: () -> Unit, onAbout: () -> Unit,
    onArchive: () -> Unit, onTrash: () -> Unit, onBack: () -> Unit,
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Header("Settings", onBack)
        HubRow("Appearance", "Style, colour theme, light or dark", onAppearance)
        HubRow("Security", "Auto-lock, wrong password limits, lock now", onSecurity)
        if (onBackup != null) HubRow("Backup", "Save and restore an encrypted copy, health of your backups", onBackup)
        HubRow("Privacy", "Clipboard, disguised icon, rooted-phone warning", onPrivacy)
        HubRow("Archive", "Notes you put away without deleting", onArchive)
        HubRow("Trash", "Deleted notes stay for 30 days", onTrash)
        HubRow("About and donate", "Version, privacy promise, ways to support", onAbout)
    }
}

@Composable
internal fun HubRow(title: String, blurb: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(title, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(blurb, color = p.muted, fontSize = 14.sp)
    }
}

@Composable
fun SecurityScreen(
    settings: LockStore, bioBlockedReason: String?, bioEnabled: Boolean, bioMessage: String?, onBioChange: (Boolean) -> Unit,
    onLockNow: () -> Unit, onBack: () -> Unit, extras: SecurityExtras? = null,
) {
    val p = LocalPalette.current
    var autoLock by remember { mutableStateOf(settings.autoLock) }
    var wipeAfter by remember { mutableStateOf(settings.wipeAfter) }

    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState())) {
        Header("Security", onBack)
        if (extras == null || !extras.inDecoy) {
        Section("Fingerprint or face")
        BiometricRow(bioBlockedReason, bioEnabled, onBioChange)
        Text(
            bioMessage ?: ("Opens the vault without typing the password. The password is still asked every ${BiometricPolicy.MAX_DAYS} days, " +
                "after fingerprints change, and whenever you lock the vault from this screen."),
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        }
        Section("Lock when I leave the app")
        AutoLockOption.entries.forEach { o ->
            Choice(o.label, autoLock == o) { autoLock = o; settings.autoLock = o }
        }
        Section("Erase after wrong passwords")
        Text(
            "Off by default. If on, the vault, its notes and its files are deleted for good after this many wrong passwords in a row. " +
                "Only turn it on if you keep a backup.",
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        LockPolicy.WIPE_CHOICES.forEach { n ->
            Choice(if (n == 0) "Never erase" else "After $n wrong passwords", wipeAfter == n) { wipeAfter = n; settings.wipeAfter = n }
        }
        Text(
            "Wrong passwords also slow down: after the 4th you wait 30 seconds, then longer each time. " +
                "This stops guessing on the phone itself; the real protection is a long password.",
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        if (extras != null && !extras.inDecoy) { DecoySection(extras); IntruderSection(extras) }
        HubRow("Lock now", "Close the vault and ask for the password", onLockNow)
    }
}

/** What the Security screen needs beyond the basic lock settings. */
class SecurityExtras(
    val inDecoy: Boolean,
    val hasDecoy: () -> Boolean,
    val setDecoy: suspend (CharArray) -> String?,
    val removeDecoy: () -> Unit,
    val attempts: () -> List<Long>,
    val clearAttempts: () -> Unit,
)

@Composable
private fun DecoySection(x: SecurityExtras) {
    val p = LocalPalette.current
    var has by remember { mutableStateOf(x.hasDecoy()) }
    var dialog by remember { mutableStateOf(false) }
    Section("Decoy password")
    Text(
        "A second password that opens a different, separate vault instead of your real one. If you are ever forced to unlock the app, " +
            "type it and show the decoy. Nothing in the app tells the two apart. Never use your real password for anything but the real vault.",
        color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
    HubRow(if (has) "Change the decoy password" else "Set a decoy password", if (has) "The decoy vault already exists" else "Creates an empty decoy vault you can fill with harmless notes") { dialog = true }
    if (has) HubRow("Remove the decoy vault", "Deletes the decoy password and everything in the decoy vault") { x.removeDecoy(); has = false }
    if (dialog) DecoyDialog(x, onDone = { has = x.hasDecoy(); dialog = false }, onDismiss = { dialog = false })
}

@Composable
private fun DecoyDialog(x: SecurityExtras, onDone: () -> Unit, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Decoy password") },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(pw, { pw = it; problem = null }, label = { Text("Decoy password") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                androidx.compose.material3.OutlinedTextField(again, { again = it; problem = null }, label = { Text("Repeat it") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.padding(top = 8.dp))
                com.aevonex.stashio.ui.lock.StrengthMeter(pw, Modifier.padding(top = 8.dp))
                problem?.let { Text(it, color = LocalPalette.current.warn, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = !busy, onClick = {
                val a = pw.toCharArray(); val b = again.toCharArray()
                val issue = PasswordRules.check(a, b)
                if (issue != null) { problem = issue.message; return@TextButton }
                busy = true
                scope.launch { val r = x.setDecoy(a); busy = false; if (r == null) onDone() else problem = r }
            }) { Text(if (busy) "Working…" else "Save") }
        },
        dismissButton = { androidx.compose.material3.TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun IntruderSection(x: SecurityExtras) {
    val p = LocalPalette.current
    var list by remember { mutableStateOf(x.attempts()) }
    Section("Wrong password log")
    Text(
        "Every wrong master password is noted here with its time. Only the time is kept: no photo, no location.",
        color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
    if (list.isEmpty()) Text("No wrong passwords recorded.", color = p.ink, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    else {
        val fmt = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT) }
        list.asReversed().take(10).forEach { t -> Text(fmt.format(java.util.Date(t)), color = p.ink, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        HubRow("Clear the log", "Removes all ${list.size} entries") { x.clearAttempts(); list = emptyList() }
    }
}

@Composable
internal fun Section(title: String) {
    val p = LocalPalette.current
    Text(title, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp))
}

@Composable
internal fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = p.primary, unselectedColor = p.muted), modifier = Modifier.padding(8.dp))
        Text(label, color = p.ink, fontSize = 16.sp)
    }
}

@Composable
private fun BiometricRow(blockedReason: String?, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Unlock with biometrics", color = p.ink, fontSize = 16.sp)
            if (blockedReason != null) Text(blockedReason, color = p.muted, fontSize = 14.sp)
        }
        Switch(
            checked = enabled, onCheckedChange = onChange, enabled = blockedReason == null,
            colors = SwitchDefaults.colors(checkedTrackColor = p.primary, checkedThumbColor = p.onPrimary),
        )
    }
}
