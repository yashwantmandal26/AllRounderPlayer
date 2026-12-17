@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.player

import android.content.Context
import android.app.ActivityManager
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.data.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.ArrayDeque

/**
 * Singleton managing shared video playback across the full-screen [VideoPlayerScreen]
 * and the floating YouTube-style [InAppMiniPlayer].
 */
object VideoPlaybackManager {
    data class CompatibilityFallbackRequest(
        val uri: String,
        val title: String,
        val positionMs: Long,
        val reason: String,
        val requestId: Long = SystemClock.elapsedRealtime()
    )

    data class PlaybackDiagnostic(
        val timestampMs: Long,
        val event: String,
        val details: String
    )

    var player: ExoPlayer? = null
        private set

    val isMiniPlayerActive: MutableState<Boolean> = mutableStateOf(false)
    val currentVideoUrl: MutableState<String?> = mutableStateOf(null)
    val currentVideoTitle: MutableState<String?> = mutableStateOf(null)
    val currentPosterUrl: MutableState<String?> = mutableStateOf(null)
    val isPlaying: MutableState<Boolean> = mutableStateOf(false)
    val currentPosition: MutableState<Long> = mutableLongStateOf(0L)
    val duration: MutableState<Long> = mutableLongStateOf(0L)
    val videoWidth: MutableState<Int> = mutableIntStateOf(0)
    val videoHeight: MutableState<Int> = mutableIntStateOf(0)
    val currentAudioSessionId: MutableState<Int> = mutableIntStateOf(0)
    val windowFocusEvent: MutableState<Long> = mutableLongStateOf(0L)
    val safeModeActive: MutableState<Boolean> = mutableStateOf(false)
    val recoveryMessage: MutableState<String?> = mutableStateOf(null)
    val compatibilityFallbackRequest: MutableState<CompatibilityFallbackRequest?> = mutableStateOf(null)

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val sleepTimerSecondsRemaining = mutableIntStateOf(0)
    private var sleepTimerJob: Job? = null

    fun setSleepTimer(minutes: Int) = startSleepTimer(minutes.coerceAtLeast(0).toLong() * 60_000L)

