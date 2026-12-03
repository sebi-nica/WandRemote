package com.example.wandremote.touchpad

import org.junit.Assert.assertEquals
import org.junit.Test

class PadRotationTest {
    private val w = 400f
    private val h = 800f

    @Test
    fun everyRotationMapsTheAreaOntoItself() {
        for (r in PadRotation.entries) {
            val turned = r == PadRotation.R90 || r == PadRotation.R270
            val (uw, uh) = if (turned) h to w else w to h
            for ((x, y) in listOf(0f to 0f, 10f to 700f, 399f to 1f, 400f to 800f)) {
                val (ux, uy) = r.toUser(x, y, w, h)
                assert(ux in 0f..uw && uy in 0f..uh) { "$r ($x, $y) -> ($ux, $uy)" }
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
