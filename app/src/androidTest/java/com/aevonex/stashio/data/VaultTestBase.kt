// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.aevonex.stashio.crypto.Argon2Params
import org.junit.After
import org.junit.Before
import java.util.UUID

class FakeClock(var now: Long = 1_700_000_000_000L) : () -> Long {
    override fun invoke(): Long = now
}

/** Each test gets its own uniquely named vault, removed afterwards, so tests never see each other's data. */
abstract class VaultTestBase {
    protected val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    protected val fast = Argon2Params(memoryKiB = 64, iterations = 1, parallelism = 1)
    protected val password = "correct horse battery staple".toCharArray()
    protected val clock = FakeClock()
    protected lateinit var storage: VaultStorage
    private val opened = mutableListOf<UnlockedVault>()

    @Before
    fun createStorage() {
        storage = VaultStorage(context, "t" + UUID.randomUUID().toString().replace("-", ""), clock)
    }

    @After
    fun cleanUp() {
        opened.forEach { it.close() }
        storage.deleteEverything()
    }

    protected fun newVault(): UnlockedVault = storage.create(password, fast).also { opened += it }

    protected fun unlock(pw: CharArray = password): UnlockedVault = storage.unlock(pw).also { opened += it }
}
