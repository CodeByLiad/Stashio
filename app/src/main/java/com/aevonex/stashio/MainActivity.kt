// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aevonex.stashio.lock.AutoLock
import com.aevonex.stashio.lock.AutoLockOption
import com.aevonex.stashio.lock.SessionState
import com.aevonex.stashio.lock.VaultSession
import com.aevonex.stashio.ui.components.Tab
import com.aevonex.stashio.ui.home.ArchiveScreen
import com.aevonex.stashio.ui.home.HomeScreen
import com.aevonex.stashio.ui.home.collectSafely
import com.aevonex.stashio.ui.home.TrashScreen
import com.aevonex.stashio.ui.lock.SetupScreen
import com.aevonex.stashio.ui.lock.biometricSupport
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.aevonex.stashio.ui.lock.showBiometricPrompt
import com.aevonex.stashio.ui.lock.UnlockScreen
import com.aevonex.stashio.ui.settings.AppearanceScreen
import com.aevonex.stashio.ui.settings.SecurityExtras
import com.aevonex.stashio.ui.settings.SecurityScreen
import com.aevonex.stashio.ui.settings.SettingsHub
import com.aevonex.stashio.ui.theme.AppearanceStore
import com.aevonex.stashio.ui.theme.StashioTheme
import kotlinx.coroutines.launch

private enum class Route { HOME, SECRETS, SETTINGS, APPEARANCE, SECURITY, BACKUP, PRIVACY, ABOUT, ARCHIVE, TRASH, CATEGORIES }

private fun routeFor(tab: Tab) = when (tab) { Tab.NOTES -> Route.HOME; Tab.SECRETS -> Route.SECRETS; Tab.MORE -> Route.SETTINGS }

class MainActivity : FragmentActivity() {
    private lateinit var session: VaultSession

    /** When the app left the screen, on a clock that keeps counting while the phone sleeps and cannot be set back. */
    private var leftAt: Long? = null

    /** Something another app shared to Stashio. Kept only in memory and saved once the vault is open. */
    private class SharedContent(val subject: String, val text: String, val uris: List<android.net.Uri>)

    private var pendingShare by mutableStateOf<SharedContent?>(null)

