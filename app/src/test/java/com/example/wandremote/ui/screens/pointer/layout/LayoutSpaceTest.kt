package com.example.wandremote.ui.screens.pointer.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutSpaceTest {
    private val w = 1000f
    private val h = 2000f

    @Test
    fun boundsOfCircleAndRect() {
        assertEquals(PxRect(400f, 900f, 600f, 1100f), ControlShape.Circle(0.5f, 0.5f, 0.1f).boundsPx(w, h))
        assertEquals(PxRect(100f, 200f, 300f, 600f), ControlShape.RoundRect(0.1f, 0.1f, 0.3f, 0.3f, 0f).boundsPx(w, h))
    }

    @Test
    fun boundsOfQuarterSlice() {
        // North-west quarter (180..270) of radii 100..300 px around (500, 1000).
        val b = ControlShape.RingSector(0.5f, 0.5f, 0.1f, 0.3f, 180f, 90f).boundsPx(w, h)
        assertEquals(200f, b.left, 1f)
        assertEquals(700f, b.top, 1f)
        assertEquals(500f, b.right, 1f)
        assertEquals(1000f, b.bottom, 1f)
    }

    @Test
    fun defaultLayoutLeavesTheTopStripFree() {
        for (aspect in listOf(1.6f, 1.85f, 2.05f)) {
            val hp = w * aspect
            val spot = DefaultLayouts.forScreen(aspect, flipped = false).freeSpot(listOf(900f to 140f), w, hp, 20f)
            assertNotNull(spot)
            assertEquals(0f, spot!!.top, 0f)
        }
    }

    @Test
    fun freeSpotSkipsAControlInTheWay() {
        val blocker = ControlSpec(ControlId.LASER, ControlShape.RoundRect(0f, 0f, 1f, 0.1f, 0f)) // top 200 px
        val spot = PointerLayout(listOf(blocker)).freeSpot(listOf(900f to 100f), w, h, 10f)!!
        assertTrue(spot.top > 200f)
        assertTrue(PointerLayout(listOf(blocker)).isFree(spot, w, h))
    }

    @Test
    fun freeSpotFallsBackToNarrowerSizeOrNull() {
        // A full-width band in the middle and a column on the right: only a narrow box on the left fits on top.
        val layout = PointerLayout(
            listOf(
                ControlSpec(ControlId.LASER, ControlShape.RoundRect(0.6f, 0f, 1f, 1f, 0f)),
            ),
        )
        val spot = layout.freeSpot(listOf(900f to 100f, 500f to 150f), w, h, 10f)!!
        assertEquals(500f, spot.right - spot.left, 0f)
        val full = PointerLayout(listOf(ControlSpec(ControlId.LASER, ControlShape.RoundRect(0f, 0f, 1f, 1f, 0f))))
        assertNull(full.freeSpot(listOf(900f to 100f), w, h, 10f))
    }

    @Test
    fun snapsCenterToAnotherControlsCenter() {
        val other = ControlShape.Circle(0.5f, 0.3f, 0.05f) // center (500, 600)
        val moving = ControlShape.Circle(0.207f, 0.304f, 0.05f) // center (207, 608): 8 px below
        val snap = moving.snapped(listOf(other), w, h, thresholdPx = 10f)
        assertEquals(600f, snap.shape.centerPx(w, h).y, 1e-3f)
        assertEquals(207f, snap.shape.centerPx(w, h).x, 1e-3f) // x not near anything: unchanged
        assertEquals(600f, snap.guideY!!, 0f)
        assertNull(snap.guideX)
    }

    @Test
    fun snapsEdgeToTheAreaEdge() {
        val moving = ControlShape.Circle(0.106f, 0.25f, 0.1f) // left edge at 6 px
        val snap = moving.snapped(emptyList(), w, h, thresholdPx = 10f)
        assertEquals(0f, snap.shape.boundsPx(w, h).left, 1e-3f)
        assertEquals(0f, snap.guideX!!, 0f)
    }

    @Test
    fun noSnapBeyondTheThreshold() {
        val moving = ControlShape.Circle(0.3f, 0.3f, 0.05f)
        val snap = moving.snapped(listOf(ControlShape.Circle(0.7f, 0.7f, 0.05f)), w, h, thresholdPx = 10f)
        assertEquals(moving, snap.shape)
        assertNull(snap.guideX)
        assertNull(snap.guideY)
    }

    @Test
    fun defaultLayoutHasNoOverlaps() {
        for (aspect in listOf(1.6f, 1.85f, 2.05f)) {
            for (flipped in listOf(false, true)) {
                assertEquals(emptySet<ControlId>(), DefaultLayouts.forScreen(aspect, flipped).overlappingIds(w, w * aspect))
            }
        }
    }

    @Test
    fun overlappingIdsFindsBothControlsOfAnOverlap() {
        val layout = PointerLayout(
            listOf(
                ControlSpec(ControlId.KNOB, ControlShape.Circle(0.3f, 0.3f, 0.1f)),
                ControlSpec(ControlId.LASER, ControlShape.Circle(0.42f, 0.3f, 0.1f)), // 120 px apart, radii 100
                ControlSpec(ControlId.MOVE_TOGGLE, ControlShape.Circle(0.8f, 0.8f, 0.05f)),
                ControlSpec(ControlId.ARROW_UP, ControlShape.Circle(0.42f, 0.3f, 0.1f), visible = false),
            ),
        )
        assertEquals(setOf(ControlId.KNOB, ControlId.LASER), layout.overlappingIds(w, h))
    }
}
