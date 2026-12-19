// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aevonex.stashio.crypto.AuthenticationException
import com.aevonex.stashio.crypto.NoteLock
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.NoteSwatches
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A note with its own password. Without the password only the title is visible. The text is sealed again each
 * time it changes; the password and the derived key live in memory only while the note is open, and the note
 * closes itself when the app is left.
 */
@Composable
fun LockedNoteScreen(
    initialTitle: String, initialSealed: String, color: Int,
    onChange: (title: String, sealed: String) -> Unit,
    onClose: (title: String, sealed: String) -> Unit,
    onColorClick: () -> Unit, onCategoriesClick: () -> Unit,
) {
    val p = LocalPalette.current
    val (bg, ink) = NoteSwatches.resolve(color, p)
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(initialTitle) }
    var sealed by remember { mutableStateOf(initialSealed) }
    var key by remember { mutableStateOf<NoteLock.Key?>(null) }
    var text by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val isNew = !NoteLock.isSealed(sealed)

    fun lockAndClose() {
        key?.wipe(); key = null; text = ""
        onClose(title.trim(), sealed)
    }
    DisposableEffect(Unit) { onDispose { key?.wipe() } }
    // Leaving the app hides the text again: the password is asked for once more.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (key != null) { key?.wipe(); key = null; text = ""; pw = "" } }
    BackHandler { lockAndClose() }

    fun push(newText: String) {
        val k = key ?: return
        text = newText
        sealed = NoteLock.seal(k, newText)
        onChange(title.trim(), sealed)
    }

    Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { lockAndClose() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Lock and go back", tint = ink) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onCategoriesClick) { Text("Categories", color = ink) }
            TextButton(onClick = onColorClick) { Text("Colour", color = ink) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).windowInsetsPadding(WindowInsets.ime)) {
            BasicTextField(
                value = title, onValueChange = { title = it.replace("\n", " "); if (key != null) onChange(title.trim(), sealed) },
                textStyle = TextStyle(color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(ink), singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                decorationBox = { inner -> if (title.isEmpty()) Text("Title", color = ink.copy(alpha = 0.55f), fontSize = 24.sp, fontWeight = FontWeight.Bold); inner() },
            )
            Text("Locked note", color = ink.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 16.dp))

            if (key == null) {
                Text(
                    if (isNew) "Choose a password for this note. It is separate from your vault password. If you forget it, the text of this note cannot be recovered by anyone."
                    else "Enter this note's password to read it.",
                    color = ink, fontSize = 15.sp, modifier = Modifier.padding(bottom = 12.dp),
                )
                OutlinedTextField(
                    value = pw, onValueChange = { pw = it; error = null }, label = { Text("Note password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isNew) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pw2, onValueChange = { pw2 = it; error = null }, label = { Text("Repeat password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, color = p.warn, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(16.dp))
                Button(
                    enabled = !busy && pw.length >= (if (isNew) 6 else 1),
                    onClick = {
                        if (isNew && pw != pw2) { error = "The two passwords are different."; return@Button }
                        busy = true; error = null
                        val chars = pw.toCharArray()
                        scope.launch {
                            val result = withContext(Dispatchers.Default) {
                                runCatching {
                                    if (isNew) NoteLock.newKey(chars) to ""
                                    else {
                                        val k = NoteLock.keyFor(chars, sealed)!!
                                        try { k to NoteLock.open(k, sealed) } catch (e: AuthenticationException) { k.wipe(); throw e }
                                    }
                                }
                            }
                            chars.fill('\u0000')
                            busy = false
                            result.onSuccess { (k, t) -> key = k; text = t; pw = ""; pw2 = ""; if (isNew) { sealed = NoteLock.seal(k, ""); onChange(title.trim(), sealed) } }
                                .onFailure { error = if (it is AuthenticationException) "Wrong password." else "Could not open this note." }
                        }
                    },
                ) { Text(if (busy) "Working…" else if (isNew) "Lock this note" else "Unlock") }
                if (isNew) Text("At least 6 characters.", color = ink.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            } else {
                BasicTextField(
                    value = text, onValueChange = { push(it) },
                    textStyle = TextStyle(color = ink, fontSize = 17.sp, lineHeight = 24.sp), cursorBrush = SolidColor(ink),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp),
                    decorationBox = { inner -> if (text.isEmpty()) Text("Write here. It is encrypted with this note's password.", color = ink.copy(alpha = 0.55f), fontSize = 17.sp); inner() },
                )
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { lockAndClose() }) { Text("Lock now", color = ink) }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
