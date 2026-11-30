package com.example.ymediaplayer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.example.ymediaplayer.R
import com.example.ymediaplayer.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Coordinates the cold-start launch overlay so it appears on every fresh app launch,
 * plays continuously until the initial screen content is hydrated, and exits smoothly.
 */
object AppLaunchCoordinator {
    val isOverlayVisible = mutableStateOf(false)
    val isHomeContentReady = mutableStateOf(false)

    @Volatile
    private var hasCompletedProcessInit = false

    fun beginLaunch(isConfigRecreated: Boolean, hasDirectLaunchTarget: Boolean) {
        val isColdProcess = !hasCompletedProcessInit
        hasCompletedProcessInit = true
        val shouldSkip = hasDirectLaunchTarget || (!isColdProcess && isConfigRecreated)
        if (shouldSkip) {
            isOverlayVisible.value = false
            isHomeContentReady.value = true
        } else {
            isHomeContentReady.value = false
            isOverlayVisible.value = true
        }
    }

    fun markHomeContentReady() {
        isHomeContentReady.value = true
    }
}

private fun loadAppEmblemBitmap(context: Context): ImageBitmap? {
    return runCatching {
        val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_foreground)
            ?: ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
            ?: return@runCatching null
        val sizePx = 256
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        bmp.asImageBitmap()
    }.getOrNull()
}

