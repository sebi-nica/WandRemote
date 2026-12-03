package com.example.wandremote.ui.screens.touchpad

import android.os.SystemClock
import android.view.KeyEvent
import android.view.OrientationEventListener
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.wandremote.WandViewModel
import com.example.wandremote.network.ConnectionState
import com.example.wandremote.sensors.VolumeKeys
import com.example.wandremote.shared.MouseButton
import com.example.wandremote.shared.Packet
import com.example.wandremote.shared.RemoteKey
import com.example.wandremote.shared.RemoteMode
import com.example.wandremote.touchpad.PadRotation
import com.example.wandremote.touchpad.TouchpadGestures
import com.example.wandremote.touchpad.TouchpadOutput
import kotlinx.coroutines.delay
import kotlin.math.hypot

private val GRID_STEP = 28.dp
private val PLUS_ARM = 3.dp
private val FINGER_RADIUS = 22.dp
private val SYMBOL_MARGIN = 30.dp
private val SYMBOL_TOUCH_RADIUS = 28.dp

/**
 * A laptop-style touchpad (see [TouchpadGestures] for the gestures). Only the pad follows how the phone is held
 * (portrait or landscape, read from the accelerometer); the app around it never rotates. The phone symbol always sits
 * in the screen's top-right corner (as seen in portrait) and shows the pad's orientation; tap it to lock the
 * orientation (it lights up).
 * Every finger on the pad gets a circle under it.
 */
@Composable
fun TouchpadScreen(vm: WandViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings by vm.settings.collectAsState()
    val connection by vm.connectionState.collectAsState()
    val isConnected = connection !is ConnectionState.Disconnected

    val speed by rememberUpdatedState(settings.touchpadSpeed)
    val gestures = remember(vm) {
        TouchpadGestures(
            out = object : TouchpadOutput {
                override fun move(dx: Float, dy: Float) = vm.output.send(Packet.Move(dx, dy))
                override fun button(button: MouseButton, pressed: Boolean) = vm.output.send(Packet.Button(button, pressed))
                override fun scroll(dx: Float, dy: Float) = vm.output.send(Packet.Scroll(dx, dy))
                override fun zoom(amount: Float) = vm.output.send(Packet.Zoom(amount))
                override fun key(key: RemoteKey, pressed: Boolean) = vm.output.send(Packet.Key(key, pressed))
                override fun clicked() = vm.haptics.tick(view)
            },
            speed = { speed },
        )
    }

    // Orientation: `target` follows the phone (unless locked); `rotation` is what the pad uses, and only changes
    // while no finger is down, so a gesture is never turned halfway through.
    var locked by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(PadRotation.R0) }
    var rotation by remember { mutableStateOf(PadRotation.R0) }
    val fingers = remember { mutableStateMapOf<Long, Offset>() } // screen px, for the finger circles

    val listener = remember(context) {
        object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (locked) return
                target = PadRotation.follow(target, orientation)
                if (fingers.isEmpty()) rotation = target
            }
        }
    }

    // Mouse buttons held with the volume keys; released if the screen goes away before the key comes back up.
    val volumeHeld = remember { mutableSetOf<MouseButton>() }
    fun releaseVolumeButtons() {
        volumeHeld.forEach { vm.output.send(Packet.Button(it, false)) }
        volumeHeld.clear()
    }

    LifecycleResumeEffect(vm) {
        vm.setMode(RemoteMode.POINTER) // e.g. pinch = zoom the app under the cursor, not the PC's 3D viewer
        if (listener.canDetectOrientation()) listener.enable()
        onPauseOrDispose {
            listener.disable()
            gestures.onCancel()
            fingers.clear()
            releaseVolumeButtons()
        }
    }

    // Volume keys click here too, like on the Pointer screen.
    DisposableEffect(isConnected) {
        val uninstall = if (!isConnected) null else VolumeKeys.install { code, pressed ->
            val button = if (code == KeyEvent.KEYCODE_VOLUME_UP) MouseButton.RIGHT else MouseButton.LEFT
            vm.output.send(Packet.Button(button, pressed))
            if (pressed) volumeHeld += button else volumeHeld -= button
            if (pressed) vm.haptics.pulse(20)
        }
        onDispose {
            uninstall?.invoke()
            releaseVolumeButtons()
        }
    }

    // Delayed tap clicks and scroll momentum need a clock while they're pending (only while on screen).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(gestures, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (gestures.needsTicks) gestures.tick(SystemClock.uptimeMillis())
                delay(8)
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val plusColor = scheme.onSurface.copy(alpha = 0.10f)
    val fingerColor = scheme.primary

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(gestures) {
                val symbolTouch = SYMBOL_TOUCH_RADIUS.toPx()
                var lockFinger: Long? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        for (c in event.changes) {
                            val id = c.id.value
                            val t = c.uptimeMillis
                            when {
                                c.changedToDown() -> {
                                    if (fingers.isEmpty()) {
                                        rotation = target
                                        val s = symbolCenter(w, SYMBOL_MARGIN.toPx())
                                        if (hypot(c.position.x - s.x, c.position.y - s.y) <= symbolTouch) {
                                            lockFinger = id
                                            c.consume()
                                            continue
                                        }
                                    }
                                    fingers[id] = c.position
                                    val (ux, uy) = rotation.toUser(c.position.x, c.position.y, w, h)
                                    gestures.onDown(id, ux / density, uy / density, t)
                                }
                                c.changedToUp() -> {
                                    if (id == lockFinger) {
                                        lockFinger = null
                                        locked = !locked
                                        if (!locked) rotation = target
                                        vm.haptics.pulse(20)
                                    } else if (fingers.remove(id) != null) {
                                        gestures.onUp(id, t)
                                    }
                                }
                                c.pressed && c.positionChanged() && id in fingers -> {
                                    fingers[id] = c.position
                                    val (ux, uy) = rotation.toUser(c.position.x, c.position.y, w, h)
                                    gestures.onMove(id, ux / density, uy / density, t)
                                }
                            }
                            c.consume()
                        }
                    }
                }
            },
    ) {
        drawPlusGrid(plusColor)
        for (p in fingers.values) {
            drawCircle(fingerColor.copy(alpha = 0.16f), FINGER_RADIUS.toPx(), p)
            drawCircle(fingerColor.copy(alpha = 0.55f), FINGER_RADIUS.toPx(), p, style = Stroke(2.dp.toPx()))
        }
        drawPhoneSymbol(
            center = symbolCenter(size.width, SYMBOL_MARGIN.toPx()),
            rotation = rotation,
            locked = locked,
            on = scheme.primary,
            onContent = scheme.onPrimary,
            off = scheme.onSurfaceVariant,
        )
    }
}

