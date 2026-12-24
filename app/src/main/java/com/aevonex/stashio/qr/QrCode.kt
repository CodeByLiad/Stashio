// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.qr

/**
 * A small QR code encoder (byte mode, error correction level M, versions 1 to 15), written for this app so
 * that no library is needed. Used to show a donation address as a code. Follows ISO/IEC 18004.
 */
class QrCode private constructor(val version: Int, private val modules: Array<BooleanArray>) {
    val size: Int get() = modules.size

    /** True for a dark module; false outside the code, which is the quiet zone. */
    operator fun get(x: Int, y: Int): Boolean = x in 0 until size && y in 0 until size && modules[y][x]

    companion object {
        private val ECC_PER_BLOCK = intArrayOf(0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24)
        private val BLOCKS = intArrayOf(0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10)
        const val MAX_VERSION = 15

        fun encode(text: String): QrCode {
            val data = text.toByteArray(Charsets.UTF_8)
            var version = 1
            while (true) {
                require(version <= MAX_VERSION) { "text too long for a code" }
                val countBits = if (version < 10) 8 else 16
                if (4 + countBits + data.size * 8 <= dataCodewords(version) * 8) break
                version++
            }
            val bits = ArrayList<Int>()
            fun put(value: Int, n: Int) { for (i in n - 1 downTo 0) bits.add((value ushr i) and 1) }
            put(0b0100, 4)
            put(data.size, if (version < 10) 8 else 16)
            for (b in data) put(b.toInt() and 0xFF, 8)
            val capacity = dataCodewords(version) * 8
            put(0, minOf(4, capacity - bits.size))
            while (bits.size % 8 != 0) bits.add(0)
            var pad = 0xEC
            while (bits.size < capacity) { put(pad, 8); pad = pad xor (0xEC xor 0x11) }
            val codewords = ByteArray(bits.size / 8)
            for (i in bits.indices) codewords[i ushr 3] = (codewords[i ushr 3].toInt() or (bits[i] shl (7 - (i and 7)))).toByte()
            return build(version, interleave(version, codewords))
        }

        private fun rawModules(ver: Int): Int {
            var r = (16 * ver + 128) * ver + 64
            if (ver >= 2) {
                val n = ver / 7 + 2
                r -= (25 * n - 10) * n - 55
                if (ver >= 7) r -= 36
            }
            return r
        }

        private fun dataCodewords(ver: Int) = rawModules(ver) / 8 - ECC_PER_BLOCK[ver] * BLOCKS[ver]

        private fun interleave(ver: Int, data: ByteArray): ByteArray {
            val blocks = BLOCKS[ver]
            val eccLen = ECC_PER_BLOCK[ver]
            val raw = rawModules(ver) / 8
            val shortBlocks = blocks - raw % blocks
            val shortLen = raw / blocks
            val divisor = rsDivisor(eccLen)
            val list = ArrayList<ByteArray>()
            var k = 0
            for (i in 0 until blocks) {
                val len = shortLen - eccLen + if (i < shortBlocks) 0 else 1
                val dat = data.copyOfRange(k, k + len)
                k += len
                val ecc = rsRemainder(dat, divisor)
                val block = ByteArray(shortLen + 1)
                System.arraycopy(dat, 0, block, 0, dat.size)
                System.arraycopy(ecc, 0, block, block.size - eccLen, eccLen)
                list.add(block)
            }
            val out = ArrayList<Byte>()
            for (i in 0..shortLen) for (j in 0 until blocks) {
                if (i != shortLen - eccLen || j >= shortBlocks) out.add(list[j][i])
            }
            return out.toByteArray()
        }

        private fun mul(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = (z shl 1) xor ((z ushr 7) * 0x11D)
                z = z xor (((y ushr i) and 1) * x)
            }
            return z
        }

        private fun rsDivisor(degree: Int): IntArray {
            val r = IntArray(degree)
            r[degree - 1] = 1
            var root = 1
            repeat(degree) {
                for (j in 0 until degree) {
                    r[j] = mul(r[j], root)
                    if (j + 1 < degree) r[j] = r[j] xor r[j + 1]
                }
                root = mul(root, 0x02)
            }
            return r
        }