@Composable
fun AppLaunchSplashOverlay() {
    val visible by AppLaunchCoordinator.isOverlayVisible
    if (!visible) return

    val isHomeReady by AppLaunchCoordinator.isHomeContentReady
    val c = LocalAppColors.current
    val context = LocalContext.current
    val emblemBitmap = remember(context) { loadAppEmblemBitmap(context) }

    val introProgress = remember { Animatable(0f) }
    val emblemPop = remember { Animatable(0.58f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }
    val minBeatElapsed = remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            introProgress.animateTo(1f, tween(durationMillis = 720, easing = FastOutSlowInEasing))
        }
        launch {
            emblemPop.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.56f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        delay(860L)
        minBeatElapsed.value = true
        // Safety cap so splash never stalls even on very large libraries
        delay(1750L)
        AppLaunchCoordinator.markHomeContentReady()
    }

    LaunchedEffect(isHomeReady, minBeatElapsed.value) {
        if (isHomeReady && minBeatElapsed.value) {
            launch {
                exitScale.animateTo(1.13f, tween(320, easing = FastOutSlowInEasing))
            }
            exitAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
            AppLaunchCoordinator.isOverlayVisible.value = false
        }
    }

    val infinite = rememberInfiniteTransition(label = "cinemaLaunchStage")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "orbitAngle"
    )
    val counterOrbitAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "counterOrbitAngle"
    )
    val sonicWave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "sonicWave"
    )
    val gleamSweep by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing)),
        label = "gleamSweep"
    )
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )

    val stageRose = Color(0xFFFF3B7F)
    val stageCyan = Color(0xFF00E5FF)
    val bgBrush = if (c.isDark) {
        Brush.radialGradient(
            colors = listOf(
                Color(0xFF0C1A3D),
                Color(0xFF060F2B),
                Color(0xFF03050C)
            )
        )
    } else {
        Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFEFF4FB),
                Color(0xFFE2EAF6)
            )
        )
    }

    val intro = introProgress.value
    val titleSpacing = (8.5f - 5.3f * intro).sp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(9997f)
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .background(bgBrush)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        ev.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Center Floating Emblem + Dead-Centered Halo/Sonic Ripples + Kinetic Wordmark + Horizon Bar
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Box(
                modifier = Modifier.size(164.dp),
                contentAlignment = Alignment.Center
            ) {
                // Volumetric aura, horizontal cinema flare, sonic ripples & dual orbital rings dead-centered behind emblem
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cPt = center

                    // 1. Volumetric chromatic glow behind emblem
                    val auraR = 148.dp.toPx() * (0.90f + 0.14f * breath)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                c.accentBlue.copy(alpha = if (c.isDark) 0.30f else 0.18f),
                                stageRose.copy(alpha = if (c.isDark) 0.15f else 0.08f),
                                Color.Transparent
                            ),
                            center = cPt,
                            radius = auraR
                        ),
                        center = cPt,
                        radius = auraR
                    )

                    // 2. Cinema anamorphic horizontal lens-flare streak behind the core
                    val flareHalf = 156.dp.toPx() * (0.85f + 0.15f * breath) * intro
                    if (flareHalf > 4f) {
                        val flareLeft = cPt.x - flareHalf
                        val flareRight = cPt.x + flareHalf
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    stageCyan.copy(alpha = 0.28f * intro),
                                    Color.White.copy(alpha = 0.62f * intro),
                                    stageRose.copy(alpha = 0.28f * intro),
                                    Color.Transparent
                                ),
                                startX = flareLeft,
                                endX = flareRight
                            ),
                            start = Offset(flareLeft, cPt.y),
                            end = Offset(flareRight, cPt.y),
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // 3. Three staggered continuous sonic shockwave rings radiating outward
                    for (waveIdx in 0..2) {
                        val p = (sonicWave + waveIdx * 0.333f) % 1f
                        val r = 52.dp.toPx() + p * 74.dp.toPx()
                        val fade = (1f - p) * (1f - p) * intro
                        if (fade > 0.01f) {
                            val ringColor = when (waveIdx) {
                                0 -> c.accentBlue
                                1 -> stageRose
                                else -> stageCyan
                            }
                            drawCircle(
                                color = ringColor.copy(alpha = fade * 0.44f),
                                center = cPt,
                                radius = r,
                                style = Stroke(width = (2.2.dp.toPx() * (1f - p * 0.5f)).coerceAtLeast(0.8f))
                            )
                        }
                    }

                    // 4. Outer dashed precision gyro ring (slow counter-clockwise)
                    val outerDia = 148.dp.toPx()
                    rotate(degrees = counterOrbitAngle, pivot = cPt) {
                        val dashCount = 12
                        val arcSpan = 16f
                        val step = 360f / dashCount
                        for (i in 0 until dashCount) {
                            drawArc(
                                color = (if (i % 2 == 0) c.accentBlue else stageCyan).copy(alpha = 0.32f * intro),
                                startAngle = i * step,
                                sweepAngle = arcSpan,
                                useCenter = false,
                                topLeft = Offset(cPt.x - outerDia / 2f, cPt.y - outerDia / 2f),
                                size = Size(outerDia, outerDia),
                                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // 5. Inner glowing comet orbital halo (clockwise)
                    val innerDia = 124.dp.toPx()
                    rotate(degrees = orbitAngle, pivot = cPt) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    c.accentBlue.copy(alpha = 0.74f * intro),
                                    stageRose.copy(alpha = 0.92f * intro),
                                    Color.White.copy(alpha = 0.96f * intro),
                                    Color.Transparent
                                ),
                                center = cPt
                            ),
                            startAngle = 0f,
                            sweepAngle = 250f,
                            useCenter = false,
                            topLeft = Offset(cPt.x - innerDia / 2f, cPt.y - innerDia / 2f),
                            size = Size(innerDia, innerDia),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )

                        val tipRad = (250.0 * PI) / 180.0
                        val r = innerDia / 2f
                        val tipX = cPt.x + (cos(tipRad) * r).toFloat()
                        val tipY = cPt.y + (sin(tipRad) * r).toFloat()
                        drawCircle(
                            color = Color.White.copy(alpha = 0.96f * intro),
                            center = Offset(tipX, tipY),
                            radius = 3.8.dp.toPx()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(98.dp)
                        .graphicsLayer {
                            val floatY = -2.5.dp.toPx() * breath
                            val s = emblemPop.value * (1f + 0.024f * breath)
                            scaleX = s
                            scaleY = s
                            translationY = floatY
                        }
                        .shadow(
                            elevation = 26.dp,
                            shape = CircleShape,
                            ambientColor = c.accentBlue.copy(alpha = 0.52f),
                            spotColor = stageRose.copy(alpha = 0.42f)
                        )
                        .clip(CircleShape)
                        .background(Color(0xFF060F2B))
                        .border(
                            width = 1.6.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.48f),
                                    c.accentBlue.copy(alpha = 0.82f),
                                    stageRose.copy(alpha = 0.78f)
                                )
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (emblemBitmap != null) {
                        Image(
                            bitmap = emblemBitmap,
                            contentDescription = "AllRounder Player",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.36f
                                    scaleY = 1.36f
                                }
                        )
                    }

                    // Diagonal glossy light gleam sweep across the glass lens
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val x = size.width * gleamSweep
                        drawLine(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.34f),
                                    Color.Transparent
                                ),
                                start = Offset(x - 30f, 0f),
                                end = Offset(x + 30f, size.height)
                            ),
                            start = Offset(x, -16f),
                            end = Offset(x - size.height * 0.48f, size.height + 16f),
                            strokeWidth = 28.dp.toPx()
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Kinetic letter-spacing compression reveal on title
            val titleBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to (if (c.isDark) Color.White.copy(alpha = 0.88f) else Color(0xFF0F172A)),
                    gleamSweep.coerceIn(0.06f, 0.88f) to c.accentBlue,
                    (gleamSweep + 0.14f).coerceIn(0.12f, 0.98f) to stageRose,
                    1.0f to (if (c.isDark) Color.White.copy(alpha = 0.88f) else Color(0xFF0F172A))
                )
            )
            Text(
                text = "ALLROUNDER",
                style = TextStyle(
                    brush = titleBrush,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = titleSpacing
                ),
                modifier = Modifier.graphicsLayer {
                    alpha = intro
                    translationY = (1f - intro) * 14.dp.toPx()
                }
            )

            Spacer(Modifier.height(12.dp))

            // Sleek luminous horizon sweep bar (replaces clunky "Loading your media..." capsule)
            Canvas(
                modifier = Modifier
                    .width(124.dp)
                    .height(3.dp)
                    .graphicsLayer { alpha = intro }
            ) {
                drawRoundRect(
                    color = (if (c.isDark) Color.White else Color(0xFF0F172A)).copy(alpha = 0.14f),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
                val barStart = ((gleamSweep - 0.18f).coerceIn(0f, 0.72f)) * size.width
                val barW = size.width * 0.34f
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(c.accentBlue, stageRose, stageCyan),
                        startX = barStart,
                        endX = barStart + barW
                    ),
                    topLeft = Offset(barStart, 0f),
                    size = Size(barW.coerceAtMost(size.width - barStart), size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
            }
        }
    }
}