/** The screen's top-right corner (as seen in portrait), whatever way the pad is turned. */
private fun symbolCenter(w: Float, margin: Float): Offset = Offset(w - margin, margin)

/** Faint "+" marks on a square grid, centered on the pad. */
private fun DrawScope.drawPlusGrid(color: Color) {
    val step = GRID_STEP.toPx()
    val arm = PLUS_ARM.toPx()
    val stroke = 1.dp.toPx()
    val x0 = (size.width % step) / 2f + step / 2f
    val y0 = (size.height % step) / 2f + step / 2f
    var y = y0
    while (y < size.height) {
        var x = x0
        while (x < size.width) {
            drawLine(color, Offset(x - arm, y), Offset(x + arm, y), stroke)
            drawLine(color, Offset(x, y - arm), Offset(x, y + arm), stroke)
            x += step
        }
        y += step
    }
}

/**
 * A small outline of the phone as the user holds it, with an arrow pointing where the pad's "up" is. Unlocked, the
 * arrow always points up for the user; locked, the pad keeps its orientation, so the arrow turns with the phone.
 * Locked: drawn on a lit disc, with a small padlock.
 */
private fun DrawScope.drawPhoneSymbol(
    center: Offset,
    rotation: PadRotation,
    locked: Boolean,
    on: Color,
    onContent: Color,
    off: Color,
) {
    val ink = if (locked) onContent else off.copy(alpha = 0.7f)
    if (locked) drawCircle(on, 20.dp.toPx(), center)
    val stroke = 1.8.dp.toPx()
    // The outline is in the phone's own frame (it always looks like the real phone); the dash is its top edge.
    val pw = 14.dp.toPx()
    val ph = 22.dp.toPx()
    val topLeft = Offset(center.x - pw / 2f, center.y - ph / 2f)
    drawRoundRect(ink, topLeft, Size(pw, ph), CornerRadius(3.dp.toPx()), style = Stroke(stroke))
    drawLine(ink, Offset(center.x - 2.dp.toPx(), topLeft.y + 3.dp.toPx()), Offset(center.x + 2.dp.toPx(), topLeft.y + 3.dp.toPx()), stroke, StrokeCap.Round)
    // The arrow is in the pad's frame: rotating the canvas by -rotation makes "up" the pad's up.
    rotate(-rotation.degrees.toFloat(), center) {
        val a = 4.dp.toPx()
        drawLine(ink, Offset(center.x, center.y + a), Offset(center.x, center.y - a), stroke, StrokeCap.Round)
        drawLine(ink, Offset(center.x - a * 0.8f, center.y - a * 0.2f), Offset(center.x, center.y - a), stroke, StrokeCap.Round)
        drawLine(ink, Offset(center.x + a * 0.8f, center.y - a * 0.2f), Offset(center.x, center.y - a), stroke, StrokeCap.Round)
        if (locked) {
            // Tiny padlock at the disc's lower right, upright for the pad.
            val lc = Offset(center.x + 11.dp.toPx(), center.y + 11.dp.toPx())
            drawCircle(on, 6.5.dp.toPx(), lc)
            drawRoundRect(onContent, Offset(lc.x - 3.dp.toPx(), lc.y - 1.dp.toPx()), Size(6.dp.toPx(), 4.5.dp.toPx()), CornerRadius(1.dp.toPx()))
            drawArc(onContent, 180f, 180f, false, Offset(lc.x - 2.dp.toPx(), lc.y - 4.dp.toPx()), Size(4.dp.toPx(), 6.dp.toPx()), style = Stroke(1.2.dp.toPx()))
        }
    }
}