    internal fun startSleepTimer(durationMs: Long) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val deadline = SystemClock.elapsedRealtime() + durationMs.coerceAtLeast(0L)
        sleepTimerSecondsRemaining.intValue = ((durationMs.coerceAtLeast(0L) + 999L) / 1000L).toInt()
        if (durationMs <= 0L) return
        sleepTimerJob = managerScope.launch {
            while (true) {
                val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                sleepTimerSecondsRemaining.intValue = ((remaining + 999L) / 1000L).toInt()
                if (remaining == 0L) {
                    manualPause()
                    break
                }
                delay(minOf(remaining, 250L))
            }
        }
    }
    private var recoveryJob: Job? = null
    private var recoveryAttempt = 0
    private var lastReadyAtMs = 0L
    private var configuredSubtitlesEnabled = true
    private val diagnostics = ArrayDeque<PlaybackDiagnostic>(MAX_DIAGNOSTICS)

    var onPlayNextAction: (() -> Unit)? = null
    var onPlayPrevAction: (() -> Unit)? = null
    internal var onFallbackPause: (() -> Unit)? = null
    internal var onFallbackPlay: (() -> Boolean)? = null

    var isPausedByCall = false
        private set
    var isManuallyResumedDuringCall = false
        private set
    @Volatile
    var isManuallyPaused = false
        private set
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private var appContextRef: Context? = null

    fun onBypassAudioFocusChanged(bypass: Boolean) {
        if (bypass) {
            abandonVideoAudioFocus()
        } else {
            val ctx = appContextRef ?: return
            if (player?.isPlaying == true) {
                requestVideoAudioFocus(ctx)
            }
        }
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val ctx = appContextRef
        if (ctx != null && AppPreferences(ctx).isPlayDuringCallsEnabled()) {
            return@OnAudioFocusChangeListener
        }
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // Incoming phone call or non-duckable transient interruption: pause only if actively playing and not manually paused
                if (!isManuallyResumedDuringCall && !isManuallyPaused) {
                    player?.let { p ->
                        if (p.isPlaying) {
                            isPausedByCall = true
                            p.playWhenReady = false
                            p.pause()
                            isPlaying.value = false
                        }
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Transient duckable event (e.g. system volume ticks, touch feedback, notification sounds):
                // Never pause the video; maintain uninterrupted playback with zero freezing.
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (!isManuallyResumedDuringCall && !isManuallyPaused) {
                    player?.let { p ->
                        if (p.isPlaying) {
                            isPausedByCall = true
                            p.playWhenReady = false
                            p.pause()
                            isPlaying.value = false
                        }
                    }
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Call finished or focus regained: resume only if paused by call AND not manually paused by user
                if (isPausedByCall && !isManuallyPaused) {
                    isPausedByCall = false
                    isManuallyResumedDuringCall = false
                    player?.play()
                }
            }
        }
    }

    private fun requestVideoAudioFocus(context: Context) {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = am
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val aAttr = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(aAttr)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonVideoAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req -> am.abandonAudioFocusRequest(req) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusChangeListener)
        }
        audioManager = null
        isPausedByCall = false
        isManuallyResumedDuringCall = false
    }

    fun manualPlay() {
        isManuallyPaused = false
        isManuallyResumedDuringCall = true
        isPausedByCall = false
        if (onFallbackPlay?.invoke() == true) {
            isPlaying.value = true
            try {
                com.example.ymediaplayer.service.VideoPlaybackService.notifyPlayerUpdated()
            } catch (_: Exception) {}
            return
        }
        val p = player ?: return
        if (p.playbackState == Player.STATE_ENDED) {
            p.seekTo(0L)
        }
        p.play()
        isPlaying.value = true
        try {
            com.example.ymediaplayer.service.VideoPlaybackService.notifyPlayerUpdated()
        } catch (_: Exception) {}
    }

    fun manualPause() {
        isManuallyPaused = true
        recoveryJob?.cancel()
        recoveryJob = null
        isPausedByCall = false
        isManuallyResumedDuringCall = false
        onFallbackPause?.invoke()
        val p = player
        if (p != null) {
            p.playWhenReady = false
            p.pause()
        }
        isPlaying.value = false
        try {
            com.example.ymediaplayer.service.VideoPlaybackService.notifyPlayerUpdated()
        } catch (_: Exception) {}
    }

    private var playerListener: Player.Listener? = null
    private var soundProcessor: MusicSoundProcessor? = null
    private var dynamicsProcessor: VideoDynamicsProcessor? = null
    private var videoHaptics: VideoHaptics? = null
    fun hasHapticSupport(context: Context? = null): Boolean {
        if (videoHaptics != null) return videoHaptics?.available == true
        return try {
            val vibrator = context?.getSystemService(android.os.Vibrator::class.java)
            vibrator?.hasVibrator() == true
        } catch (_: RuntimeException) {
            false
        }
    }
    fun setHapticsEnabled(enabled: Boolean) { videoHaptics?.setEnabled(enabled) }
    fun setHapticTuning(strength: Float, offsetMs: Long) { videoHaptics?.setTuning(strength, offsetMs) }
    internal fun applyHapticTuning(route: String, value: HapticTuning) { videoHaptics?.applyTuningForRoute(route, value) }
    private val hapticPreviewOwners = mutableSetOf<Any>()
    fun setHapticPreviewActive(owner: Any, active: Boolean) {
        if (active) hapticPreviewOwners.add(owner) else hapticPreviewOwners.remove(owner)
        videoHaptics?.setPreviewSuppressed(hapticPreviewOwners.isNotEmpty())
    }
    var activePlaylistQueue: List<VideoItem>? = null
    var activeStreamingHash: String? = null

    fun setAudioDynamics(nightStrength: Float, leveling: Boolean) {
        dynamicsProcessor?.settings = VideoDynamicsProcessor.Settings(nightStrength.coerceIn(0f, 1f), leveling)
    }

    fun setAudioSoundMode(modeId: String, strength: Float = 1.0f) {
        soundProcessor?.let { proc ->
            proc.strength = strength.coerceIn(0f, 1.5f)
            proc.mode = when (modeId) {
                "bass_boost" -> MusicProcessingMode.BASS_PUNCH
                "voice_boost" -> MusicProcessingMode.VOCAL_BOOST
                "cinema_surround" -> MusicProcessingMode.LIVE_STAGE
                else -> MusicProcessingMode.ORIGINAL
            }
        }
    }


    fun consumeCompatibilityFallback(requestId: Long) {
        if (compatibilityFallbackRequest.value?.requestId == requestId) {
            compatibilityFallbackRequest.value = null
        }
    }

    @Synchronized
    fun getDiagnosticsSnapshot(): List<PlaybackDiagnostic> = diagnostics.toList()

    private data class BufferProfile(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val playbackBufferMs: Int,
        val rebufferMs: Int,
        val backBufferMs: Int,
        val targetBytes: Int
    )

    private fun bufferProfile(context: Context, torrentStreaming: Boolean): BufferProfile {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClass = manager?.memoryClass ?: 128
        if (torrentStreaming) {
            return when {
                manager?.isLowRamDevice == true || memoryClass <= 128 -> BufferProfile(
                    minBufferMs = 6_000,
                    maxBufferMs = 20_000,
                    playbackBufferMs = 1_200,
                    rebufferMs = 3_000,
                    backBufferMs = 2_000,
                    targetBytes = 20 * 1024 * 1024
                )
                memoryClass <= 256 -> BufferProfile(
                    minBufferMs = 8_000,
                    maxBufferMs = 30_000,
                    playbackBufferMs = 1_500,
                    rebufferMs = 3_500,
                    backBufferMs = 3_000,
                    targetBytes = 32 * 1024 * 1024
                )
                else -> BufferProfile(
                    minBufferMs = 10_000,
                    maxBufferMs = 40_000,
                    playbackBufferMs = 1_500,
                    rebufferMs = 4_000,
                    backBufferMs = 4_000,
                    targetBytes = 48 * 1024 * 1024
                )
            }
        }
        return when {
            manager?.isLowRamDevice == true || memoryClass <= 128 -> BufferProfile(
                minBufferMs = 3_000,
                maxBufferMs = 12_000,
                playbackBufferMs = 250,
                rebufferMs = 1_000,
                backBufferMs = 2_000,
                targetBytes = 16 * 1024 * 1024
            )
            memoryClass <= 256 -> BufferProfile(
                minBufferMs = 4_000,
                maxBufferMs = 18_000,
                playbackBufferMs = 250,
                rebufferMs = 1_000,
                backBufferMs = 3_000,
                targetBytes = 24 * 1024 * 1024
            )
            else -> BufferProfile(
                minBufferMs = 5_000,
                maxBufferMs = 24_000,
                playbackBufferMs = 250,
                rebufferMs = 1_000,
                backBufferMs = 4_000,
                targetBytes = 36 * 1024 * 1024
            )
        }
    }

    private fun buildMediaSourceFactory(
        context: Context,
        torrentStreaming: Boolean,
        growingDownload: Boolean = false
    ): DefaultMediaSourceFactory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("AllRounderMediaPlayer/1.5.5")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
        val defaultDataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val dataSourceFactory = com.example.ymediaplayer.mycinema.service.TorrentAwareDataSourceFactory(context, defaultDataSourceFactory)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setMp3ExtractorFlags(androidx.media3.extractor.mp3.Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setAdtsExtractorFlags(androidx.media3.extractor.ts.AdtsExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setTsExtractorFlags(
                androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
            .setTsExtractorTimestampSearchBytes(8 * 1024 * 1024)
        // Torrents can fetch the Matroska cue index at the tail on demand.
        if (growingDownload && !torrentStreaming) {
            extractorsFactory.setMatroskaExtractorFlags(
                androidx.media3.extractor.mkv.MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES
            )
        }
        return DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(if (torrentStreaming) 8 else 5))
    }

    @Synchronized
    private fun recordDiagnostic(context: Context, event: String, details: String) {
        val entry = PlaybackDiagnostic(System.currentTimeMillis(), event, details.take(1_000))
        if (diagnostics.size >= MAX_DIAGNOSTICS) diagnostics.removeFirst()
        diagnostics.addLast(entry)
        Log.i(TAG, "$event: ${entry.details}")
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val file = File(context.filesDir, DIAGNOSTICS_FILE)
                if (file.exists() && file.length() > MAX_DIAGNOSTICS_FILE_BYTES) {
                    file.writeText("")
                }
                file.appendText("${entry.timestampMs}\t${entry.event}\t${entry.details.replace('\n', ' ')}\n")
            }
        }
    }

    private fun resetRecoveryForNewItem(context: Context, mediaItem: MediaItem?) {
        recoveryJob?.cancel()
        recoveryAttempt = 0
        lastReadyAtMs = 0L
        if (safeModeActive.value) {
            player?.let { targetPlayer ->
                targetPlayer.setSeekParameters(SeekParameters.EXACT)
                targetPlayer.trackSelectionParameters = targetPlayer.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !configuredSubtitlesEnabled)
                    .build()
            }
        }
        safeModeActive.value = false
        recoveryMessage.value = null
        compatibilityFallbackRequest.value = null
        mediaItem?.localConfiguration?.uri?.toString()?.let { currentVideoUrl.value = it }
        mediaItem?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }?.let {
            currentVideoTitle.value = it
        }
        recordDiagnostic(context, "media_item", currentVideoUrl.value.orEmpty())
    }

    private fun handlePlaybackError(
        context: Context,
        targetPlayer: ExoPlayer,
        error: PlaybackException
    ) {
        if (player !== targetPlayer) return
        val now = SystemClock.elapsedRealtime()
        if (lastReadyAtMs > 0L && now - lastReadyAtMs >= STABLE_PLAYBACK_RESET_MS) {
            recoveryAttempt = 0
        }
        val exoError = error as? ExoPlaybackException
        val audioRendererFailed = exoError?.rendererFormat?.sampleMimeType?.startsWith("audio/") == true ||
            exoError?.rendererName?.contains("audio", ignoreCase = true) == true
        val action = PlaybackRecoveryPolicy.actionFor(error.errorCode, recoveryAttempt, audioRendererFailed)
        recordDiagnostic(
            context,
            "playback_error",
            "code=${error.errorCodeName}, attempt=$recoveryAttempt, action=$action, renderer=${exoError?.rendererName}, message=${error.message}"
        )

        when (action) {
            RecoveryAction.RETRY -> scheduleRetry(context, targetPlayer, safe = false, disableAudio = false)
            RecoveryAction.SAFE_MODE_RETRY -> scheduleRetry(context, targetPlayer, safe = true, disableAudio = false)
            RecoveryAction.DISABLE_AUDIO_RETRY -> scheduleRetry(context, targetPlayer, safe = true, disableAudio = true)
            RecoveryAction.COMPATIBILITY_FALLBACK -> requestCompatibilityFallback(context, targetPlayer, error)
            RecoveryAction.FAIL -> {
                recoveryMessage.value = friendlyError(error)
                isPlaying.value = false
            }
        }
    }

    private fun scheduleRetry(
        context: Context,
        targetPlayer: ExoPlayer,
        safe: Boolean,
        disableAudio: Boolean
    ) {
        val attempt = recoveryAttempt++
        if (attempt >= 3) {
            triggerCompatibilityFallback(context, targetPlayer, "ExoPlayer recovery exhausted after $attempt attempts")
            return
        }
        val currentPos = targetPlayer.currentPosition.coerceAtLeast(0L)
        val totalDur = targetPlayer.duration.coerceAtLeast(0L)
        val resumePosition = when {
            attempt >= 2 -> 0L
            attempt == 1 && currentPos > 0L && (totalDur <= 0L || currentPos + 5_000L < totalDur) -> currentPos + 5_000L
            else -> currentPos
        }
        if (safe) {
            safeModeActive.value = true
            targetPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            targetPlayer.trackSelectionParameters = targetPlayer.trackSelectionParameters.buildUpon()
                .clearOverrides()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, disableAudio)
                .build()
        }
        recoveryMessage.value = when {
            disableAudio -> "Damaged audio track skipped; continuing video"
            attempt == 1 && resumePosition > currentPos -> "Skipping damaged segment; continuing playback"
            attempt >= 2 -> "Compatibility mode: playing from beginning"
            safe -> "Compatibility mode enabled; recovering playback"
            else -> "Playback interrupted; retrying"
        }
        recoveryJob?.cancel()
        if (isManuallyPaused) return
        recoveryJob = managerScope.launch {
            delay(PlaybackRecoveryPolicy.retryDelayMs(attempt))
            if (player !== targetPlayer || isManuallyPaused) return@launch
            runCatching {
                targetPlayer.seekTo(resumePosition)
                targetPlayer.prepare()
                if (!isManuallyPaused) {
                    targetPlayer.playWhenReady = true
                }
            }.onFailure {
                recordDiagnostic(context, "retry_failed", it.message ?: it.javaClass.simpleName)
            }
        }
    }

    private fun scheduleStreamRetry(
        context: Context,
        targetPlayer: ExoPlayer,
        streamHash: String
    ) {
        val attempt = recoveryAttempt++
        if (attempt >= 6) {
            recoveryMessage.value = "Stream connection stalled. Tap retry or choose another source."
            isPlaying.value = false
            return
        }
        val resumePosition = targetPlayer.currentPosition.coerceAtLeast(0L)
        val totalDuration = targetPlayer.duration.coerceAtLeast(0L)
        recoveryMessage.value = "Buffering stream... Please wait"
        recoveryJob?.cancel()
        if (isManuallyPaused) return
        recoveryJob = managerScope.launch {
            if (resumePosition <= 1_000L) {
                com.example.ymediaplayer.mycinema.service.TorrentEngine.prioritizeStreamHeadIfNeeded(streamHash, context)
            } else if (totalDuration > 0L) {
                val frac = (resumePosition.toDouble() / totalDuration.toDouble()).coerceIn(0.0, 1.0)
                com.example.ymediaplayer.mycinema.service.TorrentEngine.updateStreamSlidingWindow(
                    streamHash,
                    frac,
                    totalDuration / 1000L
                )
            }
            delay(PlaybackRecoveryPolicy.retryDelayMs(attempt))
            if (player !== targetPlayer || isManuallyPaused) return@launch
            runCatching {
                targetPlayer.seekTo(resumePosition)
                targetPlayer.prepare()
                if (!isManuallyPaused) {
                    targetPlayer.playWhenReady = true
                }
            }.onFailure {
                recordDiagnostic(context, "stream_retry_failed", it.message ?: it.javaClass.simpleName)
            }
        }
    }

    internal fun triggerCompatibilityFallback(
        context: Context,
        targetPlayer: ExoPlayer,
        reason: String
    ) {
        val uri = targetPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
            ?: currentVideoUrl.value
        if (uri.isNullOrBlank()) {
            recoveryMessage.value = "Cannot play video: media source is unavailable."
            isPlaying.value = false
            return
        }
        recoveryJob?.cancel()
        recoveryJob = null
        targetPlayer.pause()
        recoveryMessage.value = "Switched to extended compatibility engine"
        compatibilityFallbackRequest.value = CompatibilityFallbackRequest(
            uri = uri,
            title = currentVideoTitle.value ?: "Video",
            positionMs = targetPlayer.currentPosition.coerceAtLeast(0L),
            reason = reason
        )
        recordDiagnostic(context, "compatibility_fallback", reason)
    }

    private fun requestCompatibilityFallback(
        context: Context,
        targetPlayer: ExoPlayer,
        error: PlaybackException
    ) {
        val uri = targetPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
            ?: currentVideoUrl.value
        if (uri.isNullOrBlank()) {
            recoveryMessage.value = friendlyError(error)
            return
        }

        // Torrent streaming guard: keep IO/buffering retries on ExoPlayer+TorrentStreamDataSource
        // rather than skipping forward into unbuffered pieces or launching LibVLC on a sparse file.
        val resolvedStreamHash = activeStreamingHash ?: com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(uri)
        val activeStreamHash = if (
            resolvedStreamHash != null &&
            (uri.contains("stream_cache", ignoreCase = true) ||
                uri.contains("/torrents/", ignoreCase = true) ||
                uri.contains("MYCinema", ignoreCase = true) ||
                activeStreamingHash != null)
        ) {
            val state = com.example.ymediaplayer.mycinema.service.TorrentEngine.downloads.value[resolvedStreamHash]
            if (state != null &&
                state.status != com.example.ymediaplayer.mycinema.service.TorrentDownloadState.Status.FINISHED &&
                state.status != com.example.ymediaplayer.mycinema.service.TorrentDownloadState.Status.ERROR
            ) resolvedStreamHash else null
        } else null
        val exoError = error as? ExoPlaybackException
        if (activeStreamHash != null && exoError?.type != ExoPlaybackException.TYPE_RENDERER) {
            scheduleStreamRetry(context, targetPlayer, activeStreamHash)
            return
        }

        val audioFailed = exoError?.rendererFormat?.sampleMimeType?.startsWith("audio/") == true ||
            exoError?.rendererName?.contains("audio", ignoreCase = true) == true
        if (audioFailed && recoveryAttempt <= 1) {
            scheduleRetry(context, targetPlayer, safe = true, disableAudio = true)
            return
        }

        val reason = "${error.errorCodeName}: ${error.message.orEmpty()}".trim()
        triggerCompatibilityFallback(context, targetPlayer, reason)
    }

    private fun friendlyError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "Video file is missing or was moved"
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_PERMISSION_DENIED -> "Permission to read this video was lost"
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> "This network stream requires a secure HTTPS address"
        PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED -> "The video's playback licence has expired"
        else -> "This video could not be recovered (${error.errorCodeName})"
    }

    fun getOrCreatePlayer(
        context: Context,
        url: String,
        title: String,
        initialProgress: Long = 0L,
        playbackSpeed: Float = 1.0f,
        repeatMode: Int = Player.REPEAT_MODE_OFF,
        isMuted: Boolean = false,
        preferredAudioLang: String = "",
        preferredSubLang: String = "",
        subtitlesEnabled: Boolean = true
    ): ExoPlayer {
        try {
            val avail = androidx.media3.decoder.ffmpeg.FfmpegLibrary.isAvailable()
            val ver = androidx.media3.decoder.ffmpeg.FfmpegLibrary.getVersion()
            val supportsEac3 = androidx.media3.decoder.ffmpeg.FfmpegLibrary.supportsFormat("audio/eac3")
            android.util.Log.i("VideoPlayback", "FFmpeg diagnostic: available=$avail, ver=$ver, supportsEac3=$supportsEac3")
        } catch (t: Throwable) {
            android.util.Log.e("VideoPlayback", "FFmpeg diagnostic failed", t)
        }

        val current = player
        if (current != null && currentVideoUrl.value == url) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                currentVideoTitle.value = title
                isPlaying.value = current.isPlaying
            }
            return current
        }

        // Release existing player if switching to a new video (preserve queue & sleep timer)
        releasePlayer(clearSleepTimer = false, clearQueue = false)
        isManuallyPaused = false

        val applicationContext = context.applicationContext
        appContextRef = applicationContext
        configuredSubtitlesEnabled = subtitlesEnabled
        val appPreferences = AppPreferences(applicationContext)
        val handleAudioFocus = !appPreferences.isPlayDuringCallsEnabled()

        val videoSound = MusicSoundProcessor()
        soundProcessor = videoSound
        val dynamics = VideoDynamicsProcessor()
        dynamicsProcessor = dynamics
        val haptics = VideoHaptics(applicationContext)
        haptics.setPreviewSuppressed(hapticPreviewOwners.isNotEmpty())
        haptics.setEnabled(appPreferences.isVideoHapticsEnabled())
        videoHaptics = haptics
        val renderersFactory = object : DefaultRenderersFactory(applicationContext) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean): androidx.media3.exoplayer.audio.AudioSink {
                val audioTrackBufferSizeProvider = androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider.Builder()
                    .setMinPcmBufferDurationUs(120_000)
                    .setMaxPcmBufferDurationUs(320_000)
                    .setPcmBufferMultiplicationFactor(4)
                    .build()
                val sink = androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(false)
                    .setAudioTrackBufferSizeProvider(audioTrackBufferSizeProvider)
                    .setAudioProcessors(arrayOf(videoSound, dynamics))
                    .build()
                return HapticAudioSink(sink, haptics)
            }

            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: androidx.media3.exoplayer.audio.AudioSink,
                eventHandler: Handler,
                eventListener: androidx.media3.exoplayer.audio.AudioRendererEventListener,
                out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>
            ) {
                // Priority 1: Inject FfmpegAudioRenderer for universal software codec decoding (EAC-3/DDP 5.1, AC-3, DTS, TrueHD)
                try {
                    val ffmpegRenderer = androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer(
                        eventHandler, eventListener, audioSink
                    )
                    out.add(ffmpegRenderer)
                    android.util.Log.i("VideoPlayback", "Manually injected FfmpegAudioRenderer as primary audio renderer")
                } catch (t: Throwable) {
                    android.util.Log.w("VideoPlayback", "Could not inject FfmpegAudioRenderer: ${t.message}")
                }

                // Standard hardware platform renderers (pass EXTENSION_RENDERER_MODE_OFF to avoid duplicate reflection addition)
                super.buildAudioRenderers(
                    context,
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    audioSink,
                    eventHandler,
                    eventListener,
                    out
                )
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            setEnableDecoderFallback(true)
            setEnableAudioTrackPlaybackParams(false)
        }

        val torrentStreaming = activeStreamingHash != null ||
            com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(url) != null
        val growingDownload = GrowingDownloadHelper.isGrowingDownloadUrl(applicationContext, url)
        val profile = bufferProfile(applicationContext, torrentStreaming || growingDownload)
        // Keep enough data for high-bitrate playback while respecting low-RAM devices.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                profile.minBufferMs,
                profile.maxBufferMs,
                profile.playbackBufferMs,
                profile.rebufferMs
            )
            .setBackBuffer(profile.backBufferMs, true)
            .setTargetBufferBytes(profile.targetBytes)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        val newPlayer = ExoPlayer.Builder(
            applicationContext,
            renderersFactory,
            buildMediaSourceFactory(applicationContext, torrentStreaming, growingDownload)
        )
            .setLoadControl(loadControl)
            // Seeking with closest sync enables instant playback without keyframe decoding stalls
            .setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ false
            )
            .setHandleAudioBecomingNoisy(appPreferences.isPauseOnHeadsetDisconnect())
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
            .setStuckBufferingDetectionTimeoutMs(25_000)
            .setStuckPlayingDetectionTimeoutMs(30_000)
            .setStuckPlayingNotEndingTimeoutMs(30_000)
            .setUsePlatformDiagnostics(true)
            .build().apply {
                var tspBuilder = trackSelectionParameters.buildUpon()
                if (!preferredAudioLang.equals("default", ignoreCase = true) && preferredAudioLang.isNotBlank()) {
                    tspBuilder = tspBuilder.setPreferredAudioLanguage(preferredAudioLang)
                }
                if (!subtitlesEnabled) {
                    tspBuilder = tspBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                } else if (preferredSubLang.isNotEmpty()) {
                    tspBuilder = tspBuilder.setPreferredTextLanguage(preferredSubLang)
                }
                trackSelectionParameters = tspBuilder.build()

                if (playbackSpeed != 1.0f) {
                    this.playbackParameters = PlaybackParameters(playbackSpeed)
                }
                if (repeatMode != Player.REPEAT_MODE_OFF) {
                    this.repeatMode = repeatMode
                }
                volume = if (isMuted) 0f else 1f

                if (url.isNotBlank()) {
                    val initialMetadata = androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist("Video")
                        .build()

                    val mediaUri = if (url.startsWith("/")) {
                        android.net.Uri.fromFile(java.io.File(url))
                    } else {
                        android.net.Uri.parse(url)
                    }

                    val mItem = MediaItem.Builder()
                        .setUri(mediaUri)
                        .setMediaMetadata(initialMetadata)
                        .build()

                    if (initialProgress > 0L) {
                        setMediaItem(mItem, initialProgress)
                    } else {
                        setMediaItem(mItem)
                    }
                    prepare()
                    playWhenReady = true
                }
            }

        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_POSITION_DISCONTINUITY,
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_AUDIO_SESSION_ID, Player.EVENT_PLAYER_ERROR)) {
                    haptics.invalidate()
                }
                if (events.contains(Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)) haptics.refreshTiming()
                haptics.setPlaying(player.isPlaying && player.volume > 0f)
            }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying.value = playing
                com.example.ymediaplayer.service.VideoPlaybackService.serviceInstance?.updateForegroundNotification()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    lastReadyAtMs = SystemClock.elapsedRealtime()
                    recoveryMessage.value = if (safeModeActive.value) "Playing in compatibility mode" else null
                    duration.value = newPlayer.duration.coerceAtLeast(0L)
                    val vs = newPlayer.videoSize
                    val rot = vs.unappliedRotationDegrees
                    val effW = if (rot == 90 || rot == 270) vs.height else vs.width
                    val effH = if (rot == 90 || rot == 270) vs.width else vs.height
                    if (effW > 0 && effH > 0) {
                        videoWidth.value = effW
                        videoHeight.value = effH
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    isPlaying.value = false
                }
                com.example.ymediaplayer.service.VideoPlaybackService.serviceInstance?.updateForegroundNotification()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    isPlaying.value = false
                }
                com.example.ymediaplayer.service.VideoPlaybackService.serviceInstance?.updateForegroundNotification()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                resetRecoveryForNewItem(applicationContext, mediaItem)
                com.example.ymediaplayer.service.VideoPlaybackService.serviceInstance?.updateForegroundNotification()
            }

            override fun onTracksChanged(tracks: Tracks) {
                val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                if (videoGroups.isNotEmpty()) {
                    val hasSupportedVideo = videoGroups.any { it.isSupported && it.isSelected }
                    if (!hasSupportedVideo && compatibilityFallbackRequest.value == null) {
                        triggerCompatibilityFallback(applicationContext, newPlayer, "Video format unsupported by device hardware")
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlaybackError(applicationContext, newPlayer, error)
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                val rot = videoSize.unappliedRotationDegrees
                val rawW = videoSize.width
                val rawH = videoSize.height
                val effectiveW = if (rot == 90 || rot == 270) rawH else rawW
                val effectiveH = if (rot == 90 || rot == 270) rawW else rawH
                if (effectiveW > 0 && effectiveH > 0) {
                    videoWidth.value = effectiveW
                    videoHeight.value = effectiveH
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                currentAudioSessionId.value = audioSessionId
            }
        }
        newPlayer.addListener(listener)
        playerListener = listener

        player = newPlayer
        val syncPlayerState = {
            currentVideoUrl.value = url
            currentVideoTitle.value = title
            isPlaying.value = newPlayer.isPlaying
            currentAudioSessionId.value = newPlayer.audioSessionId
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            syncPlayerState()
        } else {
            android.os.Handler(android.os.Looper.getMainLooper()).post(syncPlayerState)
        }

        if (handleAudioFocus) requestVideoAudioFocus(context)
        recordDiagnostic(
            applicationContext,
            "player_created",
            "buffer=${profile.minBufferMs}-${profile.maxBufferMs}ms, target=${profile.targetBytes / (1024 * 1024)}MB"
        )

        return newPlayer
    }

    fun setInitialDimensions(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            videoWidth.value = width
            videoHeight.value = height
        }
    }

    fun minimizeToMiniPlayer(url: String, title: String, width: Int = 0, height: Int = 0) {
        currentVideoUrl.value = url
        currentVideoTitle.value = title
        if (width > 0 && height > 0) {
            videoWidth.value = width
            videoHeight.value = height
        }
        isMiniPlayerActive.value = true
    }

    fun expandFromMiniPlayer() {
        isMiniPlayerActive.value = false
    }

    fun togglePlayPause() {
        val p = player ?: return
        if (p.isPlaying || p.playWhenReady) {
            manualPause()
        } else {
            com.example.ymediaplayer.service.MusicService.pauseMusic()
            manualPlay()
        }
    }

    fun closeMiniPlayer() {
        isMiniPlayerActive.value = false
        releasePlayer()
        currentVideoUrl.value = null
        currentVideoTitle.value = null
        videoWidth.value = 0
        videoHeight.value = 0
    }

    fun releasePlayer(clearSleepTimer: Boolean = true, clearQueue: Boolean = true) {
        soundProcessor = null
        dynamicsProcessor = null
        videoHaptics?.release()
        videoHaptics = null
        if (clearSleepTimer) setSleepTimer(0)
        if (clearQueue) activePlaylistQueue = null
        activeStreamingHash = null
        recoveryJob?.cancel()
        recoveryJob = null
        recoveryAttempt = 0
        safeModeActive.value = false
        recoveryMessage.value = null
        compatibilityFallbackRequest.value = null
        videoWidth.value = 0
        videoHeight.value = 0
        abandonVideoAudioFocus()
        try {
            com.example.ymediaplayer.service.VideoPlaybackService.stopService(com.example.ymediaplayer.YMediaApplication.instance)
        } catch (_: Exception) {}
        player?.let { p ->
            playerListener?.let { l -> p.removeListener(l) }
            playerListener = null
            try {
                p.volume = 0f
                p.pause()
                p.stop()
                p.release()
            } catch (_: Exception) {}
        }
        player = null
        isManuallyPaused = false
        isPlaying.value = false
        currentAudioSessionId.value = 0
    }

    private const val TAG = "VideoPlayback"
    private const val DIAGNOSTICS_FILE = "playback_diagnostics.log"
    private const val MAX_DIAGNOSTICS = 80
    private const val MAX_DIAGNOSTICS_FILE_BYTES = 512 * 1024L
    private const val STABLE_PLAYBACK_RESET_MS = 30_000L
}

