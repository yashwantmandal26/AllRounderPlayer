@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.ui

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Locates the active video rendering view ([TextureView] or [SurfaceView]) backing playback
 * (ExoPlayer or LibVLC fallback), ignoring auxiliary subtitle surfaces.
 */
internal fun findActiveVideoView(
    playerView: PlayerView?,
    vlcLayoutView: View?,
    isVlcActive: Boolean
): View? {
    if (!isVlcActive) {
        return playerView?.videoSurfaceView
    }
    val root = vlcLayoutView ?: return null
    if (root is TextureView || root is SurfaceView) return root

    var bestTexture: TextureView? = null
    var bestSurface: SurfaceView? = null
    var fallbackView: View? = null

    val queue = ArrayDeque<View>()
    queue.add(root)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        val entryName = if (current.id != View.NO_ID) {
            runCatching { current.resources.getResourceEntryName(current.id) }.getOrNull().orEmpty()
        } else ""
        val isSubtitleSurface = entryName.contains("subtitle", ignoreCase = true)

        if (current is TextureView) {
            if (!isSubtitleSurface && current.isAvailable && current.width > 0 && current.height > 0) {
                if (bestTexture == null || current.width * current.height > bestTexture.width * bestTexture.height) {
                    bestTexture = current
                }
            } else if (!isSubtitleSurface && fallbackView == null) {
                fallbackView = current
            }
        } else if (current is SurfaceView) {
            if (!isSubtitleSurface && current.width > 0 && current.height > 0) {
                if (bestSurface == null || current.width * current.height > bestSurface.width * bestSurface.height) {
                    bestSurface = current
                }
            } else if (!isSubtitleSurface && fallbackView == null) {
                fallbackView = current
            }
        } else if (current is ViewGroup) {
            for (i in 0 until current.childCount) {
                queue.add(current.getChildAt(i))
            }
        }
    }
    return bestTexture ?: bestSurface ?: fallbackView
}

/**
 * Locates the active [SurfaceView] backing video playback (for HDR ExoPlayer or LibVLC fallback)
 * so Liquid Glass can sample frames via throttled [PixelCopy] when overlays are visible.
 */
internal fun findActiveVideoSurfaceView(
    playerView: PlayerView?,
    vlcLayoutView: View?,
    isVlcActive: Boolean
): SurfaceView? = findActiveVideoView(playerView, vlcLayoutView, isVlcActive) as? SurfaceView

/**
 * Throttled [PixelCopy] frame sampler for hardware [SurfaceView] pipelines (10-bit HDR, VLC fallback,
 * or safe playback mode). Runs ONLY while [enabled] is true so full-screen playback has zero overhead.
 */
@Composable
internal fun rememberSurfaceBackdropSnapshot(
    enabled: Boolean,
    playerView: PlayerView?,
    vlcLayoutView: View?,
    isVlcActive: Boolean,
    isPlaying: Boolean
): State<ImageBitmap?> {
    val snapshot = remember { mutableStateOf<ImageBitmap?>(null) }
    val playingState = rememberUpdatedState(isPlaying)

    val handlerThread = remember(enabled) {
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            HandlerThread("VideoGlassPixelCopy").apply { start() }
        } else {
            null
        }
    }
    val copyHandler = remember(handlerThread) {
        handlerThread?.looper?.let { Handler(it) }
    }

    DisposableEffect(handlerThread) {
        onDispose {
            handlerThread?.quitSafely()
        }
    }

    LaunchedEffect(enabled, playerView, vlcLayoutView, isVlcActive, copyHandler) {
        if (!enabled || copyHandler == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            snapshot.value = null
            return@LaunchedEffect
        }

        var bitmapA: Bitmap? = null
        var bitmapB: Bitmap? = null
        var imageA: ImageBitmap? = null
        var imageB: ImageBitmap? = null
        var allocW = 0
        var allocH = 0
        var useSlotA = true

        try {
            while (isActive) {
                val activeView = findActiveVideoView(playerView, vlcLayoutView, isVlcActive)
                val isReadyTexture = activeView is TextureView && activeView.isAvailable && activeView.width > 0 && activeView.height > 0
                val isReadySurface = activeView is SurfaceView && activeView.width > 0 && activeView.height > 0 && activeView.holder.surface.isValid
                if (activeView != null && (isReadyTexture || isReadySurface)) {
                    val maxDim = 240
                    val w = activeView.width
                    val h = activeView.height
                    val (sampleW, sampleH) = if (w >= h) {
                        maxDim to max(24, (maxDim * (h.toFloat() / w)).roundToInt())
                    } else {
                        max(24, (maxDim * (w.toFloat() / h)).roundToInt()) to maxDim
                    }

                    if (bitmapA == null || allocW != sampleW || allocH != sampleH) {
                        allocW = sampleW
                        allocH = sampleH
                        bitmapA = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
                        bitmapB = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
                        imageA = bitmapA.asImageBitmap()
                        imageB = bitmapB.asImageBitmap()
                        useSlotA = true
                    }

                    val targetBmp = if (useSlotA) bitmapA else bitmapB
                    val targetImg = if (useSlotA) imageA else imageB
                    if (targetBmp != null && targetImg != null) {
                        val ok = when (activeView) {
                            is TextureView -> runCatching { activeView.getBitmap(targetBmp); true }.getOrDefault(false)
                            is SurfaceView -> requestSurfacePixelCopy(activeView, targetBmp, copyHandler)
                            else -> false
                        }
                        if (isActive && ok) {
                            snapshot.value = targetImg
                            useSlotA = !useSlotA
                        }
                    }
                }
                delay(if (playingState.value) 75L else 320L)
            }
        } finally {
            snapshot.value = null
            bitmapA = null
            bitmapB = null
            imageA = null
            imageB = null
        }
    }

    return snapshot
}

