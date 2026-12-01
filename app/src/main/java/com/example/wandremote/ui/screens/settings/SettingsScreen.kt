package com.example.wandremote.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.wandremote.WandViewModel
import com.example.wandremote.ui.components.LabeledSlider
import com.example.wandremote.ui.components.SectionCard
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: WandViewModel) {
    val settings by vm.settings.collectAsState()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Pointer tuning is in the Config tab.", style = MaterialTheme.typography.bodyMedium, color = muted)

        SectionCard("General") {
            Text(
                "Button layout: on the Pointer tab, open ⋮ → Edit layout to move, reshape, hide or flip the buttons.",
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
            LabeledSlider(
                "Vibration strength", settings.vibrationStrength,
                { v -> vm.updateSettings { copy(vibrationStrength = v) } },
                valueText = { if (it <= 0f) "Off" else "${(it * 100).roundToInt()}%" },
                onValueChangeFinished = { vm.haptics.pulse(30) },
            )
        }
    }
}
