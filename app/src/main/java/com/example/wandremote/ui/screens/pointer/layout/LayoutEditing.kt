package com.example.wandremote.ui.screens.pointer.layout

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Geometry used by the layout editor (and by the renderer to place icons and captions). Everything works in the
 * normalized units of [ControlShape]; functions that need the real proportions take the area size [w] x [h] in
 * pixels. Edits keep a control's VISUAL center (see [centerPx]) where it is, so a slider never makes it jump away.
 */

/** A point in pixels. */
data class PxPoint(val x: Float, val y: Float)

/** The shapes a user can pick for a control. */
enum class ShapeKind(val displayName: String) {
    CIRCLE("Circle"),
    ROUND_RECT("Rounded rect"),
    SLICE("Slice"),
}

val ControlShape.kind: ShapeKind
    get() = when (this) {
        is ControlShape.Circle -> ShapeKind.CIRCLE
        is ControlShape.RoundRect -> ShapeKind.ROUND_RECT
        is ControlShape.RingSector -> ShapeKind.SLICE
    }

/** Slider ranges of the editor. Lengths are fractions of the content width ("width units"). */
object EditLimits {
    val CIRCLE_RADIUS = 0.04f..0.40f
    val RECT_SIDE = 0.06f..1.00f
    val SLICE_RADIUS = 0f..0.60f
    val SLICE_THICKNESS = 0.04f..0.40f
    val SLICE_SWEEP = 10f..360f
}

/** Where the control appears to be: circle / rectangle center, or the middle of a slice's band. */
fun ControlShape.centerPx(w: Float, h: Float): PxPoint = when (this) {
    is ControlShape.Circle -> PxPoint(cx * w, cy * h)
    is ControlShape.RoundRect -> PxPoint((left + right) / 2f * w, (top + bottom) / 2f * h)
    is ControlShape.RingSector -> {
        val a = rad(startDeg + sweepDeg / 2f)
        val mid = (innerR + outerR) / 2f * w
        PxPoint(cx * w + cos(a) * mid, cy * h + sin(a) * mid)
    }
}

/** Side of the largest square that comfortably fits a glyph or icon in the control, in pixels. */
fun ControlShape.glyphSizePx(w: Float, h: Float): Float = when (this) {
    is ControlShape.Circle -> r * w * 1.1f
    is ControlShape.RoundRect -> min((right - left) * w, (bottom - top) * h) * 0.6f
    is ControlShape.RingSector -> {
        val arc = (sweepDeg / 360f) * 2f * PI.toFloat() * (innerR + outerR) / 2f * w
        min((outerR - innerR) * w, arc) * 0.7f
    }
}

/** Moved by ([dxPx], [dyPx]) pixels; the visual center is kept inside the area so a control can't be lost. */
fun ControlShape.translatedPx(dxPx: Float, dyPx: Float, w: Float, h: Float): ControlShape {
    val c = centerPx(w, h)
    val dx = (c.x + dxPx).coerceIn(0f, w) - c.x
    val dy = (c.y + dyPx).coerceIn(0f, h) - c.y
    val nx = dx / w
    val ny = dy / h
    return when (this) {
        is ControlShape.Circle -> copy(cx = cx + nx, cy = cy + ny)
        is ControlShape.RoundRect -> copy(left = left + nx, right = right + nx, top = top + ny, bottom = bottom + ny)
        is ControlShape.RingSector -> copy(cx = cx + nx, cy = cy + ny)
    }
}

// ---- Rounded rectangle --------------------------------------------------------------------------------------

/** Rectangle size in width units, and how round its corners are (0 = square corners, 1 = fully round ends). */
data class RectParams(val width: Float, val height: Float, val roundness: Float)

fun ControlShape.RoundRect.params(w: Float, h: Float): RectParams {
    val wu = right - left
    val hu = (bottom - top) * h / w
    val half = min(wu, hu) / 2f
    return RectParams(wu, hu, if (half <= 0f) 0f else (cornerRadius / half).coerceIn(0f, 1f))
}