    private fun captureShare(i: android.content.Intent?) {
        i ?: return
        val uris: List<android.net.Uri> = when (i.action) {
            android.content.Intent.ACTION_SEND -> listOfNotNull(
                if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM),
            )
            android.content.Intent.ACTION_SEND_MULTIPLE -> (
                if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
                else @Suppress("DEPRECATION") i.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)
                ).orEmpty()
            else -> return
        }
        val text = i.getStringExtra(android.content.Intent.EXTRA_TEXT).orEmpty()
        val subject = i.getStringExtra(android.content.Intent.EXTRA_SUBJECT) ?: i.getStringExtra(android.content.Intent.EXTRA_TITLE).orEmpty()
        if (text.isNotEmpty() || uris.isNotEmpty()) pendingShare = SharedContent(subject, text, uris)
        // The intent is consumed; rotating or returning to the app must not save it twice.
        i.action = null
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShare(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Block screenshots and the recent-apps preview for the whole app from the first frame.
        // Debug builds skip it so developers can take screenshots; every release build has it.
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        session = VaultSession.get(this)
        runCatching { com.aevonex.stashio.reminders.Reminders(this).rescheduleAll() }
        if (savedInstanceState == null) captureShare(intent)
        val store = AppearanceStore(this)
        setContent {
            val appearance by store.state.collectAsStateWithLifecycle()
            val state by session.state.collectAsStateWithLifecycle()
            var route by rememberSaveable { mutableStateOf(Route.HOME) }
            // Whatever the user was doing, a lock always lands on the lock screen and the next unlock on Home.
            LaunchedEffect(state is SessionState.Unlocked) { if (state !is SessionState.Unlocked) route = Route.HOME }
            BackHandler(enabled = route != Route.HOME && state is SessionState.Unlocked) {
                route = if (route == Route.SETTINGS || route == Route.SECRETS) Route.HOME else Route.SETTINGS
            }
            StashioTheme(appearance) {
                when (state) {
                    SessionState.NeedsSetup -> SetupScreen(session)
                    SessionState.Locked -> UnlockScreen(session)
                    is SessionState.Unlocked -> {
                      val repo = (state as SessionState.Unlocked).vault.notes
                      // Once per unlock: delete notes that sat in the trash for 30 days and files nothing refers to.
                      LaunchedEffect(repo) { runCatching { repo.purgeExpiredTrash(); repo.sweepOrphanFiles() } }
                      // Tell the owner once if someone typed a wrong password while they were away.
                      var missed by remember(repo) { mutableStateOf(if (session.inDecoy) emptyList() else session.intruders.unseen()) }
                      if (missed.isNotEmpty()) androidx.compose.material3.AlertDialog(
                          onDismissRequest = { session.intruders.markSeen(System.currentTimeMillis()); missed = emptyList() },
                          title = { androidx.compose.material3.Text("Wrong passwords") },
                          text = { androidx.compose.material3.Text("${missed.size} wrong password${if (missed.size == 1) " was" else "s were"} typed since you last opened Stashio. The most recent was at ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(missed.last()))}. See all of them under Settings, Security.") },
                          confirmButton = { androidx.compose.material3.TextButton(onClick = { session.intruders.markSeen(System.currentTimeMillis()); missed = emptyList() }) { androidx.compose.material3.Text("OK") } },
                      )
                      // Forget reminders for notes that no longer exist.
                      LaunchedEffect(repo) { if (!session.inDecoy) runCatching { com.aevonex.stashio.reminders.Reminders(this@MainActivity).prune(repo.allIds()) } }
                      // Save what another app shared, now that the vault is open.
                      LaunchedEffect(pendingShare, repo) {
                          val share = pendingShare ?: return@LaunchedEffect
                          pendingShare = null
                          runCatching {
                              val imp = com.aevonex.stashio.importing.Importers(repo)
                              val title = share.subject.ifBlank { share.text.lineSequence().firstOrNull().orEmpty().take(60) }
                              val id = imp.createShared(title, share.text)
                              for (u in share.uris) {
                                  val name = contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "shared file"
                                  contentResolver.openInputStream(u)?.use { repo.addAttachment(id, name, contentResolver.getType(u) ?: "application/octet-stream", it) }
                              }
                          }.onSuccess { android.widget.Toast.makeText(this@MainActivity, "Saved to Stashio", android.widget.Toast.LENGTH_SHORT).show() }
                           .onFailure { android.widget.Toast.makeText(this@MainActivity, "Could not save what was shared", android.widget.Toast.LENGTH_LONG).show() }
                      }
                      // Tell the owner once if the phone looks rooted.
                      var rootNote by remember(repo) { mutableStateOf(!session.inDecoy && com.aevonex.stashio.lock.RootCheck.looksRooted() && !com.aevonex.stashio.lock.AppPrefs(this@MainActivity).rootWarned) }
                      if (rootNote) androidx.compose.material3.AlertDialog(
                          onDismissRequest = { },
                          title = { androidx.compose.material3.Text("This phone looks rooted") },
                          text = { androidx.compose.material3.Text("Apps with root access can read what Stashio shows while it is unlocked. Your notes stay encrypted on disk, but do not rely on Stashio on a phone you do not control.") },
                          confirmButton = { androidx.compose.material3.TextButton(onClick = { com.aevonex.stashio.lock.AppPrefs(this@MainActivity).rootWarned = true; rootNote = false }) { androidx.compose.material3.Text("I understand") } },
                      )
                      when (route) {
                        Route.HOME, Route.SECRETS -> {
                          val lastBackup = remember(route) { com.aevonex.stashio.backup.BackupPrefs(this@MainActivity).lastBackupAt }
                          HomeScreen(
                              repo, registerFlush = { session.flushDraft = it },
                              tab = if (route == Route.SECRETS) Tab.SECRETS else Tab.NOTES,
                              onTab = { route = routeFor(it) }, onLock = { session.lock() },
                              lastBackupAt = lastBackup, onBackup = if (session.inDecoy) null else ({ route = Route.BACKUP }),
                          )
                        }
                        Route.SETTINGS -> {
                          val archivedNow by repo.archived.collectSafely(repo, emptyList())
                          val trashedNow by repo.trash.collectSafely(repo, emptyList())
                          val lastBackup = remember { com.aevonex.stashio.backup.BackupPrefs(this@MainActivity).lastBackupAt }
                          val days = ((System.currentTimeMillis() - lastBackup) / 86_400_000L).coerceAtLeast(0)
                          val categoriesNow by repo.labels.collectSafely(repo, emptyList())
                          val summary = com.aevonex.stashio.ui.settings.HubSummary(
                              appearance = "${appearance.style.label}, ${appearance.accent.label}",
                              security = session.settings.autoLock.label,
                              backup = if (lastBackup == 0L) "Never" else if (days == 0L) "Today" else if (days == 1L) "Yesterday" else "$days days ago",
                              archive = archivedNow.size.toString(), trash = trashedNow.size.toString(),
                              version = com.aevonex.stashio.BuildConfig.VERSION_NAME,
                              categories = categoriesNow.size.toString(),
                          )
                          SettingsHub(summary, { route = Route.APPEARANCE },{ route = Route.SECURITY }, if (session.inDecoy) null else ({ route = Route.BACKUP }), { route = Route.PRIVACY }, { route = Route.ABOUT }, { route = Route.ARCHIVE }, { route = Route.TRASH }, onCategories = { route = Route.CATEGORIES }, onTab = { route = routeFor(it) }, onLock = { session.lock() })
                        }
                        Route.ARCHIVE -> {
                            val scope = rememberCoroutineScope()
                            val list by repo.archived.collectSafely(repo, emptyList())
                            ArchiveScreen(list, { id -> scope.launch { repo.setArchived(id, false) } }, { id -> scope.launch { repo.moveToTrash(id) } }, { route = Route.SETTINGS })
                        }
                        Route.TRASH -> {
                            val scope = rememberCoroutineScope()
                            val list by repo.trash.collectSafely(repo, emptyList())
                            TrashScreen(
                                list, System.currentTimeMillis(),
                                { id -> scope.launch { repo.restore(id) } }, { id -> scope.launch { repo.deleteForever(id) } },
                                { scope.launch { repo.emptyTrash() } }, { route = Route.SETTINGS },
                            )
                        }
                        Route.CATEGORIES -> {
                            val list by repo.labels.collectSafely(repo, emptyList())
                            com.aevonex.stashio.ui.settings.CategoriesScreen(repo, list) { route = Route.SETTINGS }
                        }
                        Route.BACKUP -> com.aevonex.stashio.ui.settings.BackupScreen(repo, { (state as SessionState.Unlocked).vault.copyDataKey() }, { route = Route.SETTINGS })
                        Route.PRIVACY -> com.aevonex.stashio.ui.settings.PrivacyScreen { route = Route.SETTINGS }
                        Route.ABOUT -> com.aevonex.stashio.ui.settings.AboutScreen { route = Route.SETTINGS }
                        Route.APPEARANCE -> AppearanceScreen(appearance, onChange = { store.update(it) }, onBack = { route = Route.SETTINGS })
                        Route.SECURITY -> {
                            var bioOn by remember { mutableStateOf(session.biometricsEnabled()) }
                            var bioMsg by remember { mutableStateOf<String?>(null) }
                            var support by remember { mutableStateOf(biometricSupport(this@MainActivity)) }
                            // The person may leave to add a fingerprint and come back: look again.
                            LifecycleResumeEffect(Unit) { support = biometricSupport(this@MainActivity); onPauseOrDispose {} }
                            SecurityScreen(
                                session.settings, support.reason, bioOn, bioMsg,
                                onBioChange = { want -> if (want) enableBiometrics({ bioOn = it }, { bioMsg = it }) else { session.disableBiometrics(); bioOn = false; bioMsg = null } },
                                onLockNow = { session.lock() }, onBack = { route = Route.SETTINGS },
                                extras = SecurityExtras(
                                    inDecoy = session.inDecoy, hasDecoy = { session.hasDecoy() },
                                    setDecoy = { session.setDecoy(it) }, removeDecoy = { session.removeDecoy() },
                                    attempts = { session.intruders.list() },
                                    clearAttempts = { session.intruders.clear() },
                                ),
                            )
                        }
                      }
                    }
                }
            }
        }
    }

    /** Turning biometrics on needs one real fingerprint check, which also proves a sensor is enrolled. */
    private fun enableBiometrics(setOn: (Boolean) -> Unit, setMessage: (String?) -> Unit) {
        setMessage(null)
        val cipher = session.beginEnableBiometrics()
        if (cipher == null) { setMessage("Could not set up biometrics on this phone."); return }
        showBiometricPrompt(
            this, "Turn on biometric unlock", "Confirm with your fingerprint or face", cipher,
            onSuccess = { c ->
                if (session.finishEnableBiometrics(c)) setOn(true) else setMessage("Could not save biometric unlock. Try again.")
            },
            onFail = { err -> session.disableBiometrics(); if (err != null) setMessage(err) },
        )
    }

    override fun onStop() {
        super.onStop()
        // Rotation also stops the activity; that is not leaving the app.
        if (isChangingConfigurations) return
        leftAt = SystemClock.elapsedRealtime()
        if (session.settings.autoLock == AutoLockOption.IMMEDIATELY && !openedExternalScreen) session.lock()
    }

    override fun onStart() {
        super.onStart()
        if (AutoLock.mustLock(session.settings.autoLock, leftAt, SystemClock.elapsedRealtime(), openedExternalScreen)) session.lock()
        leftAt = null
        openedExternalScreen = false
    }

    /** True while a system screen that this app started (file picker, sign-in page) is in front. See [AutoLock]. */
    private var openedExternalScreen = false

    @Deprecated("Marks the trip as the app's own so auto-lock gives it a grace period")
    override fun startActivityForResult(intent: android.content.Intent, requestCode: Int) {
        openedExternalScreen = true
        @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode)
    }

    @Deprecated("Marks the trip as the app's own so auto-lock gives it a grace period")
    override fun startActivityForResult(intent: android.content.Intent, requestCode: Int, options: android.os.Bundle?) {
        openedExternalScreen = true
        @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode, options)
    }
}
