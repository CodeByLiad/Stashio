// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aevonex.stashio.lock.AutoLock
import com.aevonex.stashio.lock.AutoLockOption
import com.aevonex.stashio.lock.SessionState
import com.aevonex.stashio.lock.VaultSession
import com.aevonex.stashio.ui.home.HomePreviewScreen
import com.aevonex.stashio.ui.lock.SetupScreen
import com.aevonex.stashio.ui.lock.UnlockScreen
import com.aevonex.stashio.ui.settings.AppearanceScreen
import com.aevonex.stashio.ui.settings.SecurityScreen
import com.aevonex.stashio.ui.settings.SettingsHub
import com.aevonex.stashio.ui.theme.AppearanceStore
import com.aevonex.stashio.ui.theme.StashioTheme

private enum class Route { HOME, SETTINGS, APPEARANCE, SECURITY }

class MainActivity : ComponentActivity() {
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
                route = if (route == Route.APPEARANCE || route == Route.SECURITY) Route.SETTINGS else Route.HOME
            }
            StashioTheme(appearance) {
                when (state) {
                    SessionState.NeedsSetup -> SetupScreen(session)
                    SessionState.Locked -> UnlockScreen(session)
                    is SessionState.Unlocked -> when (route) {
                        Route.HOME -> HomePreviewScreen(onOpenSettings = { route = Route.SETTINGS })
                        Route.SETTINGS -> SettingsHub({ route = Route.APPEARANCE }, { route = Route.SECURITY }, { route = Route.HOME })
                        Route.APPEARANCE -> AppearanceScreen(appearance, onChange = { store.update(it) }, onBack = { route = Route.SETTINGS })
                        Route.SECURITY -> SecurityScreen(session.settings, onLockNow = { session.lock() }, onBack = { route = Route.SETTINGS })
                    }
                }
            }
        }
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
