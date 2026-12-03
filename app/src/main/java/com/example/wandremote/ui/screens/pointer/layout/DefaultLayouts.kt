package com.example.wandremote.ui.screens.pointer.layout

/**
 * The built-in Pointer layouts. All numbers are in the normalized units of [ControlShape]; vertical positions are
 * written in "width units" (a length as a fraction of the width) measured UP from the bottom of the content, and
 * turned into y fractions with the content's aspect (height / width), so the bottom-anchored cluster keeps its
 * physical size and place on any phone.
 *
 * Right-handed arrangement:
 *  - bottom-right: the scroll knob, partly off the right edge, with the left click (lower) and right click (upper)
 *    slices curving around its left side;
 *  - bottom-left: the tall laser button, level with the knob;
 *  - above them: the arrow cross on the left, the voice typing and movement toggle buttons stacked at the right edge;
 *  - the top strip is free: the status text lives there.
 */
object DefaultLayouts {
    /** Typical height / width of the content area on a 9:19.5 phone, used when the real size is not known. */
    const val TYPICAL_ASPECT = 1.85f

    /** Rounded rectangles: corner radius as a fraction of half the shorter side (the editor's "Roundness"). */
    private const val ROUNDNESS = 0.40f

    private const val KNOB_R = 0.24f
    private const val BUTTON_R = 0.10f // voice typing and movement toggle

    // Arrow cross: up/down are narrow and tall, left/right wide and flat.
    private const val CROSS_CX = 0.362f
    private const val CROSS_CY = 0.940f // above the bottom
    private const val ARROW_UD_W = 0.15f
    private const val ARROW_UD_H = 0.153f
    private const val ARROW_LR_W = 0.18f
    private const val ARROW_LR_H = 0.129f
    private const val ARROW_DX = 0.201f // center of left/right from the cross center
    private const val ARROW_DY = 0.137f // center of up/down from the cross center

    /** The default arrangement for right-handed use; [aspect] is content height / width. */
    fun rightHanded(aspect: Float = TYPICAL_ASPECT): PointerLayout {
        // y fraction of a point [up] width units above the bottom.
        fun y(up: Float) = (aspect - up) / aspect

        fun rect(id: ControlId, cx: Float, cyUp: Float, width: Float, height: Float): ControlSpec {
            val top = cyUp + height / 2f
            val bottom = cyUp - height / 2f
            return ControlSpec(
                id,
                ControlShape.RoundRect(
                    left = cx - width / 2f,
                    top = y(top),
                    right = cx + width / 2f,
                    bottom = y(bottom),
                    cornerRadius = ROUNDNESS * minOf(width, height) / 2f,
                ),
            )
        }

        fun slice(id: ControlId, cx: Float, cyUp: Float, inner: Float, outer: Float, middleDeg: Float, sweepDeg: Float) =
            ControlSpec(id, ControlShape.RingSector(cx, y(cyUp), inner, outer, middleDeg - sweepDeg / 2f, sweepDeg))

        return PointerLayout(
            listOf(
                ControlSpec(ControlId.KNOB, ControlShape.Circle(0.99f, y(0.362f), KNOB_R)),
                slice(ControlId.LEFT_CLICK, cx = 1.071f, cyUp = 0.357f, inner = 0.35f, outer = 0.67f, middleDeg = 172f, sweepDeg = 40f),
                slice(ControlId.RIGHT_CLICK, cx = 1.003f, cyUp = 0.354f, inner = 0.29f, outer = 0.61f, middleDeg = 221f, sweepDeg = 38f),
                ControlSpec(ControlId.MOVE_TOGGLE, ControlShape.Circle(1f - BUTTON_R, y(0.770f), BUTTON_R)),
                rect(ControlId.LASER, cx = 0.195f, cyUp = 0.362f, width = 0.29f, height = 0.632f),
                rect(ControlId.ARROW_UP, CROSS_CX, CROSS_CY + ARROW_DY, ARROW_UD_W, ARROW_UD_H),
                rect(ControlId.ARROW_LEFT, CROSS_CX - ARROW_DX, CROSS_CY, ARROW_LR_W, ARROW_LR_H),
                rect(ControlId.ARROW_RIGHT, CROSS_CX + ARROW_DX, CROSS_CY, ARROW_LR_W, ARROW_LR_H),
                rect(ControlId.ARROW_DOWN, CROSS_CX, CROSS_CY - ARROW_DY, ARROW_UD_W, ARROW_UD_H),
                ControlSpec(ControlId.VOICE, ControlShape.Circle(1f - BUTTON_R, y(0.999f), BUTTON_R)),
            ),
        )
    }

    /** [rightHanded] for the given content aspect, mirrored when [flipped] (the user flipped the layout). */
    fun forScreen(aspect: Float, flipped: Boolean): PointerLayout {
        val base = rightHanded(aspect)
        return if (flipped) base.mirrored() else base
    }
}
