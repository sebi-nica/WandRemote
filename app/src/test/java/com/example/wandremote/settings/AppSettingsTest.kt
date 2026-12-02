package com.example.wandremote.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @Test
    fun defaultsAreAlreadyValid() {
        assertEquals(AppSettings(), AppSettings().coerced())
    }

    @Test
    fun coercedClampsEveryRange() {
        val low = AppSettings(
            pointerRangeDeg = -1f, acceleration = -1f, smoothing = -1f, deadZone = -1f,
            scrollDegreesPerNotch = 0f, vibrationStrength = -1f,
        ).coerced()
        assertEquals(AppSettings.POINTER_RANGE_DEG_RANGE.start, low.pointerRangeDeg, 0f)
        assertEquals(0f, low.acceleration, 0f)
        assertEquals(0f, low.smoothing, 0f)
        assertEquals(0f, low.deadZone, 0f)
        assertEquals(AppSettings.DEGREES_PER_NOTCH_RANGE.start, low.scrollDegreesPerNotch, 0f)
        assertEquals(0f, low.vibrationStrength, 0f)

        val high = AppSettings(
            pointerRangeDeg = 999f, smoothing = 5f, scrollDegreesPerNotch = 999f, vibrationStrength = 7f,
        ).coerced()
        assertEquals(AppSettings.POINTER_RANGE_DEG_RANGE.endInclusive, high.pointerRangeDeg, 0f)
        assertEquals(AppSettings.SMOOTHING_RANGE.endInclusive, high.smoothing, 0f)
        assertEquals(AppSettings.DEGREES_PER_NOTCH_RANGE.endInclusive, high.scrollDegreesPerNotch, 0f)
        assertEquals(1f, high.vibrationStrength, 0f)
    }

    @Test
    fun defaultTuningIsCloseToTheOriginalPointerFeel() {
        val t = AppSettings().toPointerTuning()
        // 45 degrees across 1920 px = 2445 px/rad; the old fixed default was 2500.
        assertEquals(2445f, t.baseSensitivity, 1f)
        assertEquals(0.6f, t.smoothing, 0.0001f)
        assertEquals(0.02f, t.deadZone, 0f)
    }

    @Test
    fun pointerRangeMeansDegreesPerScreenWidth() {
        // A slow turn of exactly the range crosses the screen: base (px/rad) * range (rad) = width.
        for (width in listOf(1280, 1920, 3840)) {
            val t = AppSettings(pointerRangeDeg = 30f).toPointerTuning(width)
            assertEquals(width.toFloat(), t.baseSensitivity * Math.toRadians(30.0).toFloat(), 0.5f)
        }
    }

    @Test
    fun fastRangeShrinksWithAcceleration() {
        assertEquals(40f, AppSettings(pointerRangeDeg = 40f, acceleration = 0f).fastPointerRangeDeg(), 1e-4f)
        val fast = AppSettings(pointerRangeDeg = 40f, acceleration = 1f).fastPointerRangeDeg()
        assertEquals(40f / (1f + Math.PI.toFloat()), fast, 1e-3f)
    }

    @Test
    fun withDefaultTuningKeepsHandednessVibrationAndBias() {
        val s = AppSettings(pointerRangeDeg = 90f, invertScroll = true, leftHanded = true, vibrationStrength = 0.2f, gyroBiasTimeMs = 5L)
        val r = s.withDefaultTuning()
        assertEquals(AppSettings.DEFAULT_POINTER_RANGE, r.pointerRangeDeg, 0f)
        assertFalse(r.invertScroll)
        assertTrue(r.leftHanded)
        assertEquals(0.2f, r.vibrationStrength, 0f)
        assertEquals(5L, r.gyroBiasTimeMs)
    }

    @Test
    fun laserRangeDefaultsClampsAndResets() {
        assertEquals(30f, AppSettings().laserRangeDeg, 0f)
        assertEquals(10f, AppSettings(laserRangeDeg = 1f).coerced().laserRangeDeg, 0f)
        assertEquals(90f, AppSettings(laserRangeDeg = 500f).coerced().laserRangeDeg, 0f)
        assertEquals(30f, AppSettings(laserRangeDeg = 60f).withDefaultTuning().laserRangeDeg, 0f)
    }

    @Test
    fun themeDefaultsToDarkAndSurvivesDefaultTuning() {
        assertEquals(AppTheme.DARK, AppSettings().theme)
        val s = AppSettings(theme = AppTheme.CREAM, touchpadSpeed = 2f).withDefaultTuning()
        assertEquals(AppTheme.CREAM, s.theme)
        assertEquals(AppSettings.DEFAULT_TOUCHPAD_SPEED, s.touchpadSpeed, 0f)
    }

    @Test
    fun touchpadSpeedIsCoerced() {
        assertEquals(AppSettings.TOUCHPAD_SPEED_RANGE.start, AppSettings(touchpadSpeed = 0f).coerced().touchpadSpeed, 0f)
        assertEquals(AppSettings.TOUCHPAD_SPEED_RANGE.endInclusive, AppSettings(touchpadSpeed = 9f).coerced().touchpadSpeed, 0f)
        assertEquals(1f, AppSettings.DEFAULT_TOUCHPAD_SPEED, 0f)
    }
}
