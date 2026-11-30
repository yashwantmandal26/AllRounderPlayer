package com.example.ymediaplayer.ui

import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Global coordinator for the center-screen radiant Heart Like symbol burst.
 * Shows only the crisp animated heart symbol (no text) above all screens and modals.
 */
object AppHeartFeedback {
    val burstNonce = mutableLongStateOf(0L)

    fun trigger(view: View? = null) {
        view?.performHaptic(HapticType.MEDIUM)
        burstNonce.longValue = System.nanoTime()
    }
}

/**
 * Floating radiant heart symbol overlay hosted at app root so any heart/like action
 * anywhere in Music, Video, or Cinema produces an unmistakable celebratory symbol.
 */
@Composable
fun AppHeartBurstOverlay() {
    val triggerNonce by AppHeartFeedback.burstNonce
    var visible by remember { mutableStateOf(false) }

    val scaleAnim = remember { Animatable(0f) }
    val alphaAnim = remember { Animatable(0f) }
    val ringProgress = remember { Animatable(0f) }
    val floatUpAnim = remember { Animatable(0f) }

    LaunchedEffect(triggerNonce) {
        if (triggerNonce <= 0L) return@LaunchedEffect
        visible = true
        scaleAnim.snapTo(0.28f)
        alphaAnim.snapTo(1f)
        ringProgress.snapTo(0f)
        floatUpAnim.snapTo(0f)

        coroutineScope {
            launch {
                scaleAnim.animateTo(
                    targetValue = 1.0f,
                    animationSpec = spring(
                        dampingRatio = 0.46f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                ringProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                )
            }
            launch {
                delay(380L)
                coroutineScope {
                    launch {
                        alphaAnim.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
                    }
                    launch {
                        floatUpAnim.animateTo(-28f, tween(300, easing = FastOutSlowInEasing))
                    }
                }
                visible = false
            }
        }
    }

    if (!visible) return

    Popup(
        alignment = Alignment.Center,
        properties = PopupProperties(focusable = false, clippingEnabled = false)
    ) {
        val burstProgress = ringProgress.value
        val curAlpha = alphaAnim.value
        val curScale = scaleAnim.value
        val curTranslateY = floatUpAnim.value

        Box(
            modifier = Modifier
                .size(210.dp)
                .graphicsLayer {
                    alpha = curAlpha
                    scaleX = curScale
                    scaleY = curScale
                    translationY = curTranslateY
                },
            contentAlignment = Alignment.Center
        ) {
            // Expanding luminous pulse ring + celebratory radial sparkles
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension * 0.46f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF2A6D).copy(alpha = 0.46f * (1f - burstProgress * 0.45f)),
                            Color(0xFFFF6B9D).copy(alpha = 0.18f * (1f - burstProgress * 0.55f)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxRadius * 0.95f
                    ),
                    center = center,
                    radius = maxRadius * 0.95f
                )

                val ringRadius = maxRadius * (0.35f + burstProgress * 0.65f)
                val ringAlpha = ((1f - burstProgress) * 0.68f).coerceIn(0f, 1f)
                if (ringAlpha > 0.01f) {
                    drawCircle(
                        color = Color(0xFFFF4D88).copy(alpha = ringAlpha),
                        center = center,
                        radius = ringRadius,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = (4.dp.toPx() * (1f - burstProgress * 0.65f)).coerceAtLeast(1f)
                        )
                    )
                }

                // 8 radiating sparkles around the heart
                val count = 8
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i) / count + 0.25
                    val dist = maxRadius * (0.42f + burstProgress * 0.56f)
                    val px = center.x + (cos(angle) * dist).toFloat()
                    val py = center.y + (sin(angle) * dist).toFloat()
                    val dotAlpha = ((1f - burstProgress) * 0.92f).coerceIn(0f, 1f)
                    val dotColor = if (i % 2 == 0) Color(0xFFFF3366) else Color(0xFFFFB3C6)
                    val dotR = (4.2.dp.toPx() * (1f - burstProgress * 0.35f)).coerceAtLeast(1.5f)
                    if (dotAlpha > 0.02f) {
                        drawCircle(
                            color = dotColor.copy(alpha = dotAlpha),
                            center = Offset(px, py),
                            radius = dotR
                        )
                    }
                }
            }

            // Large vivid crimson heart symbol
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF2E63),
                modifier = Modifier.size(102.dp)
            )
            // Soft inner specular sheen for depth
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.26f),
                modifier = Modifier
                    .size(82.dp)
                    .graphicsLayer {
                        translationY = (-3).dp.toPx()
                    }
            )
        }
    }
}

