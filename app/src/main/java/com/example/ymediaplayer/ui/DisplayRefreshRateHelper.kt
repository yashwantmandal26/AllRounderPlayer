package com.example.ymediaplayer.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.preferredFrameRate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Coordinates 60Hz / 90Hz / 120Hz display refresh rate policies across Compose UI and video
 * playback surfaces while respecting Battery Saver and user/system peak refresh caps.
 */
object DisplayRefreshRateHelper {

    private const val RATE_TOLERANCE_HZ = 0.55f
    private const val INTEGER_MULTIPLE_TOLERANCE = 0.028f

    /**
     * Computes the maximum refresh rate allowed for UI rendering given hardware capabilities,
     * system `peak_refresh_rate` setting, and Power Save mode.
     */
    fun resolveMaxAllowedRefreshRate(
        supportedRates: List<Float>,
        systemPeakRefreshRate: Float,
        isPowerSaveMode: Boolean
    ): Float {
        val valid = supportedRates.filter { it.isFinite() && it > 1f }.sorted()
        if (valid.isEmpty()) return 60f

        if (isPowerSaveMode) {
            return valid.lastOrNull { it <= 60f + RATE_TOLERANCE_HZ } ?: valid.first()
        }

        if (systemPeakRefreshRate.isFinite() && systemPeakRefreshRate > 1f) {
            return valid.lastOrNull { it <= systemPeakRefreshRate + RATE_TOLERANCE_HZ }
                ?: valid.first()
        }

        return valid.last()
    }

    /**
     * Picks the best display refresh rate for a playing video's [videoFps] and [playbackSpeed],
     * preferring the highest allowed integer multiple (e.g. 24/30/60fps -> 120Hz on a 120Hz
     * panel to eliminate 3:2 pulldown judder while keeping overlays/gestures at full smoothness).
     */
    fun resolvePreferredPlaybackRefreshRate(
        videoFps: Float,
        playbackSpeed: Float = 1.0f,
        supportedRates: List<Float>,
        systemPeakRefreshRate: Float,
        isPowerSaveMode: Boolean
    ): Float {
        val valid = supportedRates.filter { it.isFinite() && it > 1f }.sorted()
        if (valid.isEmpty()) return 60f

        val maxAllowed = resolveMaxAllowedRefreshRate(valid, systemPeakRefreshRate, isPowerSaveMode)
        val allowedRates = valid.filter { it <= maxAllowed + RATE_TOLERANCE_HZ }
        if (allowedRates.isEmpty()) return maxAllowed

        val effectiveFps = if (videoFps.isFinite() && videoFps > 1f && playbackSpeed.isFinite() && playbackSpeed > 0.1f) {
            videoFps * playbackSpeed
        } else {
            return maxAllowed
        }

        val integerMultipleMatch = allowedRates.lastOrNull { rate ->
            if (rate + RATE_TOLERANCE_HZ < effectiveFps) return@lastOrNull false
            val ratio = rate / effectiveFps
            val rounded = ratio.roundToInt()
            rounded >= 1 && abs(ratio - rounded) <= INTEGER_MULTIPLE_TOLERANCE
        }
        return integerMultipleMatch ?: maxAllowed
    }

    fun readSystemPeakRefreshRate(context: Context): Float {
        return try {
            Settings.System.getFloat(context.contentResolver, "peak_refresh_rate", 0f)
        } catch (_: Throwable) {
            0f
        }
    }

