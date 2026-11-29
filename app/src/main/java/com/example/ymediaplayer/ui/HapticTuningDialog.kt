package com.example.ymediaplayer.ui

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ymediaplayer.player.currentHapticRoute
import com.example.ymediaplayer.player.HapticTuning
import kotlin.math.roundToInt

@Composable
internal fun rememberHapticRoute(manager: AudioManager): String {
    var route by remember(manager) { mutableStateOf(currentHapticRoute(manager)) }
    DisposableEffect(manager) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) { route = currentHapticRoute(manager) }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) { route = currentHapticRoute(manager) }
        }
        manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterAudioDeviceCallback(callback) }
    }
    return route
}

@Composable
internal fun HapticTuningDialog(
    route: String,
    initialStrength: Float,
    initialOffsetMs: Long,
    onApply: (Float, Long) -> Unit,
    onDismiss: () -> Unit,
    mediaLabel: String = "video",
    defaultOffsetMs: Long = 0L,
    initialTuning: HapticTuning = HapticTuning(strength = initialStrength, syncMs = initialOffsetMs),
    onTuningChanged: ((HapticTuning) -> Unit)? = null
) {
    var strength by remember(route) { mutableFloatStateOf(initialStrength) }
    var offset by remember(route) { mutableLongStateOf(initialOffsetMs) }
    var tuning by remember(route) { mutableStateOf(initialTuning) }
    fun change(next: HapticTuning) {
        tuning = next.bounded()
        strength = tuning.strength; offset = tuning.syncMs
        onTuningChanged?.invoke(tuning)
    }
    fun save() {
        if (onTuningChanged != null) change(tuning.copy(strength = strength, syncMs = offset))
        else onApply(strength, offset)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Haptic tuning") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(when (route) { "bluetooth" -> "Bluetooth earphones"; "headphones" -> "Wired headphones"; else -> "Phone speaker" })
                Text("Intensity follows the audio automatically. Adjust its overall strength here.")
                if (onTuningChanged != null) {
                    Text("Ticks, taps, punches, rumble, swells and grain follow the sound.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Subtle", "Balanced", "Cinematic").forEach { name ->
                            TextButton(onClick = { change(HapticTuning.preset(name).copy(syncMs = offset)) }) { Text(name) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Clicks and punches")
                        Switch(tuning.impacts, { change(tuning.copy(impacts = it)) },
                            Modifier.semantics { contentDescription = "Clicks and punches" })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Rumble, swells and grain")
                        Switch(tuning.textures, { change(tuning.copy(textures = it)) },
                            Modifier.semantics { contentDescription = "Rumble, swells and grain" })
                    }
                    Text("Impact strength: ${(tuning.impactStrength * 100).roundToInt()}%")
                    Slider(tuning.impactStrength, { change(tuning.copy(impactStrength = it)) },
                        Modifier.semantics { contentDescription = "Impact strength" }, valueRange = 0f..1.5f)
                    Text("Texture strength: ${(tuning.textureStrength * 100).roundToInt()}%")
                    Slider(tuning.textureStrength, { change(tuning.copy(textureStrength = it)) },
                        Modifier.semantics { contentDescription = "Texture strength" }, valueRange = 0f..1.5f)
                    Text("Texture detail: ${(tuning.detail * 100).roundToInt()}%")
                    Slider(tuning.detail, { change(tuning.copy(detail = it)) }, Modifier.semantics { contentDescription = "Texture detail" })
                    Text("Dynamic range: gentle to punchy")
                    Slider(tuning.dynamics, { change(tuning.copy(dynamics = it)) }, Modifier.semantics { contentDescription = "Dynamic range" })
                    Text("Sensitivity: ${(tuning.sensitivity * 100).roundToInt()}%")
                    Slider(tuning.sensitivity, { change(tuning.copy(sensitivity = it)) },
                        Modifier.semantics { contentDescription = "Sensitivity" }, valueRange = 0.5f..1.5f)
                }
                Text("Strength: ${(strength * 100).roundToInt()}%")
                Slider(value = strength, onValueChange = { strength = it }, valueRange = 0.25f..1.5f,
                    onValueChangeFinished = { save() })
                Text("Sync: ${if (offset > 0) "+" else ""}$offset ms")
                Text("Negative: vibration earlier. Positive: vibration later. Tune while your $mediaLabel plays.")
                Slider(value = offset.toFloat(), onValueChange = { offset = ((it / 5).roundToInt() * 5).toLong() },
                    valueRange = -250f..250f, steps = 99,
                    onValueChangeFinished = { save() })
                Text("Saved separately for Bluetooth, wired headphones and speakers.")
            }
        },
        confirmButton = { TextButton(onClick = { save(); onDismiss() }) { Text("Done") } },
        dismissButton = { TextButton(onClick = {
            strength = 1f; offset = defaultOffsetMs
            tuning = HapticTuning(syncMs = defaultOffsetMs); save()
        }) { Text("Reset") } }
    )
}
