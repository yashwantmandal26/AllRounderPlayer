package com.example.ymediaplayer.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Frame-locked capture cadence (~30fps active, throttled on battery saver)
private const val INITIAL_FADE_MS = 140
private const val ACTIVE_REST_MS = 28L
private const val BATTERY_SAVER_FADE_MS = 240
private const val BATTERY_SAVER_REST_MS = 140L

enum class VideoAmbientMode(
    val prefValue: String,
    val label: String,
    val shortLabel: String,
    val levelMultiplier: Float
) {
    BRIGHT("bright", "Ambient · Bright", "Bright", 0.90f),
    DARK("dark", "Ambient · Dark", "Dark", 0.46f),
    OFF("off", "Ambient · Off", "Off", 0f);

    fun next(): VideoAmbientMode = when (this) {
        BRIGHT -> DARK
        DARK -> OFF
        OFF -> BRIGHT
    }

    companion object {
        fun fromPref(value: String?): VideoAmbientMode =
            entries.firstOrNull { it.prefValue.equals(value, ignoreCase = true) } ?: BRIGHT
    }
}

internal data class AmbientLayout(
    val vidLeft: Float,
    val vidTop: Float,
    val vidRight: Float,
    val vidBottom: Float,
    val hasVertBars: Boolean,
    val hasHorizBars: Boolean,
    val fadeTopZero: Float,
    val peakTop: Float,
    val peakBottom: Float,
    val fadeBottomZero: Float,
    val fadeLeftZero: Float,
    val peakLeft: Float,
    val peakRight: Float,
    val fadeRightZero: Float
)

internal data class RenderedVideoRect(
    val vidLeft: Float,
    val vidTop: Float,
    val vidRight: Float,
    val vidBottom: Float,
    val hasTopBar: Boolean,
    val hasBottomBar: Boolean,
    val hasLeftBar: Boolean,
    val hasRightBar: Boolean
) {
    val hasAnyBars: Boolean get() = hasTopBar || hasBottomBar || hasLeftBar || hasRightBar
}

/**
 * Pure temporal + spatial smoothing and layout helpers for ambient backlight sampling so rapid
 * flashes, compression jitter, 8-bit contour banding, and aspect-ratio bar clipping never occur.
 */
internal object VideoAmbientMath {

