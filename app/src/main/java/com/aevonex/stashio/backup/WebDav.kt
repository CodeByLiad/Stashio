// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.backup

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Plain WebDAV (Nextcloud, ownCloud, any server). Only the already-encrypted backup file is sent. Basic auth,
 * so https is required (Android also blocks plain http for apps like this).
 */
class WebDav(private val config: WebDavConfig) {

    private fun fileUrl(): URL = URL(config.url.trimEnd('/') + "/" + FILE_NAME)

    private fun open(url: URL, method: String): HttpURLConnection =
        (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = false
            if (config.user.isNotEmpty() || config.password.isNotEmpty()) {
                val cred = Base64.encodeToString("${config.user}:${config.password}".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                setRequestProperty("Authorization", "Basic $cred")
            }
        }

    /** Streams the backup to the server. [write] must produce the whole encrypted file. */
    suspend fun upload(write: suspend (OutputStream) -> Unit) = withContext(Dispatchers.IO) {
        // Written to a temporary name first and moved, so a dropped connection never destroys the last good backup.
        val temp = URL(config.url.trimEnd('/') + "/" + FILE_NAME + ".part")
        val put = open(temp, "PUT").apply {
            doOutput = true
            setChunkedStreamingMode(64 * 1024)
            setRequestProperty("Content-Type", "application/octet-stream")
        }
        try {
            put.outputStream.use { write(it) }
            check(put.responseCode in 200..299) { "The server said ${put.responseCode} when uploading." }
        } finally {
            put.disconnect()
        }
        val move = open(temp, "MOVE").apply {
            setRequestProperty("Destination", fileUrl().toString())
            setRequestProperty("Overwrite", "T")
        }
        try {
            check(move.responseCode in 200..299) { "The server said ${move.responseCode} when finishing the upload." }
        } finally {
            move.disconnect()
        }
    }

    /** Opens the stored backup for reading; the caller closes it. */
    suspend fun download(): InputStream = withContext(Dispatchers.IO) {
        val get = open(fileUrl(), "GET")
        if (get.responseCode == 404) { get.disconnect(); throw IOException("There is no backup on the server yet.") }
        if (get.responseCode !in 200..299) { get.disconnect(); throw IOException("The server said ${get.responseCode}.") }
        get.inputStream
    }

    companion object {
        const val FILE_NAME = "stashio-backup.stbk"
    }
}
