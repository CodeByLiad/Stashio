// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.BuildConfig
import com.aevonex.stashio.R
import com.aevonex.stashio.lock.AppPrefs
import com.aevonex.stashio.lock.RootCheck
import com.aevonex.stashio.ui.components.SecureClipboard
import com.aevonex.stashio.ui.theme.LocalPalette

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context) }
    var clip by remember { mutableStateOf(prefs.clipboardSeconds) }
    var disguised by remember { mutableStateOf(prefs.disguised) }
    val rooted = remember { RootCheck.looksRooted() }

    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState())) {
        Header("Privacy", onBack)
        if (rooted) {
            Text(
                "This phone looks rooted. Other apps with root access can read what Stashio shows on screen and keeps in memory while it is unlocked. " +
                    "Stashio still keeps everything encrypted on disk, but do not rely on it on a phone you do not control.",
                color = p.warn, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        Section("Clipboard")
        Text(
            "When you copy a seed phrase, key or code, it is hidden from clipboard previews and wiped after this time (only if it is still what you copied).",
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        SettingsGroup {
            AppPrefs.CLIPBOARD_CHOICES.forEach { (secs, label) ->
                Choice(label, clip == secs) { clip = secs; prefs.clipboardSeconds = secs }
            }
        }

        Section("Disguise")
        Text(
            "Shows a plain grey \"Notes\" icon and name on the home screen instead of Stashio. It hides the app from a glance, " +
                "not from someone who opens the app list or Settings. The icon may take a moment to change.",
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        SettingsGroup {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text("Look like a notes app", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Switch(checked = disguised, onCheckedChange = { disguised = it; prefs.disguised = it })
            }
        }

        Section("Screenshots")
        Text(
            "Stashio blocks screenshots and hides its window in the recent-apps view in release builds, so secrets do not leak that way.",
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val patreon = stringResource(R.string.donate_patreon_url)
    val btc = stringResource(R.string.donate_btc_address)
    val eth = stringResource(R.string.donate_eth_address)
    val otherLabel = stringResource(R.string.donate_other_label)
    val other = stringResource(R.string.donate_other_address)
    var showing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Pair<String, String>?>(null) }
    val anyDonation = patreon.isNotBlank() || btc.isNotBlank() || eth.isNotBlank() || other.isNotBlank()

    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState())) {
        Header("About and donate", onBack)
        Text("Stashio ${BuildConfig.VERSION_NAME}", color = p.ink, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        Text(
            "Free and open source (GPL-3.0-or-later). No account, no ads, no tracking, no analytics. Your notes stay on this phone, encrypted. " +
                "The app uses the network only when you start a backup to your own Google Drive or WebDAV server, and then it sends one encrypted file.",
            color = p.ink, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Section("Support Stashio")
        Text(
            if (anyDonation) "Stashio is made by one person and costs nothing. If it helps you, you can chip in. It is never required, and nothing is locked behind it."
            else "Stashio is made by one person and costs nothing.",
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        if (patreon.isNotBlank()) HubRow("Patreon", patreon) {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(patreon)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (btc.isNotBlank()) HubRow("Bitcoin", "$btc\nTap for the code and to copy") { showing = "Bitcoin" to btc }
        if (eth.isNotBlank()) HubRow("Ethereum", "$eth\nTap for the code and to copy") { showing = "Ethereum" to eth }
        if (other.isNotBlank()) HubRow(otherLabel.ifBlank { "Other" }, "$other\nTap for the code and to copy") { showing = otherLabel.ifBlank { "Other" } to other }
        showing?.let { (t, a) -> AddressDialog(t, a) { showing = null } }
    }
}

/** A donation address as a QR code (drawn black on white so any scanner reads it) with the text and a copy button. */
@androidx.compose.runtime.Composable
internal fun AddressDialog(title: String, address: String, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val code = androidx.compose.runtime.remember(address) { runCatching { com.aevonex.stashio.qr.QrCode.encode(address) }.getOrNull() }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(title) },
        text = {
            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                if (code != null) androidx.compose.foundation.Canvas(
                    androidx.compose.ui.Modifier.size(220.dp).background(androidx.compose.ui.graphics.Color.White),
                ) {
                    val quiet = 2
                    val cells = code.size + quiet * 2
                    val cell = size.width / cells
                    for (y in 0 until code.size) for (x in 0 until code.size) {
                        if (code[x, y]) drawRect(
                            androidx.compose.ui.graphics.Color.Black,
                            androidx.compose.ui.geometry.Offset((x + quiet) * cell, (y + quiet) * cell),
                            androidx.compose.ui.geometry.Size(cell + 0.5f, cell + 0.5f),
                        )
                    }
                }
                androidx.compose.material3.Text(address, modifier = androidx.compose.ui.Modifier.padding(top = 12.dp), fontSize = 13.sp)
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { SecureClipboard.copy(context, address) }) { androidx.compose.material3.Text("Copy") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { androidx.compose.material3.Text("Close") } },
    )
}

