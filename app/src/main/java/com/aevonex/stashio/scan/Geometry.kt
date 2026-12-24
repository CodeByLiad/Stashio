// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.scan

import kotlin.math.hypot
import kotlin.math.roundToInt

/** A point in bitmap pixels. */
data class Pt(val x: Float, val y: Float)

/** The four corners of the page, in order: top left, top right, bottom right, bottom left. */
data class Quad(val tl: Pt, val tr: Pt, val br: Pt, val bl: Pt) {
    fun points() = listOf(tl, tr, br, bl)

    private fun dist(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

    /** Size of the flattened page: the longer of each pair of opposite edges, so nothing is squeezed. */
    fun targetSize(maxSide: Int = 3000): Pair<Int, Int> {
        var w = maxOf(dist(tl, tr), dist(bl, br))
        var h = maxOf(dist(tl, bl), dist(tr, br))
        val big = maxOf(w, h)
        if (big > maxSide) { val k = maxSide / big; w *= k; h *= k }
        return maxOf(1f, w).roundToInt() to maxOf(1f, h).roundToInt()
    }

    /** True when the corners form a proper four-sided shape that does not cross itself. */
    fun isConvex(): Boolean {
        val p = points()
        var sign = 0
        for (i in 0 until 4) {
            val a = p[i]; val b = p[(i + 1) % 4]; val c = p[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            val s = if (cross > 0) 1 else if (cross < 0) -1 else 0
            if (s == 0) return false
            if (sign == 0) sign = s else if (sign != s) return false
        }
        return true
    }
}
