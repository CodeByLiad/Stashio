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
import com.aevonex.stashio.ui.home.ArchiveScreen
import com.aevonex.stashio.ui.home.HomeScreen
import com.aevonex.stashio.ui.home.collectSafely
import com.aevonex.stashio.ui.home.TrashScreen
import com.aevonex.stashio.ui.lock.SetupScreen
import com.aevonex.stashio.ui.lock.biometricSupport
import com.aevonex.stashio.ui.lock.showBiometricPrompt
import com.aevonex.stashio.ui.lock.UnlockScreen
import com.aevonex.stashio.ui.settings.AppearanceScreen
import com.aevonex.stashio.ui.settings.SecurityExtras
import com.aevonex.stashio.ui.settings.SecurityScreen
import com.aevonex.stashio.ui.settings.SettingsHub
import com.aevonex.stashio.ui.theme.AppearanceStore
import com.aevonex.stashio.ui.theme.StashioTheme
import kotlinx.coroutines.launch

private enum class Route { HOME, SETTINGS, APPEARANCE, SECURITY, BACKUP, PRIVACY, ABOUT, ARCHIVE, TRASH }

class MainActivity : FragmentActivity() {
    private lateinit var session: VaultSession

    /** When the app left the screen, on a clock that keeps counting while the phone sleeps and cannot be set back. */
    private var leftAt: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Block screenshots and the recent-apps preview for the whole app from the first frame.
        // Debug builds skip it so developers can take screenshots; every release build has it.
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        session = VaultSession.get(this)
        val store = AppearanceStore(this)
        setContent {
            val appearance by store.state.collectAsStateWithLifecycle()
            val state by session.state.collectAsStateWithLifecycle()
            var route by rememberSaveable { mutableStateOf(Route.HOME) }
            // Whatever the user was doing, a lock always lands on the lock screen and the next unlock on Home.
            LaunchedEffect(state is SessionState.Unlocked) { if (state !is SessionState.Unlocked) route = Route.HOME }
            BackHandler(enabled = route != Route.HOME && state is SessionState.Unlocked) {
                route = if (route == Route.SETTINGS) Route.HOME else Route.SETTINGS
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
                      // Tell the owner once if the phone looks rooted.
                      var rootNote by remember(repo) { mutableStateOf(!session.inDecoy && com.aevonex.stashio.lock.RootCheck.looksRooted() && !com.aevonex.stashio.lock.AppPrefs(this@MainActivity).rootWarned) }
                      if (rootNote) androidx.compose.material3.AlertDialog(
                          onDismissRequest = { },
                          title = { androidx.compose.material3.Text("This phone looks rooted") },
                          text = { androidx.compose.material3.Text("Apps with root access can read what Stashio shows while it is unlocked. Your notes stay encrypted on disk, but do not rely on Stashio on a phone you do not control.") },
                          confirmButton = { androidx.compose.material3.TextButton(onClick = { com.aevonex.stashio.lock.AppPrefs(this@MainActivity).rootWarned = true; rootNote = false }) { androidx.compose.material3.Text("I understand") } },
                      )
                      when (route) {
                        Route.HOME -> HomeScreen(repo, registerFlush = { session.flushDraft = it }, onOpenSettings = { route = Route.SETTINGS })
                        Route.SETTINGS -> SettingsHub({ route = Route.APPEARANCE }, { route = Route.SECURITY }, if (session.inDecoy) null else ({ route = Route.BACKUP }), { route = Route.PRIVACY }, { route = Route.ABOUT }, { route = Route.ARCHIVE }, { route = Route.TRASH }, { route = Route.HOME })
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
                        Route.BACKUP -> com.aevonex.stashio.ui.settings.BackupScreen(repo, { (state as SessionState.Unlocked).vault.copyDataKey() }, { route = Route.SETTINGS })
                        Route.PRIVACY -> com.aevonex.stashio.ui.settings.PrivacyScreen { route = Route.SETTINGS }
                        Route.ABOUT -> com.aevonex.stashio.ui.settings.AboutScreen { route = Route.SETTINGS }
                        Route.APPEARANCE -> AppearanceScreen(appearance, onChange = { store.update(it) }, onBack = { route = Route.SETTINGS })
                        Route.SECURITY -> {
                            var bioOn by remember { mutableStateOf(session.biometricsEnabled()) }
                            var bioMsg by remember { mutableStateOf<String?>(null) }
                            val support = remember { biometricSupport(this@MainActivity) }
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
        if (session.settings.autoLock == AutoLockOption.IMMEDIATELY) session.lock()
    }

    override fun onStart() {
        super.onStart()
        if (AutoLock.mustLock(session.settings.autoLock, leftAt, SystemClock.elapsedRealtime())) session.lock()
        leftAt = null
    }
}
