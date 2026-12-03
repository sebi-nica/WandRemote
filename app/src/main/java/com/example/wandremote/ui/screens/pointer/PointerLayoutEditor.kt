package com.example.wandremote.ui.screens.pointer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.wandremote.ui.components.LabeledSlider
import com.example.wandremote.ui.screens.pointer.layout.ControlId
import com.example.wandremote.ui.screens.pointer.layout.ControlShape
import com.example.wandremote.ui.screens.pointer.layout.ControlSpec
import com.example.wandremote.ui.screens.pointer.layout.DefaultLayouts
import com.example.wandremote.ui.screens.pointer.layout.EditLimits
import com.example.wandremote.ui.screens.pointer.layout.PointerLayout
import com.example.wandremote.ui.screens.pointer.layout.ShapeKind
import com.example.wandremote.ui.screens.pointer.layout.centerPx
import com.example.wandremote.ui.screens.pointer.layout.converted
import com.example.wandremote.ui.screens.pointer.layout.kind
import com.example.wandremote.ui.screens.pointer.layout.overlappingIds
import com.example.wandremote.ui.screens.pointer.layout.params
import com.example.wandremote.ui.screens.pointer.layout.snapped
import com.example.wandremote.ui.screens.pointer.layout.translatedPx
import com.example.wandremote.ui.screens.pointer.layout.withParams
import com.example.wandremote.ui.screens.pointer.layout.withRadius
import kotlin.math.roundToInt

/** How close (to a line-up or an edge) a dragged control must come to snap. */
private val SNAP_DISTANCE = 10.dp

/** Undo steps kept. */
private const val MAX_UNDO = 50

/** Controls the user may not hide: without the movement toggle the cursor could never be switched on. */
private val CANNOT_HIDE = setOf(ControlId.MOVE_TOGGLE)

/**
 * In-place editor for the Pointer layout: the real controls are drawn exactly as on the Pointer screen.
 * Drag a control to move it (it snaps into line with other controls' centers, the middle of the screen and the
 * screen edges), tap one to select it; the panel (top or bottom, away from the selection) changes its
 * shape and size, hides it, brings hidden controls back, flips the whole layout, resets it, cancels or saves.
 *
 * [onDone] gets the new layout, or null when it equals the default layout (so the default keeps adapting to the
 * screen), and whether it ended up flipped. Nothing is saved until Done; Back = [onCancel].
 */
