// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import android.content.Context
import androidx.room.Room
import com.aevonex.stashio.crypto.Argon2Params
import com.aevonex.stashio.crypto.KeyPurpose
import com.aevonex.stashio.crypto.VaultKeyring
import com.aevonex.stashio.crypto.toHexString
import com.aevonex.stashio.crypto.wipe
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Where the vault lives on the device and how it is opened.
 *
 *   <noBackupFiles>/<name>.header     the password-wrapped data key (safe to store, useless without the password)
 *   <databases>/<name>.db             SQLCipher database, keyed from the data key
 *   <files>/<name>-attachments/       one encrypted file per photo or document
 *
 * Nothing here ever holds the password. The data key exists only inside an [UnlockedVault].
 * [name] lets tests (and later the decoy vault) use a separate, fully independent vault.
 */
class VaultStorage(
    context: Context,
    val name: String = "vault",
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val headerFile = File(appContext.noBackupFilesDir, "$name.header")
    private val attachmentsDir = File(appContext.filesDir, "$name-attachments")
    private val dbName = "$name.db"

    fun exists(): Boolean = headerFile.isFile

    /** Creates a new vault. Fails if one already exists, so a vault can never be silently replaced. */
    fun create(password: CharArray, params: Argon2Params = Argon2Params.UNLOCK): UnlockedVault {
        check(!exists()) { "a vault already exists" }
        val created = VaultKeyring.create(password, params)
        writeHeaderAtomically(created.header)
        return open(created.dataKey)
    }

    /** @throws com.aevonex.stashio.crypto.WrongPasswordException for a wrong password or a damaged header. */
    fun unlock(password: CharArray): UnlockedVault {
        check(exists()) { "no vault to unlock" }
        return open(VaultKeyring.unlock(headerFile.readBytes(), password))
    }

    /** Opens the vault with a data key that the caller already has, for example one released by the Keystore after a fingerprint. Wipes [dataKey] on failure and takes ownership on success. */
    fun unlockWithDataKey(dataKey: ByteArray): UnlockedVault {
        check(exists()) { "no vault to unlock" }
        return open(dataKey)
    }

    /** Re-wraps the data key under a new password. Stored notes and files are not touched. */
    fun changePassword(
        oldPassword: CharArray,
        newPassword: CharArray,
        params: Argon2Params = Argon2Params.UNLOCK,
    ) {
        check(exists()) { "no vault" }
        writeHeaderAtomically(VaultKeyring.changePassword(headerFile.readBytes(), oldPassword, newPassword, params))
    }

    /** Deletes the header, database and attachments. Irreversible: without the header the data is unreadable. */
    fun deleteEverything() {
        headerFile.delete()
        appContext.deleteDatabase(dbName)
        attachmentsDir.deleteRecursively()
    }

    private fun open(dataKey: ByteArray): UnlockedVault {
        var database: StashioDatabase? = null
        var attachments: AttachmentStore? = null
        try {
            System.loadLibrary("sqlcipher")
            val dbKey = VaultKeyring.subKey(dataKey, KeyPurpose.DATABASE)
            // "x'<hex>'" is SQLCipher's raw-key form: the key is used as is, with no second password stretch.
            val passphrase = "x'${dbKey.toHexString()}'".toByteArray(Charsets.US_ASCII)
            dbKey.wipe()
            database = Room.databaseBuilder(appContext, StashioDatabase::class.java, dbName)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .addMigrations(*Migrations.ALL)
                .build()
            database.openHelper.writableDatabase // open now so a bad key fails here, not on the first query
            val fileKey = VaultKeyring.subKey(dataKey, KeyPurpose.ATTACHMENTS)
            attachments = AttachmentStore(attachmentsDir, fileKey)
            fileKey.wipe()
            return UnlockedVault(database, attachments, dataKey, clock)
        } catch (e: Throwable) {
            runCatching { database?.close() }
            attachments?.close()
            dataKey.wipe()
            throw e
        }
    }

    private fun writeHeaderAtomically(header: ByteArray) {
        val temp = File(headerFile.parentFile, "${headerFile.name}.tmp")
        FileOutputStream(temp).use { out ->
            out.write(header)
            out.fd.sync()
        }
        Files.move(temp.toPath(), headerFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

/** An open vault. Call [close] (lock) to close the database and erase the keys from memory. */
class UnlockedVault internal constructor(
    private val database: StashioDatabase,
    private val attachments: AttachmentStore,
    private val dataKey: ByteArray,
    clock: () -> Long,
) : Closeable {
    val notes: NoteRepository = NoteRepository(database, attachments, clock)

    /** A copy of the data key for wrapping it (for example under a Keystore key). The caller must wipe the copy. */
    @Synchronized
    fun copyDataKey(): ByteArray {
        check(isOpen) { "vault is closed" }
        return dataKey.copyOf()
    }

    @Volatile
    var isOpen: Boolean = true
        private set

    @Synchronized
    override fun close() {
        if (!isOpen) return
        isOpen = false
        database.close()
        attachments.close()
        dataKey.wipe()
    }
}
