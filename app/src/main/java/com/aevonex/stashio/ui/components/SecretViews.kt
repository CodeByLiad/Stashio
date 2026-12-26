// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/**
 * An eye drawn in code (the extended icon set is not a dependency). Open eye: the secret is hidden, tap to show.
 * Eye with a slash: the secret is showing, tap to hide.
 */
@Composable
fun EyeIcon(slashed: Boolean, tint: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        val outline = Path().apply {
            moveTo(w * 0.04f, h * 0.5f)
            quadraticTo(w * 0.5f, h * -0.12f, w * 0.96f, h * 0.5f)
            quadraticTo(w * 0.5f, h * 1.12f, w * 0.04f, h * 0.5f)
            close()
        }
        drawPath(outline, tint, style = stroke)
        drawCircle(tint, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.5f))
        if (slashed) drawLine(tint, Offset(w * 0.16f, h * 0.9f), Offset(w * 0.84f, h * 0.1f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

/** The one reveal control of a secret. Big enough to hit, and named for screen readers. */
@Composable
fun EyeButton(revealed: Boolean, tint: Color, onToggle: () -> Unit, modifier: Modifier = Modifier, what: String = "") {
    Box(
        modifier.size(48.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = (if (revealed) "Hide " else "Show ").plus(what).trim() },
        contentAlignment = Alignment.Center,
    ) { EyeIcon(slashed = revealed, tint = tint) }
}

/**
 * Same-length look-alike for a hidden secret. The real text is never put on screen or in the accessibility tree
 * while hidden: on Android 12 and later the look-alike is also blurred, on older phones it is scrambled letters.
 */
fun maskLike(s: String): String = s.map { c -> if (c.isWhitespace()) c else 'a' + ((c.code * 7 + 3) % 26) }.joinToString("")

@Composable
fun SecretText(
    text: String, revealed: Boolean, style: TextStyle, color: Color, modifier: Modifier = Modifier, struck: Boolean = false,
    singleLine: Boolean = false, onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = {},
) {
    val decoration = if (struck) TextDecoration.LineThrough else null
    val lines = if (singleLine) 1 else Int.MAX_VALUE
    if (revealed) {
        Text(text, style = style, color = color, textDecoration = decoration, modifier = modifier, maxLines = lines, softWrap = !singleLine, onTextLayout = onTextLayout)
    } else {
        val blur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(7.dp) else Modifier
        Text(
            maskLike(text), style = style, color = color, textDecoration = decoration,
            modifier = modifier.then(blur).clearAndSetSemantics { contentDescription = "Hidden" },
            maxLines = lines, softWrap = !singleLine, onTextLayout = onTextLayout,
        )
    }
}

/** One recovery-phrase word that shrinks until it fits on one line, so no word is ever cut in two. */
@Composable
fun FitSecretWord(word: String, revealed: Boolean, color: Color) {
    var size by remember(word) { mutableStateOf(16f) }
    SecretText(
        word, revealed, TextStyle(fontSize = size.sp, fontWeight = FontWeight.Medium), color, singleLine = true,
        onTextLayout = { if (it.didOverflowWidth && size > 9f) size -= 1f },
    )
}

/** Copies a secret in a way that keeps it out of clipboard previews and clears it again after 30 seconds. */
object SecureClipboard {
    private const val LABEL = "Stashio"
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    fun copy(context: Context, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(LABEL, text)
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        cm.setPrimaryClip(clip)
        pending?.let(handler::removeCallbacks)
        val job = Runnable { clearIfOurs(cm) }
        val seconds = com.aevonex.stashio.lock.AppPrefs(context).clipboardSeconds
        if (seconds > 0) {
            pending = job
            handler.postDelayed(job, seconds * 1000L)
        }
        // Android 13 and later show their own "copied" confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, if (seconds > 0) "Copied. It clears in $seconds seconds." else "Copied.", Toast.LENGTH_SHORT).show()
    }

    private fun clearIfOurs(cm: ClipboardManager) {
        // Only wipe the clipboard if it still holds what we put there, not something the user copied since.
        if (cm.primaryClipDescription?.label != LABEL) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
    }
}
