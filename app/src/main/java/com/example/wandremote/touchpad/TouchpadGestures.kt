package com.example.wandremote.touchpad

import com.example.wandremote.shared.MouseButton
import com.example.wandremote.shared.RemoteKey
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln

/** What the touchpad produces; the screen forwards it to the PC as packets. */
interface TouchpadOutput {
    /** Cursor movement in PC pixels. */
    fun move(dx: Float, dy: Float)
    fun button(button: MouseButton, pressed: Boolean)

    /** Wheel notches, fractional: [dy] > 0 scrolls down, [dx] > 0 scrolls right. */
    fun scroll(dx: Float, dy: Float)

    /** Zoom steps (about one Ctrl+wheel notch each), > 0 = zoom in. */
    fun zoom(amount: Float)
    fun key(key: RemoteKey, pressed: Boolean)

    /** A tap was recognized as a click (for haptic feedback). */
    fun clicked() {}
}

/**
 * Laptop-style touchpad gestures, as pure logic. Positions are in dp, already turned into the user's frame (so
 * "right" and "down" are as the user sees the pad, whichever way the phone is held). Time is in milliseconds.
 * The screen calls [tick] every frame (for delayed taps and scroll momentum).
 *
 *  - one finger: move the cursor (faster swipes go further);
 *  - tap: left click; two-finger tap: right click; three-finger tap: middle click;
 *  - tap, then touch again and move: drag with the left button held (lift to drop); tap twice: double click;
 *  - two fingers: scroll in both directions, content follows the fingers, with momentum after a flick;
 *  - pinch: zoom;
 *  - three-finger swipe: up = task view (Win+Tab), down = desktop (Win+D), left / right = switch apps (Alt+Tab).
 *
 * A single tap's click waits [TAP_DRAG_WINDOW_MS] (like on a laptop) to see whether a drag follows.
 */
class TouchpadGestures(private val out: TouchpadOutput, private val speed: () -> Float = { 1f }) {
    private enum class Mode { UNDECIDED, MOVE, DRAG, SCROLL, PINCH, SWIPE, DONE }

    private class Finger(var x: Float, var y: Float)

    private val fingers = LinkedHashMap<Long, Finger>()
    private var mode = Mode.UNDECIDED

    // Current gesture (from the first finger down to the last one up).
    private var gestureStart = 0L
    private var maxFingers = 0
    private var everDecided = false

    // Baseline of the current finger set: rebased whenever a finger lands or lifts.
    private var baseCx = 0f
    private var baseCy = 0f
    private var baseSpread = 0f
    private var lastCx = 0f
    private var lastCy = 0f
    private var lastSpread = 0f
    private var lastMoveTime = 0L

    // Tap -> drag / double click.
    private var pendingTapAt = -1L // time the single tap ended, its click not sent yet
    private var dragArmed = false // this gesture started inside the tap window

    // Scroll velocity (notches / ms) for momentum, and the running momentum.
    private var scrollVx = 0f
    private var scrollVy = 0f
    private var momentumVx = 0f
    private var momentumVy = 0f
    private var momentumLast = -1L

    fun onDown(id: Long, x: Float, y: Float, time: Long) {
        momentumLast = -1L // a touch stops the coasting scroll
        if (fingers.isEmpty()) {
            gestureStart = time
            maxFingers = 0
            everDecided = false
            mode = Mode.UNDECIDED
            dragArmed = pendingTapAt >= 0 && time - pendingTapAt <= TAP_DRAG_WINDOW_MS
            if (dragArmed) pendingTapAt = -1L // decided by this gesture instead
        }
        fingers[id] = Finger(x, y)
        maxFingers = maxOf(maxFingers, fingers.size)
        if (fingers.size >= 2 && dragArmed && mode == Mode.UNDECIDED) {
            // Not a drag after all: the earlier tap was a plain click.
            clickLeft()
            dragArmed = false
        }
        if (mode == Mode.MOVE || mode == Mode.SCROLL || mode == Mode.PINCH) mode = Mode.UNDECIDED
        rebase(time)
    }