    /**
     * Exponential moving average per RGB channel with deadband suppression (stops minor shimmer
     * on steady scenes) and per-step channel delta clamping (prevents sudden strobing flashes).
     */
    fun smoothAmbientPixels(
        previous: IntArray?,
        sampled: IntArray,
        blendAlpha: Float = 0.30f,
        deadband: Int = 3,
        maxStepPerChannel: Int = 28
    ): IntArray {
        val count = sampled.size
        if (count == 0) return IntArray(0)
        if (previous == null || previous.size != count) {
            return IntArray(count) { idx -> (sampled[idx] and 0x00FFFFFF) or (0xFF shl 24) }
        }
        val out = IntArray(count)
        val alpha = blendAlpha.coerceIn(0.05f, 1.0f)
        for (i in 0 until count) {
            val prev = previous[i]
            val curr = sampled[i]

            val pr = (prev ushr 16) and 0xFF
            val pg = (prev ushr 8) and 0xFF
            val pb = prev and 0xFF

            val cr = (curr ushr 16) and 0xFF
            val cg = (curr ushr 8) and 0xFF
            val cb = curr and 0xFF

            val dr = cr - pr
            val dg = cg - pg
            val db = cb - pb

            val nr = if (abs(dr) <= deadband) pr else {
                val delta = (dr * alpha).roundToInt().coerceIn(-maxStepPerChannel, maxStepPerChannel)
                val stepped = if (delta == 0) (if (dr > 0) 1 else -1) else delta
                (pr + stepped).coerceIn(0, 255)
            }
            val ng = if (abs(dg) <= deadband) pg else {
                val delta = (dg * alpha).roundToInt().coerceIn(-maxStepPerChannel, maxStepPerChannel)
                val stepped = if (delta == 0) (if (dg > 0) 1 else -1) else delta
                (pg + stepped).coerceIn(0, 255)
            }
            val nb = if (abs(db) <= deadband) pb else {
                val delta = (db * alpha).roundToInt().coerceIn(-maxStepPerChannel, maxStepPerChannel)
                val stepped = if (delta == 0) (if (db > 0) 1 else -1) else delta
                (pb + stepped).coerceIn(0, 255)
            }

            out[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        return out
    }

    /**
     * Multi-pass separable 5-tap Gaussian [1, 4, 6, 4, 1]/16 blur accumulated in floating point
     * across all passes (rounded only on final write) to avoid integer quantization plateaus.
     */
    fun blurSmallArgbGrid(pixels: IntArray, width: Int, height: Int, passes: Int = 3): IntArray {
        if (width <= 2 || height <= 2 || pixels.size != width * height) return pixels.copyOf()
        val size = pixels.size
        val srcR = FloatArray(size) { ((pixels[it] ushr 16) and 0xFF).toFloat() }
        val srcG = FloatArray(size) { ((pixels[it] ushr 8) and 0xFF).toFloat() }
        val srcB = FloatArray(size) { (pixels[it] and 0xFF).toFloat() }
        val dstR = FloatArray(size)
        val dstG = FloatArray(size)
        val dstB = FloatArray(size)
        val maxX = width - 1
        val maxY = height - 1
        val inv16 = 1f / 16f

        repeat(passes.coerceIn(1, 6)) {
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) {
                    val i0 = row + (x - 2).coerceAtLeast(0)
                    val i1 = row + (x - 1).coerceAtLeast(0)
                    val i2 = row + x
                    val i3 = row + (x + 1).coerceAtMost(maxX)
                    val i4 = row + (x + 2).coerceAtMost(maxX)

                    dstR[i2] = (srcR[i0] + 4f * srcR[i1] + 6f * srcR[i2] + 4f * srcR[i3] + srcR[i4]) * inv16
                    dstG[i2] = (srcG[i0] + 4f * srcG[i1] + 6f * srcG[i2] + 4f * srcG[i3] + srcG[i4]) * inv16
                    dstB[i2] = (srcB[i0] + 4f * srcB[i1] + 6f * srcB[i2] + 4f * srcB[i3] + srcB[i4]) * inv16
                }
            }
            for (y in 0 until height) {
                val r0 = (y - 2).coerceAtLeast(0) * width
                val r1 = (y - 1).coerceAtLeast(0) * width
                val r2 = y * width
                val r3 = (y + 1).coerceAtMost(maxY) * width
                val r4 = (y + 2).coerceAtMost(maxY) * width
                for (x in 0 until width) {
                    val o = r2 + x
                    srcR[o] = (dstR[r0 + x] + 4f * dstR[r1 + x] + 6f * dstR[o] + 4f * dstR[r3 + x] + dstR[r4 + x]) * inv16
                    srcG[o] = (dstG[r0 + x] + 4f * dstG[r1 + x] + 6f * dstG[o] + 4f * dstG[r3 + x] + dstG[r4 + x]) * inv16
                    srcB[o] = (dstB[r0 + x] + 4f * dstB[r1 + x] + 6f * dstB[o] + 4f * dstB[r3 + x] + dstB[r4 + x]) * inv16
                }
            }
        }
        return IntArray(size) { i ->
            val r = srcR[i].roundToInt().coerceIn(0, 255)
            val g = srcG[i].roundToInt().coerceIn(0, 255)
            val b = srcB[i].roundToInt().coerceIn(0, 255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    /**
     * Computes the exact fitted video rectangle and feather anchors for unit compatibility.
     */
    fun computeAmbientLayout(
        screenW: Float,
        screenH: Float,
        videoAspect: Float,
        spread: Float
    ): AmbientLayout {
        val w = screenW.coerceAtLeast(1f)
        val h = screenH.coerceAtLeast(1f)
        val aspect = videoAspect.coerceIn(0.1f, 10f)
        val screenAspect = w / h

        val (vidW, vidH) = if (screenAspect > aspect) {
            (h * aspect) to h
        } else {
            w to (w / aspect)
        }
        val vidLeft = ((w - vidW) * 0.5f).coerceAtLeast(0f)
        val vidTop = ((h - vidH) * 0.5f).coerceAtLeast(0f)
        val vidRight = (vidLeft + vidW).coerceAtMost(w)
        val vidBottom = (vidTop + vidH).coerceAtMost(h)

        val vertBar = vidTop
        val horizBar = vidLeft
        val hasVertBars = vertBar > 2f
        val hasHorizBars = horizBar > 2f

        val spreadNorm = ((spread.coerceIn(0f, 1.5f) - 0.2f) / 1.3f).coerceIn(0f, 1f)
        val reachFrac = 0.36f + spreadNorm * 0.70f

        val vertReach = if (hasVertBars) vertBar * reachFrac else 0f
        val horizReach = if (hasHorizBars) horizBar * reachFrac else 0f

        val peakTop = (vidTop / h).coerceIn(0f, 0.49f)
        val peakBottom = (vidBottom / h).coerceIn(0.51f, 1f)
        val fadeTopZero = if (hasVertBars) (vidTop - vertReach) / h else 0f
        val fadeBottomZero = if (hasVertBars) (vidBottom + vertReach) / h else 1f

        val peakLeft = (vidLeft / w).coerceIn(0f, 0.49f)
        val peakRight = (vidRight / w).coerceIn(0.51f, 1f)
        val fadeLeftZero = if (hasHorizBars) (vidLeft - horizReach) / w else 0f
        val fadeRightZero = if (hasHorizBars) (vidRight + horizReach) / w else 1f

        return AmbientLayout(
            vidLeft = vidLeft,
            vidTop = vidTop,
            vidRight = vidRight,
            vidBottom = vidBottom,
            hasVertBars = hasVertBars,
            hasHorizBars = hasHorizBars,
            fadeTopZero = fadeTopZero,
            peakTop = peakTop,
            peakBottom = peakBottom,
            fadeBottomZero = fadeBottomZero,
            fadeLeftZero = fadeLeftZero,
            peakLeft = peakLeft,
            peakRight = peakRight,
            fadeRightZero = fadeRightZero
        )
    }

    /**
     * Computes the exact rendered video rectangle inside [screenW] x [screenH] accounting for
     * [resizeMode] (FIT / ZOOM / FILL / FIXED_WIDTH / FIXED_HEIGHT), [zoomScale], [panX], and [panY],
     * across both vertical and horizontal videos in any phone/tablet orientation.
     */
    fun computeRenderedVideoRect(
        screenW: Float,
        screenH: Float,
        videoAspect: Float,
        resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
        zoomScale: Float = 1f,
        panX: Float = 0f,
        panY: Float = 0f
    ): RenderedVideoRect {
        val w = screenW.coerceAtLeast(1f)
        val h = screenH.coerceAtLeast(1f)
        val aspect = videoAspect.coerceIn(0.1f, 10f)
        val screenAspect = w / h

        val (baseW, baseH) = when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> w to h
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH -> w to (w / aspect)
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT -> (h * aspect) to h
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> {
                if (screenAspect > aspect) w to (w / aspect) else (h * aspect) to h
            }
            else -> { // RESIZE_MODE_FIT
                if (screenAspect > aspect) (h * aspect) to h else w to (w / aspect)
            }
        }

        val safeZoom = zoomScale.coerceAtLeast(0.1f)
        val scaledW = baseW * safeZoom
        val scaledH = baseH * safeZoom
        val vidLeft = (w - scaledW) * 0.5f + panX
        val vidTop = (h - scaledH) * 0.5f + panY
        val vidRight = vidLeft + scaledW
        val vidBottom = vidTop + scaledH

        return RenderedVideoRect(
            vidLeft = vidLeft,
            vidTop = vidTop,
            vidRight = vidRight,
            vidBottom = vidBottom,
            hasTopBar = vidTop > 1.5f,
            hasBottomBar = vidBottom < h - 1.5f,
            hasLeftBar = vidLeft > 1.5f,
            hasRightBar = vidRight < w - 1.5f
        )
    }
}

/**
 * MyCinema-inspired borderless edge-reflected ambient composition for Android phones & tablets.
 *
 * - Reflects a narrow edge strip seamlessly outward into top, bottom, left, right, and corner bars
 *   with ZERO fade-to-black borders.
 * - Supports 3 modes: [VideoAmbientMode.BRIGHT] (default), [VideoAmbientMode.DARK], and [VideoAmbientMode.OFF].
 * - Adapts automatically across horizontal & vertical videos, portrait & landscape orientations,
 *   pinch-zoom-out, ExoPlayer (TextureView & SurfaceView), and LibVLC fallback.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoAmbientBackdrop(
    playerView: PlayerView,
    mediaUrl: String,
    ambientMode: VideoAmbientMode = VideoAmbientMode.BRIGHT,
    isPlaying: Boolean = true,
    glowStrength: Float = 1.0f,
    spread: Float = 1.34f,
    saturation: Float = 1.05f,
    batterySaver: Boolean = false,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    zoomScale: Float = 1f,
    panX: Float = 0f,
    panY: Float = 0f,
    vlcLayoutView: View? = null,
    isVlcFallbackActive: Boolean = false,
    vlcVideoWidth: Int = 0,
    vlcVideoHeight: Int = 0,
    vlcPositionMs: Long = 0L
) {
    if (ambientMode == VideoAmbientMode.OFF) return

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentFrame = remember(playerView, mediaUrl) { mutableStateOf<ImageBitmap?>(null) }
    val previousFrame = remember(playerView, mediaUrl) { mutableStateOf<ImageBitmap?>(null) }
    val currentRawBitmap = remember(playerView, mediaUrl) { mutableStateOf<Bitmap?>(null) }
    val previousRawBitmap = remember(playerView, mediaUrl) { mutableStateOf<Bitmap?>(null) }
    val exactVideoAspect = remember(playerView, mediaUrl) { mutableFloatStateOf(16f / 9f) }
    val frameRevision = remember(playerView, mediaUrl) { mutableLongStateOf(0L) }
    val crossfadeAlpha = remember(playerView, mediaUrl) { Animatable(1f) }

    val playing = rememberUpdatedState(isPlaying)
    val saveBattery = rememberUpdatedState(batterySaver)
    val spreadState = rememberUpdatedState(spread)
    val vlcActiveState = rememberUpdatedState(isVlcFallbackActive)
    val vlcLayoutState = rememberUpdatedState(vlcLayoutView)
    val vlcWidthState = rememberUpdatedState(vlcVideoWidth)
    val vlcHeightState = rememberUpdatedState(vlcVideoHeight)
    val vlcPositionState = rememberUpdatedState(vlcPositionMs)

    val workerThread = remember { HandlerThread("AmbientCapture").apply { start() } }
    val bgHandler = remember(workerThread) { Handler(workerThread.looper) }
    DisposableEffect(workerThread) {
        onDispose { workerThread.quitSafely() }
    }

    LaunchedEffect(playerView, mediaUrl, lifecycle) {
        if (mediaUrl.isBlank()) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastPosition = Long.MIN_VALUE
            var reusableBitmap: Bitmap? = null
            var frameBitmapA: Bitmap? = null
            var frameBitmapB: Bitmap? = null
            var imageBitmapA: ImageBitmap? = null
            var imageBitmapB: ImageBitmap? = null
            var useSlotA = true
            var allocatedW = 0
            var allocatedH = 0
            var smoothedPixels: IntArray? = null
            var sampledPixels = IntArray(0)

            while (isActive) {
                val usingVlc = vlcActiveState.value
                val player = if (usingVlc) null else playerView.player
                val playbackState = if (usingVlc) Player.STATE_READY else (player?.playbackState ?: Player.STATE_IDLE)
                val position = if (usingVlc) vlcPositionState.value else (player?.currentPosition ?: 0L)

                if (!usingVlc && (playbackState == Player.STATE_IDLE ||
                    (playbackState == Player.STATE_BUFFERING && currentFrame.value != null))
                ) {
                    delay(250L)
                    continue
                }
                if (!playing.value && currentFrame.value != null && position == lastPosition) {
                    delay(320L)
                    continue
                }
                withFrameNanos { }

                val (vw, vh) = if (usingVlc) {
                    val vW = vlcWidthState.value.takeIf { it > 0 }?.toFloat()
                    val vH = vlcHeightState.value.takeIf { it > 0 }?.toFloat()
                    val sv = findActiveVideoSurfaceView(playerView, vlcLayoutState.value, true)
                    (vW ?: sv?.width?.takeIf { it > 0 }?.toFloat() ?: 16f) to
                        (vH ?: sv?.height?.takeIf { it > 0 }?.toFloat() ?: 9f)
                } else {
                    val videoSize = player?.videoSize
                    val pixelRatio = videoSize?.pixelWidthHeightRatio?.takeIf { it > 0f } ?: 1f
                    val rawVw = videoSize?.width?.takeIf { it > 0 }?.let { it * pixelRatio }
                    val rawVh = videoSize?.height?.takeIf { it > 0 }?.toFloat()
                    val surfaceView = playerView.videoSurfaceView
                    (rawVw ?: surfaceView?.width?.takeIf { it > 0 }?.toFloat() ?: 16f) to
                        (rawVh ?: surfaceView?.height?.takeIf { it > 0 }?.toFloat() ?: 9f)
                }
                exactVideoAspect.floatValue = (vw / vh).coerceIn(0.1f, 10f)

                // Match MyCinema's 128px long-edge sample resolution, adapted for vertical & horizontal videos
                val maxDim = 128
                val (sampleW, sampleH) = if (vw >= vh) {
                    maxDim to max(48, (maxDim * (vh / vw)).roundToInt())
                } else {
                    max(48, (maxDim * (vw / vh)).roundToInt()) to maxDim
                }

                var activeTarget = reusableBitmap
                if (activeTarget == null || allocatedW != sampleW || allocatedH != sampleH) {
                    allocatedW = sampleW
                    allocatedH = sampleH
                    val created = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
                    reusableBitmap = created
                    activeTarget = created
                    val bA = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
                    val bB = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
                    frameBitmapA = bA
                    frameBitmapB = bB
                    imageBitmapA = bA.asImageBitmap()
                    imageBitmapB = bB.asImageBitmap()
                    useSlotA = true
                    smoothedPixels = null
                    sampledPixels = IntArray(sampleW * sampleH)
                }

                val target = activeTarget
                val captured = if (usingVlc) {
                    val sv = findActiveVideoSurfaceView(playerView, vlcLayoutState.value, true)
                    if (sv != null && sv.width > 0 && sv.height > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        captureSurfaceFrame(sv, target, bgHandler)
                    } else false
                } else {
                    when (val surface = playerView.videoSurfaceView) {
                        is TextureView -> if (surface.isAvailable && surface.width > 0 && surface.height > 0) {
                            try {
                                surface.getBitmap(target)
                                true
                            } catch (_: Throwable) {
                                false
                            }
                        } else false
                        is SurfaceView -> if (surface.width > 0 && surface.height > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            captureSurfaceFrame(surface, target, bgHandler)
                        } else false
                        else -> false
                    }
                }

                if (isActive && captured) {
                    val prevSmoothed = smoothedPixels
                    val destBmp = if (useSlotA) frameBitmapA else frameBitmapB
                    val destImg = if (useSlotA) imageBitmapA else imageBitmapB
                    val blurPasses = (2 + (spreadState.value.coerceIn(0.2f, 1.5f) * 1.8f).roundToInt()).coerceIn(2, 5)
                    val isBatterySaver = saveBattery.value
                    val updatedSmoothed = withContext(Dispatchers.Default) {
                        target.getPixels(sampledPixels, 0, sampleW, 0, 0, sampleW, sampleH)
                        val smoothed = VideoAmbientMath.smoothAmbientPixels(
                            previous = prevSmoothed,
                            sampled = sampledPixels,
                            blendAlpha = if (isBatterySaver) 0.42f else 0.58f,
                            deadband = 2,
                            maxStepPerChannel = if (isBatterySaver) 56 else 104
                        )
                        val blurredPixels = VideoAmbientMath.blurSmallArgbGrid(
                            pixels = smoothed,
                            width = sampleW,
                            height = sampleH,
                            passes = blurPasses
                        )
                        destBmp?.setPixels(blurredPixels, 0, sampleW, 0, 0, sampleW, sampleH)
                        smoothed
                    }
                    smoothedPixels = updatedSmoothed
                    useSlotA = !useSlotA

                    if (destImg != null && destBmp != null) {
                        if (currentFrame.value == null) {
                            previousFrame.value = null
                            previousRawBitmap.value = null
                            crossfadeAlpha.snapTo(0f)
                            currentFrame.value = destImg
                            currentRawBitmap.value = destBmp
                            frameRevision.longValue += 1L
                            crossfadeAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = INITIAL_FADE_MS, easing = LinearEasing)
                            )
                        } else if (isBatterySaver) {
                            previousFrame.value = currentFrame.value
                            previousRawBitmap.value = currentRawBitmap.value
                            crossfadeAlpha.snapTo(0f)
                            currentFrame.value = destImg
                            currentRawBitmap.value = destBmp
                            frameRevision.longValue += 1L
                            crossfadeAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = BATTERY_SAVER_FADE_MS, easing = LinearEasing)
                            )
                        } else {
                            previousFrame.value = null
                            previousRawBitmap.value = null
                            currentFrame.value = destImg
                            currentRawBitmap.value = destBmp
                            frameRevision.longValue += 1L
                            crossfadeAlpha.snapTo(1f)
                        }
                    }
                    lastPosition = position
                }

                val restMs = if (saveBattery.value) BATTERY_SAVER_REST_MS else ACTIVE_REST_MS
                delay(restMs)
            }
        }
    }

    // Faithful cinema color saturation (avoids neon clipping while respecting user preference)
    val effectiveSaturation = (1.12f * saturation.coerceIn(0.4f, 2.5f)).coerceIn(0.3f, 2.8f)
    val ambientLevel = (ambientMode.levelMultiplier * glowStrength.coerceIn(0.2f, 1.8f)).coerceIn(0.08f, 1.35f)
    // MyCinema uses 0.06 reflection depth; map spread smoothly around 0.055..0.115
    val reflectionDepth = (0.055f + ((spread.coerceIn(0.2f, 1.5f) - 0.2f) / 1.3f) * 0.06f).coerceIn(0.055f, 0.12f)

    // Single-pass floating-point AGSL shader on Android 13+:
    // Matches MyCinema's 2D edge-reflected composition with zero fade-to-black borders on top, bottom,
    // left, right, or corners, plus 9-tap GPU blur, float saturation, and per-pixel IGN dithering.
    val agslAmbientShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                RuntimeShader(
                    """
                    uniform shader uBmpCurr;
                    uniform shader uBmpPrev;
                    uniform float2 uSize;
                    uniform float2 uBmpSize;
                    uniform float4 uVidRect;   // (vidLeft, vidTop, vidRight, vidBottom) px
                    uniform float uReflDepth;  // Narrow edge reflection depth (~0.06..0.11)
                    uniform float uSaturation;
                    uniform float uAmbientLevel;
                    uniform float uCrossfade;

                    float2 mapReflectedEdgeUv(float2 fc) {
                        float vidW = max(uVidRect.z - uVidRect.x, 1.0);
                        float vidH = max(uVidRect.w - uVidRect.y, 1.0);
                        float2 fg = float2((fc.x - uVidRect.x) / vidW, (fc.y - uVidRect.y) / vidH);
                        float2 margin = max(abs(fg - 0.5) - 0.5, float2(0.0));

                        float gapX = fg.x < 0.0 ? max(uVidRect.x, 1.0) / vidW : max(uSize.x - uVidRect.z, 1.0) / vidW;
                        float gapY = fg.y < 0.0 ? max(uVidRect.y, 1.0) / vidH : max(uSize.y - uVidRect.w, 1.0) / vidH;

                        float2 depth = margin * min(float2(1.0), float2(uReflDepth) / max(float2(gapX, gapY), float2(0.0001)));
                        float2 edgeClamped = clamp(fg, float2(0.012), float2(0.988));
                        float2 s = float2(fg.x < 0.5 ? -1.0 : 1.0, fg.y < 0.5 ? -1.0 : 1.0);
                        return clamp(edgeClamped - s * depth, float2(0.005), float2(0.995));
                    }

                    float3 blur9Curr(float2 p) {
                        float2 maxP = max(uBmpSize - 0.5, float2(0.5));
                        float2 r = float2(3.5, 3.5);
                        float3 c = uBmpCurr.eval(clamp(p, float2(0.5), maxP)).rgb * 0.25;
                        c += (
                            uBmpCurr.eval(clamp(p + float2(r.x, 0.0), float2(0.5), maxP)).rgb +
                            uBmpCurr.eval(clamp(p - float2(r.x, 0.0), float2(0.5), maxP)).rgb +
                            uBmpCurr.eval(clamp(p + float2(0.0, r.y), float2(0.5), maxP)).rgb +
                            uBmpCurr.eval(clamp(p - float2(0.0, r.y), float2(0.5), maxP)).rgb
                        ) * 0.125;
                        c += (
                            uBmpCurr.eval(clamp(p + float2(r.x, r.y), float2(0.5), maxP)).rgb +
                            uBmpCurr.eval(clamp(p + float2(-r.x, r.y), float2(0.5), maxP)).rgb +
                            uBmpCurr.eval(clamp(p + float2(r.x, -r.y), float2(0.5), maxP)).rgb +
                            uBmpCurr.eval(clamp(p + float2(-r.x, -r.y), float2(0.5), maxP)).rgb
                        ) * 0.0625;
                        return c;
                    }

                    float3 blur9Prev(float2 p) {
                        float2 maxP = max(uBmpSize - 0.5, float2(0.5));
                        float2 r = float2(3.5, 3.5);
                        float3 c = uBmpPrev.eval(clamp(p, float2(0.5), maxP)).rgb * 0.25;
                        c += (
                            uBmpPrev.eval(clamp(p + float2(r.x, 0.0), float2(0.5), maxP)).rgb +
                            uBmpPrev.eval(clamp(p - float2(r.x, 0.0), float2(0.5), maxP)).rgb +
                            uBmpPrev.eval(clamp(p + float2(0.0, r.y), float2(0.5), maxP)).rgb +
                            uBmpPrev.eval(clamp(p - float2(0.0, r.y), float2(0.5), maxP)).rgb
                        ) * 0.125;
                        c += (
                            uBmpPrev.eval(clamp(p + float2(r.x, r.y), float2(0.5), maxP)).rgb +
                            uBmpPrev.eval(clamp(p + float2(-r.x, r.y), float2(0.5), maxP)).rgb +
                            uBmpPrev.eval(clamp(p + float2(r.x, -r.y), float2(0.5), maxP)).rgb +
                            uBmpPrev.eval(clamp(p + float2(-r.x, -r.y), float2(0.5), maxP)).rgb
                        ) * 0.0625;
                        return c;
                    }

                    half4 main(float2 fragCoord) {
                        float2 uv = mapReflectedEdgeUv(fragCoord);
                        float2 px = uv * uBmpSize;
                        float3 rgb = blur9Curr(px);
                        if (uCrossfade < 0.998) {
                            float3 prevRgb = blur9Prev(px);
                            rgb = mix(prevRgb, rgb, clamp(uCrossfade, 0.0, 1.0));
                        }

                        float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
                        rgb = clamp(mix(float3(luma), rgb, uSaturation), 0.0, 1.0);
                        float3 lit = clamp(rgb * uAmbientLevel, 0.0, 1.0);

                        // Per-pixel Interleaved Gradient Noise dithering prevents 8-bit OLED banding
                        float maxLit = max(lit.r, max(lit.g, lit.b));
                        float ditherWeight = smoothstep(0.0, 1.0 / 255.0, maxLit);
                        float ign = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
                        lit = clamp(lit + ((ign - 0.5) / 255.0) * ditherWeight, 0.0, 1.0);
                        return half4(half3(lit), 1.0);
                    }
                    """.trimIndent()
                )
            }.getOrNull()
        } else {
            null
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslAmbientShader != null) {
        val shaderPaint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
                isFilterBitmap = true
                isDither = true
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    @Suppress("UNUSED_VARIABLE")
                    val rev = frameRevision.longValue
                    val currBmp = currentRawBitmap.value ?: return@drawBehind
                    val prevBmp = previousRawBitmap.value
                    val w = size.width
                    val h = size.height
                    if (w <= 8f || h <= 8f) return@drawBehind

                    val rect = VideoAmbientMath.computeRenderedVideoRect(
                        screenW = w,
                        screenH = h,
                        videoAspect = exactVideoAspect.floatValue,
                        resizeMode = resizeMode,
                        zoomScale = zoomScale,
                        panX = panX,
                        panY = panY
                    )
                    if (!rect.hasAnyBars) return@drawBehind

                    val cf = crossfadeAlpha.value.coerceIn(0f, 1f)
                    val currShader = BitmapShader(currBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                        filterMode = BitmapShader.FILTER_MODE_LINEAR
                    }
                    val prevShader = if (prevBmp != null && cf < 0.998f) {
                        BitmapShader(prevBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                            filterMode = BitmapShader.FILTER_MODE_LINEAR
                        }
                    } else {
                        currShader
                    }

                    agslAmbientShader.setInputShader("uBmpCurr", currShader)
                    agslAmbientShader.setInputShader("uBmpPrev", prevShader)
                    agslAmbientShader.setFloatUniform("uSize", w, h)
                    agslAmbientShader.setFloatUniform("uBmpSize", currBmp.width.toFloat(), currBmp.height.toFloat())
                    agslAmbientShader.setFloatUniform(
                        "uVidRect",
                        rect.vidLeft, rect.vidTop, rect.vidRight, rect.vidBottom
                    )
                    agslAmbientShader.setFloatUniform("uReflDepth", reflectionDepth)
                    agslAmbientShader.setFloatUniform("uSaturation", effectiveSaturation)
                    agslAmbientShader.setFloatUniform("uAmbientLevel", ambientLevel)
                    agslAmbientShader.setFloatUniform("uCrossfade", if (prevBmp != null) cf else 1f)

                    drawIntoCanvas { canvas ->
                        shaderPaint.shader = agslAmbientShader
                        canvas.nativeCanvas.drawRect(0f, 0f, w, h, shaderPaint)
                        shaderPaint.shader = null
                    }
                }
        )
        return
    }

    // Android 7-12 fallback: 3x3 mirrored edge-tile composition (same geometry as MyCinema's HTML5 fallback)
    // with zero fade-to-black borders on top, bottom, left, right, or corners.
    val colorMatrix = remember(effectiveSaturation) {
        ColorMatrix().apply { setToSaturation(effectiveSaturation) }
    }
    val ambientColorFilter = remember(colorMatrix) { ColorFilter.colorMatrix(colorMatrix) }

    Box(
        Modifier
            .fillMaxSize()
            .blur(radius = 26.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            .drawBehind {
                @Suppress("UNUSED_VARIABLE")
                val rev = frameRevision.longValue
                val cf = crossfadeAlpha.value.coerceIn(0f, 1f)
                val prev = previousFrame.value
                val curr = currentFrame.value
                val w = size.width
                val h = size.height
                if (w <= 8f || h <= 8f) return@drawBehind

                val rect = VideoAmbientMath.computeRenderedVideoRect(
                    screenW = w,
                    screenH = h,
                    videoAspect = exactVideoAspect.floatValue,
                    resizeMode = resizeMode,
                    zoomScale = zoomScale,
                    panX = panX,
                    panY = panY
                )
                if (!rect.hasAnyBars) return@drawBehind

                data class AxisTile(
                    val srcStart: Int,
                    val srcSize: Int,
                    val dstStart: Float,
                    val dstSize: Float,
                    val reflected: Boolean
                )

                fun buildAxisTiles(bmpDim: Int, startPx: Float, endPx: Float, screenDim: Float): List<AxisTile> {
                    val vidDim = (endPx - startPx).coerceAtLeast(1f)
                    val list = ArrayList<AxisTile>(3)
                    if (startPx > 0.5f) {
                        val depthFrac = min(reflectionDepth, startPx / vidDim).coerceAtLeast(0.02f)
                        val srcLen = (bmpDim * depthFrac).roundToInt().coerceIn(2, bmpDim)
                        list.add(AxisTile(0, srcLen, 0f, startPx, reflected = true))
                    }
                    val clampedStart = startPx.coerceIn(0f, screenDim)
                    val clampedEnd = endPx.coerceIn(0f, screenDim)
                    if (clampedEnd - clampedStart > 0.5f) {
                        val srcStartFrac = ((clampedStart - startPx) / vidDim).coerceIn(0f, 1f)
                        val srcEndFrac = ((clampedEnd - startPx) / vidDim).coerceIn(0f, 1f)
                        val s0 = (srcStartFrac * bmpDim).roundToInt().coerceIn(0, bmpDim - 1)
                        val sLen = ((srcEndFrac - srcStartFrac) * bmpDim).roundToInt().coerceIn(1, bmpDim - s0)
                        list.add(AxisTile(s0, sLen, clampedStart, clampedEnd - clampedStart, reflected = false))
                    }
                    if (endPx < screenDim - 0.5f) {
                        val tailSize = screenDim - endPx
                        val depthFrac = min(reflectionDepth, tailSize / vidDim).coerceAtLeast(0.02f)
                        val srcLen = (bmpDim * depthFrac).roundToInt().coerceIn(2, bmpDim)
                        list.add(AxisTile((bmpDim - srcLen).coerceAtLeast(0), srcLen, endPx, tailSize, reflected = true))
                    }
                    return list
                }

                fun DrawScope.renderReflectedTiles(image: ImageBitmap, alphaRatio: Float) {
                    val effectiveAlpha = (alphaRatio * ambientLevel).coerceIn(0f, 1f)
                    if (effectiveAlpha <= 0.005f) return
                    val xTiles = buildAxisTiles(image.width, rect.vidLeft, rect.vidRight, w)
                    val yTiles = buildAxisTiles(image.height, rect.vidTop, rect.vidBottom, h)

                    for (tx in xTiles) {
                        for (ty in yTiles) {
                            if (!tx.reflected && !ty.reflected) continue
                            val dstW = tx.dstSize.roundToInt().coerceAtLeast(1)
                            val dstH = ty.dstSize.roundToInt().coerceAtLeast(1)
                            val sx = if (tx.reflected) -1f else 1f
                            val sy = if (ty.reflected) -1f else 1f
                            val px = tx.dstStart + tx.dstSize * 0.5f
                            val py = ty.dstStart + ty.dstSize * 0.5f

                            withTransform({
                                scale(sx, sy, pivot = androidx.compose.ui.geometry.Offset(px, py))
                            }) {
                                drawImage(
                                    image = image,
                                    srcOffset = IntOffset(tx.srcStart, ty.srcStart),
                                    srcSize = IntSize(tx.srcSize, ty.srcSize),
                                    dstOffset = IntOffset(tx.dstStart.roundToInt(), ty.dstStart.roundToInt()),
                                    dstSize = IntSize(dstW, dstH),
                                    colorFilter = ambientColorFilter,
                                    filterQuality = FilterQuality.High,
                                    alpha = effectiveAlpha
                                )
                            }
                        }
                    }
                }

                if (prev != null && cf < 0.995f) renderReflectedTiles(prev, 1f)
                if (curr != null) renderReflectedTiles(curr, if (prev != null) cf else 1f)
            }
    )
}

private suspend fun captureSurfaceFrame(
    surface: SurfaceView,
    destination: Bitmap,
    handler: Handler
): Boolean {
    if (!surface.holder.surface.isValid) return false
    return suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(surface, destination, { result ->
                if (continuation.isActive) {
                    continuation.resume(result == PixelCopy.SUCCESS)
                }
            }, handler)
        } catch (_: Throwable) {
            if (continuation.isActive) continuation.resume(false)
        }
    }
}
