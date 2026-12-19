// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aevonex.stashio.ui.home.HomePreviewScreen
import com.aevonex.stashio.ui.settings.AppearanceScreen
import com.aevonex.stashio.ui.theme.AppearanceStore
import com.aevonex.stashio.ui.theme.StashioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Block screenshots and the recent-apps preview for the whole app from the first frame.
        // Debug builds skip it so developers can take screenshots; every release build has it.
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val store = AppearanceStore(this)
        setContent {
            val appearance by store.state.collectAsStateWithLifecycle()
            var inSettings by rememberSaveable { mutableStateOf(false) }
            BackHandler(enabled = inSettings) { inSettings = false }
            StashioTheme(appearance) {
                if (inSettings) AppearanceScreen(appearance, onChange = { store.update(it) }, onBack = { inSettings = false })
                else HomePreviewScreen(onOpenSettings = { inSettings = true })
            }
        }
    }
}
