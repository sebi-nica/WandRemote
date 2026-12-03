package com.example.wandremote.ui.screens.pointer

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.wandremote.WandViewModel
import com.example.wandremote.network.ConnectionState
import com.example.wandremote.network.companionConnected
import com.example.wandremote.sensors.SensorHub
import com.example.wandremote.sensors.VolumeKeys
import com.example.wandremote.shared.MouseButton
import com.example.wandremote.shared.Packet
import com.example.wandremote.shared.RemoteKey
import com.example.wandremote.shared.RemoteMode
import com.example.wandremote.ui.screens.pointer.layout.ControlId
import com.example.wandremote.ui.screens.pointer.layout.DefaultLayouts
import com.example.wandremote.ui.screens.pointer.layout.freeSpot
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val EDGE_PADDING = 12.dp

/** Fraction of the content width the status text may use, and the room it needs at that width. */
private const val STATUS_WIDTH_FRACTION = 0.9f
private val STATUS_WIDE_HEIGHT = 52.dp

/** Narrower, taller block for the status text when no full-width strip is free. */
private const val STATUS_NARROW_FRACTION = 0.55f
private val STATUS_NARROW_HEIGHT = 84.dp

private fun keyFor(id: ControlId): RemoteKey? = when (id) {
    ControlId.ARROW_LEFT -> RemoteKey.LEFT
    ControlId.ARROW_RIGHT -> RemoteKey.RIGHT
    ControlId.ARROW_UP -> RemoteKey.UP
    ControlId.ARROW_DOWN -> RemoteKey.DOWN
    else -> null
}

/**
 * Main screen: gyro cursor with a clutch toggle, scroll knob, click ring, arrow keys and a hold-for-laser button.
 * The button arrangement comes from a [com.example.wandremote.ui.screens.pointer.layout.PointerLayout]; this
 * function only binds behavior to each [ControlId].
 */
