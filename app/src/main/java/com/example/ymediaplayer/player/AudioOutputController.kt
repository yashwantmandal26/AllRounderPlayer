package com.example.ymediaplayer.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.exoplayer.ExoPlayer

internal data class VolumeGuardDecision(
    val allowedRatio: Float,
    val triggeredWarning: Boolean
)

/**
 * Pure state machine guarding earphone volume above 60%:
 * - First attempt pushing past 60% in an earphone session locks at 60% and warns once.
 * - Trying volume up a second time unlocks >60% for the remainder of that earphone connection.
 * - Physically disconnecting earphones re-arms the safety guard.
 */
internal object EarphoneVolumeGuard {
    const val SAFE_RATIO = 0.60f

    @Volatile var unlockedForSession: Boolean = false
        private set
    @Volatile var waitingForRetry: Boolean = false
        private set
    @Volatile var warnedInSession: Boolean = false
        private set
    @Volatile var blockedInCurrentGesture: Boolean = false
        private set

    @Synchronized
    fun evaluateVolumeChange(
        requestedRatio: Float,
        earphonesActive: Boolean,
        isContinuousDrag: Boolean
    ): VolumeGuardDecision {
        val target = requestedRatio.coerceIn(0f, 1f)
        if (earphonesActive && target <= 0.50f) {
            reset()
        }
        if (!earphonesActive || unlockedForSession) {
            blockedInCurrentGesture = false
            waitingForRetry = false
            return VolumeGuardDecision(allowedRatio = target, triggeredWarning = false)
        }

        if (target <= SAFE_RATIO + 0.004f) {
            return VolumeGuardDecision(allowedRatio = target, triggeredWarning = false)
        }

        // User is trying to push above 60% while protected.
        if (blockedInCurrentGesture) {
            return VolumeGuardDecision(allowedRatio = SAFE_RATIO, triggeredWarning = false)
        }

        return if (!waitingForRetry) {
            waitingForRetry = true
            blockedInCurrentGesture = isContinuousDrag
            val shouldWarnNow = !warnedInSession
            warnedInSession = true
            VolumeGuardDecision(allowedRatio = SAFE_RATIO, triggeredWarning = shouldWarnNow)
        } else {
            unlockedForSession = true
            waitingForRetry = false
            blockedInCurrentGesture = false
            VolumeGuardDecision(allowedRatio = target, triggeredWarning = false)
        }
    }

    @Synchronized
    fun markAlreadyAboveSafe() {
        unlockedForSession = true
        waitingForRetry = false
        warnedInSession = true
        blockedInCurrentGesture = false
    }

    @Synchronized
    fun onDragEnded() {
        blockedInCurrentGesture = false
    }

    @Synchronized
    fun reset() {
        unlockedForSession = false
        waitingForRetry = false
        warnedInSession = false
        blockedInCurrentGesture = false
    }
}

internal data class FocusTransitionAction(
    val shouldPause: Boolean = false,
    val shouldResume: Boolean = false,
    val targetVolume: Float? = null
)

/**
 * Pure state machine managing automatic pause on incoming calls / other apps' media
 * and automatic resume when the interruption ends (unless bypassed in Settings or manually paused).
 */
internal class PlaybackInterruptionTracker(initialBypass: Boolean = false) {
    @Volatile var bypassEnabled: Boolean = initialBypass
        private set
    @Volatile var pausedByInterruption: Boolean = false
        private set
    @Volatile var userManuallyPaused: Boolean = false
        private set
    @Volatile var isDucked: Boolean = false
        private set

    @Synchronized
    fun onBypassChanged(bypass: Boolean) {
        bypassEnabled = bypass
        if (bypass) {
            pausedByInterruption = false
            isDucked = false
        }
    }

    @Synchronized
    fun onUserManualPause() {
        userManuallyPaused = true
        pausedByInterruption = false
        isDucked = false
    }

    @Synchronized
    fun onUserManualPlay() {
        userManuallyPaused = false
        pausedByInterruption = false
    }

    @Synchronized
    fun onStop() {
        pausedByInterruption = false
        userManuallyPaused = false
        isDucked = false
    }

    @Synchronized
    fun shouldMonitorExternalAudioStop(): Boolean =
        pausedByInterruption && !userManuallyPaused && !bypassEnabled

