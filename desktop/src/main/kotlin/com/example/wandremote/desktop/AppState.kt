package com.example.wandremote.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.prefs.Preferences

enum class ControlMode(val label: String) { POINTER("Pointer"), THREE_D("3D") }

/** Observable holder for everything the UI shows. Written from background threads only via the Swing EDT. */
class AppState(private val prefs: Preferences? = null) {
    var phoneName by mutableStateOf<String?>(null)
    var packetRate by mutableStateOf(0)
    var mode by mutableStateOf(ControlMode.POINTER)
    var serverRunning by mutableStateOf(true)
    var serverError by mutableStateOf<String?>(null)
    /** Bluetooth RFCOMM server status line ("listening (WandRemote)", "connected: ...", "unavailable: ..."). */
    var bluetoothStatus by mutableStateOf("starting...")
    /** This PC's Bluetooth name and address, when the adapter could be queried. */
    var bluetoothLocal by mutableStateOf<String?>(null)
    /** Latest phone orientation quaternion (w, x, y, z). */
    var orientation by mutableStateOf(floatArrayOf(1f, 0f, 0f, 0f))
    /** 3D viewer zoom factor (1 = default), accumulated from Zoom packets. */
    var zoom by mutableStateOf(1f)
    val localIp: String = findLocalIpv4()

    /** Last text typed on the PC for the phone (voice typing), truncated for display; null if none. */
    var lastTypedText by mutableStateOf<String?>(null)

    var laserVisible by mutableStateOf(false)
    var laserX by mutableStateOf(0.5f)
    var laserY by mutableStateOf(0.5f)

    private var zoomSpeedState by mutableStateOf(loadSpeed(KEY_ZOOM_SPEED))

    /** Zoom multiplier for the built-in 3D viewer ([MIN_SPEED]..[MAX_SPEED]). Persisted. */
    var zoomSpeed: Float
        get() = zoomSpeedState
        set(v) { zoomSpeedState = v.coerceIn(MIN_SPEED, MAX_SPEED); save(KEY_ZOOM_SPEED, zoomSpeedState) }

    private fun loadSpeed(key: String): Float =
        (prefs?.getFloat(key, 1f) ?: 1f).takeIf { !it.isNaN() }?.coerceIn(MIN_SPEED, MAX_SPEED) ?: 1f

    private fun save(key: String, value: Float) {
        runCatching { prefs?.putFloat(key, value) }
    }

    private var startMinimizedState by mutableStateOf(prefs?.getBoolean(KEY_START_MINIMIZED, false) ?: false)

    /** Open only the tray icon at the next start (the window opens from the tray). Persisted. */
    var startMinimized: Boolean
        get() = startMinimizedState
        set(v) { startMinimizedState = v; runCatching { prefs?.putBoolean(KEY_START_MINIMIZED, v) } }

    companion object {
        const val MIN_SPEED = 0.25f
        const val MAX_SPEED = 3.0f
        private const val KEY_ZOOM_SPEED = "zoomSpeed"
        private const val KEY_START_MINIMIZED = "startMinimized"

        /** The per-user preferences node the real app stores its settings in. */
        fun defaultPrefs(): Preferences = Preferences.userRoot().node("com/example/wandremote/desktop")
    }
}

/** First non-loopback, up, site-local IPv4 address; falls back to 127.0.0.1. */
fun findLocalIpv4(): String = try {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        ?.hostAddress ?: "127.0.0.1"
} catch (e: Exception) {
    "127.0.0.1"
}

/** What the phone is doing right now (shown on the Status and 3D viewer tabs). */
fun AppState.modeLabel(): String = when {
    phoneName == null -> "No phone connected"
    mode == ControlMode.THREE_D -> "3D control"
    laserVisible -> "Laser"
    else -> "Pointer"
}
