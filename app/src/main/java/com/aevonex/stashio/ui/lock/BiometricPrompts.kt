// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import javax.crypto.Cipher

enum class BioSupport(val reason: String?) {
    AVAILABLE(null),
    NONE_ENROLLED("Add a fingerprint or face in your phone's settings first."),
    NO_HARDWARE("This phone has no fingerprint or face sensor that is strong enough."),
    BUSY("The fingerprint or face sensor is busy or switched off. Restart the phone and try again."),
    NEEDS_UPDATE("Your phone needs a security update before its sensor can be trusted."),
    UNAVAILABLE("Biometrics are not available right now."),
}

/** Strong class only: a weak face unlock that a photo can fool is not allowed to open a vault. */
fun biometricSupport(context: Context): BioSupport = when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)) {
    BiometricManager.BIOMETRIC_SUCCESS -> BioSupport.AVAILABLE
    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BioSupport.NONE_ENROLLED
    BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BioSupport.NO_HARDWARE
    BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BioSupport.BUSY
    BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BioSupport.NEEDS_UPDATE
    else -> BioSupport.UNAVAILABLE
}

/**
 * Shows the system biometric prompt tied to [cipher]: the Keystore only releases its key for that one operation
 * after a successful check. [onFail] gets null when the person simply cancelled or chose the password.
 */
fun showBiometricPrompt(
    activity: FragmentActivity, title: String, subtitle: String, cipher: Cipher,
    onSuccess: (Cipher) -> Unit, onFail: (String?) -> Unit,
) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            val c = result.cryptoObject?.cipher
            if (c != null) onSuccess(c) else onFail("Could not verify. Use your password.")
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            when (errorCode) {
                BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED -> onFail(null)
                BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT ->
                    onFail("Too many tries. Biometrics are paused by the phone. Use your password.")
                else -> onFail(errString.toString())
            }
        }
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title).setSubtitle(subtitle)
        .setAllowedAuthenticators(BIOMETRIC_STRONG)
        .setNegativeButtonText("Use password")
        .setConfirmationRequired(false)
        .build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info, BiometricPrompt.CryptoObject(cipher))
}
