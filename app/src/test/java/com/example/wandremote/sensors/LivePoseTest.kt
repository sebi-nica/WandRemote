package com.example.wandremote.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class LivePoseTest {
    /** Where device axis ([x], [y], [z]) points after rotating by [q]. */
    private fun rotate(q: Quat, x: Double, y: Double, z: Double): DoubleArray {
        val m = q.toMatrix()
        return doubleArrayOf(m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z)
    }

    private fun assertVec(expected: DoubleArray, actual: DoubleArray) {
        for (i in 0..2) assertEquals("axis $i of ${actual.toList()}", expected[i], actual[i], 1e-6)
    }

    private val yawEast = Quat.fromAxisAngle(0.0, 0.0, 1.0, -PI / 2) // world heading is arbitrary: start facing east
    private val upright = Quat.fromAxisAngle(1.0, 0.0, 0.0, PI / 2) // device top edge up, screen toward the user

    @Test
    fun flatPhonePointingAtThePcLiesFlatPointingIntoTheScreen() {
        val view = LivePose().toView(yawEast)
        assertVec(doubleArrayOf(0.0, 0.0, -1.0), rotate(view, 0.0, 1.0, 0.0)) // top edge: away from the viewer
        assertVec(doubleArrayOf(0.0, 1.0, 0.0), rotate(view, 0.0, 0.0, 1.0)) // screen: up
    }

    @Test
    fun uprightPhoneFacingTheUserIsShownUprightFacingTheViewer() {
        val view = LivePose().toView(yawEast * upright)
        assertVec(doubleArrayOf(0.0, 1.0, 0.0), rotate(view, 0.0, 1.0, 0.0)) // top edge: up
        assertVec(doubleArrayOf(0.0, 0.0, 1.0), rotate(view, 0.0, 0.0, 1.0)) // screen: toward the viewer
    }

    @Test
    fun headingIsRememberedUntilRecenter() {
        val pose = LivePose()
        pose.toView(yawEast) // reference: east is "toward the PC"
        val turnedLeft = Quat.fromAxisAngle(0.0, 0.0, 1.0, PI / 2) * yawEast // now pointing north
        assertVec(doubleArrayOf(-1.0, 0.0, 0.0), rotate(pose.toView(turnedLeft), 0.0, 1.0, 0.0)) // points left
        pose.recenter()
        assertVec(doubleArrayOf(0.0, 0.0, -1.0), rotate(pose.toView(turnedLeft), 0.0, 1.0, 0.0)) // forward again
    }

    @Test
    fun streamIsRateLimitedAndSkipsTinyChanges() {
        val sent = ArrayList<Quat>()
        val stream = PoseStream { sent += it }
        stream.onSample(yawEast, 0L)
        stream.onSample(Quat.fromAxisAngle(1.0, 0.0, 0.0, 0.2) * yawEast, 10_000_000L) // too soon
        stream.onSample(yawEast, 100_000_000L) // no change
        stream.onSample(yawEast * Quat.fromAxisAngle(1.0, 0.0, 0.0, 0.2), 200_000_000L)
        assertEquals(2, sent.size)
        assertTrue(sent.all { it.w >= 0 })
    }
}
