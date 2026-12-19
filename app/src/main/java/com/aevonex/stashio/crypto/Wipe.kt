// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

/** Overwrites the array with zeros. Call as soon as key material or a password is no longer needed. */
fun ByteArray.wipe() = fill(0)

fun CharArray.wipe() = fill('\u0000')

/** Runs [block] with this array and always wipes it afterwards, even if [block] throws. */
inline fun <T> ByteArray.useAndWipe(block: (ByteArray) -> T): T =
    try {
        block(this)
    } finally {
        wipe()
    }