private suspend fun requestSurfacePixelCopy(
    surfaceView: SurfaceView,
    destination: Bitmap,
    handler: Handler
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    if (!surfaceView.holder.surface.isValid) return false
    return suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(
                surfaceView,
                destination,
                { result ->
                    if (continuation.isActive) {
                        continuation.resume(result == PixelCopy.SUCCESS)
                    }
                },
                handler
            )
        } catch (_: Throwable) {
            if (continuation.isActive) continuation.resume(false)
        }
    }
}

/**
 * Draws a [PixelCopy] fallback snapshot into the offscreen [com.kyant.backdrop.backdrops.LayerBackdrop]
 * matching the player's resize mode, zoom, pan, and Night Mode tint without drawing over the live [SurfaceView].
 */
internal fun DrawScope.drawSurfaceBackdropSnapshot(
    snapshot: ImageBitmap,
    resizeMode: Int,
    videoZoomScale: Float,
    videoPanX: Float,
    videoPanY: Float,
    isNightMode: Boolean
) {
    drawRect(Color.Black)
    val canvasW = size.width
    val canvasH = size.height
    if (canvasW <= 0f || canvasH <= 0f) return

    val imgW = snapshot.width.toFloat().coerceAtLeast(1f)
    val imgH = snapshot.height.toFloat().coerceAtLeast(1f)
    val imgAspect = imgW / imgH
    val canvasAspect = canvasW / canvasH

    val (drawW, drawH) = when (resizeMode) {
        AspectRatioFrameLayout.RESIZE_MODE_FILL -> canvasW to canvasH
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> {
            if (canvasAspect > imgAspect) {
                canvasW to (canvasW / imgAspect)
            } else {
                (canvasH * imgAspect) to canvasH
            }
        }
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH -> canvasW to (canvasW / imgAspect)
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT -> (canvasH * imgAspect) to canvasH
        else -> {
            if (canvasAspect > imgAspect) {
                (canvasH * imgAspect) to canvasH
            } else {
                canvasW to (canvasW / imgAspect)
            }
        }
    }

    val left = (canvasW - drawW) * 0.5f
    val top = (canvasH - drawH) * 0.5f

    withTransform({
        translate(left = videoPanX, top = videoPanY)
        scale(scaleX = videoZoomScale, scaleY = videoZoomScale, pivot = Offset(canvasW * 0.5f, canvasH * 0.5f))
    }) {
        drawImage(
            image = snapshot,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.Medium
        )
    }

    if (isNightMode) {
        drawRect(Color.Black.copy(alpha = 0.42f))
    }
}

/**
 * Borderless iOS 26 / OriginOS-style Liquid Glass circular orb with a slightly wider soft feathered
 * blur halo around the edges plus optical vibrancy, blur, curved lens refraction, chromatic
 * aberration, and a delicate interior specular sheen (no solid border or hard outline).
 */
