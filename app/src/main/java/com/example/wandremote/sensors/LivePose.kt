package com.example.wandremote.sensors

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Turns the phone's absolute orientation (device -> world, from the game rotation vector) into the pose the PC's
 * 3D viewer draws, seen from behind the user: the viewer's x = right, y = up, z = toward the viewer (= toward the
 * user, away from the PC).
 *
 * The game rotation vector knows up/down exactly but its compass heading is arbitrary, so the heading is taken from
 * a reference: the direction the phone points at the first sample after [recenter] counts as "toward the PC".
 * Tilt and roll stay absolute (a phone lying flat is shown lying flat).
 *
 * So: phone held upright with the screen facing the user -> model upright, screen facing the viewer;
 * phone lying flat, top edge toward the PC -> model lying flat, top edge pointing into the PC screen.
 */
class LivePose {
    private var headingRef: Quat? = null

    /** The next sample's pointing direction becomes "toward the PC". */
    fun recenter() {
        headingRef = null
    }

    fun toView(deviceToWorld: Quat): Quat {
        val q = deviceToWorld.normalized()
        val ref = headingRef ?: headingReference(q).also { headingRef = it }
        return (WORLD_TO_VIEW * ref * q).normalized()
    }

    companion object {
        /** World (x east, y = "toward the PC", z up) -> viewer (x right, y up, z toward the viewer): -90 deg about x. */
        private val WORLD_TO_VIEW = Quat.fromAxisAngle(1.0, 0.0, 0.0, -PI / 2)

        /**
         * Rotation about the vertical axis that turns where the phone points into world +y. "Where it points" is the
         * horizontal part of top-edge + back-camera direction, so it works for a phone held flat (top edge points)
         * or upright (the back points), and anything in between.
         */
        fun headingReference(deviceToWorld: Quat): Quat {
            val m = deviceToWorld.toMatrix() // row-major; column j = where device axis j points in the world
            val fx = m[1] - m[2] // x of (top edge) + (-screen normal)
            val fy = m[4] - m[5]
            if (hypot(fx, fy) < 1e-6) return Quat.IDENTITY
            val heading = atan2(fx, fy) // clockwise from +y toward +x
            return Quat.fromAxisAngle(0.0, 0.0, 1.0, heading)
        }
    }
}

/**
 * Streams [LivePose] views of the phone's orientation, rate-limited. Feed it with [onSample]; [send] gets the
 * already-normalized quaternion (w >= 0).
 */
class PoseStream(private val send: (Quat) -> Unit) {
    private val pose = LivePose()
    private var lastSent: Quat? = null
    private var lastSentNs = 0L

    /** Next sample re-defines "toward the PC" (e.g. the laser was pressed: the phone points at the screen). */
    fun recenter() {
        pose.recenter()
        lastSent = null
    }

    fun onSample(deviceToWorld: Quat, timestampNs: Long) {
        val view = pose.toView(deviceToWorld).withPositiveW()
        val last = lastSent
        if (last != null) {
            if (timestampNs - lastSentNs < MIN_INTERVAL_NS) return
            if (view.angleTo(last) < MIN_CHANGE_RADIANS) return
        }
        lastSent = view
        lastSentNs = timestampNs
        send(view)
    }

    companion object {
        /** About 30 Hz at most: plenty for a preview, light on the link. */
        const val MIN_INTERVAL_NS = 33_000_000L

        /** 0.3 degrees. */
        val MIN_CHANGE_RADIANS = Math.toRadians(0.3)
    }
}
