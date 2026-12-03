package com.example.wandremote.sensors

/**
 * Bridge between MainActivity's key events and the screens that turn volume keys into clicks (Pointer, Touchpad).
 * A screen [install]s its handler while visible and connected; MainActivity then consumes volume keys.
 * Arguments: keyCode, pressed.
 */
object VolumeKeys {
    @Volatile var handler: ((keyCode: Int, pressed: Boolean) -> Unit)? = null

    /**
     * Sets [h] as the handler; the returned function removes it again, unless another screen has installed its own
     * since (during a tab switch the new screen appears before the old one is disposed).
     */
    fun install(h: (keyCode: Int, pressed: Boolean) -> Unit): () -> Unit {
        handler = h
        return { if (handler === h) handler = null }
    }
}
