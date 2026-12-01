package com.example.wandremote.ui.screens.pointer.layout

/** One control: what it is ([id]), where/how big ([shape]) and whether the user keeps it on screen ([visible]). */
data class ControlSpec(val id: ControlId, val shape: ControlShape, val visible: Boolean = true)

/**
 * The arrangement of all Pointer-screen controls. The list order is the z-order: later entries are drawn on top and
 * win [hitTest]. Coordinates follow the convention documented on [ControlShape].
 * Hidden controls ([ControlSpec.visible] false) keep their shape, so showing them again puts them back where they
 * were, but they are neither drawn nor hit.
 *
 * The renderer and the touch dispatcher (`PointerControls`) only ever read a [PointerLayout] value; the layout
 * editor produces new ones ([replaced], [toFront]) and [LayoutCodec] stores them.
 */
data class PointerLayout(val controls: List<ControlSpec>) {
    init {
        require(controls.map { it.id }.toSet().size == controls.size) { "duplicate control ids" }
    }

    operator fun get(id: ControlId): ControlSpec? = controls.firstOrNull { it.id == id }

    val visibleControls: List<ControlSpec> get() = controls.filter { it.visible }

    /** This layout with [spec] in place of the control with the same id (appended if there was none). */
    fun replaced(spec: ControlSpec): PointerLayout =
        if (get(spec.id) == null) PointerLayout(controls + spec)
        else PointerLayout(controls.map { if (it.id == spec.id) spec else it })

    /** [id] moved to the end of the list, so it is drawn on top and wins touches where it overlaps others. */
    fun toFront(id: ControlId): PointerLayout {
        val spec = get(id) ?: return this
        return PointerLayout(controls.filter { it.id != id } + spec)
    }

    /** Adds every control of [defaults] this layout lacks (e.g. one added in a newer app version). */
    fun withMissingFrom(defaults: PointerLayout): PointerLayout {
        val missing = defaults.controls.filter { get(it.id) == null }
        return if (missing.isEmpty()) this else PointerLayout(controls + missing)
    }

    /**
     * The layout flipped horizontally. Directional controls keep their meaning: ARROW_LEFT and ARROW_RIGHT swap
     * shapes afterwards, so the cross moves to the other side but its left arrow is still its left-hand button.
     * Click-ring sectors keep their ids (the left click stays the half nearest the screen edge).
     */
    fun mirrored(): PointerLayout {
        val flipped = controls.map { it.copy(shape = it.shape.mirrored()) }
        val left = flipped.firstOrNull { it.id == ControlId.ARROW_LEFT }
        val right = flipped.firstOrNull { it.id == ControlId.ARROW_RIGHT }
        if (left == null || right == null) return PointerLayout(flipped)
        return PointerLayout(
            flipped.map {
                when (it.id) {
                    ControlId.ARROW_LEFT -> it.copy(shape = right.shape)
                    ControlId.ARROW_RIGHT -> it.copy(shape = left.shape)
                    else -> it
                }
            },
        )
    }

    /** The topmost visible control containing pixel ([px], [py]) in an area of [widthPx] x [heightPx], or null. */
    fun hitTest(px: Float, py: Float, widthPx: Float, heightPx: Float): ControlId? {
        for (i in controls.indices.reversed()) {
            val c = controls[i]
            if (c.visible && c.shape.contains(px, py, widthPx, heightPx)) return c.id
        }
        return null
    }
}