fun ControlShape.RoundRect.withParams(p: RectParams, w: Float, h: Float): ControlShape.RoundRect {
    val c = centerPx(w, h)
    val wu = p.width.coerceIn(EditLimits.RECT_SIDE)
    val hu = p.height.coerceIn(EditLimits.RECT_SIDE)
    val cx = c.x / w
    val cy = c.y / h
    val halfH = hu * w / h / 2f
    return ControlShape.RoundRect(
        left = cx - wu / 2f,
        top = cy - halfH,
        right = cx + wu / 2f,
        bottom = cy + halfH,
        cornerRadius = p.roundness.coerceIn(0f, 1f) * min(wu, hu) / 2f,
    )
}

// ---- Slice (ring sector) ------------------------------------------------------------------------------------

/**
 * A slice as the editor shows it: [radius] = inner radius (0 = a pie wedge, larger = a flatter arc),
 * [thickness] = depth of the band, [sweepDeg] = how far it reaches around, [rotationDeg] = the direction its
 * middle points, from the ring center (screen angle, 0 = east, clockwise).
 */
data class SliceParams(val radius: Float, val thickness: Float, val sweepDeg: Float, val rotationDeg: Float)

fun ControlShape.RingSector.params(): SliceParams =
    SliceParams(innerR, outerR - innerR, sweepDeg, normalizeDeg(startDeg + sweepDeg / 2f))

/** The slice with new parameters, re-centered so its band stays where it was on screen. */
fun ControlShape.RingSector.withParams(p: SliceParams, w: Float, h: Float): ControlShape.RingSector =
    sliceAt(centerPx(w, h), p, w, h)

private fun sliceAt(center: PxPoint, p: SliceParams, w: Float, h: Float): ControlShape.RingSector {
    val inner = p.radius.coerceIn(EditLimits.SLICE_RADIUS)
    val thick = p.thickness.coerceIn(EditLimits.SLICE_THICKNESS)
    val sweep = p.sweepDeg.coerceIn(EditLimits.SLICE_SWEEP)
    val rot = normalizeDeg(p.rotationDeg)
    val a = rad(rot)
    val mid = (inner + thick / 2f) * w
    return ControlShape.RingSector(
        cx = (center.x - cos(a) * mid) / w,
        cy = (center.y - sin(a) * mid) / h,
        innerR = inner,
        outerR = inner + thick,
        startDeg = normalizeDeg(rot - sweep / 2f),
        sweepDeg = sweep,
    )
}

// ---- Circle -------------------------------------------------------------------------------------------------

fun ControlShape.Circle.withRadius(r: Float): ControlShape.Circle = copy(r = r.coerceIn(EditLimits.CIRCLE_RADIUS))

// ---- Changing the kind of shape -----------------------------------------------------------------------------

/** This shape as a [kind] of about the same size, at the same visual center. Same kind: returned unchanged. */
fun ControlShape.converted(kind: ShapeKind, w: Float, h: Float): ControlShape {
    if (kind == this.kind) return this
    val c = centerPx(w, h)
    // Half of the control's smaller dimension, in width units: the size carried over to the new shape.
    val half = when (this) {
        is ControlShape.Circle -> r
        is ControlShape.RoundRect -> params(w, h).let { min(it.width, it.height) / 2f }
        is ControlShape.RingSector -> (outerR - innerR) / 2f
    }
    return when (kind) {
        ShapeKind.CIRCLE -> ControlShape.Circle(c.x / w, c.y / h, half.coerceIn(EditLimits.CIRCLE_RADIUS))
        ShapeKind.ROUND_RECT ->
            ControlShape.RoundRect(c.x / w, c.y / h, c.x / w, c.y / h, 0f)
                .withParams(RectParams(half * 2f, half * 2f, 0.4f), w, h)
        ShapeKind.SLICE -> sliceAt(c, SliceParams(radius = half * 2f, thickness = half * 2f, sweepDeg = 60f, rotationDeg = 270f), w, h)
    }
}

private fun rad(deg: Float): Float = (deg * PI / 180.0).toFloat()