@Composable
fun PointerScreen(vm: WandViewModel) {
    val view = LocalView.current
    val settings by vm.settings.collectAsState()
    val haptics = vm.haptics
    val connection by vm.connectionState.collectAsState()
    val laserHeld by vm.laser.laserHeld.collectAsState()
    val customLayout by vm.customLayout.collectAsState()
    val editing by vm.editingLayout.collectAsState()
    val isConnected = connection.companionConnected || connection is ConnectionState.ConnectedBluetooth
    val bluetooth = connection is ConnectionState.ConnectedBluetooth

    var movementOn by remember { mutableStateOf(false) }
    var leftDown by remember { mutableStateOf(false) }
    var rightDown by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<SensorHub.PointerSession?>(null) }
    val keysDown = remember { mutableSetOf<RemoteKey>() }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun notify(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    fun setButton(button: MouseButton, pressed: Boolean) {
        val left = button == MouseButton.LEFT
        if ((if (left) leftDown else rightDown) == pressed) return
        if (left) leftDown = pressed else rightDown = pressed
        vm.output.send(Packet.Button(button, pressed))
        if (pressed) haptics.pulse(20)
    }

    fun setKey(key: RemoteKey, pressed: Boolean) {
        if (pressed == (key in keysDown)) return
        if (pressed) keysDown.add(key) else keysDown.remove(key)
        vm.output.send(Packet.Key(key, pressed))
        if (pressed) haptics.pulse(12)
    }

    fun setMovement(on: Boolean) {
        movementOn = on
        session?.movementEnabled = on
    }

    // Gyro (and the laser's aim sensor) only while this screen is resumed. Movement always starts OFF.
    LifecycleResumeEffect(vm, bluetooth) {
        setMovement(false)
        vm.setMode(RemoteMode.POINTER)
        session = vm.sensors.openPointer(onMove = { dx, dy -> vm.output.send(Packet.Move(dx, dy)) })
        if (!bluetooth) vm.laser.start()
        onPauseOrDispose {
            vm.laser.stop()
            session?.close()
            session = null
            movementOn = false
            // Never leave a button or key stuck down on the PC.
            setButton(MouseButton.LEFT, false)
            setButton(MouseButton.RIGHT, false)
            for (key in keysDown.toList()) setKey(key, false)
        }
    }

    // Volume keys act as clicks only while connected and on this screen (and not while editing the layout).
    DisposableEffect(isConnected, editing) {
        val uninstall = if (isConnected && !editing) {
            VolumeKeys.install { code, pressed ->
                setButton(if (code == KeyEvent.KEYCODE_VOLUME_UP) MouseButton.RIGHT else MouseButton.LEFT, pressed)
            }
        } else {
            null
        }
        onDispose { uninstall?.invoke() }
    }

    fun pressLaser() {
        when {
            bluetooth -> notify("The laser needs the PC app (Wi-Fi or Bluetooth link)")
            !vm.laser.hasAimSensor -> notify("This phone has no rotation sensor for the laser")
            else -> {
                setMovement(false) // touching the laser always turns the cursor off, and it stays off
                if (vm.laser.setHeld(true)) haptics.pulse(20)
            }
        }
    }

    // Voice typing: Android's speech recognizer (its own dialog, so no microphone permission is needed here);
    // whatever it hears is typed on the PC.
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        if (result.resultCode == Activity.RESULT_OK && text.isNotEmpty()) {
            vm.typeText(text)
            notify("Typed: $text")
        }
    }

    fun startVoiceTyping() {
        if (!isConnected) {
            notify("Connect to a PC first")
            return
        }
        haptics.pulse(15)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to type on the PC")
        try {
            speech.launch(intent)
        } catch (e: ActivityNotFoundException) {
            notify("No speech recognition on this phone")
        }
    }

    val onPress by rememberUpdatedState<(ControlId) -> Unit> { id ->
        when (id) {
            ControlId.LEFT_CLICK -> setButton(MouseButton.LEFT, true)
            ControlId.RIGHT_CLICK -> setButton(MouseButton.RIGHT, true)
            ControlId.ARROW_LEFT, ControlId.ARROW_RIGHT, ControlId.ARROW_UP, ControlId.ARROW_DOWN ->
                keyFor(id)?.let { setKey(it, true) }
            ControlId.LASER -> pressLaser()
            ControlId.KNOB, ControlId.MOVE_TOGGLE, ControlId.VOICE -> Unit
        }
    }
    val onRelease by rememberUpdatedState<(ControlId, Boolean) -> Unit> { id, inside ->
        when (id) {
            ControlId.LEFT_CLICK -> setButton(MouseButton.LEFT, false)
            ControlId.RIGHT_CLICK -> setButton(MouseButton.RIGHT, false)
            ControlId.ARROW_LEFT, ControlId.ARROW_RIGHT, ControlId.ARROW_UP, ControlId.ARROW_DOWN ->
                keyFor(id)?.let { setKey(it, false) }
            ControlId.LASER -> vm.laser.setHeld(false)
            ControlId.MOVE_TOGGLE -> if (inside) {
                setMovement(!movementOn)
                haptics.pulse(15)
            }
            ControlId.VOICE -> if (inside) startVoiceTyping()
            ControlId.KNOB -> Unit
        }
    }
    val invertScroll = settings.invertScroll
    val degreesPerNotch = settings.scrollDegreesPerNotch
    val onKnobTurn by rememberUpdatedState<(Float) -> Unit> { deltaDeg ->
        val notches = deltaDeg / degreesPerNotch
        vm.output.send(Packet.Scroll(0f, if (invertScroll) -notches else notches))
    }
    val onKnobNotch by rememberUpdatedState<() -> Unit> { haptics.tick(view) }

    val scheme = MaterialTheme.colorScheme

    // Entering edit mode: the cursor stops and the laser can't be held (the controls aren't there to press).
    LaunchedEffect(editing) {
        if (editing) {
            setMovement(false)
            vm.laser.setHeld(false)
        }
    }
    // Leaving the screen (another tab or menu entry) while editing = cancel.
    DisposableEffect(Unit) { onDispose { vm.setEditingLayout(false) } }

    BoxWithConstraints(Modifier.fillMaxSize().padding(EDGE_PADDING)) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val aspect = hPx / wPx
        val layout = remember(aspect, settings.leftHanded, customLayout) {
            val default = DefaultLayouts.forScreen(aspect, flipped = settings.leftHanded)
            customLayout?.withMissingFrom(default) ?: default
        }

        if (editing) {
            PointerLayoutEditor(
                initial = layout,
                initialFlipped = settings.leftHanded,
                degreesPerNotch = settings.scrollDegreesPerNotch,
                onDone = { edited, flipped ->
                    vm.saveLayout(edited, flipped)
                    vm.setEditingLayout(false)
                },
                onCancel = { vm.setEditingLayout(false) },
                onHaptic = { haptics.tick(view) },
            )
            return@BoxWithConstraints
        }

        val active = buildSet {
            if (movementOn) add(ControlId.MOVE_TOGGLE)
            if (laserHeld) add(ControlId.LASER)
        }
        val disabled = if (bluetooth) setOf(ControlId.LASER) else emptySet()
        val visuals = ControlsVisuals(active = active, disabled = disabled)

        PointerControls(
            layout = layout,
            visuals = visuals,
            degreesPerNotch = degreesPerNotch,
            onPress = { onPress(it) },
            onRelease = { id, inside -> onRelease(id, inside) },
            onKnobTurn = { onKnobTurn(it) },
            onKnobNotch = { onKnobNotch() },
        )

        // Status text: in the first free spot from the top (a custom layout may use the top strip). If the buttons
        // leave no room anywhere, it goes on top of them at the top, on a translucent backing so it stays readable.
        val statusSpot = remember(layout, wPx, hPx) {
            with(density) {
                layout.freeSpot(
                    sizes = listOf(
                        wPx * STATUS_WIDTH_FRACTION to STATUS_WIDE_HEIGHT.toPx(),
                        wPx * STATUS_NARROW_FRACTION to STATUS_NARROW_HEIGHT.toPx(),
                    ),
                    w = wPx,
                    h = hPx,
                    rowStepPx = 8.dp.toPx(),
                )
            }
        }
        val statusModifier = if (statusSpot != null) {
            Modifier
                .offset { IntOffset(statusSpot.left.roundToInt(), statusSpot.top.roundToInt()) }
                .width(with(density) { (statusSpot.right - statusSpot.left).toDp() })
        } else {
            Modifier
                .align(Alignment.TopStart)
                .width(maxWidth * STATUS_WIDTH_FRACTION)
                .background(scheme.surface.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                .padding(4.dp)
        }
        Column(statusModifier) {
            Text(
                if (movementOn) "Movement ON" else "Movement OFF",
                style = MaterialTheme.typography.titleMedium,
                color = if (movementOn) scheme.primary else scheme.onSurfaceVariant,
            )
            val hint = when {
                connection is ConnectionState.Disconnected -> "Not connected"
                bluetooth -> "Bluetooth mouse: laser unavailable, connect to the PC app"
                else -> "Volume down = left click, volume up = right click"
            }
            Text(hint, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.Center))
    }
}
