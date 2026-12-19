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
import javax.crypto.Cipher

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
    override var lastPasswordAt: Long
        get() = prefs.getLong("lastPasswordAt", 0L)
        set(v) = prefs.edit().putLong("lastPasswordAt", v).apply()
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
    private val wrap = KeystoreKeyWrap("stashio.vault.biometric")
    private val bioFile = java.io.File(context.noBackupFilesDir, "vault.bio")
    private val clock: () -> Long = System::currentTimeMillis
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
            settings.lastPasswordAt = clock()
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
                settings.lastPasswordAt = clock()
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



    // ---- biometric unlock -------------------------------------------------------------------------------

    /** A fingerprint or face is set up for this vault and the Keystore key for it still exists. */
    fun biometricsEnabled(): Boolean = bioFile.isFile && runCatching { wrap.hasKey() }.getOrDefault(false)

    /** Enabled, and the password was typed recently enough that a fingerprint may stand in for it. */
    fun biometricsUsable(): Boolean = biometricsEnabled() && BiometricPolicy.allowed(settings.lastPasswordAt, clock())

    /**
     * Step 1 of turning biometrics on (vault must be open): makes a new Keystore key and returns the cipher that
     * the biometric prompt must authorise. Null if the vault is not open or the phone refused the key.
     */
    fun beginEnableBiometrics(): Cipher? {
        if (_state.value !is SessionState.Unlocked) return null
        return try {
            wrap.createKey()
            wrap.encryptCipher()
        } catch (_: Exception) {
            disableBiometrics()
            null
        }
    }

    /** Step 2: [cipher] has been authorised by the prompt. Wraps the data key and stores it. */
    fun finishEnableBiometrics(cipher: Cipher): Boolean {
        val vault = (_state.value as? SessionState.Unlocked)?.vault ?: return false
        val key = vault.copyDataKey()
        return try {
            val blob = KeystoreKeyWrap.seal(cipher, key)
            val tmp = java.io.File(bioFile.parentFile, "vault.bio.tmp")
            tmp.writeBytes(blob)
            java.nio.file.Files.move(tmp.toPath(), bioFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (_: Exception) {
            disableBiometrics()
            false
        } finally {
            key.wipe()
        }
    }

    /** Step 1 of unlocking: the cipher the prompt must authorise, or null (with [biometricsEnabled] now false if the key was invalidated). */
    fun beginBiometricUnlock(): Cipher? {
        if (!biometricsUsable()) return null
        return try {
            wrap.decryptCipher(bioFile.readBytes())
        } catch (_: Exception) {
            // Fingerprints were added or removed, so Android destroyed the key: the password is the only way in.
            disableBiometrics()
            null
        }
    }

    /** Step 2: [cipher] has been authorised. Opens the vault with the released data key. */
    suspend fun finishBiometricUnlock(cipher: Cipher): Boolean = gate.withLock {
        var key: ByteArray? = null
        try {
            key = KeystoreKeyWrap.open(cipher, bioFile.readBytes())
            val vault = withContext(Dispatchers.Default) { storage.unlockWithDataKey(key) }
            key = null // the vault owns it now
            tracker.recordSuccess()
            _state.value = SessionState.Unlocked(vault)
            true
        } catch (_: Exception) {
            false
        } finally {
            key?.wipe()
        }
    }

    fun disableBiometrics() {
        runCatching { wrap.delete() }
        bioFile.delete()
    }

    /**
     * Set by an open editor so that locking never throws away what is being typed: [lock] runs it first, while the
     * database is still open. It must be quick; it is given a few seconds at most.
     */
    @Volatile var flushDraft: (suspend () -> Unit)? = null

    fun lock() {
        val s = _state.value
        if (s is SessionState.Unlocked) {
            flushDraft?.let { flush -> runCatching { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(3_000) { flush() } } } }
            _state.value = SessionState.Locked
            s.vault.close()
        }
    }

    private fun eraseEverything() {
        (_state.value as? SessionState.Unlocked)?.vault?.close()
        storage.deleteEverything()
        disableBiometrics()
        tracker.reset()
        _state.value = SessionState.NeedsSetup
    }

    companion object {
        @Volatile private var instance: VaultSession? = null
        fun get(context: Context): VaultSession =
            instance ?: synchronized(this) { instance ?: VaultSession(context.applicationContext).also { instance = it } }
    }
}
