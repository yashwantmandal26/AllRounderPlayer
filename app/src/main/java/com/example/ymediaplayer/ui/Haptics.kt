package com.example.ymediaplayer.ui

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

import com.example.ymediaplayer.data.AppPreferences

enum class HapticType {
    TICK, LIGHT, MEDIUM, HEAVY
}

internal const val TOUCH_HAPTIC_DURATION_MS = 1L
internal const val TOUCH_HAPTIC_DEBOUNCE_MS = 35L
private val touchHapticLock = Any()
@Volatile
private var lastTouchHapticMs = -TOUCH_HAPTIC_DEBOUNCE_MS

internal fun resetTouchHapticDebounceForTest() {
    synchronized(touchHapticLock) {
        lastTouchHapticMs = -TOUCH_HAPTIC_DEBOUNCE_MS
    }
}

internal fun shouldFireTouchHaptic(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
    synchronized(touchHapticLock) {
        if (nowMs - lastTouchHapticMs < TOUCH_HAPTIC_DEBOUNCE_MS) return false
        lastTouchHapticMs = nowMs
        return true
    }
}

internal fun baseTouchAmplitude(type: HapticType): Int = when (type) {
    HapticType.TICK -> 42
    HapticType.LIGHT -> 56
    HapticType.MEDIUM -> 72
    HapticType.HEAVY -> 88
}

internal fun resolveSoftTouchAmplitude(baseAmplitude: Int, strength: Float): Int =
    (baseAmplitude * strength.coerceIn(0f, 1.5f)).toInt().coerceIn(1, 255)

private fun Context.resolveVibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

private fun Context.dispatchSingleSoftVibration(baseAmplitude: Int): Boolean {
    val prefs = AppPreferences(this)
    if (!prefs.isHapticsEnabled()) return false
    val strength = prefs.getTouchHapticStrength().coerceIn(0f, 1.5f)
    if (strength <= 0.01f) return false

    val vibrator = resolveVibrator()
    if (vibrator == null || !vibrator.hasVibrator()) return false
    if (!shouldFireTouchHaptic()) return true

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val scaledAmplitude = if (vibrator.hasAmplitudeControl()) {
            resolveSoftTouchAmplitude(baseAmplitude, strength)
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
        val effect = VibrationEffect.createOneShot(TOUCH_HAPTIC_DURATION_MS, scaledAmplitude)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
            vibrator.vibrate(effect, attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val attrs = android.media.AudioAttributes.Builder()
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .build()
            vibrator.vibrate(effect, attrs)
        } else {
            vibrator.vibrate(effect)
        }
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(TOUCH_HAPTIC_DURATION_MS)
    }
    return true
}

fun View.performHaptic(type: HapticType) {
    try {
        val prefs = AppPreferences(context)
        if (!prefs.isHapticsEnabled() || prefs.getTouchHapticStrength() <= 0.01f) return
        if (context.performHapticIfVibratorAvailable(type)) return

        // Fallback only when no hardware vibrator is exposed (keeps emulator/headless safe)
        if (!shouldFireTouchHaptic()) return
        val flag = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        performHapticFeedback(constant, flag)
    } catch (_: Exception) {}
}

private fun Context.performHapticIfVibratorAvailable(type: HapticType): Boolean {
    return dispatchSingleSoftVibration(baseTouchAmplitude(type))
}

fun Context.performHaptic(type: HapticType) {
    try {
        performHapticIfVibratorAvailable(type)
    } catch (_: Exception) {}
}

fun View.performLevelHaptic(level: Float) {
    try {
        if (!context.performLevelHapticIfVibratorAvailable(level)) {
            if (!AppPreferences(context).isHapticsEnabled()) return
            if (!shouldFireTouchHaptic()) return
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
        }
    } catch (_: Exception) {}
}

private fun Context.performLevelHapticIfVibratorAvailable(level: Float): Boolean {
    val clampedLevel = level.coerceIn(0f, 1f)
    val baseAmplitude = (36f + clampedLevel * 54f).toInt()
    return dispatchSingleSoftVibration(baseAmplitude)
}

fun Context.performLevelHaptic(level: Float) {
    try {
        performLevelHapticIfVibratorAvailable(level)
    } catch (_: Exception) {}
}