        private fun rsRemainder(data: ByteArray, divisor: IntArray): ByteArray {
            val r = IntArray(divisor.size)
            for (b in data) {
                val factor = (b.toInt() and 0xFF) xor r[0]
                for (i in 0 until r.size - 1) r[i] = r[i + 1]
                r[r.size - 1] = 0
                for (i in r.indices) r[i] = r[i] xor mul(divisor[i], factor)
            }
            return ByteArray(r.size) { r[it].toByte() }
        }

        private fun build(version: Int, codewords: ByteArray): QrCode {
            val size = version * 4 + 17
            val m = Array(size) { BooleanArray(size) }
            val fn = Array(size) { BooleanArray(size) }
            fun set(x: Int, y: Int, dark: Boolean) { m[y][x] = dark; fn[y][x] = true }

            for (i in 0 until size) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
            for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) {
                for (dy in -4..4) for (dx in -4..4) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0 until size && y in 0 until size) set(x, y, maxOf(Math.abs(dx), Math.abs(dy)) != 2 && maxOf(Math.abs(dx), Math.abs(dy)) != 4)
                }
            }
            val pos = alignmentPositions(version)
            for (i in pos.indices) for (j in pos.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == pos.size - 1) || (i == pos.size - 1 && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2) set(pos[i] + dx, pos[j] + dy, maxOf(Math.abs(dx), Math.abs(dy)) != 1)
            }
            // Reserve the format and version areas now; they are written for real once the mask is known.
            drawFormat(m, fn, size, 0)
            if (version >= 7) {
                var rem = version
                repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
                val bits = (version shl 12) or rem
                for (i in 0 until 18) {
                    val dark = ((bits ushr i) and 1) != 0
                    val a = size - 11 + i % 3
                    val b = i / 3
                    set(a, b, dark); set(b, a, dark)
                }
            }

            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vert in 0 until size) for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!fn[y][x] && i < codewords.size * 8) {
                        m[y][x] = ((codewords[i ushr 3].toInt() ushr (7 - (i and 7))) and 1) != 0
                        i++
                    }
                }
                right -= 2
            }

            var best = 0
            var bestScore = Int.MAX_VALUE
            for (mask in 0 until 8) {
                applyMask(m, fn, size, mask)
                drawFormat(m, fn, size, mask)
                val s = penalty(m, size)
                if (s < bestScore) { bestScore = s; best = mask }
                applyMask(m, fn, size, mask) // XOR again to undo
            }
            applyMask(m, fn, size, best)
            drawFormat(m, fn, size, best)
            return QrCode(version, m)
        }

        private fun alignmentPositions(ver: Int): IntArray {
            if (ver == 1) return IntArray(0)
            val n = ver / 7 + 2
            val step = (ver * 8 + n * 3 + 5) / (n * 4 - 4) * 2
            val r = IntArray(n)
            r[0] = 6
            var p = ver * 4 + 10
            for (i in n - 1 downTo 1) { r[i] = p; p -= step }
            return r
        }

        private fun drawFormat(m: Array<BooleanArray>, fn: Array<BooleanArray>, size: Int, mask: Int) {
            val data = (0 shl 3) or mask // error correction level M is 00
            var rem = data
            repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = ((data shl 10) or rem) xor 0x5412
            fun bit(i: Int) = ((bits ushr i) and 1) != 0
            fun set(x: Int, y: Int, d: Boolean) { m[y][x] = d; fn[y][x] = true }
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6)); set(8, 8, bit(7)); set(7, 8, bit(8))
            for (i in 9..14) set(14 - i, 8, bit(i))
            for (i in 0..7) set(size - 1 - i, 8, bit(i))
            for (i in 8..14) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }

        private fun applyMask(m: Array<BooleanArray>, fn: Array<BooleanArray>, size: Int, mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                if (fn[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (invert) m[y][x] = !m[y][x]
            }
        }

        /** Runs of five or more equal modules, and 2x2 blocks: the two penalties that matter most in practice. */
        private fun penalty(m: Array<BooleanArray>, size: Int): Int {
            var score = 0
            for (pass in 0..1) for (a in 0 until size) {
                var run = 1
                for (b in 1 until size) {
                    val cur = if (pass == 0) m[a][b] else m[b][a]
                    val prev = if (pass == 0) m[a][b - 1] else m[b - 1][a]
                    if (cur == prev) { run++; if (run == 5) score += 3 else if (run > 5) score++ } else run = 1
                }
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = m[y][x]
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) score += 3
            }
            return score
        }
    }
}
