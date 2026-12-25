// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.lock

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.lock.LockPolicy
import com.aevonex.stashio.lock.PasswordRules
import com.aevonex.stashio.lock.UnlockResult
import com.aevonex.stashio.lock.VaultSession
import com.aevonex.stashio.ui.components.KeyholeMark
import com.aevonex.stashio.ui.components.MarkBadge
import com.aevonex.stashio.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit, show: Boolean, enabled: Boolean, imeAction: ImeAction, onDone: () -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        BasicTextField(
            value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
            textStyle = TextStyle(color = p.ink, fontSize = 18.sp),
            cursorBrush = SolidColor(p.primary),
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { onDone() }, onNext = { onDone() }),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .background(p.surface, RoundedCornerShape(14.dp))
                .border(1.dp, p.muted.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .semantics { contentDescription = label },
        )
    }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .background(if (enabled) p.primary else p.muted.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .semantics { role = Role.Button }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) p.onPrimary else p.ink.copy(alpha = 0.6f), fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Composable
private fun ShowToggle(show: Boolean, onToggle: () -> Unit) {
    val p = LocalPalette.current
    Text(
        if (show) "Hide password" else "Show password", color = p.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onToggle).padding(vertical = 14.dp),
    )
}

@Composable
private fun LockFrame(content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) { content() }
}

/** First run: choose the master password. There is no reset, and the screen says so before it is made. */
@Composable
fun SetupScreen(session: VaultSession) {
    val p = LocalPalette.current
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (busy) return
        val a = pw.toCharArray(); val b = again.toCharArray()
        val issue = PasswordRules.check(a, b)
        if (issue != null) { problem = issue.message; return }
        problem = null; busy = true
        pw = ""; again = ""
        scope.launch {
            val ok = session.create(a)
            b.fill('\u0000')
            if (!ok) { problem = "Could not create the vault on this device. Check free storage and try again."; busy = false }
        }
    }

    LockFrame {
        KeyholeMark(Modifier.padding(top = 8.dp).size(40.dp))
        Text("Create your vault", color = p.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            "Your master password locks everything on this phone. Nobody can reset it, not us and not you: " +
                "if it is forgotten, the notes are gone. Backups use their own separate password.",
            color = p.ink, fontSize = 16.sp, lineHeight = 23.sp,
        )
        PasswordField("Master password", pw, { pw = it }, show, !busy, ImeAction.Next) {}
        PasswordField("Repeat the password", again, { again = it }, show, !busy, ImeAction.Done) { submit() }
        StrengthMeter(pw)
        ShowToggle(show) { show = !show }
        Text("At least ${PasswordRules.MIN_LENGTH} characters. A few unrelated words in a row are easy to remember and hard to guess.", color = p.muted, fontSize = 14.sp)
        problem?.let { Text(it, color = p.warn, fontSize = 15.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Spacer(Modifier.height(4.dp))
        PrimaryButton(if (busy) "Creating, one moment..." else "Create vault", enabled = !busy) { submit() }
    }
}

@Composable
fun UnlockScreen(session: VaultSession) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val bioReady = remember { session.biometricsUsable() && biometricSupport(context) == BioSupport.AVAILABLE }
    val bioNeedsPassword = remember { session.biometricsEnabled() && !session.biometricsUsable() }
    var autoTried by rememberSaveable { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var waitUntil by remember { mutableLongStateOf(SystemClock.elapsedRealtime() + session.remainingMillis()) }
    var left by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()

    fun tryBiometric() {
        val act = activity ?: return
        if (busy) return
        val cipher = session.beginBiometricUnlock()
        if (cipher == null) {
            message = "Fingerprint unlock was turned off because the phone's fingerprints changed. Use your password."
            return
        }
        showBiometricPrompt(act, "Unlock Stashio", "Use your fingerprint or face", cipher,
            onSuccess = { c -> scope.launch { if (!session.finishBiometricUnlock(c)) message = "Could not unlock. Use your password." } },
            onFail = { err -> if (err != null) message = err })
    }

    // Offer the prompt once each time the screen appears, only while the app is in front.
    LifecycleResumeEffect(Unit) {
        if (bioReady && !autoTried) { autoTried = true; tryBiometric() }
        onPauseOrDispose {}
    }

    LaunchedEffect(waitUntil) {
        while (true) {
            left = (waitUntil - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            if (left == 0L) break
            delay(250)
        }
    }

    fun submit() {
        if (busy || left > 0 || pw.isEmpty()) return
        busy = true; message = null
        val chars = pw.toCharArray()
        pw = ""
        scope.launch {
            when (val r = session.unlock(chars)) {
                UnlockResult.Success -> {}
                is UnlockResult.Wrong -> {
                    waitUntil = SystemClock.elapsedRealtime() + r.waitMillis
                    message = buildString {
                        append("That is not the password.")
                        r.triesBeforeWipe?.let { append(" $it ${if (it == 1) "try" else "tries"} left before this vault is erased.") }
                    }
                }
                is UnlockResult.Waiting -> waitUntil = SystemClock.elapsedRealtime() + r.millis
                UnlockResult.Wiped -> {}
                UnlockResult.Failed -> message = "Could not open the vault. Try again."
            }
            busy = false
        }
    }

    LockFrame {
        Column(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MarkBadge(92)
            Text("Stashio is locked", color = p.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
            Text("Your vault is closed and encrypted.", color = p.muted, fontSize = 14.sp)
        }
        PasswordField("Master password", pw, { pw = it }, show, !busy && left == 0L, ImeAction.Done) { submit() }
        ShowToggle(show) { show = !show }
        if (left > 0) {
            Text(
                "Too many wrong tries. Try again in ${LockPolicy.formatWait(left)}.", color = p.warn, fontSize = 15.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else message?.let {
            Text(it, color = p.warn, fontSize = 15.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        PrimaryButton(if (busy) "Unlocking..." else "Unlock", enabled = !busy && left == 0L && pw.isNotEmpty()) { submit() }
        if (bioReady) Text(
            "Use fingerprint or face", color = p.primary, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { tryBiometric() }.padding(vertical = 14.dp),
        ) else if (bioNeedsPassword) Text(
            "Type your password now and then, so you never forget it. Fingerprint unlock is back after that.",
            color = p.muted, fontSize = 14.sp,
        )
    }
}