@Composable
internal fun PointerLayoutEditor(
    initial: PointerLayout,
    initialFlipped: Boolean,
    degreesPerNotch: Float,
    onDone: (layout: PointerLayout?, flipped: Boolean) -> Unit,
    onCancel: () -> Unit,
    /** Light feedback when a control is picked up or snaps into line. */
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf(initial) }
    var guides by remember { mutableStateOf<Pair<Float?, Float?>>(null to null) }
    var flipped by remember { mutableStateOf(initialFlipped) }
    var selected by remember { mutableStateOf<ControlId?>(null) }

    // Undo history: the state before each change. Changes with the same key in a row (one slider being dragged,
    // one finger drag) are a single step; a null key is always its own step.
    val history = remember { mutableStateListOf<Pair<PointerLayout, Boolean>>() }
    var lastKey by remember { mutableStateOf<Any?>(null) }
    fun record(key: Any?) {
        if (key != null && key == lastKey) return
        history.add(draft to flipped)
        if (history.size > MAX_UNDO) history.removeAt(0)
        lastKey = key ?: Any()
    }
    fun undo() {
        val (layout, wasFlipped) = history.removeAt(history.lastIndex)
        draft = layout
        flipped = wasFlipped
        lastKey = null
        if (selected?.let { layout[it]?.visible } != true) selected = null
    }

    val drawing = rememberControlDrawing()
    val scheme = MaterialTheme.colorScheme

    BackHandler(onBack = onCancel)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val aspect = h / w
        val overlapping = remember(draft, w, h) { draft.overlappingIds(w, h) }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val cw = size.width.toFloat()
                        val ch = size.height.toFloat()
                        val hit = draft.hitTest(down.position.x, down.position.y, cw, ch)
                        selected = hit
                        if (hit == null) return@awaitEachGesture
                        draft = draft.toFront(hit)
                        onHaptic()
                        down.consume()
                        val snapPx = SNAP_DISTANCE.toPx()
                        // The finger moves the unsnapped shape; what's shown is that shape snapped, so a snap
                        // never sticks: drag further than the threshold and the control lets go.
                        var raw = draft[hit]?.shape ?: return@awaitEachGesture
                        val dragKey = Any()
                        try {
                            drag(down.id) { change ->
                                record(dragKey)
                                val spec = draft[hit] ?: return@drag
                                val d = change.positionChange()
                                raw = raw.translatedPx(d.x, d.y, cw, ch)
                                val others = draft.visibleControls.filter { it.id != hit }.map { it.shape }
                                val snap = raw.snapped(others, cw, ch, snapPx)
                                val g = snap.guideX to snap.guideY
                                val newLine = (g.first != null && g.first != guides.first) ||
                                    (g.second != null && g.second != guides.second)
                                if (newLine) onHaptic() // one tick each time it clicks into a line
                                guides = g
                                draft = draft.replaced(spec.copy(shape = snap.shape))
                                change.consume()
                            }
                        } finally {
                            guides = null to null
                        }
                    }
                },
        ) {
            for (id in overlapping) draft[id]?.let { drawSelection(it.shape, scheme.error) }
            drawLayout(
                draft,
                drawing,
                pressed = emptySet(),
                visuals = ControlsVisuals(active = setOfNotNull(selected)),
                knobAngle = 0f,
                degreesPerNotch = degreesPerNotch,
            )
            selected?.let { id -> draft[id]?.let { drawSelection(it.shape, scheme.primary) } }
            drawGuides(guides, scheme.tertiary)
        }

        // The panel goes to the half of the screen the selected control is NOT in.
        val selectedSpec = selected?.let { draft[it] }
        val panelAtBottom = selectedSpec != null && selectedSpec.shape.centerPx(w, h).y < h / 2f
        Card(
            Modifier
                .align(if (panelAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                .fillMaxWidth()
                .heightIn(max = maxHeight * 0.48f),
            colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh.copy(alpha = 0.97f)),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = {
                        record(null)
                        draft = draft.mirrored()
                        flipped = !flipped
                    }) { Icon(Icons.Default.Flip, contentDescription = "Flip layout") }
                    IconButton(onClick = {
                        record(null)
                        draft = DefaultLayouts.forScreen(aspect, flipped)
                        selected = null
                    }) { Icon(Icons.Default.RestartAlt, contentDescription = "Reset to default") }
                    IconButton(onClick = ::undo, enabled = history.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onCancel) { Text("Cancel") }
                    Button(onClick = {
                        // Order-insensitive: tapping a control brings it to the front, which alone isn't an edit
                        // (the default has no overlaps, so its z-order doesn't matter).
                        val default = DefaultLayouts.forScreen(aspect, flipped)
                        val unchanged = draft.controls.toSet() == default.controls.toSet()
                        onDone(if (unchanged) null else draft, flipped)
                    }) { Text("Done") }
                }

                if (selectedSpec == null) {
                    Text(
                        "Drag a button to move it. Tap one to change its shape and size.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    OverlapNote(overlapping.isNotEmpty())
                    val hidden = draft.controls.filter { !it.visible }
                    if (hidden.isNotEmpty()) {
                        Text("Hidden buttons (tap to show):", style = MaterialTheme.typography.labelMedium)
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (spec in hidden) {
                                AssistChip(
                                    onClick = {
                                        record(null)
                                        draft = draft.replaced(spec.copy(visible = true)).toFront(spec.id)
                                        selected = spec.id
                                    },
                                    label = { Text(spec.id.displayName) },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                )
                            }
                        }
                    }
                } else {
                    ControlEditor(
                        spec = selectedSpec,
                        w = w,
                        h = h,
                        onChange = { spec, key ->
                            record(key)
                            draft = draft.replaced(spec)
                        },
                        onStepEnd = { lastKey = null },
                        onHide = {
                            record(null)
                            draft = draft.replaced(selectedSpec.copy(visible = false))
                            selected = null
                        },
                    )
                    OverlapNote(selectedSpec.id in overlapping)
                }
            }
        }
    }
}

@Composable
private fun OverlapNote(show: Boolean) {
    if (!show) return
    Text(
        "Red outline: these buttons overlap. Where they do, only the one on top reacts.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
    )
}

