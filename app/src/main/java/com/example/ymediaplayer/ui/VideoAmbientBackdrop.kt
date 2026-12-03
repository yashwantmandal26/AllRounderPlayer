package com.example.ymediaplayer.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

// Fast frame-locked cadence so ambient glow tracks the displayed video frame with minimal delay
private const val INITIAL_FADE_MS = 140
private const val ACTIVE_REST_MS = 24L
private const val BATTERY_SAVER_FADE_MS = 260
private const val BATTERY_SAVER_REST_MS = 140L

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
        var srcR = FloatArray(size) { ((pixels[it] ushr 16) and 0xFF).toFloat() }
        var srcG = FloatArray(size) { ((pixels[it] ushr 8) and 0xFF).toFloat() }
        var srcB = FloatArray(size) { (pixels[it] and 0xFF).toFloat() }
        var dstR = FloatArray(size)
        var dstG = FloatArray(size)
        var dstB = FloatArray(size)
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
     * Computes the exact fitted video rectangle and raised-cosine feather anchors so ambient
     * lighting radiates cleanly at full strength from the video edges across any aspect ratio:
     * 16:9 portrait, 9:16 portrait (tall phone letterbox), and landscape pillarbox orientations.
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
}

/**
 * Flicker-free, band-free cinematic Ambilight-style ambient backlighting.
 *
 * 1. Temporal EMA smoothing + step clamping on low-res grid eliminates strobe/action flicker.
 * 2. Floating-point multi-pass CPU blur + single-pass AGSL 9-tap GPU blur + per-channel IGN RGB
 *    dithering eliminates 8-bit offscreen/DST_IN color-contour banding ("layered gradient rings").
 * 3. Exact video-rect edge-anchored falloff gives rich, proportional ambient glow across 16:9
 *    portrait, 9:16 portrait, and landscape pillarbox orientations alike.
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
    val currentRawBitmap = remember(playerView, mediaUrl) { mutableStateOf<Bitmap?>(null) }
    val previousRawBitmap = remember(playerView, mediaUrl) { mutableStateOf<Bitmap?>(null) }
    val exactVideoAspect = remember(playerView, mediaUrl) { mutableFloatStateOf(16f / 9f) }
    val frameRevision = remember(playerView, mediaUrl) { mutableStateOf(0L) }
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
                val pixelRatio = videoSize?.pixelWidthHeightRatio?.takeIf { it > 0f } ?: 1f
                val rawVw = videoSize?.width?.takeIf { it > 0 }?.let { it * pixelRatio }
                val rawVh = videoSize?.height?.takeIf { it > 0 }?.toFloat()
                val surfaceView = playerView.videoSurfaceView
                val vw = rawVw ?: surfaceView?.width?.takeIf { it > 0 }?.toFloat() ?: 16f
                val vh = rawVh ?: surfaceView?.height?.takeIf { it > 0 }?.toFloat() ?: 9f
                exactVideoAspect.floatValue = (vw / vh).coerceIn(0.1f, 10f)

                val maxDim = 76
                val (sampleW, sampleH) = if (vw >= vh) {
                    maxDim to max(24, (maxDim * (vh / vw)).roundToInt())
                } else {
                    max(24, (maxDim * (vw / vh)).roundToInt()) to maxDim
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

                    if (destImg != null && destBmp != null) {
                        if (currentFrame.value == null) {
                            previousFrame.value = null
                            previousRawBitmap.value = null
                            crossfadeAlpha.snapTo(0f)
                            currentFrame.value = destImg
                            currentRawBitmap.value = destBmp
                            frameRevision.value += 1L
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
                            frameRevision.value += 1L
                            crossfadeAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = BATTERY_SAVER_FADE_MS, easing = LinearEasing)
                            )
                        } else {
                            previousFrame.value = null
                            previousRawBitmap.value = null
                            currentFrame.value = destImg
                            currentRawBitmap.value = destBmp
                            frameRevision.value += 1L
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

    val effectiveSaturation = (1.85f * saturation.coerceIn(0.4f, 2.5f)).coerceIn(0.2f, 4.0f)
    val effectiveGlow = glowStrength.coerceIn(0.2f, 2.0f)
    val layerAlpha = (effectiveGlow * 0.88f).coerceIn(0.16f, 1.0f)

    // Single-pass floating-point AGSL shader on Android 13+:
    // Combines edge-matched UV bleed, 9-tap GPU Gaussian filter, float saturation,
    // raised-cosine feathering, and per-pixel IGN dithering directly on final RGB (no 8-bit Offscreen/DST_IN banding).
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
                    uniform float4 uVert;      // (fadeTopZero, peakTop, peakBottom, fadeBottomZero) 0..1
                    uniform float4 uHoriz;     // (fadeLeftZero, peakLeft, peakRight, fadeRightZero) 0..1
                    uniform float uUseVert;
                    uniform float uUseHoriz;
                    uniform float uSaturation;
                    uniform float uGlowAlpha;
                    uniform float uCrossfade;

                    float raisedCosine(float x, float a, float b) {
                        float t = clamp((x - a) / max(b - a, 0.0001), 0.0, 1.0);
                        return 0.5 - 0.5 * cos(3.14159265 * t);
                    }

                    float2 mapVideoUv(float2 fc) {
                        float vidW = max(uVidRect.z - uVidRect.x, 1.0);
                        float vidH = max(uVidRect.w - uVidRect.y, 1.0);

                        float u;
                        if (fc.x < uVidRect.x) {
                            float leftBar = max(uVidRect.x, 1.0);
                            u = clamp((uVidRect.x - fc.x) / max(vidW * 1.15, leftBar * 2.5), 0.0, 0.35);
                        } else if (fc.x > uVidRect.z) {
                            float rightBar = max(uSize.x - uVidRect.z, 1.0);
                            u = 1.0 - clamp((fc.x - uVidRect.z) / max(vidW * 1.15, rightBar * 2.5), 0.0, 0.35);
                        } else {
                            u = clamp((fc.x - uVidRect.x) / vidW, 0.0, 1.0);
                        }

                        float v;
                        if (fc.y < uVidRect.y) {
                            float topBar = max(uVidRect.y, 1.0);
                            v = clamp((uVidRect.y - fc.y) / max(vidH * 1.15, topBar * 2.5), 0.0, 0.35);
                        } else if (fc.y > uVidRect.w) {
                            float botBar = max(uSize.y - uVidRect.w, 1.0);
                            v = 1.0 - clamp((fc.y - uVidRect.w) / max(vidH * 1.15, botBar * 2.5), 0.0, 0.35);
                        } else {
                            v = clamp((fc.y - uVidRect.y) / vidH, 0.0, 1.0);
                        }
                        return float2(u, v);
                    }

                    float3 blur9Curr(float2 p) {
                        float2 maxP = max(uBmpSize - 0.5, float2(0.5));
                        float2 r = float2(3.0, 3.0);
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
                        float2 r = float2(3.0, 3.0);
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
                        float ay = 1.0;
                        if (uUseVert > 0.5) {
                            float ny = fragCoord.y / max(uSize.y, 1.0);
                            if (ny < uVert.y) {
                                ay = raisedCosine(ny, uVert.x, uVert.y);
                            } else if (ny > uVert.z) {
                                ay = 1.0 - raisedCosine(ny, uVert.z, uVert.w);
                            }
                        }

                        float ax = 1.0;
                        if (uUseHoriz > 0.5) {
                            float nx = fragCoord.x / max(uSize.x, 1.0);
                            if (nx < uHoriz.y) {
                                ax = raisedCosine(nx, uHoriz.x, uHoriz.y);
                            } else if (nx > uHoriz.z) {
                                ax = 1.0 - raisedCosine(nx, uHoriz.z, uHoriz.w);
                            }
                        }

                        float mask = ay * ax * uGlowAlpha;
                        if (mask <= 0.0001) {
                            return half4(0.0, 0.0, 0.0, 1.0);
                        }

                        float2 uv = mapVideoUv(fragCoord);
                        float2 px = uv * uBmpSize;
                        float3 rgb = blur9Curr(px);
                        if (uCrossfade < 0.998) {
                            float3 prevRgb = blur9Prev(px);
                            rgb = mix(prevRgb, rgb, clamp(uCrossfade, 0.0, 1.0));
                        }

                        float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
                        rgb = clamp(mix(float3(luma), rgb, uSaturation), 0.0, 1.0);
                        float3 lit = rgb * mask;

                        // Per-pixel Interleaved Gradient Noise dithering directly on final float RGB
                        // eliminates 8-bit OLED contour banding while keeping pure-black regions at 0.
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
                    // Read frameRevision so Canvas redraws on in-place double-buffer bitmap updates.
                    @Suppress("UNUSED_VARIABLE")
                    val rev = frameRevision.value
                    val currBmp = currentRawBitmap.value ?: return@drawBehind
                    val prevBmp = previousRawBitmap.value
                    val w = size.width
                    val h = size.height
                    if (w <= 8f || h <= 8f) return@drawBehind

                    val layout = VideoAmbientMath.computeAmbientLayout(
                        screenW = w,
                        screenH = h,
                        videoAspect = exactVideoAspect.floatValue,
                        spread = spread
                    )
                    if (!layout.hasVertBars && !layout.hasHorizBars) return@drawBehind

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
                        layout.vidLeft, layout.vidTop, layout.vidRight, layout.vidBottom
                    )
                    agslAmbientShader.setFloatUniform(
                        "uVert",
                        layout.fadeTopZero, layout.peakTop, layout.peakBottom, layout.fadeBottomZero
                    )
                    agslAmbientShader.setFloatUniform(
                        "uHoriz",
                        layout.fadeLeftZero, layout.peakLeft, layout.peakRight, layout.fadeRightZero
                    )
                    agslAmbientShader.setFloatUniform("uUseVert", if (layout.hasVertBars) 1f else 0f)
                    agslAmbientShader.setFloatUniform("uUseHoriz", if (layout.hasHorizBars) 1f else 0f)
                    agslAmbientShader.setFloatUniform("uSaturation", effectiveSaturation)
                    agslAmbientShader.setFloatUniform("uGlowAlpha", layerAlpha)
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

    // Legacy Android 7-12 fallback: uses exact same VideoAmbientMath layout + mirrored edge bleed
    val colorMatrix = remember(effectiveSaturation) {
        ColorMatrix().apply { setToSaturation(effectiveSaturation) }
    }
    val ambientColorFilter = remember(colorMatrix) { ColorFilter.colorMatrix(colorMatrix) }
    val dstInPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            isDither = true
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    }

    fun buildCosineStops(
        fadeStart: Float,
        peakStart: Float,
        peakEnd: Float,
        fadeEnd: Float
    ): Pair<IntArray, FloatArray> {
        fun alphaAt(pos: Float): Int {
            val a = when {
                pos < peakStart -> {
                    val t = ((pos - fadeStart) / (peakStart - fadeStart).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
                    (0.5 - 0.5 * cos(PI * t)).toFloat()
                }
                pos > peakEnd -> {
                    val t = ((pos - peakEnd) / (fadeEnd - peakEnd).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
                    (1.0 - (0.5 - 0.5 * cos(PI * t))).toFloat()
                }
                else -> 1f
            }
            return (a.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255) shl 24
        }

        val stepsPerSide = 24
        val list = ArrayList<Pair<Float, Int>>(stepsPerSide * 2 + 4)
        list.add(0f to alphaAt(0f))
        val topStart = fadeStart.coerceIn(0f, peakStart)
        for (i in 0 until stepsPerSide) {
            val pos = topStart + (peakStart - topStart) * (i.toFloat() / (stepsPerSide - 1).toFloat())
            if (pos > 0.0005f && pos < 0.9995f) list.add(pos to alphaAt(pos))
        }
        val botEnd = fadeEnd.coerceIn(peakEnd, 1f)
        for (i in 0 until stepsPerSide) {
            val pos = peakEnd + (botEnd - peakEnd) * (i.toFloat() / (stepsPerSide - 1).toFloat())
            if (pos > 0.0005f && pos < 0.9995f) list.add(pos to alphaAt(pos))
        }
        list.add(1f to alphaAt(1f))
        list.sortBy { it.first }
        return IntArray(list.size) { list[it].second } to FloatArray(list.size) { list[it].first }
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = layerAlpha
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .blur(radius = 28.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                .drawBehind {
                    @Suppress("UNUSED_VARIABLE")
                    val rev = frameRevision.value
                    val cf = crossfadeAlpha.value.coerceIn(0f, 1f)
                    val prev = previousFrame.value
                    val curr = currentFrame.value

                    fun DrawScope.renderLegacyAmbient(image: ImageBitmap, alphaRatio: Float) {
                        if (alphaRatio <= 0.005f) return
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return
                        val layout = VideoAmbientMath.computeAmbientLayout(
                            screenW = w,
                            screenH = h,
                            videoAspect = exactVideoAspect.floatValue,
                            spread = spread
                        )
                        val vidW = (layout.vidRight - layout.vidLeft).coerceAtLeast(1f)
                        val vidH = (layout.vidBottom - layout.vidTop).coerceAtLeast(1f)
                        val scaleX = if (layout.hasHorizBars) w / vidW else 1.06f
                        val scaleY = if (layout.hasVertBars) h / vidH else 1.06f
                        val dstW = (vidW * scaleX).roundToInt().coerceAtLeast(1)
                        val dstH = (vidH * scaleY).roundToInt().coerceAtLeast(1)
                        val dstL = ((w - dstW) * 0.5f).roundToInt()
                        val dstT = ((h - dstH) * 0.5f).roundToInt()
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(dstL, dstT),
                            dstSize = IntSize(dstW, dstH),
                            colorFilter = ambientColorFilter,
                            filterQuality = FilterQuality.High,
                            alpha = alphaRatio.coerceIn(0f, 1f)
                        )
                    }

                    if (prev != null && cf < 0.995f) renderLegacyAmbient(prev, 1f)
                    if (curr != null) renderLegacyAmbient(curr, if (prev != null) cf else 1f)
                }
        )

        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (h <= 8f || w <= 8f) return@drawBehind
                    val layout = VideoAmbientMath.computeAmbientLayout(
                        screenW = w,
                        screenH = h,
                        videoAspect = exactVideoAspect.floatValue,
                        spread = spread
                    )
                    if (!layout.hasVertBars && !layout.hasHorizBars) return@drawBehind

                    drawIntoCanvas { canvas ->
                        val nativeCanvas = canvas.nativeCanvas
                        if (layout.hasVertBars) {
                            val (vColors, vPos) = buildCosineStops(
                                layout.fadeTopZero, layout.peakTop, layout.peakBottom, layout.fadeBottomZero
                            )
                            dstInPaint.shader = LinearGradient(
                                0f, 0f, 0f, h,
                                vColors, vPos, Shader.TileMode.CLAMP
                            )
                            nativeCanvas.drawRect(0f, 0f, w, h, dstInPaint)
                        }
                        if (layout.hasHorizBars) {
                            val (hColors, hPos) = buildCosineStops(
                                layout.fadeLeftZero, layout.peakLeft, layout.peakRight, layout.fadeRightZero
                            )
                            dstInPaint.shader = LinearGradient(
                                0f, 0f, w, 0f,
                                hColors, hPos, Shader.TileMode.CLAMP
                            )
                            nativeCanvas.drawRect(0f, 0f, w, h, dstInPaint)
                        }
                        dstInPaint.shader = null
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
