// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aevonex.stashio.data.Bip39
import com.aevonex.stashio.data.KeyFields
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.data.PhraseFields
import com.aevonex.stashio.data.RecoveryCode
import com.aevonex.stashio.data.RecoveryCodes
import com.aevonex.stashio.ui.components.EyeButton
import com.aevonex.stashio.ui.components.SecretText
import com.aevonex.stashio.ui.components.SecureClipboard
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.NoteSwatches
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

/** How long a revealed secret stays readable before it hides again by itself. */
const val REVEAL_SECONDS = 30

private val SecretKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password)

/**
 * One screen for the three secret kinds. Words, key or codes are hidden behind a single eye; showing them lasts
 * [REVEAL_SECONDS] seconds, or until the app leaves the screen. A new note opens in edit mode, an existing one in
 * read mode. [onChange] reports title, notes and the stored `fields` text after every edit.
 */
@Composable
fun SecretNoteScreen(
    type: NoteType, initialTitle: String, initialNotes: String, initialFields: String, color: Int, startInEdit: Boolean,
    onChange: (title: String, notes: String, fields: String) -> Unit,
    onClose: (title: String, notes: String, fields: String) -> Unit,
    onColorClick: () -> Unit, onCategoriesClick: () -> Unit,
) {
    val p = LocalPalette.current
    val (bg, ink) = NoteSwatches.resolve(color, p)
    val context = LocalContext.current
    var title by remember { mutableStateOf(initialTitle) }
    var notes by remember { mutableStateOf(initialNotes) }
    var codes by remember { mutableStateOf(if (type == NoteType.RECOVERY_CODES) RecoveryCodes.decode(initialFields) else emptyList()) }
    var raw by remember { mutableStateOf(if (type == NoteType.RECOVERY_CODES) codes.joinToString("\n") { it.value } else initialFields) }
    var editing by remember { mutableStateOf(startInEdit) }
    var revealed by remember { mutableStateOf(false) }

    fun fields(): String = when (type) {
        NoteType.WALLET_PASSPHRASE -> PhraseFields.normalize(raw)
        NoteType.WALLET_PRIVATE_KEY -> KeyFields.normalize(raw)
        NoteType.RECOVERY_CODES -> RecoveryCodes.encode(codes)
        else -> ""
    }

    val latestOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(Unit) { snapshotFlow { Triple(title, notes, fields()) }.drop(1).collect { (t, n, f) -> latestOnChange(t, n, f) } }
    LaunchedEffect(revealed) { if (revealed) { delay(REVEAL_SECONDS * 1000L); revealed = false } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { revealed = false }
    BackHandler { onClose(title.trim(), notes, fields()) }

    val kind = when (type) {
        NoteType.WALLET_PASSPHRASE -> "Wallet recovery phrase"
        NoteType.WALLET_PRIVATE_KEY -> "Wallet private key"
        else -> "Recovery codes"
    }

    Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onClose(title.trim(), notes, fields()) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save and go back", tint = ink)
            }
            Text("", Modifier.weight(1f))
            TextButton(onClick = { editing = !editing; revealed = false; if (!editing && type != NoteType.RECOVERY_CODES) raw = fields() }) {
                Text(if (editing) "Done" else "Edit", color = ink, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onCategoriesClick) { Text("Categories", color = ink) }
            TextButton(onClick = onColorClick) { Text("Colour", color = ink) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).windowInsetsPadding(WindowInsets.ime)) {
            BasicTextField(
                value = title, onValueChange = { title = it.replace("\n", " ") },
                textStyle = TextStyle(color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(ink), singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                decorationBox = { inner ->
                    if (title.isEmpty()) Text("Title", color = ink.copy(alpha = 0.55f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    inner()
                },
            )
            Text(kind, color = ink.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 16.dp))

            if (editing) EditBlock(type, raw, ink, revealed, { revealed = !revealed }) { v ->
                raw = v
                if (type == NoteType.RECOVERY_CODES) codes = RecoveryCodes.merge(codes, RecoveryCodes.parse(v))
            } else ReadBlock(type, fields(), codes, ink, revealed, { revealed = !revealed }, { codes = RecoveryCodes.toggled(codes, it) }) { SecureClipboard.copy(context, it) }

            Spacer(Modifier.height(20.dp))
            Text("Notes", color = ink.copy(alpha = 0.7f), fontSize = 14.sp)
            BasicTextField(
                value = notes, onValueChange = { notes = it },
                textStyle = TextStyle(color = ink, fontSize = 16.sp, lineHeight = 24.sp), cursorBrush = SolidColor(ink),
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(top = 6.dp, bottom = 32.dp),
                decorationBox = { inner ->
                    if (notes.isEmpty()) Text("Which wallet, where the paper copy is, anything that is not secret.", color = ink.copy(alpha = 0.5f), fontSize = 16.sp)
                    inner()
                },
            )
        }
    }
}

@Composable
private fun EditBlock(type: NoteType, raw: String, ink: Color, revealed: Boolean, onToggle: () -> Unit, onChange: (String) -> Unit) {
    val label = when (type) {
        NoteType.WALLET_PASSPHRASE -> "Type or paste the words, separated by spaces"
        NoteType.WALLET_PRIVATE_KEY -> "Paste the private key"
        else -> "Type or paste the codes, separated by spaces or lines"
    }
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            BasicTextField(
                value = raw, onValueChange = onChange,
                textStyle = TextStyle(color = ink, fontSize = 17.sp, lineHeight = 26.sp, fontFamily = if (type == NoteType.WALLET_PASSPHRASE) FontFamily.Default else FontFamily.Monospace),
                cursorBrush = SolidColor(ink), keyboardOptions = SecretKeyboard,
                visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation('•'),
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(16.dp)).background(ink.copy(alpha = 0.08f)).padding(16.dp),
                decorationBox = { inner ->
                    if (raw.isEmpty()) Text(label, color = ink.copy(alpha = 0.5f), fontSize = 16.sp)
                    inner()
                },
            )
            val info = when (type) {
                NoteType.WALLET_PASSPHRASE -> phraseStatus(raw, revealed, LocalContext.current)
                NoteType.RECOVERY_CODES -> RecoveryCodes.parse(raw).size.let { n -> if (n == 0) null else "$n code${if (n == 1) "" else "s"}" }
                else -> null
            }
            Text(
                info ?: when (type) {
                    NoteType.WALLET_PASSPHRASE -> "Anyone with these words can take the funds. They stay encrypted on this phone and are never sent anywhere."
                    NoteType.WALLET_PRIVATE_KEY -> "Anyone with this key can take the funds. It stays encrypted on this phone and is never sent anywhere."
                    else -> "Codes you mark as used stay in the list, crossed out."
                },
                color = ink.copy(alpha = 0.75f), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp),
            )
        }
        EyeButton(revealed, ink, onToggle)
    }
}

