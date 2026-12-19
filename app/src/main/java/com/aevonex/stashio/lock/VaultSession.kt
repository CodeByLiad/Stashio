// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

import android.content.Context
import com.aevonex.stashio.crypto.Argon2Calibrator
import com.aevonex.stashio.crypto.WrongPasswordException
import com.aevonex.stashio.crypto.wipe
import com.aevonex.stashio.data.UnlockedVault
import com.aevonex.stashio.data.VaultStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Counters in plain preferences. They are not secret: see the limit stated in [LockPolicy]. */
class PrefsLockStore(context: Context) : LockStore {
    private val prefs = context.applicationContext.getSharedPreferences("lock", Context.MODE_PRIVATE)
    override var failures: Int
        get() = prefs.getInt("failures", 0)
        set(v) = prefs.edit().putInt("failures", v).apply()
    override var lockedUntil: Long
        get() = prefs.getLong("lockedUntil", 0L)
        set(v) = prefs.edit().putLong("lockedUntil", v).apply()
    override var wipeAfter: Int
        get() = prefs.getInt("wipeAfter", 0)
        set(v) = prefs.edit().putInt("wipeAfter", v).apply()
    override var autoLock: AutoLockOption
        get() = AutoLockOption.decode(prefs.getString("autoLock", null))
        set(v) = prefs.edit().putString("autoLock", v.name).apply()
}

sealed interface SessionState {
    data object NeedsSetup : SessionState
    data object Locked : SessionState
    class Unlocked(val vault: UnlockedVault) : SessionState
}

sealed interface UnlockResult {
    data object Success : UnlockResult
    /** [waitMillis] before the next try; [triesBeforeWipe] is set only when wipe is on and getting close. */
    data class Wrong(val waitMillis: Long, val triesBeforeWipe: Int?) : UnlockResult
    data class Waiting(val millis: Long) : UnlockResult
    data object Wiped : UnlockResult
    data object Failed : UnlockResult
}

/**
 * The one place that knows whether the vault is open. Created once per process; if Android kills the process
 * the vault is simply locked on the next start, because the data key only ever lived in memory.
 */
class VaultSession private constructor(context: Context) {
    private val storage = VaultStorage(context)
    val settings: LockStore = PrefsLockStore(context)
    private val tracker = AttemptTracker(settings)
    private val gate = Mutex() // one guess at a time, so parallel taps cannot dodge the counters

    private val _state = MutableStateFlow<SessionState>(if (storage.exists()) SessionState.Locked else SessionState.NeedsSetup)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    fun remainingMillis(): Long = tracker.remainingMillis()

    /** Makes the vault. Takes about a second: it measures this phone to pick the Argon2 cost first. */
    suspend fun create(password: CharArray): Boolean = gate.withLock {
        try {
            val vault = withContext(Dispatchers.Default) {
                storage.create(password, Argon2Calibrator.forUnlock())
            }
            tracker.reset()
            _state.value = SessionState.Unlocked(vault)
            true
        } catch (_: Exception) {
            false
        } finally {
            password.wipe()
        }
    }

    suspend fun unlock(password: CharArray): UnlockResult = gate.withLock {
        try {
            val left = tracker.remainingMillis()
            if (left > 0) return@withLock UnlockResult.Waiting(left)
            try {
                val vault = withContext(Dispatchers.Default) { storage.unlock(password) }
                tracker.recordSuccess()
                _state.value = SessionState.Unlocked(vault)
                UnlockResult.Success
            } catch (_: WrongPasswordException) {
                when (val r = tracker.recordFailure()) {
                    FailureResult.Wipe -> {
                        eraseEverything()
                        UnlockResult.Wiped
                    }
                    is FailureResult.Wait -> UnlockResult.Wrong(r.millis, triesBeforeWipe())
                }
            }
        } catch (_: Exception) {
            UnlockResult.Failed
        } finally {
            password.wipe()
        }
    }

    private fun triesBeforeWipe(): Int? {
        val n = settings.wipeAfter
        if (n <= 0) return null
        val left = n - tracker.failures
        return if (left in 1..3) left else null
    }

    fun lock() {
        val s = _state.value
        if (s is SessionState.Unlocked) {
            _state.value = SessionState.Locked
            s.vault.close()
        }
    }

    private fun eraseEverything() {
        (_state.value as? SessionState.Unlocked)?.vault?.close()
        storage.deleteEverything()
        tracker.reset()
        _state.value = SessionState.NeedsSetup
    }

    companion object {
        @Volatile private var instance: VaultSession? = null
        fun get(context: Context): VaultSession =
            instance ?: synchronized(this) { instance ?: VaultSession(context.applicationContext).also { instance = it } }
    }
}
