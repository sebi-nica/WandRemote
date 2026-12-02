package com.example.wandremote.touchpad

import kotlin.math.abs

/**
 * How the touchpad is turned relative to the phone's screen, following how the user holds the phone (the app itself
 * never rotates). [degrees] uses OrientationEventListener's convention: 90 = the phone's left side is up (turned
 * clockwise, top edge pointing right), 270 = its right side is up.
 *
 * "User frame": x to the user's right, y toward the user's bottom, in the same units as the screen coordinates.
 */
enum class PadRotation(val degrees: Int) {
    R0(0), R90(90), R180(180), R270(270);

    /** Screen point ([x], [y]) of a [w] x [h] area, in the user frame. */
    fun toUser(x: Float, y: Float, w: Float, h: Float): Pair<Float, Float> = when (this) {
        R0 -> x to y
        R90 -> (h - y) to x
        R180 -> (w - x) to (h - y)
        R270 -> y to (w - x)
    }

    /** User-frame point ([ux], [uy]) back to screen coordinates of a [w] x [h] area. */
    fun toScreen(ux: Float, uy: Float, w: Float, h: Float): Pair<Float, Float> = when (this) {
        R0 -> ux to uy
        R90 -> uy to (h - ux)
        R180 -> (w - ux) to (h - uy)
        R270 -> (w - uy) to ux
    }

    /** Size of the area as the user sees it. */
    fun userSize(w: Float, h: Float): Pair<Float, Float> = if (this == R0 || this == R180) w to h else h to w

    companion object {
        /** How close (degrees) the phone must come to another quarter turn before the pad follows it. */
        const val SNAP_WITHIN = 30

        /**
         * The rotation for a raw sensor angle [rawDegrees] (0..359, or < 0 when the phone lies flat), keeping
         * [current] unless the phone is clearly closer to another quarter turn (no flicker near 45 degrees).
         */
        fun follow(current: PadRotation, rawDegrees: Int): PadRotation {
            if (rawDegrees < 0) return current
            val nearest = entries.minBy { angleBetween(it.degrees, rawDegrees) }
            return if (nearest != current && angleBetween(nearest.degrees, rawDegrees) <= SNAP_WITHIN) nearest else current
        }

        private fun angleBetween(a: Int, b: Int): Int {
            val d = abs(a - b) % 360
            return if (d > 180) 360 - d else d
        }
    }
}
