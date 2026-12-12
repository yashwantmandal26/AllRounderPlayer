package com.example.ymediaplayer.ui

import com.example.ymediaplayer.theme.LocalAppColors
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure geometry and gesture settle helpers for continuously expandable bottom sheets.
 */
object ExpandableSheetMath {
    fun computeInterpolatedHeightPx(
        collapsedHeightPx: Int,
        fullHeightPx: Int,
        expansionFraction: Float
    ): Int {
        if (collapsedHeightPx <= 0) return fullHeightPx.coerceAtLeast(0)
        val clampedFull = fullHeightPx.coerceAtLeast(collapsedHeightPx)
        val clamped = expansionFraction.coerceIn(0f, 1f)
        return collapsedHeightPx + ((clampedFull - collapsedHeightPx) * clamped).roundToInt()
    }

    fun applyDragDelta(
        currentFraction: Float,
        deltaY: Float,
        dragRangePx: Float
    ): Float {
        val safeRange = dragRangePx.coerceAtLeast(120f)
        return (currentFraction - deltaY / safeRange).coerceIn(0f, 1f)
    }

    fun resolveSettleTarget(
        currentFraction: Float,
        velocityY: Float,
        startedExpanded: Boolean
    ): Float {
        if (velocityY <= -420f) return 1f
        if (velocityY >= 420f) return 0f
        val threshold = if (startedExpanded) 0.78f else 0.22f
        return if (currentFraction >= threshold) 1f else 0f
    }
}

@Stable
class ExpandableSheetController {
    val expansion = Animatable(0f)
    val dismissOffsetPx = Animatable(0f)
    var isDragging by mutableStateOf(false)

    suspend fun settle(targetExpansion: Float) {
        expansion.animateTo(
            targetValue = targetExpansion.coerceIn(0f, 1f),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    suspend fun resetImmediate() {
        isDragging = false
        expansion.snapTo(0f)
        dismissOffsetPx.snapTo(0f)
    }
}

@Composable
fun rememberExpandableSheetController(): ExpandableSheetController =
    remember { ExpandableSheetController() }

/**
 * Attaches continuous vertical drag-to-fullscreen (and optional swipe-down dismiss) handling to a sheet pill/header.
 * Moving upward while collapsed or moving vertically while expanded tracks the finger 1:1 with zero snapping break.
 */
fun Modifier.expandableSheetDragHandle(
    controller: ExpandableSheetController,
    scope: CoroutineScope,
    dragRangePx: Float,
    allowDismissDragDown: Boolean,
    dismissThresholdPx: Float = 180f,
    onDismiss: (() -> Unit)? = null,
    enableTapToggle: Boolean = true
): Modifier = pointerInput(
    controller,
    dragRangePx,
    allowDismissDragDown,
    dismissThresholdPx,
    onDismiss,
    enableTapToggle
) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var lockedVertical = false
        var lockedHorizontal = false
        var claimedByUs = false
        var hadConsumed = down.isConsumed
        val startedExpanded = controller.expansion.value > 0.5f
        var liveExpansion = controller.expansion.value
        var liveDismiss = controller.dismissOffsetPx.value
        val velocityTracker = VelocityTracker()
        velocityTracker.addPointerInputChange(down)

        try {
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.any { it.isConsumed }) {
                    hadConsumed = true
                }
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    if (change != null) velocityTracker.addPointerInputChange(change)
                    break
                }
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y

                if (!lockedVertical && !lockedHorizontal) {
                    if (abs(totalDy) > touchSlop && abs(totalDy) >= abs(totalDx)) {
                        lockedVertical = true
                        if (!allowDismissDragDown && liveExpansion <= 0.001f && totalDy > 0f) {
                            return@awaitEachGesture
                        }
                        claimedByUs = true
                        controller.isDragging = true
                    } else if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                        lockedHorizontal = true
                        return@awaitEachGesture
                    }
                }

                if (lockedVertical && claimedByUs) {
                    change.consume()
                    velocityTracker.addPointerInputChange(change)
                    val dy = delta.y
                    if (allowDismissDragDown && liveExpansion <= 0.001f && (dy > 0f || liveDismiss > 0f)) {
                        val nextOffset = liveDismiss + dy
                        if (nextOffset < 0f) {
                            liveDismiss = 0f
                            liveExpansion = ExpandableSheetMath.applyDragDelta(0f, nextOffset, dragRangePx)
                            val snapExp = liveExpansion
                            scope.launch {
                                controller.dismissOffsetPx.snapTo(0f)
                                controller.expansion.snapTo(snapExp)
                            }
                        } else {
                            liveDismiss = nextOffset
                            val snapOff = liveDismiss
                            scope.launch {
                                controller.dismissOffsetPx.snapTo(snapOff)
                            }
                        }
                    } else {
                        liveDismiss = 0f
                        liveExpansion = ExpandableSheetMath.applyDragDelta(liveExpansion, dy, dragRangePx)
                        val snapExp = liveExpansion
                        scope.launch {
                            if (controller.dismissOffsetPx.value > 0f) {
                                controller.dismissOffsetPx.snapTo(0f)
                            }
                            controller.expansion.snapTo(snapExp)
                        }
                    }
                }
            }

            if (claimedByUs) {
                val vy = velocityTracker.calculateVelocity().y
                val finalDismiss = liveDismiss
                val finalExpansion = liveExpansion
                controller.isDragging = false
                scope.launch {
                    if (allowDismissDragDown && finalDismiss > 0f) {
                        val shouldDismiss = finalDismiss > dismissThresholdPx.coerceAtLeast(120f) || vy > 850f
                        if (shouldDismiss && onDismiss != null) {
                            controller.dismissOffsetPx.animateTo(
                                targetValue = (dismissThresholdPx * 4f).coerceAtLeast(700f),
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                            onDismiss()
                        } else {
                            controller.dismissOffsetPx.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                    } else {
                        val target = ExpandableSheetMath.resolveSettleTarget(
                            currentFraction = finalExpansion,
                            velocityY = vy,
                            startedExpanded = startedExpanded
                        )
                        controller.settle(target)
                    }
                }
            } else if (enableTapToggle && !hadConsumed && abs(totalDy) <= touchSlop && abs(totalDx) <= touchSlop) {
                scope.launch {
                    val target = if (controller.expansion.value >= 0.5f) 0f else 1f
                    controller.settle(target)
                }
            }
        } catch (e: CancellationException) {
            controller.isDragging = false
            throw e
        }
    }
}

