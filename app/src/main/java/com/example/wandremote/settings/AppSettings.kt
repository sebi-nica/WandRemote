package com.example.wandremote.settings

import com.example.wandremote.sensors.GyroBias
import com.example.wandremote.sensors.PointerTuning

/** Selectable app color themes. */
enum class AppTheme(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    AMOLED_DARK("AMOLED dark"),
    CREAM("Cream"),
}

/** User-adjustable options, persisted by [SettingsRepository]. Always valid after [coerced]. */
data class AppSettings(
    /** Slow hand turn (degrees) that moves the cursor from the left edge of the PC screen to the right edge. */
    val pointerRangeDeg: Float = DEFAULT_POINTER_RANGE,
    /** Extra gain per rad/s of angular speed. */
    val acceleration: Float = DEFAULT_ACCELERATION,
    /** 0 = raw gyro, higher = smoother but laggier. Inverse of [PointerTuning.smoothing]. */
    val smoothing: Float = DEFAULT_SMOOTHING,
    /** Angular speeds below this (rad/s) are ignored. */
    val deadZone: Float = DEFAULT_DEAD_ZONE,
    val scrollDegreesPerNotch: Float = DEFAULT_DEGREES_PER_NOTCH,
    val invertScroll: Boolean = false,
    /** True when the user has flipped the Pointer layout (left-handed); the 3D screen follows it too. */
    val leftHanded: Boolean = false,
    /** 0 = no vibration, 1 = full strength. */
    val vibrationStrength: Float = DEFAULT_VIBRATION,
    /** Hand turn (degrees) that sweeps the laser from one screen edge to the other. */
    val laserRangeDeg: Float = DEFAULT_LASER_RANGE,
    val gyroBias: GyroBias = GyroBias.ZERO,
    /** Epoch millis of the last gyro bias calibration, 0 if never. */
    val gyroBiasTimeMs: Long = 0L,
    val theme: AppTheme = AppTheme.DARK,
    /** Speed multiplier of the touchpad cursor. */
    val touchpadSpeed: Float = DEFAULT_TOUCHPAD_SPEED,
) {
    fun coerced() = copy(
        pointerRangeDeg = pointerRangeDeg.coerceIn(POINTER_RANGE_DEG_RANGE),
        acceleration = acceleration.coerceIn(ACCELERATION_RANGE),
        smoothing = smoothing.coerceIn(SMOOTHING_RANGE),
        deadZone = deadZone.coerceIn(DEAD_ZONE_RANGE),
        scrollDegreesPerNotch = scrollDegreesPerNotch.coerceIn(DEGREES_PER_NOTCH_RANGE),
        laserRangeDeg = laserRangeDeg.coerceIn(LASER_RANGE_DEG_RANGE),
        vibrationStrength = vibrationStrength.coerceIn(0f, 1f),
        touchpadSpeed = touchpadSpeed.coerceIn(TOUCHPAD_SPEED_RANGE),
    )

    /**
     * The gyro pipeline's tuning for a PC screen [screenWidthPx] wide: a slow turn of [pointerRangeDeg] crosses it.
     * (Turning faster goes further, see [acceleration].)
     */
    fun toPointerTuning(screenWidthPx: Int = ASSUMED_SCREEN_WIDTH_PX) = PointerTuning(
        baseSensitivity = screenWidthPx.coerceAtLeast(1) / Math.toRadians(pointerRangeDeg.toDouble()).toFloat(),
        acceleration = acceleration,
        deadZone = deadZone,
        smoothing = 1f - smoothing,
    )

    /** Resets everything the Config tab edits; keeps layout flip, vibration and gyro bias. */
    fun withDefaultTuning() = copy(
        pointerRangeDeg = DEFAULT_POINTER_RANGE,
        acceleration = DEFAULT_ACCELERATION,
        smoothing = DEFAULT_SMOOTHING,
        deadZone = DEFAULT_DEAD_ZONE,
        scrollDegreesPerNotch = DEFAULT_DEGREES_PER_NOTCH,
        invertScroll = false,
        laserRangeDeg = DEFAULT_LASER_RANGE,
        touchpadSpeed = DEFAULT_TOUCHPAD_SPEED,
    )

    /** Degrees a quick turn ([FAST_TURN_RAD_PER_S]) needs to cross the screen, with the current acceleration. */
    fun fastPointerRangeDeg(): Float = pointerRangeDeg / (1f + acceleration * FAST_TURN_RAD_PER_S)

    companion object {
        const val DEFAULT_POINTER_RANGE = 45f

        /** Screen width used for the pointer range while the PC hasn't said (e.g. as a plain Bluetooth mouse). */
        const val ASSUMED_SCREEN_WIDTH_PX = 1920

        /** Turn speed used to describe acceleration: a quick 180 degrees per second. */
        const val FAST_TURN_RAD_PER_S = Math.PI.toFloat()
        const val DEFAULT_ACCELERATION = 0.4f
        const val DEFAULT_SMOOTHING = 0.4f
        const val DEFAULT_DEAD_ZONE = 0.02f
        const val DEFAULT_DEGREES_PER_NOTCH = 24f
        const val DEFAULT_VIBRATION = 0.7f
        const val DEFAULT_LASER_RANGE = 30f
        const val DEFAULT_TOUCHPAD_SPEED = 1f

        val POINTER_RANGE_DEG_RANGE = 10f..120f
        val ACCELERATION_RANGE = 0f..1.5f
        val SMOOTHING_RANGE = 0f..0.9f
        val DEAD_ZONE_RANGE = 0f..0.15f
        val DEGREES_PER_NOTCH_RANGE = 10f..60f
        val LASER_RANGE_DEG_RANGE = 10f..90f
        val TOUCHPAD_SPEED_RANGE = 0.3f..3f
    }
}