/** Shape picker, size sliders and Hide for one control. */
@Composable
private fun ControlEditor(
    spec: ControlSpec,
    w: Float,
    h: Float,
    /** The changed control, and an undo key (same key = same undo step; null = a step of its own). */
    onChange: (ControlSpec, Any?) -> Unit,
    /** A slider was let go: its next drag is a new undo step. */
    onStepEnd: () -> Unit,
    onHide: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    fun set(shape: ControlShape, key: Any? = null) = onChange(spec.copy(shape = shape), key)
    fun pct(v: Float) = "${(v * 100).roundToInt()}%"
    fun deg(v: Float) = "${v.roundToInt()}°"

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(spec.id.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (spec.id in CANNOT_HIDE) {
            Text("Can't be hidden", style = MaterialTheme.typography.labelSmall, color = muted)
        } else {
            TextButton(onClick = onHide) { Text("Hide") }
        }
    }

    if (spec.id == ControlId.KNOB) {
        Text("The scroll knob is always round.", style = MaterialTheme.typography.bodySmall, color = muted)
    } else {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (kind in ShapeKind.entries) {
                FilterChip(
                    selected = spec.shape.kind == kind,
                    onClick = { set(spec.shape.converted(kind, w, h)) },
                    label = { Text(kind.displayName) },
                )
            }
        }
    }

    when (val s = spec.shape) {
        is ControlShape.Circle ->
            LabeledSlider("Size", s.r, { set(s.withRadius(it), "${spec.id}/Size") }, valueRange = EditLimits.CIRCLE_RADIUS, valueText = ::pct, onValueChangeFinished = onStepEnd)
        is ControlShape.RoundRect -> {
            val p = s.params(w, h)
            LabeledSlider("Width", p.width, { set(s.withParams(p.copy(width = it), w, h), "${spec.id}/Width") }, valueRange = EditLimits.RECT_SIDE, valueText = ::pct, onValueChangeFinished = onStepEnd)
            LabeledSlider("Height", p.height, { set(s.withParams(p.copy(height = it), w, h), "${spec.id}/Height") }, valueRange = EditLimits.RECT_SIDE, valueText = ::pct, onValueChangeFinished = onStepEnd)
            LabeledSlider("Roundness", p.roundness, { set(s.withParams(p.copy(roundness = it), w, h), "${spec.id}/Roundness") }, valueText = ::pct, onValueChangeFinished = onStepEnd)
        }
        is ControlShape.RingSector -> {
            val p = s.params()
            LabeledSlider("Depth", p.thickness, { set(s.withParams(p.copy(thickness = it), w, h), "${spec.id}/Depth") }, valueRange = EditLimits.SLICE_THICKNESS, valueText = ::pct, onValueChangeFinished = onStepEnd)
            LabeledSlider("Length", p.sweepDeg, { set(s.withParams(p.copy(sweepDeg = it), w, h), "${spec.id}/Length") }, valueRange = EditLimits.SLICE_SWEEP, valueText = ::deg, onValueChangeFinished = onStepEnd)
            LabeledSlider("Curve radius", p.radius, { set(s.withParams(p.copy(radius = it), w, h), "${spec.id}/Curve radius") }, valueRange = EditLimits.SLICE_RADIUS, valueText = ::pct, onValueChangeFinished = onStepEnd)
            LabeledSlider("Rotation", p.rotationDeg, { set(s.withParams(p.copy(rotationDeg = it), w, h), "${spec.id}/Rotation") }, valueRange = 0f..360f, valueText = ::deg, onValueChangeFinished = onStepEnd)
        }
    }
    Text("Sizes are a percentage of the screen width.", style = MaterialTheme.typography.labelSmall, color = muted)
}

/** Snap guide lines across the whole area (x = vertical line, y = horizontal line). */
private fun DrawScope.drawGuides(guides: Pair<Float?, Float?>, color: Color) {
    val stroke = 1.5.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
    guides.first?.let { x -> drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke, pathEffect = dash) }
    guides.second?.let { y -> drawLine(color, Offset(0f, y), Offset(size.width, y), stroke, pathEffect = dash) }
}

/** Dashed outline just outside [shape], marking the selected control. */
private fun DrawScope.drawSelection(shape: ControlShape, color: Color) {
    val w = size.width
    val h = size.height
    val gap = 4.dp.toPx()
    val stroke = Stroke(width = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx())))
    when (shape) {
        is ControlShape.Circle -> drawCircle(color, shape.r * w + gap, Offset(shape.cx * w, shape.cy * h), style = stroke)
        is ControlShape.RoundRect -> {
            val l = shape.left * w - gap
            val t = shape.top * h - gap
            val size = Size((shape.right - shape.left) * w + 2 * gap, (shape.bottom - shape.top) * h + 2 * gap)
            drawRoundRect(color, Offset(l, t), size, CornerRadius(shape.cornerRadius * w + gap), style = stroke)
        }
        is ControlShape.RingSector -> {
            val c = Offset(shape.cx * w, shape.cy * h)
            val outer = shape.outerR * w + gap
            val inner = (shape.innerR * w - gap).coerceAtLeast(0f)
            if (shape.sweepDeg >= 359.5f) {
                drawCircle(color, outer, c, style = stroke)
                if (inner > 0f) drawCircle(color, inner, c, style = stroke)
                return
            }
            val path = Path().apply {
                arcTo(Rect(c, outer), shape.startDeg, shape.sweepDeg, forceMoveTo = true)
                if (inner > 0f) arcTo(Rect(c, inner), shape.startDeg + shape.sweepDeg, -shape.sweepDeg, forceMoveTo = false)
                else lineTo(c.x, c.y)
                close()
            }
            drawPath(path, color, style = stroke)
        }
    }
}
