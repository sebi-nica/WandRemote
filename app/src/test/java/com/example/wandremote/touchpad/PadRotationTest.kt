package com.example.wandremote.touchpad

import org.junit.Assert.assertEquals
import org.junit.Test

class PadRotationTest {
    private val w = 400f
    private val h = 800f

    @Test
    fun toScreenUndoesToUser() {
        for (r in PadRotation.entries) {
            for ((x, y) in listOf(0f to 0f, 10f to 700f, 399f to 1f, 200f to 400f)) {
                val (ux, uy) = r.toUser(x, y, w, h)
                val (sx, sy) = r.toScreen(ux, uy, w, h)
                assertEquals("$r x", x, sx, 1e-3f)
                assertEquals("$r y", y, sy, 1e-3f)
            }
        }
    }

    @Test
    fun turnedClockwiseTheTopEdgeIsTheUsersRight() {
        // Phone turned clockwise (left side up): moving toward the phone's top edge (y decreasing) is "right".
        val (ax, _) = PadRotation.R90.toUser(200f, 500f, w, h)
        val (bx, _) = PadRotation.R90.toUser(200f, 300f, w, h)
        assert(bx > ax)
        // ... and the phone's right edge (x increasing) is "down".
        val (_, cy) = PadRotation.R90.toUser(100f, 400f, w, h)
        val (_, dy) = PadRotation.R90.toUser(300f, 400f, w, h)
        assert(dy > cy)
        assertEquals(h to w, PadRotation.R90.userSize(w, h))
    }

    @Test
    fun followSnapsWithHysteresisAndIgnoresFlat() {
        assertEquals(PadRotation.R0, PadRotation.follow(PadRotation.R0, 50)) // 40 from 90: not yet
        assertEquals(PadRotation.R90, PadRotation.follow(PadRotation.R0, 70))
        assertEquals(PadRotation.R90, PadRotation.follow(PadRotation.R90, 40)) // still closer-ish, keep
        assertEquals(PadRotation.R0, PadRotation.follow(PadRotation.R90, 20))
        assertEquals(PadRotation.R0, PadRotation.follow(PadRotation.R270, 350))
        assertEquals(PadRotation.R270, PadRotation.follow(PadRotation.R270, -1)) // flat on the table
    }
}