    fun onMove(id: Long, x: Float, y: Float, time: Long) {
        val f = fingers[id] ?: return
        f.x = x
        f.y = y
        val (cx, cy) = centroid()
        val spread = spread()
        val dt = (time - lastMoveTime).coerceAtLeast(1L).toFloat()

        if (mode == Mode.UNDECIDED) decide(cx, cy, spread)

        when (mode) {
            Mode.MOVE, Mode.DRAG -> {
                val dx = cx - lastCx
                val dy = cy - lastCy
                val v = hypot(dx, dy) / dt // dp per ms
                val gain = BASE_GAIN * speed() * (1f + ACCELERATION * v.coerceAtMost(MAX_ACCEL_SPEED))
                if (dx != 0f || dy != 0f) out.move(dx * gain, dy * gain)
            }
            Mode.SCROLL -> {
                // Content follows the fingers: fingers up = scroll down.
                val nx = -(cx - lastCx) / DP_PER_NOTCH
                val ny = -(cy - lastCy) / DP_PER_NOTCH
                if (nx != 0f || ny != 0f) out.scroll(nx, ny)
                scrollVx = 0.6f * scrollVx + 0.4f * (nx / dt)
                scrollVy = 0.6f * scrollVy + 0.4f * (ny / dt)
            }
            Mode.PINCH -> if (lastSpread > 0f && spread > 0f) {
                val amount = ln(spread / lastSpread) / ZOOM_LOG_PER_STEP
                if (amount != 0f) out.zoom(amount)
            }
            Mode.SWIPE -> {
                val dx = cx - baseCx
                val dy = cy - baseCy
                if (hypot(dx, dy) >= SWIPE_DP) {
                    swipe(dx, dy)
                    mode = Mode.DONE
                }
            }
            Mode.UNDECIDED, Mode.DONE -> Unit
        }
        lastCx = cx
        lastCy = cy
        lastSpread = spread
        lastMoveTime = time
    }

    fun onUp(id: Long, time: Long) {
        if (fingers.remove(id) == null) return
        if (fingers.isNotEmpty()) {
            // A finger lifted mid-gesture: keep going with the rest from a new baseline.
            // Down to one finger: a scroll or pinch is over (fingers never lift at exactly the same time, so a
            // scroll's flick starts coasting here). The remaining finger doesn't suddenly move the cursor.
            if (fingers.size == 1 && (mode == Mode.SCROLL || mode == Mode.PINCH)) {
                if (mode == Mode.SCROLL) startMomentum(time)
                mode = Mode.DONE
            }
            rebase(time)
            return
        }
        // Last finger up: finish the gesture.
        val wasTap = !everDecided && time - gestureStart <= TAP_TIMEOUT_MS
        when {
            mode == Mode.DRAG -> out.button(MouseButton.LEFT, false)
            mode == Mode.SCROLL -> startMomentum(time)
            wasTap && maxFingers == 1 -> {
                if (dragArmed) {
                    // Second tap within the window: double click.
                    clickLeft()
                    clickLeft()
                } else {
                    pendingTapAt = time
                }
            }
            wasTap && maxFingers == 2 -> click(MouseButton.RIGHT)
            wasTap && maxFingers >= 3 -> click(MouseButton.MIDDLE)
            dragArmed -> clickLeft() // the touch after a tap turned into something else: the tap still counts
        }
        dragArmed = false
        mode = Mode.UNDECIDED
    }

    /** The touch was taken away (screen left, dialog...): let go of everything. */
    fun onCancel() {
        if (mode == Mode.DRAG) out.button(MouseButton.LEFT, false)
        fingers.clear()
        mode = Mode.UNDECIDED
        dragArmed = false
        pendingTapAt = -1L
        momentumLast = -1L
    }

    /** Call every frame: sends a waiting tap's click and coasts the scroll after a flick. */
    fun tick(time: Long) {
        if (pendingTapAt >= 0 && time - pendingTapAt > TAP_DRAG_WINDOW_MS) {
            pendingTapAt = -1L
            clickLeft()
        }
        if (momentumLast >= 0) {
            val dt = (time - momentumLast).toFloat()
            if (dt <= 0f) return
            momentumLast = time
            val decay = exp(-dt / MOMENTUM_TIME_MS)
            momentumVx *= decay
            momentumVy *= decay
            if (hypot(momentumVx, momentumVy) < MIN_MOMENTUM) {
                momentumLast = -1L
                return
            }
            out.scroll(momentumVx * dt, momentumVy * dt)
        }
    }

    /** True while something still needs [tick] (a waiting tap or coasting scroll). */
    val needsTicks: Boolean get() = pendingTapAt >= 0 || momentumLast >= 0

