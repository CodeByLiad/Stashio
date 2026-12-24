// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.backup.BackupPrefs
import com.aevonex.stashio.backup.BackupService
import com.aevonex.stashio.backup.WebDav
import com.aevonex.stashio.backup.WebDavConfig
import com.aevonex.stashio.crypto.AuthenticationException
import com.aevonex.stashio.crypto.InvalidFormatException
import com.aevonex.stashio.crypto.wipe
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.lock.PasswordRules
import com.aevonex.stashio.ui.lock.StrengthMeter
import com.aevonex.stashio.ui.theme.LocalPalette
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

private enum class Kind { BACKUP, RESTORE, VERIFY }
private enum class Where(val label: String) { FILE("a file"), DAV("WebDAV"), DRIVE("Google Drive") }

private class Op(val kind: Kind, val where: Where, var uri: Uri? = null)

/** The sub-pages of Backup and import, so no single screen is a long scroll. */
private enum class BackupPage(
    val title: String, val blurb: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val hue: androidx.compose.ui.graphics.Color,
) {
    SAVE("Back up now", "To a file, Google Drive or WebDAV", Icons.Filled.Share, Hue.Green),
    RESTORE("Restore", "Bring notes back from a backup", Icons.Filled.Refresh, Hue.Blue),
    TEST("Test a backup", "Prove it opens before you need it", Icons.Filled.CheckCircle, Hue.Teal),
    IMPORT("Import notes", "From Google Keep, text or Markdown", Icons.Filled.Add, Hue.Orange),
    TOOLS("Accounts and recovery sheet", "Google sign-out, WebDAV, a paper copy", Icons.Filled.Settings, Hue.Purple),
}

/** What the health line says, and whether it deserves attention. */
internal data class Health(val text: String, val ok: Boolean)

internal fun backupHealth(now: Long, lastBackupAt: Long, lastChange: Long, notes: Int): Health {
    if (notes == 0 && lastBackupAt == 0L) return Health("Nothing to back up yet.", true)
    if (lastBackupAt == 0L) return Health("You have never made a backup. If this phone is lost, so are your notes.", false)
    val days = TimeUnit.MILLISECONDS.toDays((now - lastBackupAt).coerceAtLeast(0))
    val ago = when {
        days == 0L -> "today"
        days == 1L -> "yesterday"
        else -> "$days days ago"
    }
    return when {
        lastChange > lastBackupAt && days >= 30 -> Health("Last backup was $ago, and you have changed notes since. Back up again.", false)
        lastChange > lastBackupAt -> Health("Last backup was $ago. Some notes changed after it.", true)
        else -> Health("Last backup was $ago. Everything is in it.", true)
    }
}

