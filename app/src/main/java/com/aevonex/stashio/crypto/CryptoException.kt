// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

/** Base type for every failure the crypto layer reports. Messages never contain secrets. */
open class CryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** An authentication tag did not verify: wrong key, wrong password, or the data was changed or truncated. */
class AuthenticationException(message: String = "Authentication failed") : CryptoException(message)

/** A password-protected key could not be unwrapped. Indistinguishable from corruption by design. */
class WrongPasswordException : CryptoException("Wrong password or damaged data")

/** The bytes are not a valid Stashio structure (bad magic, version, length or out-of-range parameters). */
class InvalidFormatException(message: String) : CryptoException(message)