/**
 * The line under the phrase box: word count plus a BIP-39 check. It is only a hint (some wallets use other word
 * schemes). While the words are hidden it never repeats a word or a suggestion, since the box itself is masked.
 */
private fun phraseStatus(raw: String, revealed: Boolean, context: android.content.Context): String? {
    val words = PhraseFields.words(raw)
    val n = words.size
    if (n == 0) return null
    val count = "$n word${if (n == 1) "" else "s"}"
    val bip = Bip39.get(context) ?: return count + (PhraseFields.lengthHint(n)?.let { ". $it" } ?: "")
    // The last word is probably still being typed unless the text ends in a space or the count is already a usual one.
    val typing = !raw.last().isWhitespace() && n !in PhraseFields.usualLengths
    val toCheck = if (typing) words.dropLast(1) else words
    return when (val r = bip.check(toCheck)) {
        is Bip39.Result.UnknownWords -> {
            val first = r.unknown.first()
            val more = if (r.unknown.size > 1) " and ${r.unknown.size - 1} more" else ""
            val detail = if (revealed) "\"${first.word}\"" else ""
            val tip = if (revealed && first.suggestion != null) " Did you mean \"${first.suggestion}\"?" else ""
            "$count. Word ${first.position}${if (detail.isEmpty()) "" else " $detail"}$more is not on the BIP-39 list.$tip"
        }
        Bip39.Result.BadChecksum -> "$count. Every word is on the BIP-39 list, but the checksum does not match: a word may be wrong or out of order. Some wallets use other formats, so this is only a hint."
        Bip39.Result.Valid -> "$count. Valid BIP-39 phrase: every word and the checksum match."
        is Bip39.Result.BadLength -> count + (PhraseFields.lengthHint(n)?.let { ". $it" } ?: "")
    }
}