/**
 * Pure queue index navigation helper for video playlists so ordered feeds like
 * Recently Added and Continue Watching never wrap around past their start/end
 * unless the user explicitly enables Repeat All.
 */
internal object VideoQueueNavigation {
    fun resolvePreviousIndex(
        currentIndex: Int,
        size: Int,
        repeatMode: Int
    ): Int {
        if (size <= 1 || currentIndex !in 0 until size) return -1
        return when {
            currentIndex > 0 -> currentIndex - 1
            repeatMode == Player.REPEAT_MODE_ALL -> size - 1
            else -> -1
        }
    }

    fun resolveNextIndex(
        currentIndex: Int,
        size: Int,
        repeatMode: Int,
        isShuffleOn: Boolean = false,
        randomIndexProvider: () -> Int = { (0 until size).random() }
    ): Int {
        if (size <= 1) return -1
        if (isShuffleOn) {
            var candidate = randomIndexProvider().coerceIn(0, size - 1)
            var guard = 0
            while (candidate == currentIndex && guard < 12) {
                candidate = randomIndexProvider().coerceIn(0, size - 1)
                guard++
            }
            if (candidate == currentIndex) {
                candidate = (currentIndex + 1) % size
            }
            return candidate
        }
        if (currentIndex < 0) return 0
        return when {
            currentIndex < size - 1 -> currentIndex + 1
            repeatMode == Player.REPEAT_MODE_ALL -> 0
            else -> -1
        }
    }
}