    @Synchronized
    fun onFocusChange(
        focusChange: Int,
        isCurrentlyPlaying: Boolean,
        duckingEnabled: Boolean
    ): FocusTransitionAction {
        if (bypassEnabled) {
            return FocusTransitionAction()
        }
        return when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (isCurrentlyPlaying && !userManuallyPaused) {
                    pausedByInterruption = true
                    FocusTransitionAction(shouldPause = true)
                } else {
                    FocusTransitionAction()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (duckingEnabled) {
                    isDucked = true
                    FocusTransitionAction(targetVolume = 0.25f)
                } else if (isCurrentlyPlaying && !userManuallyPaused) {
                    pausedByInterruption = true
                    FocusTransitionAction(shouldPause = true)
                } else {
                    FocusTransitionAction()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                val shouldResume = pausedByInterruption && !userManuallyPaused
                pausedByInterruption = false
                val restoreVol = if (isDucked) {
                    isDucked = false
                    1.0f
                } else null
                FocusTransitionAction(shouldResume = shouldResume, targetVolume = restoreVol)
            }
            else -> FocusTransitionAction()
        }
    }
}

internal object AudioOutputController {
    val forceSpeakerOutput = mutableStateOf(false)
    val earphonesConnected = mutableStateOf(false)
    val highVolumeWarningNonce = mutableLongStateOf(0L)

    fun refreshConnectionState(context: Context): Boolean {
        val connected = hasEarphoneDevice(context)
        if (!connected && earphonesConnected.value) {
            // Earphones removed: reset forceSpeaker and re-arm 60% safety guard.
            forceSpeakerOutput.value = false
            EarphoneVolumeGuard.reset()
        }
        earphonesConnected.value = connected
        return connected
    }

    fun isActivelyUsingEarphones(context: Context): Boolean =
        refreshConnectionState(context) && !forceSpeakerOutput.value

    fun triggerHighVolumeWarning() {
        highVolumeWarningNonce.longValue = System.currentTimeMillis()
    }

    fun clearHighVolumeWarning() {
        highVolumeWarningNonce.longValue = 0L
    }

    fun hasEarphoneDevice(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return findEarphoneDevice(am) != null
    }

    fun getConnectedExternalAudioDeviceIds(context: Context): Set<Int> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptySet()
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .asSequence()
            .filter(::isEarphoneOutputDevice)
            .map { it.id }
            .toSet()
    }

    fun findSpeakerDevice(context: Context): AudioDeviceInfo? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    }

    fun findEarphoneDevice(context: Context): AudioDeviceInfo? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return findEarphoneDevice(am)
    }

    private fun isEarphoneOutputDevice(info: AudioDeviceInfo): Boolean = when (info.type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_HEARING_AID -> true
        else -> Build.VERSION.SDK_INT >= 31 && (
            info.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                (Build.VERSION.SDK_INT >= 33 && info.type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
            )
    }

    private fun findEarphoneDevice(am: AudioManager): AudioDeviceInfo? {
        val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return devices.firstOrNull(::isEarphoneOutputDevice)
    }

    fun applyPreferredOutput(player: androidx.media3.common.Player?, context: Context, useSpeaker: Boolean) {
        val exo = player as? ExoPlayer ?: return
        val targetDevice = if (useSpeaker) findSpeakerDevice(context) else null
        runCatching {
            exo.setPreferredAudioDevice(targetDevice)
        }
    }
}

internal enum class AudioRouteTransition {
    NONE,
    DISCONNECTED_ALL,
    CONNECTED_OR_SWITCHED
}

/**
 * Pure policy decisions for audio route transitions (e.g. swapping Bluetooth earphones)
 * and stuck-player recovery when ExoPlayer retains a stale AudioTrack after a route change.
 */
internal object AudioRouteRecoveryPolicy {
    fun detectExternalDeviceChange(previousIds: Set<Int>, currentIds: Set<Int>): AudioRouteTransition {
        if (previousIds == currentIds) return AudioRouteTransition.NONE
        if (currentIds.isEmpty()) return AudioRouteTransition.DISCONNECTED_ALL
        return AudioRouteTransition.CONNECTED_OR_SWITCHED
    }

    fun shouldRebuildStuckPlayback(
        isPlaying: Boolean,
        playWhenReady: Boolean,
        playbackState: Int,
        playbackSuppressionReason: Int,
        hasPlayerError: Boolean,
        hasLoadedMedia: Boolean,
        routeNeedsRebind: Boolean
    ): Boolean {
        if (!hasLoadedMedia) return false
        if (routeNeedsRebind || hasPlayerError) return true
        if (playbackState == androidx.media3.common.Player.STATE_IDLE) return true
        return playWhenReady && !isPlaying && (
            playbackState == androidx.media3.common.Player.STATE_READY ||
                playbackSuppressionReason != androidx.media3.common.Player.PLAYBACK_SUPPRESSION_REASON_NONE
            )
    }
}
