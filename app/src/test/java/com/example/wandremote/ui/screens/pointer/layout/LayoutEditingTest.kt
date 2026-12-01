package com.example.wandremote.ui.screens.pointer.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutEditingTest {
    private val w = 1000f
    private val h = 1800f
    private val tol = 1e-3f

    private val circle = ControlShape.Circle(0.5f, 0.5f, 0.1f)
    private val rect = ControlShape.RoundRect(0.2f, 0.3f, 0.6f, 0.4f, 0.03f)
    private val slice = ControlShape.RingSector(0.8f, 0.8f, 0.15f, 0.35f, 200f, 70f)
    private val shapes = listOf(circle, rect, slice)

    private fun assertCenter(expected: PxPoint, actual: PxPoint, msg: String = "") {
        assertEquals("$msg x", expected.x, actual.x, tol)
        assertEquals("$msg y", expected.y, actual.y, tol)
    }

    @Test
    fun translatedMovesCenterByDelta() {
        for (s in shapes) {
            val c = s.centerPx(w, h)
            val moved = s.translatedPx(-30f, 40f, w, h).centerPx(w, h)
            assertCenter(PxPoint(c.x - 30f, c.y + 40f), moved, s.kind.name)
        }
    }

    @Test
    fun translatedClampsCenterInsideArea() {
        for (s in shapes) {
            val a = s.translatedPx(99999f, 99999f, w, h).centerPx(w, h)
            assertCenter(PxPoint(w, h), a, s.kind.name)
            val b = s.translatedPx(-99999f, -99999f, w, h).centerPx(w, h)
            assertCenter(PxPoint(0f, 0f), b, s.kind.name)
        }
    }

    @Test
    fun roundRectParamsRoundTripKeepCenter() {
        val p = rect.params(w, h)
        val back = rect.withParams(p, w, h)
        assertCenter(rect.centerPx(w, h), back.centerPx(w, h))
        assertEquals(rect.left, back.left, 1e-5f)
        assertEquals(rect.right, back.right, 1e-5f)
        assertEquals(rect.top, back.top, 1e-5f)
        assertEquals(rect.bottom, back.bottom, 1e-5f)
        assertEquals(rect.cornerRadius, back.cornerRadius, 1e-5f)
        val bigger = rect.withParams(p.copy(width = p.width + 0.1f, roundness = 1f), w, h)
        assertCenter(rect.centerPx(w, h), bigger.centerPx(w, h))
        assertEquals(p.width + 0.1f, bigger.params(w, h).width, 1e-5f)
        assertEquals(1f, bigger.params(w, h).roundness, 1e-5f)
    }

    @Test
    fun sliceParamsKeepCenter() {
        val p = slice.params()
        val c = slice.centerPx(w, h)
        val variants = listOf(
            p,
            p.copy(radius = p.radius + 0.1f),
            p.copy(thickness = p.thickness + 0.1f),
            p.copy(sweepDeg = 120f),
            p.copy(rotationDeg = 10f),
            p.copy(radius = 0.05f, thickness = 0.2f, sweepDeg = 200f, rotationDeg = 300f),
        )
        for (v in variants) {
            val n = slice.withParams(v, w, h)
            assertCenter(c, n.centerPx(w, h), v.toString())
            assertEquals(v.radius, n.params().radius, 1e-5f)
            assertEquals(v.thickness, n.params().thickness, 1e-5f)
            assertEquals(v.sweepDeg, n.params().sweepDeg, 1e-4f)
            assertEquals(v.rotationDeg, n.params().rotationDeg, 1e-3f)
        }
    }

    @Test
    fun convertedKeepsCenterAndReturnsRightKind() {
        for (from in shapes) {
            for (kind in ShapeKind.entries) {
                val to = from.converted(kind, w, h)
                assertEquals("${from.kind} -> $kind", kind, to.kind)
                if (kind == from.kind) {
                    assertSame(from, to)
                } else {
                    assertCenter(from.centerPx(w, h), to.centerPx(w, h), "${from.kind} -> $kind")
                }
            }
        }
        assertTrue(circle.converted(ShapeKind.SLICE, w, h) is ControlShape.RingSector)
    }
}