@Composable
internal fun LiquidGlassCircleOrb(
    backdrop: Backdrop?,
    orbSize: Dp,
    haloSize: Dp,
    blurRadius: Dp,
    haloBlurRadius: Dp,
    refractionHeight: Dp,
    refractionAmount: Dp,
    centerTintAlpha: Float,
    modifier: Modifier = Modifier
) {
    val supportsRenderEffect = backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val haloFeatherBrush = remember {
        Brush.radialGradient(
            0.0f to Color.White,
            0.40f to Color.White.copy(alpha = 0.86f),
            0.72f to Color.White.copy(alpha = 0.34f),
            1.0f to Color.Transparent
        )
    }
    val fallbackHaloBrush = remember {
        Brush.radialGradient(
            0.0f to Color(0x58090B12),
            0.55f to Color(0x340C0F18),
            1.0f to Color.Transparent
        )
    }
    val fallbackOrbBrush = remember(centerTintAlpha) {
        Brush.radialGradient(
            0.0f to Color(0xFF0A0D14).copy(alpha = (centerTintAlpha + 0.30f).coerceAtMost(0.76f)),
            0.70f to Color(0xFF0D111A).copy(alpha = (centerTintAlpha + 0.14f).coerceAtMost(0.58f)),
            1.0f to Color.Transparent
        )
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // 1. Soft wider blur halo extending gently beyond the circular lens perimeter
        if (supportsRenderEffect) {
            val activeBackdrop = requireNotNull(backdrop)
            Box(
                modifier = Modifier
                    .requiredSize(haloSize)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(haloFeatherBrush, blendMode = BlendMode.DstIn)
                    }
                    .drawPlainBackdrop(
                        backdrop = activeBackdrop,
                        shape = { CircleShape },
                        effects = {
                            vibrancy()
                            blur(haloBlurRadius.toPx())
                        },
                        onDrawSurface = {
                            drawCircle(Color(0x28080A12))
                        }
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .requiredSize(haloSize)
                    .background(fallbackHaloBrush, CircleShape)
            )
        }

        // 2. Borderless Liquid Glass lens orb (vibrancy + blur + curved refraction + dispersion)
        if (supportsRenderEffect) {
            val activeBackdrop = requireNotNull(backdrop)
            val midAlpha = (centerTintAlpha * 0.62f).coerceIn(0.08f, 0.30f)
            val edgeAlpha = (centerTintAlpha * 0.32f).coerceIn(0.04f, 0.16f)
            Box(
                modifier = Modifier
                    .size(orbSize)
                    .clip(CircleShape)
                    .drawBackdrop(
                        backdrop = activeBackdrop,
                        shape = { CircleShape },
                        effects = {
                            vibrancy()
                            blur(blurRadius.toPx())
                            lens(
                                refractionHeight = refractionHeight.toPx(),
                                refractionAmount = refractionAmount.toPx(),
                                depthEffect = true,
                                chromaticAberration = true
                            )
                        },
                        highlight = null,
                        shadow = null,
                        onDrawSurface = {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFF090C14).copy(alpha = centerTintAlpha),
                                        Color(0xFF0C101A).copy(alpha = midAlpha),
                                        Color(0xFF0D111C).copy(alpha = edgeAlpha)
                                    )
                                )
                            )
                            // Delicate interior specular sheen (no border stroke)
                            drawCircle(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.16f),
                                        Color.White.copy(alpha = 0.04f),
                                        Color.Transparent
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(size.width * 0.72f, size.height * 0.72f)
                                )
                            )
                        }
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .size(orbSize)
                    .clip(CircleShape)
                    .background(fallbackOrbBrush)
            )
        }
    }
}

/**
 * Applies Liquid Glass (vibrancy + blur + capsule lens refraction + chromatic aberration + subtle
 * interior sheen) to vertical Brightness/Volume capsules, falling back to frosted scrim on API < 31.
 */
internal fun Modifier.liquidGlassCapsule(
    backdrop: Backdrop?,
    cornerRadius: Dp = 17.dp,
    blurRadius: Dp = 20.dp
): Modifier {
    val capsuleShape = RoundedCornerShape(cornerRadius)
    if (backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return this.background(
            brush = Brush.verticalGradient(
                listOf(
                    Color(0xA6101420),
                    Color(0xBA0B0E17)
                )
            ),
            shape = capsuleShape
        )
    }

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { capsuleShape },
        effects = {
            vibrancy()
            blur(blurRadius.toPx())
            lens(
                refractionHeight = 10.dp.toPx(),
                refractionAmount = 14.dp.toPx(),
                depthEffect = true,
                chromaticAberration = true
            )
        },
        highlight = null,
        shadow = null,
        onDrawSurface = {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(
                        Color(0x460F1320),
                        Color(0x580A0D16)
                    )
                )
            )
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height * 0.45f)
                )
            )
        }
    )
}
