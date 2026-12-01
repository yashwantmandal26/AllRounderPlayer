package com.example.ymediaplayer.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.data.MediaViewType
import com.example.ymediaplayer.data.VideoItem
import com.example.ymediaplayer.theme.LocalAppColors

// ═══════════════════════════════════════════════════════════════════════════════
// 1. DETAILED LIST ITEM
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun VideoDetailedListItem(
    video: VideoItem,
    isFavorite: Boolean = false,
    inSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val appPreferences = remember(context) { AppPreferences(context) }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val cornerRadius = when (remember(progressRev) { appPreferences.getUiCornerStyle() }) {
        "SLEEK" -> 12.dp
        "EXTRA" -> 22.dp
        else -> 16.dp
    }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val displayTitle = remember(video.title) { video.title.substringBeforeLast(".") }
    val formattedDuration = remember(video.duration) { formatTime(video.duration) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 1.dp)
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = if (!c.isDark) 2.dp else if (isSelected) 8.dp else 4.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = if (isSelected) c.accentBlue.copy(0.35f) else c.cardShadowColor,
                spotColor = if (isSelected) c.accentBlue.copy(0.45f) else c.cardShadowColor
            ))
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                if (!c.isDark) {
                    if (isSelected) SolidColor(c.accentBlue.copy(alpha = 0.08f)) else SolidColor(Color.White)
                } else if (c.isMatte) {
                    SolidColor(if (isSelected) c.accentBlue.copy(alpha = 0.15f) else c.cardBg)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(c.accentBlue.copy(0.28f), c.cardBg))
                    else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))
                }
            )
            .border(
                width = if (isSelected) 1.5.dp else 0.8.dp,
                brush = if (!c.isDark) {
                    SolidColor(if (isSelected) Color(0xFF007AFF) else Color(0xFFE2E8F0))
                } else if (c.isMatte) {
                    androidx.compose.ui.graphics.SolidColor(if (isSelected) c.accentBlue else c.glassBorder)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(Color.White.copy(0.65f), c.accentBlue))
                    else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))
                },
                shape = RoundedCornerShape(cornerRadius)
            )
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnClick() }, onLongPress = { latestOnLongPress() })
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Selection Checkbox
            AnimatedVisibility(visible = inSelectionMode) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) c.accentBlue else c.cardBg)
                        .border(1.5.dp, if (isSelected) Color.White else c.glassBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
            }

            // Thumbnail with 3D Bezel
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF282A36))
                    .border(1.2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            ) {
                AsyncImage(
                    model = remember(video.uri, video.duration) {
                        buildVideoThumbnailRequest(context, video.uri, video.duration)
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Duration Pill
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.85f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(formattedDuration, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                // Watch Progress (Bold)
                if (progress > 0 && video.duration > 0) {
                    val r = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
                    Box(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(0.65f))) {
                        Box(modifier = Modifier.fillMaxWidth(r).height(5.dp).clip(RoundedCornerShape(topEnd = 2.5.dp, bottomEnd = 2.5.dp)).background(c.accentBlue))
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            // Metadata Column
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    displayTitle,
                    fontSize = 15.sp,
                    color = c.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Favorite Button
            if (!inSelectionMode) {
                IconButton(onClick = onFavoriteToggle) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFavorite) Color(0xFFFF4D6D) else c.textSecondary
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 2. COMPACT LIST ITEM
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun VideoCompactListItem(
    video: VideoItem,
    isFavorite: Boolean = false,
    inSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val appPreferences = remember(context) { AppPreferences(context) }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val displayTitle = remember(video.title) { video.title.substringBeforeLast(".") }
    val formattedDuration = remember(video.duration) { formatTime(video.duration) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 1.dp)
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = if (isSelected) 8.dp else 4.dp,
                shape = RoundedCornerShape(14.dp),
                ambientColor = if (isSelected) c.accentBlue.copy(0.35f) else c.cardShadowColor,
                spotColor = if (isSelected) c.accentBlue.copy(0.45f) else c.cardShadowColor
            ))
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (c.isMatte) {
                    SolidColor(if (isSelected) c.accentBlue.copy(alpha = 0.15f) else c.cardBg)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(c.accentBlue.copy(0.24f), c.cardBg))
                    else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))
                }
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                brush = if (c.isMatte) {
                    androidx.compose.ui.graphics.SolidColor(if (isSelected) c.accentBlue else c.glassBorder)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(Color.White.copy(0.6f), c.accentBlue))
                    else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))
                },
                shape = RoundedCornerShape(14.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnClick() }, onLongPress = { latestOnLongPress() })
            }
            .padding(horizontal = 10.dp, vertical = 4.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Selection Checkbox
        AnimatedVisibility(visible = inSelectionMode) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) c.accentBlue else c.cardBg)
                    .border(1.2.dp, if (isSelected) Color.White else c.glassBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
        }

        // Dense Thumbnail
        Box(
            modifier = Modifier
                .width(84.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF282A36))
                .border(0.8.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
        ) {
            AsyncImage(
                model = remember(video.uri, video.duration) {
                    buildVideoThumbnailRequest(context, video.uri, video.duration)
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            ) {
                Text(formattedDuration, color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
            }
            if (progress > 0 && video.duration > 0) {
                val r = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
                Box(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.5.dp).background(Color.Black.copy(0.65f))) {
                    Box(modifier = Modifier.fillMaxWidth(r).height(4.5.dp).clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)).background(c.accentBlue))
                }
            }
        }

        Spacer(Modifier.width(10.dp))

        // Dense info
        Column(modifier = Modifier.weight(1f)) {
            Text(
                displayTitle,
                fontSize = 14.5.sp,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium
            )
        }

        if (!inSelectionMode) {
            IconButton(onClick = onFavoriteToggle, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) Color(0xFFFF4D6D) else c.textSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 3. GRID ITEM 2 (2 COLUMNS)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun VideoGridItem2(
    video: VideoItem,
    isFavorite: Boolean = false,
    inSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    horizontalPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val appPreferences = remember(context) { AppPreferences(context) }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val displayTitle = remember(video.title) { video.title.substringBeforeLast(".") }
    val formattedDuration = remember(video.duration) { formatTime(video.duration) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = if (!c.isDark) 2.dp else if (isSelected) 8.dp else 5.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = if (isSelected) c.accentBlue.copy(0.35f) else c.cardShadowColor,
                spotColor = if (isSelected) c.accentBlue.copy(0.45f) else c.cardShadowColor
            ))
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (!c.isDark) {
                    if (isSelected) SolidColor(c.accentBlue.copy(alpha = 0.08f)) else SolidColor(Color.White)
                } else if (c.isMatte) {
                    SolidColor(if (isSelected) c.accentBlue.copy(alpha = 0.15f) else c.cardBg)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(c.accentBlue.copy(0.24f), c.cardBg))
                    else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))
                }
            )
            .border(
                width = if (isSelected) 1.5.dp else 0.8.dp,
                brush = if (!c.isDark) {
                    SolidColor(if (isSelected) Color(0xFF007AFF) else Color(0xFFE2E8F0))
                } else if (c.isMatte) {
                    androidx.compose.ui.graphics.SolidColor(if (isSelected) c.accentBlue else c.glassBorder)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(Color.White.copy(0.6f), c.accentBlue))
                    else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))
                },
                shape = RoundedCornerShape(16.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnClick() }, onLongPress = { latestOnLongPress() })
            }
    ) {
        // Thumbnail with 16:9 ratio
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9.5f)
                .background(Color(0xFF282A36))
        ) {
            AsyncImage(
                model = remember(video.uri, video.duration) {
                    buildVideoThumbnailRequest(context, video.uri, video.duration)
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Duration badge at bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(formattedDuration, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }

            // Top controls: Selection / Favorite
            if (inSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) c.accentBlue else Color.Black.copy(0.5f))
                        .border(1.2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        .clickable { onFavoriteToggle() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Progress bar (Bold)
            if (progress > 0 && video.duration > 0) {
                val r = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
                Box(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(0.65f))) {
                    Box(modifier = Modifier.fillMaxWidth(r).height(5.dp).clip(RoundedCornerShape(topEnd = 2.5.dp, bottomEnd = 2.5.dp)).background(c.accentBlue))
                }
            }
        }

        // Body Info
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                displayTitle,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 4. GRID ITEM 3 (3 COLUMNS)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun VideoGridItem3(
    video: VideoItem,
    isFavorite: Boolean = false,
    inSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val appPreferences = remember(context) { AppPreferences(context) }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val displayTitle = remember(video.title) { video.title.substringBeforeLast(".") }
    val formattedDuration = remember(video.duration) { formatTime(video.duration) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = if (!c.isDark) 2.dp else if (isSelected) 6.dp else 3.dp,
                shape = RoundedCornerShape(12.dp),
                ambientColor = if (isSelected) c.accentBlue.copy(0.35f) else c.cardShadowColor,
                spotColor = if (isSelected) c.accentBlue.copy(0.45f) else c.cardShadowColor
            ))
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (!c.isDark) {
                    if (isSelected) SolidColor(c.accentBlue.copy(alpha = 0.08f)) else SolidColor(Color.White)
                } else if (c.isMatte) {
                    SolidColor(if (isSelected) c.accentBlue.copy(alpha = 0.15f) else c.cardBg)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(c.accentBlue.copy(0.25f), c.cardBg))
                    else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))
                }
            )
            .border(
                width = if (isSelected) 1.5.dp else 0.8.dp,
                brush = if (!c.isDark) {
                    SolidColor(if (isSelected) Color(0xFF007AFF) else Color(0xFFE2E8F0))
                } else if (c.isMatte) {
                    androidx.compose.ui.graphics.SolidColor(if (isSelected) c.accentBlue else c.glassBorder)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(Color.White.copy(0.6f), c.accentBlue))
                    else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))
                },
                shape = RoundedCornerShape(12.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnClick() }, onLongPress = { latestOnLongPress() })
            }
    ) {
        // Square 1:1 Aspect Ratio Thumbnail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(Color(0xFF282A36))
        ) {
            AsyncImage(
                model = remember(video.uri, video.duration) {
                    buildVideoThumbnailRequest(context, video.uri, video.duration)
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Duration badge at bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(formattedDuration, color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
            }

            // Selection indicator
            if (inSelectionMode && isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(c.accentBlue)
                        .border(1.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                }
            }

            if (isFavorite && !inSelectionMode) {
                Icon(
                    Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF4D6D),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(13.dp)
                )
            }

            // Progress line
            if (progress > 0 && video.duration > 0) {
                val r = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
                Box(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.5.dp).background(Color.Black.copy(0.65f))) {
                    Box(modifier = Modifier.fillMaxWidth(r).height(4.5.dp).clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)).background(c.accentBlue))
                }
            }
        }

        // Minimalist label
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)) {
            Text(
                displayTitle,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 5. LARGE CARD (CINEMATIC HERO)
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun VideoLargeCard(
    video: VideoItem,
    isFavorite: Boolean = false,
    inSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val appPreferences = remember(context) { AppPreferences(context) }
    val progressRev = appPreferences.lastProgressUpdate.longValue
    val progress = remember(video.uri, progressRev) { appPreferences.getVideoProgress(video.uri.toString()) }
    val cornerRadius = when (remember(progressRev) { appPreferences.getUiCornerStyle() }) {
        "SLEEK" -> 16.dp
        "EXTRA" -> 28.dp
        else -> 22.dp
    }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val displayTitle = remember(video.title) { video.title.substringBeforeLast(".") }
    val formattedDuration = remember(video.duration) { formatTime(video.duration) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(if (c.isMatte) Modifier else Modifier.shadow(
                elevation = if (isSelected) 14.dp else 10.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = if (isSelected) c.accentBlue.copy(0.4f) else c.cardShadowColor,
                spotColor = if (isSelected) c.accentBlue.copy(0.5f) else c.cardShadowColor
            ))
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                if (c.isMatte) {
                    SolidColor(if (isSelected) c.accentBlue.copy(alpha = 0.15f) else c.cardBg)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(c.accentBlue.copy(0.28f), c.cardBg))
                    else Brush.verticalGradient(listOf(c.cardBgElevated, c.cardBg))
                }
            )
            .border(
                width = if (isSelected) 2.dp else 1.4.dp,
                brush = if (c.isMatte) {
                    androidx.compose.ui.graphics.SolidColor(if (isSelected) c.accentBlue else c.glassBorder)
                } else {
                    if (isSelected) Brush.verticalGradient(listOf(Color.White.copy(0.7f), c.accentBlue))
                    else Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))
                },
                shape = RoundedCornerShape(cornerRadius)
            )
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnClick() }, onLongPress = { latestOnLongPress() })
            }
    ) {
        // Hero Wide Aspect Preview (16:9)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color(0xFF282A36))
        ) {
            AsyncImage(
                model = remember(video.uri, video.duration) {
                    buildVideoThumbnailRequest(context, video.uri, video.duration)
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Cinematic Scrim Gradient
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.45f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.75f)
                            )
                        )
                    )
            )

            // Centered 3D Glass Play Button
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(54.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(34.dp))
            }

            // Top Bar: Selection / Category / Favorite
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (inSelectionMode) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) c.accentBlue else Color.Black.copy(0.6f))
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("HD VIDEO", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (!inSelectionMode) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable { onFavoriteToggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Bottom Overlay: Duration and Resume state
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.75f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(formattedDuration, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                if (progress > 0 && video.duration > 0) {
                    val pct = ((progress.toFloat() / video.duration) * 100).toInt()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.accentBlue.copy(alpha = 0.85f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("Watched $pct%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Progress bar along the very bottom of the thumbnail (Bold)
            if (progress > 0 && video.duration > 0) {
                val r = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
                Box(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(0.65f))) {
                    Box(modifier = Modifier.fillMaxWidth(r).height(5.dp).clip(RoundedCornerShape(topEnd = 2.5.dp, bottomEnd = 2.5.dp)).background(c.accentBlue))
                }
            }
        }

        // Details below thumbnail
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                video.title.substringBeforeLast("."),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 6. VIEW SWITCHER BUTTON & DROPDOWN MENU
// ═══════════════════════════════════════════════════════════════════════════════
fun getIconForMediaViewType(type: MediaViewType): ImageVector = when (type) {
    MediaViewType.DETAILED_LIST -> Icons.AutoMirrored.Rounded.ViewList
    MediaViewType.COMPACT_LIST -> Icons.Rounded.DensitySmall
    MediaViewType.GRID_2 -> Icons.Rounded.GridView
    MediaViewType.GRID_3 -> Icons.Rounded.Apps
    MediaViewType.LARGE_CARD -> Icons.Rounded.ViewAgenda
}

@Composable
fun MediaViewSwitcherMenu(
    currentViewType: MediaViewType,
    onViewTypeSelected: (MediaViewType) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current

    IconButton(
        onClick = {
            val entries = MediaViewType.entries
            val nextIndex = (currentViewType.ordinal + 1) % entries.size
            val nextType = entries[nextIndex]
            onViewTypeSelected(nextType)
            AppToast.show(context, nextType.displayName)
        },
        modifier = modifier
            .size(38.dp)
            .holdActionHint { "Switch video view layout · Current: ${currentViewType.displayName}" }
    ) {
        Icon(
            getIconForMediaViewType(currentViewType),
            contentDescription = "Switch View: ${currentViewType.displayName}",
            tint = if (!c.isDark) c.textPrimary else c.accentBlue,
            modifier = Modifier.size(21.dp)
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 7. UNIFIED MEDIA FILES VIEW
// ═══════════════════════════════════════════════════════════════════════════════
@Composable
fun MediaFilesView(
    videos: List<VideoItem>,
    viewType: MediaViewType,
    inSelectionMode: Boolean = false,
    selectedVideoIds: Set<Long> = emptySet(),
    favorites: Set<String> = emptySet(),
    onVideoClick: (VideoItem) -> Unit,
    onVideoLongPress: (VideoItem) -> Unit = {},
    onFavoriteToggle: (VideoItem) -> Unit = {},
    onSelectToggle: (VideoItem) -> Unit = {},
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(bottom = 100.dp),
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState()
) {
    val adaptive = rememberAdaptiveLayout()
    val scrollModifier = modifier.smoothFrameRate(LocalObservedRefreshRate.current)
    when (viewType) {
        MediaViewType.DETAILED_LIST -> {
            if (adaptive.videoListColumns > 1) {
                val cols = adaptive.videoListColumns
                val chunked = remember(videos, cols) { videos.chunked(cols) }
                LazyColumn(state = listState, modifier = scrollModifier, contentPadding = contentPadding) {
                    item(key = "det_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    if (headerContent != null) {
                        item(key = "det_header", contentType = "header") { headerContent() }
                    }
                    itemsIndexed(chunked, key = { idx, row -> "detailed_row_${idx}_${row.first().id}" }, contentType = { _, _ -> "detailed_row" }) { _, rowVideos ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = adaptive.horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            for (video in rowVideos) {
                                Box(modifier = Modifier.weight(1f)) {
                                    VideoDetailedListItem(
                                        video = video,
                                        isFavorite = favorites.contains(video.uri.toString()),
                                        inSelectionMode = inSelectionMode,
                                        isSelected = selectedVideoIds.contains(video.id),
                                        onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                                        onLongPress = { onVideoLongPress(video) },
                                        onFavoriteToggle = { onFavoriteToggle(video) }
                                    )
                                }
                            }
                            repeat(cols - rowVideos.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                LazyColumn(state = listState, modifier = scrollModifier, contentPadding = contentPadding) {
                    item(key = "det_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    if (headerContent != null) {
                        item(key = "det_header", contentType = "header") { headerContent() }
                    }
                    itemsIndexed(videos, key = { idx, v -> "detailed_${idx}_${v.id}" }, contentType = { _, _ -> "detailed" }) { _, video ->
                        VideoDetailedListItem(
                            video = video,
                            isFavorite = favorites.contains(video.uri.toString()),
                            inSelectionMode = inSelectionMode,
                            isSelected = selectedVideoIds.contains(video.id),
                            onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                            onLongPress = { onVideoLongPress(video) },
                            onFavoriteToggle = { onFavoriteToggle(video) }
                        )
                    }
                }
            }
        }

        MediaViewType.COMPACT_LIST -> {
            if (adaptive.videoListColumns > 1) {
                val cols = adaptive.videoListColumns
                val chunked = remember(videos, cols) { videos.chunked(cols) }
                LazyColumn(state = listState, modifier = scrollModifier, contentPadding = contentPadding) {
                    item(key = "cmp_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    if (headerContent != null) {
                        item(key = "cmp_header", contentType = "header") { headerContent() }
                    }
                    itemsIndexed(chunked, key = { idx, row -> "compact_row_${idx}_${row.first().id}" }, contentType = { _, _ -> "compact_row" }) { _, rowVideos ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = adaptive.horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            for (video in rowVideos) {
                                Box(modifier = Modifier.weight(1f)) {
                                    VideoCompactListItem(
                                        video = video,
                                        isFavorite = favorites.contains(video.uri.toString()),
                                        inSelectionMode = inSelectionMode,
                                        isSelected = selectedVideoIds.contains(video.id),
                                        onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                                        onLongPress = { onVideoLongPress(video) },
                                        onFavoriteToggle = { onFavoriteToggle(video) }
                                    )
                                }
                            }
                            repeat(cols - rowVideos.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                LazyColumn(state = listState, modifier = scrollModifier, contentPadding = contentPadding) {
                    item(key = "cmp_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    if (headerContent != null) {
                        item(key = "cmp_header", contentType = "header") { headerContent() }
                    }
                    itemsIndexed(videos, key = { idx, v -> "compact_${idx}_${v.id}" }, contentType = { _, _ -> "compact" }) { _, video ->
                        VideoCompactListItem(
                            video = video,
                            isFavorite = favorites.contains(video.uri.toString()),
                            inSelectionMode = inSelectionMode,
                            isSelected = selectedVideoIds.contains(video.id),
                            onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                            onLongPress = { onVideoLongPress(video) },
                            onFavoriteToggle = { onFavoriteToggle(video) }
                        )
                    }
                }
            }
        }

        MediaViewType.GRID_2 -> {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(adaptive.videoGrid2Columns),
                modifier = scrollModifier.padding(horizontal = adaptive.horizontalGutter),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 8.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "g2_top_anchor", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(1.dp)) }
                if (headerContent != null) {
                    item(key = "g2_header", contentType = "header", span = { GridItemSpan(maxLineSpan) }) {
                        headerContent()
                    }
                }
                itemsIndexed(videos, key = { idx, v -> "grid2_${idx}_${v.id}" }, contentType = { _, _ -> "grid2" }) { _, video ->
                    VideoGridItem2(
                        video = video,
                        isFavorite = favorites.contains(video.uri.toString()),
                        inSelectionMode = inSelectionMode,
                        isSelected = selectedVideoIds.contains(video.id),
                        onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                        onLongPress = { onVideoLongPress(video) },
                        onFavoriteToggle = { onFavoriteToggle(video) }
                    )
                }
            }
        }

        MediaViewType.GRID_3 -> {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(adaptive.videoGrid3Columns),
                modifier = scrollModifier.padding(horizontal = adaptive.horizontalGutter),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(if (adaptive.isCompactNarrow) 6.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "g3_top_anchor", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(1.dp)) }
                if (headerContent != null) {
                    item(key = "g3_header", contentType = "header", span = { GridItemSpan(maxLineSpan) }) {
                        headerContent()
                    }
                }
                itemsIndexed(videos, key = { idx, v -> "grid3_${idx}_${v.id}" }, contentType = { _, _ -> "grid3" }) { _, video ->
                    VideoGridItem3(
                        video = video,
                        isFavorite = favorites.contains(video.uri.toString()),
                        inSelectionMode = inSelectionMode,
                        isSelected = selectedVideoIds.contains(video.id),
                        onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                        onLongPress = { onVideoLongPress(video) }
                    )
                }
            }
        }

        MediaViewType.LARGE_CARD -> {
            if (adaptive.videoListColumns > 1) {
                val cols = adaptive.videoListColumns
                val chunked = remember(videos, cols) { videos.chunked(cols) }
                LazyColumn(state = listState, modifier = scrollModifier, contentPadding = contentPadding) {
                    item(key = "lrg_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    if (headerContent != null) {
                        item(key = "lrg_header", contentType = "header") { headerContent() }
                    }
                    itemsIndexed(chunked, key = { idx, row -> "large_row_${idx}_${row.first().id}" }, contentType = { _, _ -> "large_row" }) { _, rowVideos ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = adaptive.horizontalGutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            for (video in rowVideos) {
                                Box(modifier = Modifier.weight(1f)) {
                                    VideoLargeCard(
                                        video = video,
                                        isFavorite = favorites.contains(video.uri.toString()),
                                        inSelectionMode = inSelectionMode,
                                        isSelected = selectedVideoIds.contains(video.id),
                                        onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                                        onLongPress = { onVideoLongPress(video) },
                                        onFavoriteToggle = { onFavoriteToggle(video) }
                                    )
                                }
                            }
                            repeat(cols - rowVideos.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                LazyColumn(state = listState, modifier = scrollModifier, contentPadding = contentPadding) {
                    item(key = "lrg_top_anchor") { Spacer(Modifier.height(1.dp)) }
                    if (headerContent != null) {
                        item(key = "lrg_header", contentType = "header") { headerContent() }
                    }
                    itemsIndexed(videos, key = { idx, v -> "large_${idx}_${v.id}" }, contentType = { _, _ -> "large" }) { _, video ->
                        VideoLargeCard(
                            video = video,
                            isFavorite = favorites.contains(video.uri.toString()),
                            inSelectionMode = inSelectionMode,
                            isSelected = selectedVideoIds.contains(video.id),
                            onClick = { if (inSelectionMode) onSelectToggle(video) else onVideoClick(video) },
                            onLongPress = { onVideoLongPress(video) },
                            onFavoriteToggle = { onFavoriteToggle(video) }
                        )
                    }
                }
            }
        }
    }
}
