// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.backup

import com.aevonex.stashio.crypto.BackupCrypto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream

/**
 * Turns the vault into an encrypted backup stream and back. The zip is produced and consumed through an
 * in-memory pipe, so the unencrypted archive never touches the disk. The backup password is a separate one,
 * asked for every time and never stored.
 */
class BackupService(
    private val archive: VaultArchive,
    private val clock: () -> Long = System::currentTimeMillis,
    private val params: com.aevonex.stashio.crypto.Argon2Params = com.aevonex.stashio.crypto.Argon2Params.BACKUP,
) {

    /** Writes the encrypted backup to [out] and returns how many notes it holds. */
    suspend fun create(out: OutputStream, password: CharArray): Int = coroutineScope {
        val pin = PipedInputStream(PIPE)
        val pout = PipedOutputStream(pin)
        val count = CompletableDeferred<Int>()
        launch(Dispatchers.IO) {
            try {
                count.complete(archive.write(pout, clock()))
            } catch (t: Throwable) {
                count.completeExceptionally(t)
            } finally {
                runCatching { pout.close() }
            }
        }
        try {
            withContext(Dispatchers.IO) { BackupCrypto.encrypt(pin, out, password, params) }
        } finally {
            runCatching { pin.close() }
        }
        count.await()
    }

    /** Decrypts and merges a backup into the vault. A wrong password or damaged file changes nothing. */
    suspend fun restore(input: InputStream, password: CharArray): RestoreResult = coroutineScope {
        val pin = PipedInputStream(PIPE)
        val pout = PipedOutputStream(pin)
        val decrypted = CompletableDeferred<Unit>()
        launch(Dispatchers.IO) {
            try {
                BackupCrypto.decrypt(input, pout, password)
                decrypted.complete(Unit)
            } catch (t: Throwable) {
                decrypted.completeExceptionally(t)
            } finally {
                runCatching { pout.close() }
            }
        }
        try {
            // Nothing is written to the database until the whole file has decrypted without error.
            archive.restore(pin) { decrypted.await() }
        } catch (t: Throwable) {
            // A failed decryption is the real cause; the zip error that follows from it is noise.
            if (decrypted.isCompleted && decrypted.getCompletionExceptionOrNull() != null) throw decrypted.getCompletionExceptionOrNull()!!
            throw t
        } finally {
            runCatching { pin.close() }
        }
    }

    /** "Test restore": proves the password and the whole file are good without touching the vault. */
    suspend fun verify(input: InputStream, password: CharArray) = withContext(Dispatchers.IO) {
        BackupCrypto.verify(input, password)
    }

    private companion object {
        const val PIPE = 64 * 1024
    }
}