@Composable
fun ExpandableSheetPillHandle(
    modifier: Modifier = Modifier,
    tint: Color,
    topStatusInsetDp: Dp = 0.dp,
    baseTopPaddingDp: Dp = 10.dp,
    bottomPaddingDp: Dp = 10.dp,
    expansionFraction: Float = 0f
) {
    val e = expansionFraction.coerceIn(0f, 1f)
    val pillWidth = (36f + 12f * e).dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topStatusInsetDp * e + baseTopPaddingDp, bottom = bottomPaddingDp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(4.dp)
                .clip(CircleShape)
                .background(tint)
        )
    }
}

/**
 * Drop-in ModalBottomSheet replacement whose top pill handle can be smoothly dragged up
 * without any snap break until the sheet fills the entire screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandableModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    cornerRadius: Dp = 28.dp,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = BottomSheetDefaults.Elevation,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    initialHeightFraction: Float? = null,
    dragHandleTint: Color = LocalAppColors.current.textSecondary.copy(alpha = 0.42f),
    content: @Composable ColumnScope.() -> Unit
) {
    val controller = rememberExpandableSheetController()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val expansion = controller.expansion.value.coerceIn(0f, 1f)
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var collapsedContentPx by remember { mutableIntStateOf(0) }
    var maxContentPx by remember { mutableIntStateOf(0) }
    val dragRangePx = (maxContentPx - collapsedContentPx).coerceAtLeast(160).toFloat()

    val animatedCorner = (cornerRadius.value * (1f - expansion)).coerceAtLeast(0f).dp
    val animatedShape = RoundedCornerShape(
        topStart = animatedCorner,
        topEnd = animatedCorner,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    )
    val screenWidthDp = configuration.screenWidthDp.dp
    val resolvedMaxWidth = if (sheetMaxWidth != Dp.Unspecified && screenWidthDp > sheetMaxWidth) {
        lerpDp(sheetMaxWidth, screenWidthDp, expansion)
    } else {
        sheetMaxWidth
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = resolvedMaxWidth,
        shape = animatedShape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = {
            ExpandableSheetPillHandle(
                modifier = Modifier.expandableSheetDragHandle(
                    controller = controller,
                    scope = scope,
                    dragRangePx = dragRangePx,
                    allowDismissDragDown = false,
                    enableTapToggle = true
                ),
                tint = dragHandleTint,
                topStatusInsetDp = statusBarTopDp,
                expansionFraction = expansion
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val availableMaxPx = constraints.maxHeight
            SideEffect {
                if (maxContentPx != availableMaxPx) {
                    maxContentPx = availableMaxPx
                }
            }
            val isExpanding = expansion > 0.001f || controller.isDragging || controller.expansion.isRunning
            val sizeModifier = if (isExpanding && collapsedContentPx > 0) {
                val targetPx = ExpandableSheetMath.computeInterpolatedHeightPx(
                    collapsedHeightPx = collapsedContentPx,
                    fullHeightPx = availableMaxPx,
                    expansionFraction = expansion
                )
                Modifier.height(with(density) { targetPx.toDp() })
            } else if (initialHeightFraction != null) {
                Modifier.fillMaxHeight(initialHeightFraction)
            } else {
                Modifier.wrapContentHeight()
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(sizeModifier)
                    .onSizeChanged { size ->
                        if (!controller.isDragging &&
                            controller.expansion.value <= 0.001f &&
                            !controller.expansion.isRunning &&
                            size.height > 0
                        ) {
                            collapsedContentPx = size.height
                        }
                    },
                content = content
            )
        }
    }
}