    fun isPowerSaveActive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isPowerSaveMode == true
    }

    @Suppress("DEPRECATION")
    fun getActivityDisplay(activity: Activity): Display? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            activity.windowManager?.defaultDisplay
        }
    }

    /**
     * Lists refresh rates supported at the display's current physical resolution so applying a
     * preferred rate never causes an unintended resolution change.
     */
    fun getSupportedRefreshRatesForCurrentResolution(display: Display?): List<Float> {
        if (display == null) return listOf(60f)
        val fallbackRate = display.refreshRate.takeIf { it.isFinite() && it > 1f } ?: 60f
        val activeMode = display.mode ?: return listOf(fallbackRate)
        val supported = runCatching { display.supportedModes.orEmpty().toList() }.getOrDefault(emptyList())
        val sameResModes = supported.filter { mode ->
            mode.physicalWidth == activeMode.physicalWidth &&
                mode.physicalHeight == activeMode.physicalHeight
        }
        val rates = (if (sameResModes.isNotEmpty()) sameResModes else supported)
            .map { it.refreshRate }
            .filter { it.isFinite() && it > 1f }
            .distinct()
            .sorted()
        return if (rates.isNotEmpty()) rates else listOf(fallbackRate)
    }

    fun computeUiRefreshRate(activity: Activity): Float {
        val display = getActivityDisplay(activity)
        val rates = getSupportedRefreshRatesForCurrentResolution(display)
        return resolveMaxAllowedRefreshRate(
            supportedRates = rates,
            systemPeakRefreshRate = readSystemPeakRefreshRate(activity),
            isPowerSaveMode = isPowerSaveActive(activity)
        )
    }

    /**
     * Updates the Activity window's `preferredRefreshRate` for smooth 60/90/120Hz motion
     * without violating Battery Saver or user system refresh caps. Returns the applied rate.
     */
    fun applyWindowRefreshRate(
        activity: Activity,
        videoFps: Float = 0f,
        playbackSpeed: Float = 1.0f
    ): Float {
        val display = getActivityDisplay(activity)
        val rates = getSupportedRefreshRatesForCurrentResolution(display)
        val peak = readSystemPeakRefreshRate(activity)
        val powerSave = isPowerSaveActive(activity)
        val targetRate = if (videoFps > 1f) {
            resolvePreferredPlaybackRefreshRate(
                videoFps = videoFps,
                playbackSpeed = playbackSpeed,
                supportedRates = rates,
                systemPeakRefreshRate = peak,
                isPowerSaveMode = powerSave
            )
        } else {
            resolveMaxAllowedRefreshRate(
                supportedRates = rates,
                systemPeakRefreshRate = peak,
                isPowerSaveMode = powerSave
            )
        }

        val win = activity.window ?: return targetRate
        val lp: WindowManager.LayoutParams = win.attributes
        if (abs(lp.preferredRefreshRate - targetRate) > 0.25f) {
            lp.preferredRefreshRate = targetRate
            win.attributes = lp
        }
        return targetRate
    }

    /**
     * Hints Android's SurfaceFlinger about the playing video's frame rate so seamless
     * 60Hz/90Hz/120Hz cadence matching can avoid judder on SurfaceView surfaces.
     */
    fun applyVideoSurfaceFrameRate(surface: Surface?, videoFps: Float, playbackSpeed: Float = 1.0f) {
        if (surface == null || !surface.isValid) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val effectiveFps = if (videoFps.isFinite() && videoFps > 1f && playbackSpeed.isFinite() && playbackSpeed > 0.1f) {
            (videoFps * playbackSpeed).coerceIn(1f, 240f)
        } else {
            0f
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                surface.setFrameRate(
                    effectiveFps,
                    if (effectiveFps > 0f) Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE else Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                )
            } else {
                surface.setFrameRate(
                    effectiveFps,
                    if (effectiveFps > 0f) Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE else Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
                )
            }
        } catch (_: Throwable) {}
    }
}

/**
 * Observes display mode changes and Power Save toggles so the window and Compose UI
 * immediately adapt when switching between 60Hz and 120Hz in device settings.
 */
@Composable
fun rememberObservedUiRefreshRate(
    videoFps: Float = 0f,
    playbackSpeed: Float = 1.0f
): Float {
    val context = LocalContext.current
    val activity = context as? Activity
    var activeRate by remember(activity) {
        mutableFloatStateOf(
            if (activity != null) {
                DisplayRefreshRateHelper.applyWindowRefreshRate(activity, videoFps, playbackSpeed)
            } else {
                60f
            }
        )
    }

    DisposableEffect(activity, videoFps, playbackSpeed) {
        if (activity == null) {
            return@DisposableEffect onDispose {}
        }
        val mainHandler = Handler(Looper.getMainLooper())
        val refreshNow = {
            activeRate = DisplayRefreshRateHelper.applyWindowRefreshRate(activity, videoFps, playbackSpeed)
        }
        if (videoFps > 1f) {
            refreshNow()
        }

        val displayManager = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                val currentDisplayId = DisplayRefreshRateHelper.getActivityDisplay(activity)?.displayId
                if (currentDisplayId == null || currentDisplayId == displayId) {
                    refreshNow()
                }
            }
        }
        displayManager?.registerDisplayListener(displayListener, mainHandler)

        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshNow()
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                activity.registerReceiver(powerReceiver, filter)
            }
        } catch (_: Throwable) {}

        val settingsObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                refreshNow()
            }
        }
        try {
            val resolver = activity.contentResolver
            Settings.System.getUriFor("peak_refresh_rate")?.let { uri ->
                resolver.registerContentObserver(uri, false, settingsObserver)
            }
            Settings.System.getUriFor("min_refresh_rate")?.let { uri ->
                resolver.registerContentObserver(uri, false, settingsObserver)
            }
        } catch (_: Throwable) {}

        onDispose {
            displayManager?.unregisterDisplayListener(displayListener)
            try {
                activity.unregisterReceiver(powerReceiver)
            } catch (_: Throwable) {}
            try {
                activity.contentResolver.unregisterContentObserver(settingsObserver)
            } catch (_: Throwable) {}
        }
    }

    return activeRate
}

val LocalObservedRefreshRate = staticCompositionLocalOf { 60f }

/**
 * Applies Compose's native preferred frame rate category/rate on scrolling containers and
 * smooth animated surfaces while respecting an active 60Hz ceiling.
 */
fun Modifier.smoothFrameRate(maxAllowedRate: Float): Modifier {
    return if (maxAllowedRate <= 0f || maxAllowedRate > 65f) {
        this.preferredFrameRate(FrameRateCategory.High)
    } else {
        this.preferredFrameRate(maxAllowedRate)
    }
}
