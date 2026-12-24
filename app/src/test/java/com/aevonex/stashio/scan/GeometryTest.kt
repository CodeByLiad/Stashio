// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {
    @Test fun rectangleKeepsItsSize() {
        val q = Quad(Pt(10f, 10f), Pt(110f, 10f), Pt(110f, 210f), Pt(10f, 210f))
        assertEquals(100 to 200, q.targetSize())
        assertTrue(q.isConvex())
    }

    @Test fun trapezoidUsesLongerEdges() {
        val q = Quad(Pt(20f, 0f), Pt(80f, 0f), Pt(100f, 100f), Pt(0f, 100f))
        assertEquals(100, q.targetSize().first)
    }

    @Test fun bowtieIsNotConvex() {
        assertFalse(Quad(Pt(0f, 0f), Pt(100f, 100f), Pt(100f, 0f), Pt(0f, 100f)).isConvex())
    }

    @Test fun hugeIsScaledDown() {
        val q = Quad(Pt(0f, 0f), Pt(6000f, 0f), Pt(6000f, 3000f), Pt(0f, 3000f))
        assertEquals(3000 to 1500, q.targetSize(3000))
    }
}