/**
 * Interactive global press indication for buttons & menus:
 * - Immediate light haptic tick on touch-down (respects app Haptics setting)
 * - Snappy spring scale pulse on buttons/menu rows without shrinking full media cards
 * - Crisp radial ripple wave + surface highlight so every tap feels responsive
 */
class AppButtonPressIndication(
    private val rippleColor: Color
) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        AppPressNode(interactionSource, rippleColor)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AppButtonPressIndication) return false
        return rippleColor == other.rippleColor
    }

    override fun hashCode(): Int = rippleColor.hashCode()

    private class AppPressNode(
        private val interactionSource: InteractionSource,
        private val rippleColor: Color
    ) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

        private val pressAnim = Animatable(0f)
        private val rippleRadiusFrac = Animatable(0f)
        private val rippleAlpha = Animatable(0f)
        private var pressCenter = Offset.Unspecified

        override fun onAttach() {
            coroutineScope.launch {
                interactionSource.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> {
                            pressCenter = interaction.pressPosition
                            try {
                                currentValueOf(LocalView).performHaptic(HapticType.TICK)
                            } catch (_: Throwable) {}

                            launch {
                                pressAnim.animateTo(1f, tween(durationMillis = 65, easing = FastOutSlowInEasing))
                            }
                            launch {
                                rippleRadiusFrac.snapTo(0.18f)
                                rippleRadiusFrac.animateTo(1f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
                            }
                            launch {
                                rippleAlpha.animateTo(0.24f, tween(durationMillis = 70))
                            }
                        }
                        is PressInteraction.Release, is PressInteraction.Cancel -> {
                            launch {
                                pressAnim.animateTo(0f, tween(durationMillis = 155, easing = FastOutSlowInEasing))
                            }
                            launch {
                                rippleAlpha.animateTo(0f, tween(durationMillis = 220))
                            }
                        }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            val minDimPx = size.minDimension
            val isButtonOrMenu = minDimPx in 1f..112.dp.toPx()
            val p = pressAnim.value
            val rAlpha = rippleAlpha.value

            if (isButtonOrMenu && p > 0.004f) {
                val scaleDelta = if (size.width <= 130.dp.toPx()) 0.085f else 0.025f
                val s = 1f - scaleDelta * p
                scale(scaleX = s, scaleY = s, pivot = center) {
                    this@draw.drawContent()
                }
            } else {
                drawContent()
            }

            if (rAlpha > 0.004f || (isButtonOrMenu && p > 0.004f)) {
                clipRect {
                    if (isButtonOrMenu && p > 0.004f) {
                        drawRect(color = rippleColor.copy(alpha = 0.09f * p))
                    }
                    if (rAlpha > 0.004f) {
                        val origin = if (pressCenter == Offset.Unspecified) center else pressCenter
                        val maxRadius = (size.maxDimension * 0.95f).coerceAtLeast(16.dp.toPx())
                        val curRadius = (maxRadius * rippleRadiusFrac.value).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    rippleColor.copy(alpha = rAlpha),
                                    rippleColor.copy(alpha = rAlpha * 0.45f),
                                    Color.Transparent
                                ),
                                center = origin,
                                radius = curRadius
                            ),
                            center = origin,
                            radius = curRadius
                        )
                    }
                }
            }
        }
    }
}