@Composable
private fun ReadBlock(
    type: NoteType, fields: String, codes: List<RecoveryCode>, ink: Color, revealed: Boolean,
    onToggle: () -> Unit, onToggleUsed: (Int) -> Unit, onCopy: (String) -> Unit,
) {
    val cell = ink.copy(alpha = 0.08f)
    when (type) {
        NoteType.WALLET_PASSPHRASE -> {
            val words = PhraseFields.words(fields)
            if (words.isEmpty()) Empty(ink, "No words yet. Tap Edit to add them.") else {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        words.chunked(3).forEachIndexed { r, line ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                line.forEachIndexed { c, w ->
                                    Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(cell).padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("${r * 3 + c + 1}", color = ink.copy(alpha = 0.55f), fontSize = 12.sp)
                                        SecretText(w, revealed, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium), ink)
                                    }
                                }
                                repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    EyeButton(revealed, ink, onToggle)
                }
                if (revealed) CopyButton("Copy all words", ink) { onCopy(words.joinToString(" ")) }
            }
        }
        NoteType.WALLET_PRIVATE_KEY -> {
            if (fields.isBlank()) Empty(ink, "No key yet. Tap Edit to add it.") else {
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(cell).padding(16.dp)) {
                        SecretText(fields, revealed, TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontFamily = FontFamily.Monospace), ink)
                    }
                    EyeButton(revealed, ink, onToggle)
                }
                if (revealed) CopyButton("Copy key", ink) { onCopy(fields) }
            }
        }
        else -> {
            if (codes.isEmpty()) Empty(ink, "No codes yet. Tap Edit to add them.") else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${RecoveryCodes.remaining(codes)} of ${codes.size} left", color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    EyeButton(revealed, ink, onToggle)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    codes.forEachIndexed { i, c ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cell).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            SecretText(c.value, revealed, TextStyle(fontSize = 16.sp, fontFamily = FontFamily.Monospace), if (c.used) ink.copy(alpha = 0.5f) else ink, Modifier.weight(1f), struck = c.used)
                            if (revealed) TextButton(onClick = { onCopy(c.value) }) { Text("Copy", color = ink) }
                            Checkbox(
                                checked = c.used, onCheckedChange = { onToggleUsed(i) }, enabled = revealed,
                                colors = CheckboxDefaults.colors(checkedColor = ink, checkmarkColor = Color.White, uncheckedColor = ink.copy(alpha = 0.6f), disabledUncheckedColor = ink.copy(alpha = 0.3f), disabledCheckedColor = ink.copy(alpha = 0.3f)),
                            )
                        }
                    }
                }
                Text(if (revealed) "Tick a code once you have used it." else "Show the codes to copy them or mark one as used.", color = ink.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun Empty(ink: Color, text: String) = Text(text, color = ink.copy(alpha = 0.7f), fontSize = 16.sp, modifier = Modifier.padding(vertical = 8.dp))

@Composable
private fun CopyButton(label: String, ink: Color, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text("$label (clears in $REVEAL_SECONDS s)", color = ink) }
}
