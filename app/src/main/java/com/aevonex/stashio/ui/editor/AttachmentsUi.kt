// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aevonex.stashio.data.AttachmentEntity
import com.aevonex.stashio.data.NoteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun ContentResolver.displayName(uri: Uri): String =
    runCatching {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "file"

/** Decodes at most about [maxSide] pixels on the long edge, so a 12 MP photo never fills memory. */
internal fun decodeScaled(bytes: ByteArray, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

private fun formatSize(b: Long): String = when {
    b >= 1_000_000 -> "%.1f MB".format(b / 1_000_000.0)
    b >= 1_000 -> "%d KB".format(b / 1_000)
    else -> "$b B"
}

@Composable
private fun Thumb(repo: NoteRepository, a: AttachmentEntity, size: Int, modifier: Modifier) = PictureThumb(repo, a.id, a.name, size, modifier)

/** One encrypted picture, decrypted and scaled down for showing. Nothing decrypted is written to disk. */
@Composable
internal fun PictureThumb(repo: NoteRepository, id: String, name: String?, size: Int, modifier: Modifier) {
    var bmp by remember(id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(id) {
        bmp = withContext(Dispatchers.IO) { runCatching { decodeScaled(repo.attachmentBytes(id), size) }.getOrNull() }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), name, modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(Color(0x22000000)))
}

/**
 * Lists the photos and documents of one note. They are copied in through the system file picker (no storage
 * permission needed) and encrypted straight away; the originals are never touched.
 */
@Composable
fun AttachmentsDialog(
    repo: NoteRepository, attachments: List<AttachmentEntity>,
    ensureNote: suspend () -> String, onChanged: suspend () -> Unit, onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var viewing by remember { mutableStateOf<AttachmentEntity?>(null) }
    var toSave by remember { mutableStateOf<AttachmentEntity?>(null) }
    var removing by remember { mutableStateOf<AttachmentEntity?>(null) }
    var scanning by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val id = ensureNote()
            var failed = 0
            for (u in uris) {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = ctx.contentResolver.displayName(u)
                        val mime = ctx.contentResolver.getType(u) ?: "application/octet-stream"
                        ctx.contentResolver.openInputStream(u)!!.use { repo.addAttachment(id, name, mime, it) }
                    }.isSuccess
                }
                if (!ok) failed++
            }
            onChanged()
            if (failed > 0) Toast.makeText(ctx, "$failed file(s) could not be added", Toast.LENGTH_SHORT).show()
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val a = toSave
        toSave = null
        if (uri == null || a == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { repo.copyAttachmentTo(a.id, it) } }.isSuccess
            }
            Toast.makeText(ctx, if (ok) "Saved a copy" else "Could not save", Toast.LENGTH_SHORT).show()
        }
    }

    if (scanning) com.aevonex.stashio.scan.ScannerDialog(
        onScanned = { jpeg ->
            scanning = false
            scope.launch {
                val id = ensureNote()
                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HHmm", java.util.Locale.US).format(java.util.Date())
                val ok = withContext(Dispatchers.IO) { runCatching { repo.addAttachment(id, "Scan $stamp.jpg", "image/jpeg", java.io.ByteArrayInputStream(jpeg)) }.isSuccess }
                if (!ok) Toast.makeText(ctx, "Could not save the scan", Toast.LENGTH_SHORT).show()
                onChanged()
            }
        },
        onDismiss = { scanning = false },
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Photos and files") },
        text = {
            Column {
                if (attachments.isEmpty()) Text("Nothing attached yet. Files are encrypted as soon as you add them.")
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(attachments, key = { it.id }) { a ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { if (a.mime.startsWith("image/")) viewing = a else { toSave = a; save.launch(a.name) } }
                            .padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (a.mime.startsWith("image/")) Thumb(repo, a, 160, Modifier.height(56.dp).width(56.dp).clip(RoundedCornerShape(10.dp)))
                            else Box(Modifier.height(56.dp).width(56.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x22000000)), contentAlignment = Alignment.Center) { Text("FILE") }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(a.name, maxLines = 1)
                                Text(formatSize(a.sizeBytes) + if (a.mime.startsWith("image/")) "" else " · tap to save a copy", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { removing = a }) { Text("Remove") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text("Add photo or file") } },
        dismissButton = { Row { TextButton(onClick = { scanning = true }) { Text("Scan a page") }; TextButton(onClick = onDismiss) { Text("Close") } } },
    )

    removing?.let { a ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove this file?") },
            text = { Text("\"${a.name}\" is deleted from the note and from this phone. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { removing = null; scope.launch { repo.removeAttachment(a.id); onChanged() } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
    viewing?.let { a ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            var full by remember(a.id) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(a.id) { full = withContext(Dispatchers.IO) { runCatching { decodeScaled(repo.attachmentBytes(a.id), 2048) }.getOrNull() } }
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { viewing = null }, contentAlignment = Alignment.Center) {
                full?.let { Image(it.asImageBitmap(), a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    ?: Text("Opening…", color = Color.White)
                Row(Modifier.align(Alignment.BottomCenter).padding(16.dp)) {
                    TextButton(onClick = { toSave = a; save.launch(a.name) }) { Text("Save a copy", color = Color.White) }
                    TextButton(onClick = { viewing = null }) { Text("Close", color = Color.White) }
                }
            }
        }
    }
}
