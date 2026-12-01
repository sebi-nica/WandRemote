package com.example.wandremote.ui.screens.pointer.layout

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/*
 * Free-space search (where the status text can go) and snapping (layout editor), in pixels of an area w x h.
 */

/** An axis-aligned rectangle in pixels. */
data class PxRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/** Smallest rectangle around the shape, in pixels (slices: sampled along their arcs, exact to a pixel or two). */
fun ControlShape.boundsPx(w: Float, h: Float): PxRect = when (this) {
    is ControlShape.Circle -> PxRect(cx * w - r * w, cy * h - r * w, cx * w + r * w, cy * h + r * w)
    is ControlShape.RoundRect -> PxRect(left * w, top * h, right * w, bottom * h)
    is ControlShape.RingSector -> {
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        val steps = maxOf(2, (sweepDeg / 3f).toInt())
        for (i in 0..steps) {
            val a = (startDeg + sweepDeg * i / steps) * PI / 180.0
            for (rad in floatArrayOf(innerR, outerR)) {
                val x = cx * w + (cos(a) * rad * w).toFloat()
                val y = cy * h + (sin(a) * rad * w).toFloat()
                l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y)
            }
        }
        PxRect(l, t, r, b)
    }
}

/** True if no visible control of [layout] covers any part of [rect] (checked on a grid of [stepPx]). */
fun PointerLayout.isFree(rect: PxRect, w: Float, h: Float, stepPx: Float = 6f): Boolean {
    val visible = visibleControls
    var y = rect.top
    while (y <= rect.bottom) {
        var x = rect.left
        while (x <= rect.right) {
            if (visible.any { it.shape.contains(x, y, w, h) }) return false
            x += stepPx
        }
        y += stepPx
    }
    return true
}

/**
 * The first free spot for a box of [boxW] x [boxH] pixels: rows from the top down (then the left and right side
 * of each row), trying each size in [sizes] from first to last. Null if none fits anywhere.
 * [sizes] are (width, height) pairs, widest first: a wide one-line block before a narrow, taller one.
 */
fun PointerLayout.freeSpot(sizes: List<Pair<Float, Float>>, w: Float, h: Float, rowStepPx: Float): PxRect? {
    for ((boxW, boxH) in sizes) {
        if (boxW > w || boxH > h) continue
        var top = 0f
        while (top + boxH <= h) {
            for (left in floatArrayOf(0f, w - boxW)) {
                val rect = PxRect(left, top, left + boxW, top + boxH)
                if (isFree(rect, w, h)) return rect
            }
            top += rowStepPx
        }
    }
    return null
}

/** Result of [snapped]: the moved shape, and the guide lines it snapped to (pixels; null = not snapped). */
data class Snap(val shape: ControlShape, val guideX: Float?, val guideY: Float?)

/**
 * [shape] nudged so that, on each axis independently, whichever of these is within [thresholdPx] and closest wins:
 *  - its visual center lines up with another visible control's center, or with the middle of the area;
 *  - its edge touches the area edge.
 */
fun ControlShape.snapped(others: List<ControlShape>, w: Float, h: Float, thresholdPx: Float): Snap {
    val c = centerPx(w, h)
    val b = boundsPx(w, h)
    val otherCenters = others.map { it.centerPx(w, h) }

    // (delta to apply, where to draw the guide)
    val xs = buildList {
        otherCenters.forEach { add(it.x - c.x to it.x) }
        add(w / 2f - c.x to w / 2f)
        add(-b.left to 0f)
        add(w - b.right to w)
    }
    val ys = buildList {
        otherCenters.forEach { add(it.y - c.y to it.y) }
        add(h / 2f - c.y to h / 2f)
        add(-b.top to 0f)
        add(h - b.bottom to h)
    }
    val sx = xs.filter { abs(it.first) <= thresholdPx }.minByOrNull { abs(it.first) }
    val sy = ys.filter { abs(it.first) <= thresholdPx }.minByOrNull { abs(it.first) }
    if (sx == null && sy == null) return Snap(this, null, null)
    val moved = translatedPx(sx?.first ?: 0f, sy?.first ?: 0f, w, h)
    return Snap(moved, sx?.second, sy?.second)
}

/**
 * Ids of visible controls that overlap another visible control (the topmost one would take touches there).
 * Checked on a grid of [stepPx] inside each pair's common bounding box, so overlaps thinner than that may be missed.
 */
fun PointerLayout.overlappingIds(w: Float, h: Float, stepPx: Float = 4f): Set<ControlId> {
    val visible = visibleControls
    val bounds = visible.map { it.shape.boundsPx(w, h) }
    val result = HashSet<ControlId>()
    for (i in visible.indices) {
        for (j in i + 1 until visible.size) {
            val a = bounds[i]
            val b = bounds[j]
            val l = maxOf(a.left, b.left)
            val t = maxOf(a.top, b.top)
            val r = minOf(a.right, b.right)
            val btm = minOf(a.bottom, b.bottom)
            if (l > r || t > btm) continue
            var hit = false
            var y = t
            while (!hit && y <= btm) {
                var x = l
                while (x <= r) {
                    if (visible[i].shape.contains(x, y, w, h) && visible[j].shape.contains(x, y, w, h)) {
                        hit = true
                        break
                    }
                    x += stepPx
                }
                y += stepPx
            }
            if (hit) {
                result += visible[i].id
                result += visible[j].id
            }
        }
    }
    return result
}
