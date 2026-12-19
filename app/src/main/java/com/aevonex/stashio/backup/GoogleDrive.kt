// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aevonex.stashio.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Backups in the hidden "app data" folder of the user's own Google Drive. The scope is `drive.appdata` only:
 * Stashio cannot see any other file in the Drive, and no other app can see this one. No Play Services are used;
 * sign-in goes through the system browser (AppAuth, PKCE). The file holds only the already-encrypted backup,
 * so Google, or anyone who gets into the Google account, cannot read it without the backup password.
 *
 * The OAuth client id is not part of the source: whoever builds the app supplies their own (docs/DRIVE.md).
 */
class GoogleDrive(private val context: Context, private val prefs: BackupPrefs) {
    private val authConfig = AuthorizationServiceConfiguration(
        Uri.parse("https://accounts.google.com/o/oauth2/v2/auth"),
        Uri.parse("https://oauth2.googleapis.com/token"),
    )

    /** False in builds made without a client id; the screens then explain instead of offering Drive. */
    val isConfigured: Boolean get() = BuildConfig.GOOGLE_CLIENT_ID.endsWith(".apps.googleusercontent.com")

    private fun redirect(): Uri =
        Uri.parse("com.googleusercontent.apps." + BuildConfig.GOOGLE_CLIENT_ID.removeSuffix(".apps.googleusercontent.com") + ":/oauth2redirect")

    fun signInIntent(): Intent {
        val request = AuthorizationRequest.Builder(authConfig, BuildConfig.GOOGLE_CLIENT_ID, ResponseTypeValues.CODE, redirect())
            .setScope(SCOPE)
            .build()
        val service = AuthorizationService(context)
        // The intent is handed to the browser; the service object is not needed afterwards.
        return service.getAuthorizationRequestIntent(request).also { service.dispose() }
    }

    /** Completes sign-in with the browser's answer and stores the result under the vault key. */
    suspend fun finishSignIn(data: Intent, dataKey: ByteArray) {
        val response = AuthorizationResponse.fromIntent(data)
        val error = AuthorizationException.fromIntent(data)
        if (response == null) throw IOException(error?.errorDescription ?: error?.error ?: "Google sign-in was cancelled.")
        val state = AuthState(response, error)
        val service = AuthorizationService(context)
        try {
            val tokens = suspendCancellableCoroutine { cont ->
                service.performTokenRequest(response.createTokenExchangeRequest()) { t, ex ->
                    if (t != null) cont.resume(t) else cont.resumeWithException(IOException(ex?.errorDescription ?: "Google did not accept the sign-in."))
                }
            }
            state.update(tokens, null)
        } finally {
            service.dispose()
        }
        prefs.saveDriveState(state.jsonSerializeString(), dataKey)
    }

    fun isSignedIn(dataKey: ByteArray): Boolean = prefs.driveState(dataKey) != null

    fun signOut() = prefs.clearDrive()

    private suspend fun accessToken(dataKey: ByteArray): String {
        val json = prefs.driveState(dataKey) ?: throw IOException("Sign in to Google first.")
        val state = AuthState.jsonDeserialize(json)
        val service = AuthorizationService(context)
        try {
            val token = suspendCancellableCoroutine { cont ->
                state.performActionWithFreshTokens(service) { access, _, ex ->
                    if (access != null) cont.resume(access) else cont.resumeWithException(IOException(ex?.errorDescription ?: "Sign in to Google again."))
                }
            }
            prefs.saveDriveState(state.jsonSerializeString(), dataKey) // a refresh may have changed it
            return token
        } finally {
            service.dispose()
        }
    }

    private fun open(url: String, method: String, token: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun findFileId(token: String): String? {
        val q = URLEncoder.encode("name='$FILE_NAME' and trashed=false", "UTF-8")
        val c = open("$API/files?spaces=appDataFolder&q=$q&fields=files(id)", "GET", token)
        try {
            if (c.responseCode !in 200..299) throw IOException("Google Drive said ${c.responseCode}.")
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val files = (MiniJson.parse(body) as Map<*, *>)["files"] as List<*>
            return (files.firstOrNull() as Map<*, *>?)?.get("id") as String?
        } finally {
            c.disconnect()
        }
    }

    private fun createFile(token: String): String {
        val c = open("$API/files?fields=id", "POST", token).apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            c.outputStream.use { it.write(MiniJson.write(mapOf("name" to FILE_NAME, "parents" to listOf("appDataFolder"))).toByteArray()) }
            if (c.responseCode !in 200..299) throw IOException("Google Drive said ${c.responseCode}.")
            return (MiniJson.parse(c.inputStream.bufferedReader().use { it.readText() }) as Map<*, *>)["id"] as String
        } finally {
            c.disconnect()
        }
    }

    /** Replaces the stored backup with what [write] produces. */
    suspend fun upload(dataKey: ByteArray, write: suspend (OutputStream) -> Unit) {
        val token = accessToken(dataKey)
        withContext(Dispatchers.IO) {
            val id = findFileId(token) ?: createFile(token)
            val c = open("$UPLOAD/files/$id?uploadType=media", "PATCH", token).apply {
                doOutput = true
                setChunkedStreamingMode(256 * 1024)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            try {
                c.outputStream.use { write(it) }
                if (c.responseCode !in 200..299) throw IOException("Google Drive said ${c.responseCode} when uploading.")
            } finally {
                c.disconnect()
            }
        }
    }

    suspend fun download(dataKey: ByteArray): InputStream {
        val token = accessToken(dataKey)
        return withContext(Dispatchers.IO) {
            val id = findFileId(token) ?: throw IOException("There is no backup in your Google Drive yet.")
            val c = open("$API/files/$id?alt=media", "GET", token)
            if (c.responseCode !in 200..299) { c.disconnect(); throw IOException("Google Drive said ${c.responseCode}.") }
            c.inputStream
        }
    }

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val FILE_NAME = "stashio-backup.stbk"
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
    }
}
