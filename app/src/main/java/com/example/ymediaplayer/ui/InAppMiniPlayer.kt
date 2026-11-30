@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.example.ymediaplayer.player.VideoPlaybackManager
import com.example.ymediaplayer.theme.LocalThemeController
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * YouTube-style floating In-App Picture-in-Picture miniplayer.
 * Appears floating over the Folder/Home screen, with video preview,
 * Play/Pause toggle, Close ('X') button, and tap-to-expand.
 */
@Composable
fun InAppMiniPlayer(
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeController = LocalThemeController.current
    val primaryAccent = themeController.colorTheme.primaryAccent
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize

    val isPlaying by VideoPlaybackManager.isPlaying
    val title by VideoPlaybackManager.currentVideoTitle
    val player = VideoPlaybackManager.player
    val vWidth by VideoPlaybackManager.videoWidth
    val vHeight by VideoPlaybackManager.videoHeight

    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var showControls by remember { mutableStateOf(true) }
    var controlsInteractionKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(showControls, controlsInteractionKey) {
        if (showControls) {
            delay(3_000)
            showControls = false
        }
    }

    // Dynamic sizing strictly matching video's native aspect ratio (supports vertical 9:16, 4:3, 16:9, 21:9)
    val (miniWidth, miniHeight) = remember(vWidth, vHeight) {
        val aspect = if (vWidth > 0 && vHeight > 0) {
            (vWidth.toFloat() / vHeight.toFloat()).coerceIn(0.48f, 2.39f)
        } else {
            16f / 9f
        }
        if (aspect < 1.0f) {
            // Vertical / Portrait video (Reels / Shorts / TikTok / 9:16)
            val h = 188.dp
            val w = (188.dp * aspect).coerceIn(100.dp, 150.dp)
            Pair(w, h)
        } else {
            // Horizontal / Landscape video (16:9, 4:3, 21:9)
            val w = 202.dp
            val h = (202.dp / aspect).coerceIn(86.dp, 150.dp)
            Pair(w, h)
        }
    }
    val minOffsetX = with(density) { -(windowSize.width - miniWidth.toPx() - 32.dp.toPx()).coerceAtLeast(0f) }
    val minOffsetY = with(density) { -(windowSize.height - miniHeight.toPx() - 128.dp.toPx()).coerceAtLeast(0f) }
    val latestMinOffsetX by rememberUpdatedState(minOffsetX)
    val latestMinOffsetY by rememberUpdatedState(minOffsetY)

    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = offsetX
                translationY = offsetY
            }
            .padding(end = 16.dp, bottom = 80.dp)
            .width(miniWidth)
            .height(miniHeight)
            .shadow(16.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0F0F14))
            .border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.10f))), RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(latestMinOffsetX, 0f)
                    offsetY = (offsetY + dragAmount.y).coerceIn(latestMinOffsetY, 0f)
                }
            }
            .clickable {
                if (showControls) onExpand() else {
                    showControls = true
                    controlsInteractionKey++
                }
            }
    ) {
        // ── Video Frame View (TextureView clips cleanly to rounded corners) ──
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        useArtwork = false
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player != player) {
                        view.player = player
                    }
                    view.resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle gradient scrim overlay for controls visibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.65f)
                        )
                    )
                )
        )

        // ── Top Bar: Title & Close ('X') button ──
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
            Text(
                text = title ?: "Playing Video",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            )

            // Close button
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .holdActionHint(forceDarkSurface = true) { "Close mini video player" }
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close Miniplayer",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            }
        }

        // ── Center Controls: Play / Pause Button ──
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val miniVideoBounce = rememberPlayPauseBounceScale(isPlaying)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = miniVideoBounce
                        scaleY = miniVideoBounce
                    }
                    .holdActionHint(forceDarkSurface = true) { if (isPlaying) "Pause mini video" else "Resume mini video" }
                    .clickable {
                        VideoPlaybackManager.togglePlayPause()
                        controlsInteractionKey++
                    },
                contentAlignment = Alignment.Center
            ) {
                AnimatedPlayPauseIcon(
                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    iconSize = 28.dp,
                    ringColor = Color.White
                )
            }
        }
    }
}