    private fun decide(cx: Float, cy: Float, spread: Float) {
        val travel = hypot(cx - baseCx, cy - baseCy)
        when (fingers.size) {
            1 -> if (travel > SLOP_DP) {
                mode = if (dragArmed) Mode.DRAG else Mode.MOVE
                if (mode == Mode.DRAG) {
                    dragArmed = false
                    out.button(MouseButton.LEFT, true)
                }
            }
            2 -> {
                val spreadChange = abs(spread - baseSpread)
                if (spreadChange > PINCH_SLOP_DP && spreadChange > travel) {
                    mode = Mode.PINCH
                } else if (travel > SLOP_DP) {
                    mode = Mode.SCROLL
                    scrollVx = 0f
                    scrollVy = 0f
                }
            }
            else -> if (travel > SLOP_DP) mode = Mode.SWIPE
        }
        if (mode != Mode.UNDECIDED) everDecided = true
    }

    private fun swipe(dx: Float, dy: Float) {
        if (abs(dy) >= abs(dx)) {
            if (dy < 0) chord(RemoteKey.WIN, RemoteKey.TAB) else chord(RemoteKey.WIN, RemoteKey.D)
        } else if (dx > 0) {
            chord(RemoteKey.ALT, RemoteKey.TAB)
        } else {
            out.key(RemoteKey.ALT, true)
            out.key(RemoteKey.SHIFT, true)
            out.key(RemoteKey.TAB, true)
            out.key(RemoteKey.TAB, false)
            out.key(RemoteKey.SHIFT, false)
            out.key(RemoteKey.ALT, false)
        }
    }

    private fun chord(modifier: RemoteKey, key: RemoteKey) {
        out.key(modifier, true)
        out.key(key, true)
        out.key(key, false)
        out.key(modifier, false)
    }

    private fun startMomentum(time: Long) {
        val idle = time - lastMoveTime
        if (idle > MOMENTUM_MAX_IDLE_MS || hypot(scrollVx, scrollVy) < MIN_FLICK) return
        momentumVx = scrollVx
        momentumVy = scrollVy
        momentumLast = time
    }

    private fun click(button: MouseButton) {
        out.button(button, true)
        out.button(button, false)
        out.clicked()
    }

    private fun clickLeft() = click(MouseButton.LEFT)

    private fun rebase(time: Long) {
        val (cx, cy) = centroid()
        baseCx = cx
        baseCy = cy
        lastCx = cx
        lastCy = cy
        baseSpread = spread()
        lastSpread = baseSpread
        lastMoveTime = time
    }

    private fun centroid(): Pair<Float, Float> {
        if (fingers.isEmpty()) return 0f to 0f
        var x = 0f
        var y = 0f
        for (f in fingers.values) {
            x += f.x
            y += f.y
        }
        return x / fingers.size to y / fingers.size
    }

    /** Mean distance of the fingers from their centroid (0 for one finger). */
    private fun spread(): Float {
        if (fingers.size < 2) return 0f
        val (cx, cy) = centroid()
        return fingers.values.sumOf { hypot(it.x - cx, it.y - cy).toDouble() }.toFloat() / fingers.size
    }

    companion object {
        /** Movement before a touch counts as a move rather than a tap. */
        const val SLOP_DP = 6f
        const val PINCH_SLOP_DP = 10f
        const val TAP_TIMEOUT_MS = 250L
        const val TAP_DRAG_WINDOW_MS = 220L

        /** PC pixels per dp at slow speed, and how much faster swipes speed up (per dp/ms). */
        const val BASE_GAIN = 1.6f
        const val ACCELERATION = 0.9f
        const val MAX_ACCEL_SPEED = 3f

        /** Two-finger travel per wheel notch. */
        const val DP_PER_NOTCH = 32f

        /** ln(1.12): a pinch that grows the spread by 12% is one zoom step. */
        val ZOOM_LOG_PER_STEP = ln(1.12f)

        const val SWIPE_DP = 50f

        const val MOMENTUM_TIME_MS = 350f
        const val MOMENTUM_MAX_IDLE_MS = 60L

        /** Notches per ms: below this a lifted scroll doesn't coast, and coasting stops. */
        const val MIN_FLICK = 0.004f
        const val MIN_MOMENTUM = 0.0015f
    }
}
