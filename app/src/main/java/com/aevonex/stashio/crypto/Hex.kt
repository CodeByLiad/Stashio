// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

private const val DIGITS = "0123456789abcdef"

internal fun ByteArray.toHexString(): String {
    val out = CharArray(size * 2)
    for (i in indices) {
        val v = this[i].toInt() and 0xff
        out[i * 2] = DIGITS[v ushr 4]
        out[i * 2 + 1] = DIGITS[v and 0x0f]
    }
    return String(out)
}
