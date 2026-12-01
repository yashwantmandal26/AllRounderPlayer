package com.example.ymediaplayer.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

// Fast frame-locked cadence so ambient glow tracks the displayed video frame with minimal delay
private const val INITIAL_FADE_MS = 140
private const val ACTIVE_REST_MS = 24L
private const val BATTERY_SAVER_FADE_MS = 260
private const val BATTERY_SAVER_REST_MS = 140L

/**
 * Pure temporal + spatial smoothing helpers for ambient backlight sampling so rapid flashes,
 * compression jitter, and single-frame decoder glitches never cause strobe/flicker.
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
     * Multi-pass separable 5-tap Gaussian [1, 4, 6, 4, 1]/16 blur on the sampled frame grid
     * for silky-smooth, band-free ambient color dispersion across all Android API levels.
     */
    fun blurSmallArgbGrid(pixels: IntArray, width: Int, height: Int, passes: Int = 3): IntArray {
        if (width <= 2 || height <= 2 || pixels.size != width * height) return pixels.copyOf()
        var src = pixels.copyOf()
        var dst = IntArray(pixels.size)
        val maxX = width - 1
        val maxY = height - 1

        repeat(passes.coerceIn(1, 6)) {
            // Horizontal 5-tap [1, 4, 6, 4, 1] / 16 pass
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) {
                    val p0 = src[row + (x - 2).coerceAtLeast(0)]
                    val p1 = src[row + (x - 1).coerceAtLeast(0)]
                    val p2 = src[row + x]
                    val p3 = src[row + (x + 1).coerceAtMost(maxX)]
                    val p4 = src[row + (x + 2).coerceAtMost(maxX)]

                    val r = (((p0 ushr 16) and 0xFF) + (((p1 ushr 16) and 0xFF) shl 2) + (((p2 ushr 16) and 0xFF) * 6) + (((p3 ushr 16) and 0xFF) shl 2) + ((p4 ushr 16) and 0xFF) + 8) ushr 4
                    val g = (((p0 ushr 8) and 0xFF) + (((p1 ushr 8) and 0xFF) shl 2) + (((p2 ushr 8) and 0xFF) * 6) + (((p3 ushr 8) and 0xFF) shl 2) + ((p4 ushr 8) and 0xFF) + 8) ushr 4
                    val b = ((p0 and 0xFF) + ((p1 and 0xFF) shl 2) + ((p2 and 0xFF) * 6) + ((p3 and 0xFF) shl 2) + (p4 and 0xFF) + 8) ushr 4
                    dst[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            // Vertical 5-tap [1, 4, 6, 4, 1] / 16 pass
            for (y in 0 until height) {
                val r0 = (y - 2).coerceAtLeast(0) * width
                val r1 = (y - 1).coerceAtLeast(0) * width
                val r2 = y * width
                val r3 = (y + 1).coerceAtMost(maxY) * width
                val r4 = (y + 2).coerceAtMost(maxY) * width
                for (x in 0 until width) {
                    val p0 = dst[r0 + x]
                    val p1 = dst[r1 + x]
                    val p2 = dst[r2 + x]
                    val p3 = dst[r3 + x]
                    val p4 = dst[r4 + x]

                    val r = (((p0 ushr 16) and 0xFF) + (((p1 ushr 16) and 0xFF) shl 2) + (((p2 ushr 16) and 0xFF) * 6) + (((p3 ushr 16) and 0xFF) shl 2) + ((p4 ushr 16) and 0xFF) + 8) ushr 4
                    val g = (((p0 ushr 8) and 0xFF) + (((p1 ushr 8) and 0xFF) shl 2) + (((p2 ushr 8) and 0xFF) * 6) + (((p3 ushr 8) and 0xFF) shl 2) + ((p4 ushr 8) and 0xFF) + 8) ushr 4
                    val b = ((p0 and 0xFF) + ((p1 and 0xFF) shl 2) + ((p2 and 0xFF) * 6) + ((p3 and 0xFF) shl 2) + (p4 and 0xFF) + 8) ushr 4
                    src[r2 + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        return src
    }
}

/**
 * Flicker-free, cinematic Ambilight-style ambient backlighting.
 *
 * 1. Temporal EMA smoothing + step clamping on low-res grid eliminates strobe/action flicker.
 * 2. Offscreen composited crossfade (prev @ 1.0f underneath, curr @ cf on top) keeps total
 *    luminosity 100% constant during transitions — zero dip to black at midpoint.
 * 3. Sequential capture + fade cycle guarantees every fade finishes to 1.0f cleanly before the next sample.
 * 4. CPU pre-blur on tiny 36x20 grid paired with lightweight GPU blur removes RenderEffect stutter.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoAmbientBackdrop(
    playerView: PlayerView,
    mediaUrl: String,
    isPlaying: Boolean = true,
    glowStrength: Float = 1.0f,
    spread: Float = 0.5f,
    saturation: Float = 1.0f,
    batterySaver: Boolean = false
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentFrame = remember(playerView, mediaUrl) { mutableStateOf<ImageBitmap?>(null) }
    val previousFrame = remember(playerView, mediaUrl) { mutableStateOf<ImageBitmap?>(null) }
    val crossfadeAlpha = remember(playerView, mediaUrl) { Animatable(1f) }

    val playing = rememberUpdatedState(isPlaying)
    val saveBattery = rememberUpdatedState(batterySaver)
    val spreadState = rememberUpdatedState(spread)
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
                val player = playerView.player
                val playbackState = player?.playbackState ?: Player.STATE_IDLE
                val position = player?.currentPosition ?: 0L

                if (playbackState == Player.STATE_IDLE ||
                    (playbackState == Player.STATE_BUFFERING && currentFrame.value != null)
                ) {
                    delay(250L)
                    continue
                }
                if (!playing.value && currentFrame.value != null && position == lastPosition) {
                    delay(350L)
                    continue
                }
                withFrameNanos { }

                val videoSize = player?.videoSize
                val vw = videoSize?.width?.takeIf { it > 0 }
                    ?: (playerView.videoSurfaceView as? SurfaceView)?.width?.takeIf { it > 0 }
                    ?: 16
                val vh = videoSize?.height?.takeIf { it > 0 }
                    ?: (playerView.videoSurfaceView as? SurfaceView)?.height?.takeIf { it > 0 }
                    ?: 9

                val maxDim = 76
                val (sampleW, sampleH) = if (vw >= vh) {
                    maxDim to max(24, (maxDim * (vh.toFloat() / vw)).roundToInt())
                } else {
                    max(24, (maxDim * (vw.toFloat() / vh)).roundToInt()) to maxDim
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
                val captured = when (val surface = playerView.videoSurfaceView) {
                    is TextureView -> if (surface.isAvailable && surface.width > 0 && surface.height > 0) {
                        try {
                            surface.getBitmap(target)
                            true
                        } catch (_: Throwable) {
                            false
                        }
                    } else false
                    is SurfaceView -> if (surface.width > 0 && surface.height > 0) {
                        captureSurfaceFrame(surface, target, bgHandler)
                    } else false
                    else -> false
                }

                if (isActive && captured) {
                    val prevSmoothed = smoothedPixels
                    val destBmp = if (useSlotA) frameBitmapA else frameBitmapB
                    val destImg = if (useSlotA) imageBitmapA else imageBitmapB
                    val blurPasses = (3 + (spreadState.value.coerceIn(0.1f, 1.5f) * 2f).roundToInt()).coerceIn(3, 6)
                    val isBatterySaver = saveBattery.value
                    val updatedSmoothed = withContext(Dispatchers.Default) {
                        target.getPixels(sampledPixels, 0, sampleW, 0, 0, sampleW, sampleH)
                        val smoothed = VideoAmbientMath.smoothAmbientPixels(
                            previous = prevSmoothed,
                            sampled = sampledPixels,
                            blendAlpha = if (isBatterySaver) 0.45f else 0.72f,
                            deadband = 2,
                            maxStepPerChannel = if (isBatterySaver) 64 else 120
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

                    if (destImg != null) {
                        if (currentFrame.value == null) {
                            previousFrame.value = null
                            crossfadeAlpha.snapTo(0f)
                            currentFrame.value = destImg
                            crossfadeAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = INITIAL_FADE_MS, easing = LinearEasing)
                            )
                        } else if (isBatterySaver) {
                            previousFrame.value = currentFrame.value
                            crossfadeAlpha.snapTo(0f)
                            currentFrame.value = destImg
                            crossfadeAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = BATTERY_SAVER_FADE_MS, easing = LinearEasing)
                            )
                        } else {
                            // Direct frame-locked update with fast temporal EMA — zero crossfade lag
                            previousFrame.value = null
                            currentFrame.value = destImg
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

    val colorMatrix = remember(saturation) {
        ColorMatrix().apply {
            setToSaturation((1.85f * saturation.coerceIn(0.4f, 2.5f)).coerceIn(0.2f, 4.0f))
        }
    }
    val ambientColorFilter = remember(colorMatrix) { ColorFilter.colorMatrix(colorMatrix) }

    // +5% larger visible reach into top/bottom/side areas with silky high-res Gaussian + GPU blur
    val ambientScale = 1.44f + (spread.coerceIn(0.1f, 1.5f) * 0.78f)
    val effectiveGlow = glowStrength.coerceIn(0.2f, 2.0f)
    val layerAlpha = (effectiveGlow * 0.94f).coerceIn(0.18f, 1.0f)

    Box(
        Modifier
            .fillMaxSize()
            .blur(radius = 20.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    ) {
        // Offscreen-composited Ambient Glow Layer with full-canvas DstIn feathering
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = layerAlpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawBehind {
                    val cf = crossfadeAlpha.value.coerceIn(0f, 1f)
                    val prev = previousFrame.value
                    val curr = currentFrame.value

                    var drawnLeft = 0
                    var drawnTop = 0
                    var drawnRight = 0
                    var drawnBottom = 0
                    var hasDrawn = false

                    fun DrawScope.renderAmbientImage(image: ImageBitmap, alphaRatio: Float) {
                        if (alphaRatio <= 0.005f) return
                        val screenW = size.width
                        val screenH = size.height
                        if (screenW <= 0f || screenH <= 0f) return

                        val imgW = image.width.toFloat().coerceAtLeast(1f)
                        val imgH = image.height.toFloat().coerceAtLeast(1f)
                        val imgAspect = imgW / imgH
                        val screenAspect = screenW / screenH

                        val (vidW, vidH) = if (screenAspect > imgAspect) {
                            (screenH * imgAspect) to screenH
                        } else {
                            screenW to (screenW / imgAspect)
                        }

                        val targetW = vidW * ambientScale
                        val targetH = vidH * ambientScale

                        val dstLeft = ((screenW - targetW) / 2f).roundToInt()
                        val dstTop = ((screenH - targetH) / 2f).roundToInt()
                        val dstWidth = targetW.roundToInt().coerceAtLeast(1)
                        val dstHeight = targetH.roundToInt().coerceAtLeast(1)

                        drawnLeft = dstLeft
                        drawnTop = dstTop
                        drawnRight = dstLeft + dstWidth
                        drawnBottom = dstTop + dstHeight
                        hasDrawn = true

                        drawImage(
                            image = image,
                            dstOffset = IntOffset(dstLeft, dstTop),
                            dstSize = IntSize(dstWidth, dstHeight),
                            colorFilter = ambientColorFilter,
                            filterQuality = FilterQuality.High,
                            alpha = alphaRatio.coerceIn(0f, 1f)
                        )
                    }

                    if (prev != null && cf < 0.995f) {
                        renderAmbientImage(prev, 1f)
                    }
                    if (curr != null) {
                        renderAmbientImage(curr, if (prev != null) cf else 1f)
                    }

                    // Full-canvas DstIn feathering inset slightly inside the integer bitmap bounds
                    // guarantees 0 alpha at and beyond every edge so no 1px horizontal/vertical line can ever remain.
                    if (hasDrawn && size.height > 8f && size.width > 8f) {
                        val h = size.height
                        val w = size.width
                        val visTop = drawnTop.toFloat().coerceIn(0f, h)
                        val visBottom = drawnBottom.toFloat().coerceIn(0f, h)
                        if (visBottom > visTop + 4f) {
                            val t0 = (visTop / h).coerceIn(0f, 0.45f)
                            val b0 = (visBottom / h).coerceIn(0.55f, 1f)
                            val span = (b0 - t0).coerceAtLeast(0.05f)
                            val inset = (span * 0.015f).coerceAtLeast(3f / h)
                            val fadeTopZero = (t0 + inset).coerceAtMost(t0 + span * 0.07f)
                            val fadeBottomZero = (b0 - inset).coerceAtLeast(b0 - span * 0.07f)

                            val stops = buildList {
                                add(0.00f to Color.Transparent)
                                if (fadeTopZero > 0.001f) add(fadeTopZero to Color.Transparent)
                                add((t0 + span * 0.09f) to Color.Black.copy(alpha = 0.08f))
                                add((t0 + span * 0.20f) to Color.Black.copy(alpha = 0.42f))
                                add((t0 + span * 0.32f) to Color.Black.copy(alpha = 0.85f))
                                add((t0 + span * 0.40f) to Color.Black)
                                add((t0 + span * 0.60f) to Color.Black)
                                add((t0 + span * 0.68f) to Color.Black.copy(alpha = 0.85f))
                                add((t0 + span * 0.80f) to Color.Black.copy(alpha = 0.42f))
                                add((t0 + span * 0.91f) to Color.Black.copy(alpha = 0.08f))
                                if (fadeBottomZero < 0.999f) add(fadeBottomZero to Color.Transparent)
                                add(1.00f to Color.Transparent)
                            }.sortedBy { it.first }

                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = stops.toTypedArray(),
                                    startY = 0f,
                                    endY = h
                                ),
                                topLeft = Offset.Zero,
                                size = size,
                                blendMode = BlendMode.DstIn
                            )
                        }

                        val visLeft = drawnLeft.toFloat().coerceIn(0f, w)
                        val visRight = drawnRight.toFloat().coerceIn(0f, w)
                        if ((drawnLeft > 0 || drawnRight < w || w > h) && visRight > visLeft + 4f) {
                            val l0 = (visLeft / w).coerceIn(0f, 0.45f)
                            val r0 = (visRight / w).coerceIn(0.55f, 1f)
                            val spanX = (r0 - l0).coerceAtLeast(0.05f)
                            val insetX = (spanX * 0.015f).coerceAtLeast(3f / w)
                            val fadeLeftZero = (l0 + insetX).coerceAtMost(l0 + spanX * 0.07f)
                            val fadeRightZero = (r0 - insetX).coerceAtLeast(r0 - spanX * 0.07f)

                            val hStops = buildList {
                                add(0.00f to Color.Transparent)
                                if (fadeLeftZero > 0.001f) add(fadeLeftZero to Color.Transparent)
                                add((l0 + spanX * 0.10f) to Color.Black.copy(alpha = 0.16f))
                                add((l0 + spanX * 0.24f) to Color.Black.copy(alpha = 0.72f))
                                add((l0 + spanX * 0.34f) to Color.Black)
                                add((l0 + spanX * 0.66f) to Color.Black)
                                add((l0 + spanX * 0.76f) to Color.Black.copy(alpha = 0.72f))
                                add((l0 + spanX * 0.90f) to Color.Black.copy(alpha = 0.16f))
                                if (fadeRightZero < 0.999f) add(fadeRightZero to Color.Transparent)
                                add(1.00f to Color.Transparent)
                            }.sortedBy { it.first }

                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = hStops.toTypedArray(),
                                    startX = 0f,
                                    endX = w
                                ),
                                topLeft = Offset.Zero,
                                size = size,
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
                }
        )
    }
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
