package com.example.wandremote.touchpad

import com.example.wandremote.shared.MouseButton
import com.example.wandremote.shared.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadGesturesTest {
    private class Log : TouchpadOutput {
        val events = ArrayList<String>()
        var moveX = 0f
        var moveY = 0f
        var scrollX = 0f
        var scrollY = 0f
        var zoom = 0f
        override fun move(dx: Float, dy: Float) { moveX += dx; moveY += dy }
        override fun button(button: MouseButton, pressed: Boolean) { events += "$button ${if (pressed) "down" else "up"}" }
        override fun scroll(dx: Float, dy: Float) { scrollX += dx; scrollY += dy }
        override fun zoom(amount: Float) { zoom += amount }
        override fun key(key: RemoteKey, pressed: Boolean) { events += "$key ${if (pressed) "down" else "up"}" }
        val clicks get() = events.filter { it.endsWith("up") && !it.startsWith("WIN") && !it.startsWith("ALT") }
    }

    private val log = Log()
    private val pad = TouchpadGestures(log)

    private fun drag(id: Long, x0: Float, y0: Float, x1: Float, y1: Float, t0: Long, steps: Int = 10, stepMs: Long = 10) {
        for (i in 1..steps) {
            val f = i / steps.toFloat()
            pad.onMove(id, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, t0 + i * stepMs)
        }
    }

    @Test
    fun oneFingerMovesTheCursorWithoutClicking() {
        pad.onDown(1, 100f, 100f, 0)
        drag(1, 100f, 100f, 200f, 100f, 0)
        pad.onUp(1, 120)
        pad.tick(1000)
        assertTrue(log.moveX > 100f) // at least the base gain
        assertEquals(0f, log.moveY, 0.001f)
        assertEquals(emptyList<String>(), log.events)
    }

    @Test
    fun fastSwipeGoesFurtherThanSlowOne() {
        val slow = Log().also { o ->
            val p = TouchpadGestures(o)
            p.onDown(1, 0f, 0f, 0)
            for (i in 1..100) p.onMove(1, i.toFloat(), 0f, i * 20L)
        }
        val fast = Log().also { o ->
            val p = TouchpadGestures(o)
            p.onDown(1, 0f, 0f, 0)
            for (i in 1..100) p.onMove(1, i.toFloat(), 0f, i * 1L)
        }
        assertTrue(fast.moveX > slow.moveX * 1.5f)
    }

    @Test
    fun tapClicksAfterTheDragWindow() {
        pad.onDown(1, 50f, 50f, 0)
        pad.onUp(1, 80)
        pad.tick(100)
        assertEquals(emptyList<String>(), log.events) // still waiting for a possible drag
        pad.tick(80 + TouchpadGestures.TAP_DRAG_WINDOW_MS + 1)
        assertEquals(listOf("LEFT down", "LEFT up"), log.events)
    }

    @Test
    fun tapThenTouchAndMoveDrags() {
        pad.onDown(1, 50f, 50f, 0)
        pad.onUp(1, 80)
        pad.onDown(2, 50f, 50f, 150)
        drag(2, 50f, 50f, 150f, 50f, 150)
        assertEquals(listOf("LEFT down"), log.events)
        pad.onUp(2, 400)
        pad.tick(2000)
        assertEquals(listOf("LEFT down", "LEFT up"), log.events)
        assertTrue(log.moveX > 0f)
    }

    @Test
    fun doubleTapIsDoubleClick() {
        pad.onDown(1, 50f, 50f, 0)
        pad.onUp(1, 60)
        pad.onDown(2, 51f, 50f, 150)
        pad.onUp(2, 200)
        pad.tick(2000)
        assertEquals(listOf("LEFT down", "LEFT up", "LEFT down", "LEFT up"), log.events)
    }

    @Test
    fun twoAndThreeFingerTaps() {
        pad.onDown(1, 50f, 50f, 0)
        pad.onDown(2, 90f, 50f, 20)
        pad.onUp(1, 100)
        pad.onUp(2, 110)
        pad.onDown(3, 50f, 50f, 1000)
        pad.onDown(4, 80f, 50f, 1010)
        pad.onDown(5, 110f, 50f, 1020)
        pad.onUp(3, 1100)
        pad.onUp(4, 1100)
        pad.onUp(5, 1100)
        pad.tick(5000)
        assertEquals(listOf("RIGHT down", "RIGHT up", "MIDDLE down", "MIDDLE up"), log.events)
    }

    @Test
    fun twoFingersScrollNaturallyAndCoast() {
        pad.onDown(1, 50f, 300f, 0)
        pad.onDown(2, 100f, 300f, 0)
        for (i in 1..10) {
            pad.onMove(1, 50f, 300f - i * 10f, i * 10L)
            pad.onMove(2, 100f, 300f - i * 10f, i * 10L)
        }
        val during = log.scrollY
        assertTrue(during > 2f) // fingers up 100 dp = content up = scroll down ~3 notches
        assertEquals(0f, log.moveX, 0f)
        pad.onUp(1, 105)
        pad.onUp(2, 105)
        for (t in 110L..1500L step 16) pad.tick(t)
        assertTrue(log.scrollY > during) // momentum
        assertEquals(emptyList<String>(), log.events)
    }

    @Test
    fun pinchZooms() {
        pad.onDown(1, 100f, 100f, 0)
        pad.onDown(2, 140f, 100f, 0)
        for (i in 1..10) {
            pad.onMove(1, 100f - i * 4f, 100f, i * 10L)
            pad.onMove(2, 140f + i * 4f, 100f, i * 10L)
        }
        assertTrue(log.zoom > 3f) // spread doubled
        assertEquals(0f, log.scrollY, 0.01f)
    }

    @Test
    fun threeFingerSwipeUpOpensTaskView() {
        for (id in 1L..3L) pad.onDown(id, 40f * id, 300f, 0)
        for (i in 1..10) for (id in 1L..3L) pad.onMove(id, 40f * id, 300f - i * 8f, i * 10L)
        for (id in 1L..3L) pad.onUp(id, 200)
        assertEquals(listOf("WIN down", "TAB down", "TAB up", "WIN up"), log.events)
    }

    @Test
    fun cancelReleasesADrag() {
        pad.onDown(1, 50f, 50f, 0)
        pad.onUp(1, 50)
        pad.onDown(2, 50f, 50f, 100)
        drag(2, 50f, 50f, 100f, 50f, 100)
        pad.onCancel()
        assertEquals(listOf("LEFT down", "LEFT up"), log.events)
    }
}
