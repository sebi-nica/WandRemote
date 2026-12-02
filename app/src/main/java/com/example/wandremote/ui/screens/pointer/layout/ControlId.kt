package com.example.wandremote.ui.screens.pointer.layout

/** Every control on the Pointer screen. Behavior is bound to the id, never to a position or shape. */
enum class ControlId(
    /** Name shown in the layout editor. */
    val displayName: String,
    /** Caption drawn on the control, or null (icon / glyph / knob marks instead). */
    val label: String? = null,
) {
    KNOB("Scroll knob"),
    LEFT_CLICK("Left click", "L"),
    RIGHT_CLICK("Right click", "R"),
    MOVE_TOGGLE("Movement toggle"),
    LASER("Laser", "Hold for laser"),
    ARROW_LEFT("Arrow left"),
    ARROW_RIGHT("Arrow right"),
    ARROW_UP("Arrow up"),
    ARROW_DOWN("Arrow down"),
    VOICE("Voice typing"),
}
