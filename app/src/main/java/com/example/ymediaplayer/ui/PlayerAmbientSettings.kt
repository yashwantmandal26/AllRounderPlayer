package com.example.ymediaplayer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun PlayerAmbientSettings(
    ambientMode: VideoAmbientMode,
    intensity: Float,
    spread: Float,
    saturation: Float = 1.0f,
    batterySaver: Boolean,
    onModeSelect: (VideoAmbientMode) -> Unit,
    onIntensity: (Float) -> Unit,
    onSpread: (Float) -> Unit,
    onSaturation: (Float) -> Unit = {},
    onBatterySaver: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val enabled = ambientMode != VideoAmbientMode.OFF
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ambient lighting") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Mode", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoAmbientMode.entries.forEach { mode ->
                    val selected = mode == ambientMode
                    FilterChip(
                        selected = selected,
                        onClick = { onModeSelect(mode) },
                        label = { Text(mode.shortLabel) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text("Intensity · ${(intensity * 100).toInt()}%")
            AppSlider(
                value = intensity,
                onValueChange = onIntensity,
                valueRange = 0.2f..2.0f,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = "Ambient intensity" }
            )
            Text("Edge reflection · ${(spread * 100).toInt()}%")
            AppSlider(
                value = spread,
                onValueChange = onSpread,
                valueRange = 0.2f..1.5f,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = "Ambient spread" }
            )
            Text("Saturation · ${(saturation * 100).toInt()}%")
            AppSlider(
                value = saturation,
                onValueChange = onSaturation,
                valueRange = 0.4f..2.5f,
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = "Ambient saturation" }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Battery saver")
                    Text("Lower capture rate. Paused video keeps its last color.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(batterySaver, onBatterySaver)
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } })
}
