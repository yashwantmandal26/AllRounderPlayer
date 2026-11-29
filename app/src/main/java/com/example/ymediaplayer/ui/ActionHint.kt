package com.example.ymediaplayer.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.ymediaplayer.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shows a clean floating plain-text hint (without any card, box, or border) above or below
 * this control when the user presses and holds it, describing what it currently does.
 */
fun Modifier.holdActionHint(
    enabled: Boolean = true,
    consumeAfterHint: Boolean = true,
    forceDarkSurface: Boolean = false,
    holdDelayMs: Long = 380L,
    hint: () -> String
): Modifier = composed {
    if (!enabled) return@composed this

    val currentHint by rememberUpdatedState(hint)
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var showPopup by remember { mutableStateOf(false) }
    var isHoldingHint by remember { mutableStateOf(false) }
    var releaseNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(showPopup, isHoldingHint, releaseNonce) {
        if (showPopup && !isHoldingHint) {
            delay(1200L)
            showPopup = false
        }
    }

    if (showPopup) {
        val labelText = currentHint()
        if (labelText.isNotBlank()) {
            val c = LocalAppColors.current
            val useLightText = forceDarkSurface || c.isDark
            val textColor = if (useLightText) Color.White else Color(0xFF0F172A)
            val shadowColor = if (useLightText) Color.Black.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.96f)
            val gapPx = with(density) { 8.dp.roundToPx() }
            val edgeMarginPx = with(density) { 12.dp.roundToPx() }
            val positionProvider = remember(gapPx, edgeMarginPx) {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize
                    ): IntOffset {
                        val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx)
                            .coerceAtLeast(edgeMarginPx)
                        val x = (anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2)
                            .coerceIn(edgeMarginPx, maxX)
                        val aboveY = anchorBounds.top - popupContentSize.height - gapPx
                        val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx)
                            .coerceAtLeast(edgeMarginPx)
                        val y = if (aboveY >= edgeMarginPx) {
                            aboveY
                        } else {
                            (anchorBounds.bottom + gapPx).coerceAtMost(maxY)
                        }
                        return IntOffset(x, y)
                    }
                }
            }
            Popup(
                popupPositionProvider = positionProvider,
                properties = PopupProperties(focusable = false, clippingEnabled = false)
            ) {
                Text(
                    text = labelText,
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 17.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 270.dp)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    style = TextStyle(
                        shadow = Shadow(
                            color = shadowColor,
                            offset = Offset(0f, 1.5f),
                            blurRadius = 11f
                        )
                    )
                )
            }
        }
    }

    this.pointerInput(consumeAfterHint, holdDelayMs) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startPos = down.position
            var hintTriggered = false
            var finished = false
            val holdJob = scope.launch {
                delay(holdDelayMs)
                if (currentHint().isNotBlank()) {
                    hintTriggered = true
                    isHoldingHint = true
                    showPopup = true
                    view.performHaptic(HapticType.LIGHT)
                }
            }
            try {
                while (!finished) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null) {
                        finished = true
                    } else if (!change.pressed) {
                        if (hintTriggered && consumeAfterHint) {
                            event.changes.forEach { it.consume() }
                        }
                        finished = true
                    } else if (!hintTriggered && (change.position - startPos).getDistance() > touchSlop) {
                        finished = true
                    }
                }
            } finally {
                holdJob.cancel()
                if (hintTriggered) {
                    isHoldingHint = false
                    releaseNonce++
                }
            }
        }
    }
}
