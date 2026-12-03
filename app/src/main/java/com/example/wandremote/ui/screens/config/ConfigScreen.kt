package com.example.wandremote.ui.screens.config

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.wandremote.WandViewModel
import com.example.wandremote.network.ConnectionState
import com.example.wandremote.settings.AppSettings
import com.example.wandremote.ui.components.LabeledSlider
import com.example.wandremote.ui.components.SectionCard
import kotlin.math.roundToInt

/**
 * Pointer tuning. Ranges are shown as the hand turn they take, so the numbers mean something physical. The sensor
 * tools (calibration, live readings) open from here too.
 */
@Composable
fun ConfigScreen(vm: WandViewModel, onOpenCalibration: () -> Unit, onOpenSensorDebug: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val connection by vm.connectionState.collectAsState()
    val pcScreen by vm.pcScreen.collectAsState()
    val pcAspect by vm.pcAspect.collectAsState()
    val aspect = if (pcScreen != null) pcAspect else null
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard("Cursor") {
            val range = settings.pointerRangeDeg.roundToInt()
            LabeledSlider(
                "Cursor range: $range°", range.toFloat(),
                { v -> vm.updateSettings { copy(pointerRangeDeg = v.roundToInt().toFloat()) } },
                valueRange = AppSettings.POINTER_RANGE_DEG_RANGE,
                valueText = { "" },
            )
            Hint(rangeHint("move the cursor", range, aspect, slowly = true))
            if (connection is ConnectionState.ConnectedBluetooth) {
                Hint("As a Bluetooth mouse, Windows' own pointer speed setting changes this too.")
            }

            val fast = settings.fastPointerRangeDeg().roundToInt()
            LabeledSlider(
                "Acceleration", settings.acceleration,
                { v -> vm.updateSettings { copy(acceleration = v) } },
                valueRange = AppSettings.ACCELERATION_RANGE,
                valueText = { if (it <= 0.005f) "Off" else "quick turn: $fast°" },
            )
            Hint(
                if (settings.acceleration <= 0.005f) {
                    "The cursor goes the same distance however fast you turn."
                } else {
                    "Turn faster and the cursor goes further: a quick turn (about 180° per second) crosses the " +
                        "screen in only $fast°, so you can cross it fast and still aim precisely when slow."
                },
            )

            LabeledSlider(
                "Smoothing", settings.smoothing,
                { v -> vm.updateSettings { copy(smoothing = v) } },
                valueRange = AppSettings.SMOOTHING_RANGE,
                valueText = { "${(it * 100).roundToInt()}%" },
            )
            Hint("More smoothing hides hand tremor but makes the cursor lag a little.")
            LabeledSlider(
                "Dead zone", settings.deadZone,
                { v -> vm.updateSettings { copy(deadZone = v) } },
                valueRange = AppSettings.DEAD_ZONE_RANGE,
                valueText = { "%.1f°/s".format(Math.toDegrees(it.toDouble())) },
            )
            Hint("Turns slower than this are ignored, so the cursor stays still while you hold the phone still.")
        }

        SectionCard("Touchpad") {
            LabeledSlider(
                "Touchpad speed", settings.touchpadSpeed,
                { v -> vm.updateSettings { copy(touchpadSpeed = v) } },
                valueRange = AppSettings.TOUCHPAD_SPEED_RANGE,
                valueText = { "%.1f×".format(it) },
            )
            Hint("How far the cursor moves per swipe on the Touchpad tab. Quick swipes always go further.")
        }

        SectionCard("Laser") {
            val range = settings.laserRangeDeg.roundToInt()
            LabeledSlider(
                "Laser range: $range°", range.toFloat(),
                { v -> vm.updateSettings { copy(laserRangeDeg = v.roundToInt().toFloat()) } },
                valueRange = AppSettings.LASER_RANGE_DEG_RANGE,
                valueText = { "" },
            )
            Hint(rangeHint("sweep the laser", range, aspect, slowly = false))
        }

        SectionCard("Scroll knob") {
            LabeledSlider(
                "Scroll speed", settings.scrollDegreesPerNotch,
                { v -> vm.updateSettings { copy(scrollDegreesPerNotch = v) } },
                valueRange = AppSettings.DEGREES_PER_NOTCH_RANGE,
                valueText = { "%.0f° per notch".format(it) },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Invert scroll direction", Modifier.weight(1f))
                Switch(
                    checked = settings.invertScroll,
                    onCheckedChange = { v -> vm.updateSettings { copy(invertScroll = v) } },
                )
            }
        }

        SectionCard("Sensors") {
            LinkRow(Icons.Outlined.Explore, "Calibration", "Measure gyroscope drift, check the compass.", onOpenCalibration)
            LinkRow(Icons.Outlined.Sensors, "Sensor debug", "Live readings and graphs of every sensor.", onOpenSensorDebug)
        }

        OutlinedButton(
            onClick = { vm.updateSettings { withDefaultTuning() } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Reset to defaults") }
        Text(
            "Button layout: Pointer tab, ⋮ → Edit layout.",
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
    }
}

/** A tappable row that opens another screen. */
@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * "Turn your hand N° to <action> from the left edge of the screen to the right edge[, and M° from top to bottom]."
 * The vertical part needs the PC screen [aspect] (height / width), known once the PC app has reported it.
 */
internal fun rangeHint(action: String, rangeDeg: Int, aspect: Float?, slowly: Boolean): String {
    val turn = if (slowly) "Turn your hand $rangeDeg° (slowly)" else "Turn your hand $rangeDeg°"
    val horizontal = "$turn to $action from the left edge of the screen to the right edge"
    if (aspect == null) return "$horizontal."
    return "$horizontal, and ${(rangeDeg * aspect).roundToInt()}° from top to bottom."
}
