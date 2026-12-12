package com.example.ymediaplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import kotlin.math.max

@Immutable
internal data class DoubleTapRippleEvent(
    val id: Long,
    val tapX: Float,
    val tapY: Float,
    val isForward: Boolean
)

/**
 * Circular ripple wave overlay for left/right double-tap seek zones.
 * Expands radially from the exact finger tap coordinates (tapX, tapY), clipped cleanly to the
 * corresponding seek zone, using [accentColor] paired with a soft white highlight.
 */
@Composable
internal fun TouchEffectView(
    events: List<DoubleTapRippleEvent>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    if (events.isEmpty()) return
    Box(modifier = modifier.fillMaxSize()) {
        events.forEach { event ->
            key(event.id) {
                DoubleTapSeekWave(
                    event = event,
                    accentColor = accentColor
                )
            }
        }
    }
}

@Composable
private fun DoubleTapSeekWave(
    event: DoubleTapRippleEvent,
    accentColor: Color
) {
    val progress = remember(event.id) { Animatable(0f) }

    LaunchedEffect(event.id) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing)
        )
    }

    val p = progress.value
    if (p >= 0.999f) return

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val zoneLeft = if (event.isForward) w * 0.65f else 0f
        val zoneRight = if (event.isForward) w else w * 0.35f
        val origin = Offset(
            x = event.tapX.coerceIn(zoneLeft, zoneRight),
            y = event.tapY.coerceIn(0f, h)
        )
        val maxRadius = max(w * 0.38f, h * 0.52f).coerceAtLeast(140.dp.toPx())
        val fade = (1f - p).coerceIn(0f, 1f)
        val fadeSq = fade * fade

        clipRect(left = zoneLeft, top = 0f, right = zoneRight, bottom = h) {
            // 1. Soft radial bloom from exact tap point
            val bloomRadius = (maxRadius * (0.18f + 0.82f * p)).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f * fadeSq),
                        accentColor.copy(alpha = 0.28f * fade),
                        accentColor.copy(alpha = 0.08f * fade),
                        Color.Transparent
                    ),
                    center = origin,
                    radius = bloomRadius
                ),
                center = origin,
                radius = bloomRadius
            )

            // 2. Primary expanding circular ripple ring (theme primaryAccent)
            val outerRadius = (maxRadius * (0.12f + 0.88f * p)).coerceAtLeast(1f)
            val outerStroke = (3.5.dp.toPx() * (1f - 0.55f * p)).coerceAtLeast(1.dp.toPx())
            drawCircle(
                color = accentColor.copy(alpha = 0.72f * fade),
                center = origin,
                radius = outerRadius,
                style = Stroke(width = outerStroke)
            )

            // 3. Soft white inner highlight ring for crisp tactile contrast
            val innerProgress = ((p - 0.08f) / 0.92f).coerceIn(0f, 1f)
            if (innerProgress > 0.01f) {
                val innerFade = (1f - innerProgress).coerceIn(0f, 1f)
                val innerRadius = (maxRadius * (0.08f + 0.72f * innerProgress)).coerceAtLeast(1f)
                val innerStroke = (2.2.dp.toPx() * (1f - 0.5f * innerProgress)).coerceAtLeast(0.8.dp.toPx())
                drawCircle(
                    color = Color.White.copy(alpha = 0.58f * innerFade),
                    center = origin,
                    radius = innerRadius,
                    style = Stroke(width = innerStroke)
                )
            }
        }
    }
}
