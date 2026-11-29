package com.example.ymediaplayer.ui

import android.content.Context
import android.media.AudioManager
import android.os.Vibrator
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.service.MusicService
import com.example.ymediaplayer.theme.LocalAppColors

/** Audio-reactive haptics toggle; long press tunes the current output profile. */
@Composable
internal fun MusicHapticsControl(
    onToggleFeedback: (Boolean, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    tileStyle: Boolean = false,
    tileSize: Dp = 50.dp,
    labelText: String = "Vibrate",
    inactiveBg: Color = Color.Unspecified,
    activeBg: Color = Color.Unspecified,
    inactiveBorder: Color = Color.Unspecified,
    activeBorder: Color = Color.Unspecified,
    labelColor: Color = Color.Unspecified
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val c = LocalAppColors.current
    val preferences = remember(context) { AppPreferences(context) }
    val enabled by MusicService.isMusicHapticsEnabled
    val fallback by MusicService.isUsingFallbackEngine
    var showTuning by remember { mutableStateOf(false) }
    val manager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val route = rememberHapticRoute(requireNotNull(manager))
    val routeLabel = when (route) {
        "bluetooth" -> "Bluetooth earphones"
        "headphones" -> "Wired earphones"
        else -> "Phone speaker"
    }
    val available = remember(context) {
        try { context.getSystemService(Vibrator::class.java)?.hasVibrator() == true }
        catch (_: RuntimeException) { false }
    }
    // Also refresh when settings are reset while the music service is not running.
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences("ymedia_prefs", Context.MODE_PRIVATE)
        fun refresh() { MusicService.isMusicHapticsEnabled.value = AppPreferences(context).isMusicHapticsEnabled() }
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == "music_haptics_enabled") refresh()
        }
        refresh()
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val resolvedShape = if (tileStyle) RoundedCornerShape(14.dp) else CircleShape
    val resolvedBg = if (tileStyle) {
        if (enabled) {
            if (activeBg != Color.Unspecified) activeBg else c.accentBlue.copy(alpha = if (c.isDark) 0.24f else 0.14f)
        } else {
            if (inactiveBg != Color.Unspecified) inactiveBg else (if (c.isDark) Color(0xFF151C32).copy(alpha = 0.80f) else Color(0xFFF1F5F9))
        }
    } else {
        if (enabled) c.accentBlue.copy(alpha = 0.15f) else Color.Transparent
    }
    val resolvedBorder = if (tileStyle) {
        if (enabled) {
            if (activeBorder != Color.Unspecified) activeBorder else c.accentBlue.copy(alpha = 0.75f)
        } else {
            if (inactiveBorder != Color.Unspecified) inactiveBorder else (if (c.isDark) Color.White.copy(alpha = 0.11f) else Color(0xFFCBD5E1))
        }
    } else {
        if (enabled) c.accentBlue.copy(alpha = 0.45f) else Color.Transparent
    }
    val resolvedTint = if (tileStyle) {
        if (enabled) c.accentBlue
        else (if (c.isDark) Color.White.copy(alpha = if (available) 0.88f else 0.35f) else Color(0xFF334155).copy(alpha = if (available) 1f else 0.35f))
    } else {
        if (enabled) c.accentBlue else c.textSecondary.copy(alpha = if (available) 0.8f else 0.35f)
    }
    val resolvedLabelColor = if (enabled) {
        if (c.isDark) Color.White else Color(0xFF1E293B)
    } else {
        if (labelColor != Color.Unspecified) labelColor else (if (c.isDark) Color.White.copy(alpha = 0.65f) else Color(0xFF64748B))
    }

    val controlBox: @Composable () -> Unit = {
        Box(
            modifier = (if (tileStyle) Modifier else modifier)
                .size(if (tileStyle) tileSize else 48.dp)
                .clip(resolvedShape)
                .background(resolvedBg)
                .border(1.dp, resolvedBorder, resolvedShape)
                .combinedClickable(
                    enabled = available,
                    role = Role.Switch,
                    onClick = {
                        val nextEnabled = !enabled
                        view.performHaptic(HapticType.LIGHT)
                        MusicService.setMusicHapticsEnabled(context, nextEnabled)
                        if (fallback && nextEnabled) Toast.makeText(context, "Haptics resume with standard playback", Toast.LENGTH_SHORT).show()
                        else onToggleFeedback(nextEnabled, routeLabel)
                    },
                    onLongClickLabel = "Tune music haptics",
                    onLongClick = { showTuning = true }
                )
                .testTag("music_beat_haptics")
                .semantics {
                    contentDescription = "Music haptics"
                    stateDescription = if (!available) "Unavailable" else if (enabled) "On" else "Off"
                    toggleableState = ToggleableState(enabled)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Vibration,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(if (tileStyle) 20.dp else 22.dp)
            )
        }
    }

    if (tileStyle) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier
        ) {
            controlBox()
            Spacer(Modifier.height(5.dp))
            Text(
                text = labelText,
                color = resolvedLabelColor,
                fontSize = 11.sp,
                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        controlBox()
    }
    if (showTuning) {
        val tuning = preferences.getMusicHapticTuning(route)
        HapticTuningDialog(route, tuning.strength, tuning.syncMs,
            onApply = { strength, offset -> preferences.setMusicHapticTuning(route, tuning.copy(strength = strength, syncMs = offset)) },
            onDismiss = { showTuning = false }, mediaLabel = "song", defaultOffsetMs = -20L,
            initialTuning = tuning,
            onTuningChanged = { preferences.setMusicHapticTuning(route, it) })
    }
}