@Composable
fun BackupScreen(repo: NoteRepository, dataKey: () -> ByteArray, onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { BackupPrefs(context) }
    val service = remember(repo) { BackupService(repo.archive()) }
    val drive = remember { com.aevonex.stashio.backup.GoogleDrive(context, prefs) }

    var tick by remember { mutableStateOf(0) }
    var notes by remember { mutableStateOf(0) }
    var lastChange by remember { mutableStateOf(0L) }
    LaunchedEffect(tick) { notes = repo.noteCount(); lastChange = repo.lastChange() }

    var op by remember { mutableStateOf<Op?>(null) }
    var askPassword by remember { mutableStateOf(false) }
    var davDialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) op = null else { op?.uri = uri; askPassword = true }
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) op = null else { op?.uri = uri; askPassword = true }
    }

    val signIn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (data == null) { op = null; message = "Google sign-in was cancelled." } else scope.launch {
            val key = dataKey()
            try { drive.finishSignIn(data, key); askPassword = true } catch (e: Exception) { op = null; message = "Google sign-in failed: ${e.message}" } finally { key.wipe() }
        }
    }

    val importFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            busy = true
            scope.launch {
                var notes = 0
                var skipped = 0
                val importers = com.aevonex.stashio.importing.Importers(repo)
                try {
                    for (u in uris) {
                        val name = context.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"
                        val r = importers.importFile(name) { context.contentResolver.openInputStream(u)!! }
                        notes += r.notes; skipped += r.skipped
                    }
                    message = "Imported $notes note${if (notes == 1) "" else "s"}." + if (skipped > 0) " $skipped file${if (skipped == 1) " was" else "s were"} not notes and skipped." else ""
                } catch (e: Exception) {
                    message = "Import stopped: ${e.message ?: e::class.simpleName}. $notes imported before that."
                } finally { busy = false; tick++ }
            }
        }
    }

    fun start(kind: Kind, where: Where) {
        message = null
        op = Op(kind, where)
        when {
            where == Where.DRIVE -> {
                if (!drive.isConfigured) {
                    message = "Google Drive is switched off in this build: it needs a Google client id (see docs/DRIVE.md). Files and WebDAV work without it."
                    op = null
                } else {
                    val key = dataKey()
                    val signed = try { drive.isSignedIn(key) } finally { key.wipe() }
                    if (signed) askPassword = true else signIn.launch(drive.signInIntent())
                }
            }
            where == Where.DAV -> {
                val key = dataKey()
                val cfg = try { prefs.webDav(key) } finally { key.wipe() }
                if (cfg == null || !cfg.isComplete) davDialog = true else askPassword = true
            }
            kind == Kind.BACKUP -> createFile.launch("stashio-backup-${java.time.LocalDate.now()}.stbk")
            else -> openFile.launch(arrayOf("*/*"))
        }
    }

    fun run(password: CharArray) {
        val current = op ?: return
        busy = true
        scope.launch {
            val key = dataKey()
            try {
                val dav = if (current.where == Where.DAV) WebDav(prefs.webDav(key) ?: error("WebDAV is not set up")) else null
                val toDrive = current.where == Where.DRIVE
                message = when (current.kind) {
                    Kind.BACKUP -> {
                        val n = if (dav != null || toDrive) {
                            var count = 0
                            if (toDrive) drive.upload(key) { out -> count = service.create(out, password) } else dav!!.upload { out -> count = service.create(out, password) }
                            count
                        } else {
                            context.contentResolver.openOutputStream(current.uri!!, "wt")!!.use { service.create(it, password) }
                        }
                        prefs.lastBackupAt = System.currentTimeMillis()
                        prefs.lastBackupWhere = current.where.label
                        "Backup saved: $n note${if (n == 1) "" else "s"}, encrypted with your backup password."
                    }
                    Kind.VERIFY -> {
                        val input = if (toDrive) drive.download(key) else dav?.download() ?: context.contentResolver.openInputStream(current.uri!!)!!
                        input.use { service.verify(it, password) }
                        prefs.lastVerifiedAt = System.currentTimeMillis()
                        "This backup is good. The password is right and the whole file is intact."
                    }
                    Kind.RESTORE -> {
                        val input = if (toDrive) drive.download(key) else dav?.download() ?: context.contentResolver.openInputStream(current.uri!!)!!
                        val r = input.use { service.restore(it, password) }
                        "Restored: ${r.notesAdded} added, ${r.notesUpdated} updated, ${r.notesSkipped} already up to date."
                    }
                }
            } catch (e: AuthenticationException) {
                message = "That is not the right password for this backup, or the file is damaged. Nothing was changed."
            } catch (e: InvalidFormatException) {
                message = "That file is not a Stashio backup."
            } catch (e: Exception) {
                message = "It did not work: ${e.message ?: e::class.simpleName}"
            } finally {
                key.wipe()
                password.fill(' ')
                busy = false
                op = null
                tick++
            }
        }
    }

    val health = backupHealth(System.currentTimeMillis(), prefs.lastBackupAt, lastChange, notes)
    val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    var page by remember { mutableStateOf<BackupPage?>(null) }
    BackHandler(enabled = page != null) { page = null }
    // A result line belongs to the page it was made on; do not carry it to the next one.
    LaunchedEffect(page) { message = null }

    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState())) {
        Header(page?.title ?: "Backup and import", onBack = { if (page != null) page = null else onBack() })
        if (page == null) {
            SettingsGroup {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(health.text, color = if (health.ok) p.ink else p.warn, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    if (prefs.lastBackupAt != 0L) {
                        val v = if (prefs.lastVerifiedAt != 0L) " Last test: ${dateFmt.format(Date(prefs.lastVerifiedAt))}." else " It has not been test-restored."
                        Text("Saved ${dateFmt.format(Date(prefs.lastBackupAt))} to ${prefs.lastBackupWhere}.$v", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        if (busy) Text("Working… this takes a few seconds.", color = p.ink, modifier = Modifier.padding(20.dp))
        message?.let { Text(it, color = p.ink, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) }

        if (page == null) {
            Spacer(Modifier.height(8.dp))
            SettingsGroup {
                BackupPage.entries.forEachIndexed { i, pg -> SettingsRow(pg.title, { page = pg }, pg.blurb, pg.icon, pg.hue, divider = i > 0) }
            }
        }

        if (page == BackupPage.SAVE) {
        Text(
            "A backup is one file, locked with a separate backup password. Only you can open it, even if the place that holds it is hacked. " +
                "Backups only happen when you tap here.",
            color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        HubRow("Save to a file", "Pick a folder, an SD card or any app that stores files") { if (!busy) start(Kind.BACKUP, Where.FILE) }
        HubRow("Save to Google Drive", if (drive.isConfigured) "Hidden app folder in your Drive; only this app can see it" else "Not in this build (needs a Google client id)") { if (!busy) start(Kind.BACKUP, Where.DRIVE) }
        HubRow("Save to WebDAV", "Nextcloud, ownCloud or any WebDAV server") { if (!busy) start(Kind.BACKUP, Where.DAV) }
        }

        if (page == BackupPage.RESTORE) {
        Text("Adds notes that are missing and updates older ones. It never deletes anything.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        HubRow("Restore from a file", "Choose a Stashio backup file") { if (!busy) start(Kind.RESTORE, Where.FILE) }
        HubRow("Restore from Google Drive", "Fetches the backup from your Drive app folder") { if (!busy) start(Kind.RESTORE, Where.DRIVE) }
        HubRow("Restore from WebDAV", "Fetches the backup stored on your server") { if (!busy) start(Kind.RESTORE, Where.DAV) }
        }

        if (page == BackupPage.TEST) {
        Text("Opens the whole file with your password and throws the result away, to prove it works before you need it.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        HubRow("Test a file", "Checks the password and every byte") { if (!busy) start(Kind.VERIFY, Where.FILE) }
        HubRow("Test the Google Drive copy", "Same check on the copy in Drive") { if (!busy) start(Kind.VERIFY, Where.DRIVE) }
        HubRow("Test the WebDAV copy", "Same check on the server's copy") { if (!busy) start(Kind.VERIFY, Where.DAV) }
        }

        if (page == BackupPage.IMPORT) {
        Text("Bring notes in from Google Keep (the .zip from Google Takeout, or its .json files) or from plain .txt and .md files. Nothing is deleted or changed in the source.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        HubRow("Choose files", "Keep export, text or Markdown files") { if (!busy) importFiles.launch(arrayOf("*/*")) }
        }

        if (page == BackupPage.TOOLS) {
        HubRow("Sign out of Google", "Forgets the Google sign-in kept in this vault") { drive.signOut(); message = "Signed out of Google." }
        HubRow("WebDAV settings", "Address, user name and password of your server") { davDialog = true }
        HubRow("Print a recovery sheet", "How to get your notes back, to keep on paper") { printRecoverySheet(context) }
        }
    }

    if (askPassword) {
        PasswordDialog(
            creating = op?.kind == Kind.BACKUP,
            onDone = { pw -> askPassword = false; run(pw) },
            onDismiss = { askPassword = false; op = null },
        )
    }
    if (davDialog) {
        DavDialog(
            initial = run { val k = dataKey(); try { prefs.webDav(k) } finally { k.wipe() } },
            onSave = { cfg ->
                val k = dataKey()
                try { prefs.saveWebDav(cfg, k) } finally { k.wipe() }
                davDialog = false
                if (op != null) askPassword = true
            },
            onRemove = { prefs.clearWebDav(); davDialog = false; op = null },
            onDismiss = { davDialog = false; op = null },
        )
    }
}

@Composable
private fun PasswordDialog(creating: Boolean, onDone: (CharArray) -> Unit, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (creating) "Backup password" else "Backup password") },
        text = {
            Column {
                Text(
                    if (creating) "Choose a password for this backup. It is separate from your master password. If you lose it, the backup cannot be opened by anyone, including us. Write it down."
                    else "Type the password this backup was made with.",
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                OutlinedTextField(pw, { pw = it; problem = null }, label = { Text("Backup password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                if (creating) {
                    OutlinedTextField(again, { again = it; problem = null }, label = { Text("Repeat it") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.padding(top = 8.dp))
                    StrengthMeter(pw, Modifier.padding(top = 8.dp))
                }
                problem?.let { Text(it, color = LocalPalette.current.warn, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = pw.toCharArray()
                if (creating) {
                    val issue = PasswordRules.check(a, again.toCharArray())
                    if (issue != null) { problem = issue.message; return@TextButton }
                } else if (a.isEmpty()) { problem = "Type the password."; return@TextButton }
                onDone(a)
            }) { Text(if (creating) "Back up" else "Continue") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DavDialog(initial: WebDavConfig?, onSave: (WebDavConfig) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf(initial?.url ?: "") }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var pass by remember { mutableStateOf(initial?.password ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WebDAV server") },
        text = {
            Column {
                Text("Folder address, for example https://cloud.example.com/remote.php/dav/files/you/Backups. Only the encrypted backup file is sent. The password is kept inside your vault.", modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(url, { url = it }, label = { Text("Folder address (https://…)") }, singleLine = true)
                OutlinedTextField(user, { user = it }, label = { Text("User name") }, singleLine = true, modifier = Modifier.padding(top = 8.dp))
                OutlinedTextField(pass, { pass = it }, label = { Text("Password or app password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = url.trim().startsWith("https://"), onClick = { onSave(WebDavConfig(url.trim(), user.trim(), pass)) }) { Text("Save") }
        },
        dismissButton = {
            Column {
                if (initial != null) TextButton(onClick = onRemove) { Text("Forget this server") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** A page to print and keep with the backup password written on it by hand. No secret is ever put on it. */
private fun printRecoverySheet(context: Context) {
    val html = """
        <html><body style="font-family:sans-serif;margin:32px;line-height:1.5">
        <h1>Stashio recovery sheet</h1>
        <p>Keep this paper somewhere safe, away from the phone. It holds nothing secret until you write on it.</p>
        <h2>My backup password</h2>
        <p>Write it here by hand:</p>
        <p style="border-bottom:1px solid #000;height:40px"></p>
        <p>This is the password you typed when you made the backup. It is not your master password. Without it nobody can open the backup, including the makers of Stashio.</p>
        <h2>Where my backups are</h2>
        <p style="border-bottom:1px solid #000;height:32px"></p>
        <p style="border-bottom:1px solid #000;height:32px"></p>
        <h2>How to get my notes back</h2>
        <ol>
        <li>Install Stashio on the new phone (free, open source) and create a new vault.</li>
        <li>Open Settings, then Backup, then Restore, and choose where the backup is.</li>
        <li>Type the backup password from this sheet.</li>
        </ol>
        <h2>If Stashio is gone</h2>
        <p>The backup is a standard format: header "STBK", then AES-256-GCM chunks keyed by Argon2id of your password. The format is published in the Stashio source code (crypto/BackupCrypto.kt, GPL-3.0), so anyone can write a tool to open it.</p>
        </body></html>
    """.trimIndent()
    val web = android.webkit.WebView(context)
    web.settings.javaScriptEnabled = false
    web.webViewClient = object : android.webkit.WebViewClient() {
        override fun onPageFinished(view: android.webkit.WebView, url: String?) {
            val pm = context.getSystemService(Context.PRINT_SERVICE) as android.print.PrintManager
            pm.print("Stashio recovery sheet", view.createPrintDocumentAdapter("Stashio recovery sheet"), android.print.PrintAttributes.Builder().build())
        }
    }
    web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}
