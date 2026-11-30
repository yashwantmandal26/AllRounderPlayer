package com.example.ymediaplayer.ui

import kotlin.math.pow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.content.Context
import android.net.Uri
import coil3.request.ImageRequest
import coil3.video.VideoFrameDecoder
import coil3.video.videoFrameMicros
import coil3.video.videoFrameOption
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.data.VideoItem
import com.example.ymediaplayer.theme.LocalAppColors
import java.util.Locale

/** Formats a millisecond duration as H:MM:SS or MM:SS. */
internal fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, sec)
    else String.format(Locale.getDefault(), "%02d:%02d", m, sec)
}

/** Formats a byte count as B, KB, MB, or GB cleanly so small files never show as 0 MB. */
internal fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.getDefault(), "%.1f GB", gb)
        mb >= 1.0 -> String.format(Locale.getDefault(), if (mb < 10) "%.1f MB" else "%.0f MB", mb)
        kb >= 1.0 -> String.format(Locale.getDefault(), "%.0f KB", kb)
        else -> "$bytes B"
    }
}

/**
 * Builds an ImageRequest for video thumbnails that extracts a frame past timestamp 0
 * (3 seconds, or the midpoint of shorter clips) to avoid blank white or black intro frames.
 */
internal val sharedVideoFrameDecoderFactory = VideoFrameDecoder.Factory()

internal fun buildVideoThumbnailRequest(
    context: Context,
    uri: Uri,
    durationMs: Long = 0L,
    positionMs: Long = -1L
): ImageRequest {
    val frameMicros = if (positionMs > 0L) {
        positionMs * 1000L
    } else {
        com.example.ymediaplayer.util.VideoThumbnailFrame.timeMicros(durationMs)
    }
    val cacheKey = if (positionMs > 0L) {
        "video-thumb-cw:$uri:${positionMs / 2000L}"
    } else {
        "video-thumb-v4:$uri"
    }
    return ImageRequest.Builder(context)
        .data(uri)
        .videoFrameMicros(frameMicros)
        .videoFrameOption(
            if (positionMs > 0L) android.media.MediaMetadataRetriever.OPTION_CLOSEST
            else android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        )
        .memoryCacheKey(cacheKey)
        .diskCacheKey(cacheKey)
        .size(360, 240)
        .precision(coil3.size.Precision.INEXACT)
        .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
        .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
        .build()
}

internal fun saveFrameThumbnail(context: Context, uriString: String, positionMs: Long, bitmap: android.graphics.Bitmap?) {
    if (bitmap == null || positionMs <= 0L) return
    try {
        val dir = java.io.File(context.filesDir, "cw_thumbs").apply { mkdirs() }
        val file = java.io.File(dir, "${uriString.hashCode()}.jpg")
        java.io.FileOutputStream(file).use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
            out.flush()
        }
    } catch (_: Throwable) {}
}

internal fun getCachedFrameThumbnail(context: Context, uriString: String): java.io.File? {
    val persistentFile = java.io.File(context.filesDir, "cw_thumbs/${uriString.hashCode()}.jpg")
    if (persistentFile.exists() && persistentFile.length() > 0) return persistentFile
    val legacyFile = java.io.File(context.cacheDir, "cw_thumbs/${uriString.hashCode()}.jpg")
    if (legacyFile.exists() && legacyFile.length() > 0) {
        try {
            persistentFile.parentFile?.mkdirs()
            legacyFile.copyTo(persistentFile, overwrite = true)
            if (persistentFile.exists() && persistentFile.length() > 0) return persistentFile
        } catch (_: Throwable) {}
        return legacyFile
    }
    return null
}

fun Modifier.bounceClick(
    scaleDown: Float = 0.97f,
    onLongClick: (() -> Unit)? = null,
    holdHint: (() -> String)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.LaunchedEffect(isPressed) {
        if (isPressed) view.performHaptic(HapticType.TICK)
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bounceScale"
    )

    val hintModifier = if (holdHint != null && onLongClick == null) {
        Modifier.holdActionHint(hint = holdHint)
    } else {
        Modifier
    }

    this
        .then(hintModifier)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = androidx.compose.foundation.LocalIndication.current,
            onClick = onClick,
            onLongClick = onLongClick
        )
}

/**
 * Apple Liquid Glass Material Modifier:
 * Applies a multi-pass optical material with incident light refraction on the top-left,
 * caustic translucency in the body, and bevelled specular highlights along the perimeter.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    tint: Color = Color.White,
    alpha: Float = 0.14f,
    borderWidth: Dp = 0.dp,
    blurRadius: Dp = 20.dp
): Modifier = composed {
    val palette = LocalAppColors.current
    if (palette.isMatte && palette.isDark) return@composed this.clip(shape).background(palette.cardBg).border(borderWidth, palette.glassBorder, shape)
    val base = this
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(
                    tint.copy(alpha = alpha * 1.5f), // Soft specular highlight
                    tint.copy(alpha = alpha * 0.7f), // Body translucency
                    Color.Black.copy(alpha = 0.45f)  // Depth absorption
                ),
                start = Offset(0f, 0f),
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            )
        )
    if (borderWidth > 0.dp) {
        base.border(
            width = borderWidth,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.12f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                start = Offset(0f, 0f),
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            ),
            shape = shape
        )
    } else {
        base
    }
}

/**
 * Sweeps a subtle specular light gleam across the glass surface.
 */
fun Modifier.liquidGlassShimmer(
    shape: Shape,
    durationMs: Int = 3200
): Modifier = composed {
    if (LocalAppColors.current.isMatte && LocalAppColors.current.isDark) return@composed this
    val transition = rememberInfiniteTransition(label = "liquidShimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = androidx.compose.animation.core.LinearEasing)
        ),
        label = "shimmerProgress"
    )

    this.drawWithCache {
        val shimmerBrush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.25f),
                Color.White.copy(alpha = 0.12f),
                Color.Transparent
            ),
            start = Offset(-120f, 0f),
            end = Offset(120f, size.height)
        )
        onDrawWithContent {
            drawContent()
            val shimmerOffset = size.width * progress
            translate(left = shimmerOffset) {
                drawRect(
                    brush = shimmerBrush,
                    topLeft = Offset(-120f, 0f),
                    size = androidx.compose.ui.geometry.Size(240f, size.height),
                    blendMode = BlendMode.Screen
                )
            }
        }
    }
}

/**
 * 5 Handcrafted Distinct Liquid Glass Themes
 */
enum class PlayerTheme(
    val id: String,
    val displayName: String,
    val description: String,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val highlightColor: Color,
    val orbBrush: Brush,
    val gestureBrush: Brush,
    val glowColor: Color,
    val previewGradient: List<Color>
) {
    WHITE(
        id = "WHITE",
        displayName = "Pure White",
        description = "iOS Frosted Glass & Platinum White",
        primaryAccent = Color(0xFFFFFFFF),
        secondaryAccent = Color(0xFFF1F5F9),
        highlightColor = Color(0xFFFFFFFF),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC), Color(0xFFE2E8F0))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9), Color(0xFFE2E8F0))
        ),
        glowColor = Color(0xFFFFFFFF),
        previewGradient = listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9))
    ),
    VIOLET(
        id = "VIOLET",
        displayName = "Royal Violet",
        description = "Deep Royal Violet & Electric Purple",
        primaryAccent = Color(0xFF8B5CF6),
        secondaryAccent = Color(0xFF7C3AED),
        highlightColor = Color(0xFFA78BFA),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFFA78BFA), Color(0xFF8B5CF6), Color(0xFF5B21B6))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFFA78BFA), Color(0xFF8B5CF6), Color(0xFF6D28D9))
        ),
        glowColor = Color(0xFF8B5CF6),
        previewGradient = listOf(Color(0xFFA78BFA), Color(0xFF6D28D9))
    ),
    INDIGO(
        id = "INDIGO",
        displayName = "Deep Indigo",
        description = "Cosmic Indigo & Midnight Velvet",
        primaryAccent = Color(0xFF6366F1),
        secondaryAccent = Color(0xFF4F46E5),
        highlightColor = Color(0xFF818CF8),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFF818CF8), Color(0xFF6366F1), Color(0xFF3730A3))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFF818CF8), Color(0xFF6366F1), Color(0xFF4338CA))
        ),
        glowColor = Color(0xFF6366F1),
        previewGradient = listOf(Color(0xFF818CF8), Color(0xFF4338CA))
    ),
    BLUE(
        id = "BLUE",
        displayName = "Vibrant Blue",
        description = "Iconic Electric Cobalt & Sapphire",
        primaryAccent = Color(0xFF007AFF),
        secondaryAccent = Color(0xFF0051C6),
        highlightColor = Color(0xFF38BDF8),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFF38BDF8), Color(0xFF007AFF), Color(0xFF0369A1))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFF38BDF8), Color(0xFF007AFF), Color(0xFF0051C6))
        ),
        glowColor = Color(0xFF007AFF),
        previewGradient = listOf(Color(0xFF38BDF8), Color(0xFF0051C6))
    ),
    GREEN(
        id = "GREEN",
        displayName = "Emerald Green",
        description = "Vibrant Emerald & Mint Forest",
        primaryAccent = Color(0xFF10B981),
        secondaryAccent = Color(0xFF059669),
        highlightColor = Color(0xFF34D399),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFF34D399), Color(0xFF10B981), Color(0xFF065F46))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFF34D399), Color(0xFF10B981), Color(0xFF047857))
        ),
        glowColor = Color(0xFF10B981),
        previewGradient = listOf(Color(0xFF34D399), Color(0xFF047857))
    ),
    YELLOW(
        id = "YELLOW",
        displayName = "Sunlight Yellow",
        description = "Radiant Golden Amber & Canary (Default)",
        primaryAccent = Color(0xFFFBBF24),
        secondaryAccent = Color(0xFFD97706),
        highlightColor = Color(0xFFFDE047),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFFFDE047), Color(0xFFFBBF24), Color(0xFFB45309))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFFFDE047), Color(0xFFFBBF24), Color(0xFFD97706))
        ),
        glowColor = Color(0xFFFBBF24),
        previewGradient = listOf(Color(0xFFFDE047), Color(0xFFD97706))
    ),
    ORANGE(
        id = "ORANGE",
        displayName = "Blaze Orange",
        description = "Fiery Sunset Tangerine & Crimson Amber",
        primaryAccent = Color(0xFFF97316),
        secondaryAccent = Color(0xFFEA580C),
        highlightColor = Color(0xFFFB923C),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFFFB923C), Color(0xFFF97316), Color(0xFF9A3412))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFFFB923C), Color(0xFFF97316), Color(0xFFC2410C))
        ),
        glowColor = Color(0xFFF97316),
        previewGradient = listOf(Color(0xFFFB923C), Color(0xFFC2410C))
    ),
    RED(
        id = "RED",
        displayName = "Crimson Red",
        description = "Deep Ruby Rose & Scarlet Velvet",
        primaryAccent = Color(0xFFEF4444),
        secondaryAccent = Color(0xFFDC2626),
        highlightColor = Color(0xFFF87171),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFFF87171), Color(0xFFEF4444), Color(0xFF991B1B))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFFF87171), Color(0xFFEF4444), Color(0xFFB91C1C))
        ),
        glowColor = Color(0xFFEF4444),
        previewGradient = listOf(Color(0xFFF87171), Color(0xFFB91C1C))
    ),
    PINK(
        id = "PINK",
        displayName = "Blossom Pink",
        description = "Vibrant Rose Pink & Cotton Candy Glow",
        primaryAccent = Color(0xFFEC4899),
        secondaryAccent = Color(0xFFDB2777),
        highlightColor = Color(0xFFF472B6),
        orbBrush = Brush.radialGradient(
            listOf(Color(0xFFF9A8D4), Color(0xFFEC4899), Color(0xFF9D174D))
        ),
        gestureBrush = Brush.verticalGradient(
            listOf(Color(0xFFF9A8D4), Color(0xFFEC4899), Color(0xFFBE185D))
        ),
        glowColor = Color(0xFFEC4899),
        previewGradient = listOf(Color(0xFFF472B6), Color(0xFFDB2777))
    );

    companion object {
        val SAKURA get() = RED
        val CYBER get() = BLUE
        val SUNSET get() = ORANGE
        val AURORA get() = GREEN
        val NEBULA get() = VIOLET
        val ONYX get() = WHITE
        val SUNSET_GOLD get() = YELLOW
        val MATRIX get() = GREEN

        fun fromId(id: String): PlayerTheme {
            return when (id.uppercase()) {
                "WHITE", "ONYX" -> WHITE
                "VIOLET", "NEBULA" -> VIOLET
                "INDIGO" -> INDIGO
                "BLUE", "CYBER" -> BLUE
                "GREEN", "AURORA", "MATRIX" -> GREEN
                "YELLOW", "SUNSET_GOLD" -> YELLOW
                "ORANGE", "SUNSET" -> ORANGE
                "RED", "SAKURA" -> RED
                "PINK", "ROSE", "BLOSSOM" -> PINK
                else -> entries.find { it.id.equals(id, ignoreCase = true) } ?: PINK
            }
        }
    }
}

/**
 * Calculates seek target position bounded by [0, duration].
 * If duration is unset or unknown (<= 0), forward seeking is prevented to avoid negative seeks.
 */
internal fun calculateSeekTarget(currentPosition: Long, deltaMs: Long, duration: Long): Long {
    if (deltaMs > 0 && duration <= 0L) {
        return currentPosition
    }
    val maxBound = if (duration > 0L) duration else Long.MAX_VALUE
    return (currentPosition + deltaMs).coerceIn(0L, maxBound)
}

@Composable
fun VideoActionItem(
    icon: ImageVector,
    title: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SwipeableVideoRow(
    video: VideoItem,
    isFavorite: Boolean,
    inSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onFavoriteToggle: () -> Unit = {},
    onDelete: () -> Unit = {},
    onShare: () -> Unit = {},
    onSelectToggle: () -> Unit = {},
    onMenuClick: () -> Unit = {}
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val appPreferences = remember { AppPreferences(context) }
    val progress = appPreferences.getVideoProgress(video.uri.toString())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.glassBgNested)
            .border(0.5.dp, if (isSelected) c.accentBlue else c.glassBorder, RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = {
                    if (inSelectionMode) onSelectToggle()
                    else onClick()
                },
                onLongClick = {
                    view.performHaptic(HapticType.MEDIUM)
                    onLongPress()
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (inSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onSelectToggle() },
                    colors = CheckboxDefaults.colors(checkedColor = c.accentBlue)
                )
                Spacer(Modifier.width(8.dp))
            }

            Box(
                modifier = Modifier
                    .width(100.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.DarkGray)
            ) {
                AsyncImage(
                    model = remember(video.uri, video.duration) {
                        buildVideoThumbnailRequest(context, video.uri, video.duration)
                    },
                    contentDescription = "Thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        formatTime(video.duration),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (progress > 0 && video.duration > 0) {
                    val progressRatio = (progress.toFloat() / video.duration).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.Black.copy(0.5f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressRatio)
                                .height(3.dp)
                                .background(c.accentBlue)
                        )
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    video.title.substringBeforeLast("."),
                    fontSize = 15.sp,
                    color = c.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(formatSize(video.size), fontSize = 12.sp, color = c.textSecondary)
                }
            }

            if (!inSelectionMode) {
                IconButton(onClick = onFavoriteToggle) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) Color(0xFFFF4D6D) else c.textSecondary
                    )
                }
                IconButton(onClick = onMenuClick) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "More",
                        tint = c.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Reads the device's system brightness and converts it to a perceived slider value (0.01f..1.0f).
 */
internal fun getSystemBrightness(context: Context): Float {
    return try {
        val sysVal = android.provider.Settings.System.getInt(
            context.contentResolver,
            android.provider.Settings.System.SCREEN_BRIGHTNESS,
            128
        )
        val linear = (sysVal.toFloat() / 255f).coerceIn(0.01f, 1f)
        linear.toDouble().pow(1.0 / 2.2).toFloat().coerceIn(0.01f, 1f)
    } catch (_: Exception) {
        0.5f
    }
}

/**
 * Converts linear slider percentage (0.01f..1.0f) to human-eye perceptual hardware brightness.
 * Uses a gamma 2.2 power curve so that:
 * - 1% to 20% increases gently and proportionally instead of making a drastic jump.
 * - 20% to 100% continues increasing with equal perceived luminance steps throughout.
 */
internal fun sliderToScreenBrightness(sliderPct: Float): Float {
    val clamped = sliderPct.coerceIn(0.01f, 1f)
    return clamped.toDouble().pow(2.2).toFloat().coerceIn(0.005f, 1f)
}

/**
 * Converts hardware screenBrightness value (0.005f..1.0f) back to perceived UI slider percentage (0.01f..1.0f).
 */
internal fun screenBrightnessToSlider(brightness: Float): Float {
    val clamped = brightness.coerceIn(0.005f, 1f)
    return clamped.toDouble().pow(1.0 / 2.2).toFloat().coerceIn(0.01f, 1f)
}

/**
 * Reusable circular slider thumb that replaces Material3's vertical bar thumb with a clean,
 * round knob and subtle shadow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoundSliderThumb(
    thumbColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    borderColor: Color = Color.White,
    borderWidth: Dp = 2.dp,
    elevation: Dp = 3.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(elevation, androidx.compose.foundation.shape.CircleShape)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(thumbColor)
            .border(borderWidth, borderColor, androidx.compose.foundation.shape.CircleShape)
    )
}

/**
 * Standard app slider featuring a round thumb and smooth rounded track.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    trackHeight: Dp = 3.5.dp,
    thumbSize: Dp = 14.dp
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        thumb = {
            RoundSliderThumb(
                thumbColor = accentColor,
                size = thumbSize,
                borderColor = Color.White,
                borderWidth = 2.dp
            )
        },
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                modifier = Modifier
                    .height(trackHeight)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(trackHeight / 2)),
                colors = SliderDefaults.colors(
                    activeTrackColor = accentColor,
                    inactiveTrackColor = accentColor.copy(alpha = 0.22f),
                    disabledActiveTrackColor = accentColor.copy(alpha = 0.4f),
                    disabledInactiveTrackColor = Color.White.copy(alpha = 0.12f)
                ),
                thumbTrackGapSize = 0.dp,
                trackInsideCornerSize = 0.dp,
                drawStopIndicator = null
            )
        },
        colors = SliderDefaults.colors(
            thumbColor = accentColor,
            activeTrackColor = accentColor,
            inactiveTrackColor = accentColor.copy(alpha = 0.22f)
        )
    )
}

/**
 * Returns a short, snappy spring scale pulse (`1f -> 0.90f -> 1f`) whenever [triggerKey] changes
 * after initial composition, giving Play/Pause buttons tactile feedback without idle motion.
 */
@Composable
fun rememberPlayPauseBounceScale(triggerKey: Any?): Float {
    var mounted by remember { mutableStateOf(false) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(triggerKey) {
        if (!mounted) {
            mounted = true
            return@LaunchedEffect
        }
        scale.snapTo(0.88f)
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = 620f)
        )
    }
    return scale.value
}

/**
 * Renders a Play/Pause/Replay icon with a crisp scale-morph transition and a short expanding
 * pulse ring whenever [icon] changes after mount.
 */
@Composable
fun AnimatedPlayPauseIcon(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    iconSize: Dp,
    ringColor: Color = tint,
    showRingBurst: Boolean = true,
    modifier: Modifier = Modifier
) {
    var mounted by remember { mutableStateOf(false) }
    val burst = remember { Animatable(0f) }
    val bounce = remember { Animatable(1f) }

    LaunchedEffect(icon) {
        if (!mounted) {
            mounted = true
            return@LaunchedEffect
        }
        launch {
            bounce.snapTo(0.84f)
            bounce.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = 650f)
            )
        }
        if (showRingBurst) {
            launch {
                burst.snapTo(0f)
                burst.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
                burst.snapTo(0f)
            }
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (showRingBurst && burst.value > 0.01f) {
            Canvas(modifier = Modifier.size(iconSize * 1.9f)) {
                val p = burst.value.coerceIn(0f, 1f)
                val radius = (size.minDimension * 0.28f) + (size.minDimension * 0.24f * p)
                val alpha = ((1f - p) * 0.60f).coerceIn(0f, 1f)
                drawCircle(
                    color = ringColor.copy(alpha = alpha),
                    radius = radius,
                    style = Stroke(width = (2.6.dp.toPx() * (1f - 0.55f * p)).coerceAtLeast(1f))
                )
            }
        }
        AnimatedContent(
            targetState = icon,
            transitionSpec = {
                (fadeIn(tween(130)) + scaleIn(
                    initialScale = 0.56f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 600f)
                )).togetherWith(
                    fadeOut(tween(90)) + scaleOut(
                        targetScale = 0.56f,
                        animationSpec = tween(90)
                    )
                )
            },
            label = "playPauseIconMorph"
        ) { targetIcon ->
            Icon(
                imageVector = targetIcon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val s = bounce.value
                        scaleX = s
                        scaleY = s
                    }
            )
        }
    }
}

/**
 * Builds a continuous parallax horizontal slide [ContentTransform] for opaque full-screen transitions.
 */
internal fun continuousSlideTransition(
    forward: Boolean,
    slideOutToLeft: Boolean = false,
    durationMs: Int = 300
): ContentTransform {
    val easing = FastOutSlowInEasing
    return if (forward) {
        slideInHorizontally(
            initialOffsetX = { fullWidth -> fullWidth },
            animationSpec = tween(durationMillis = durationMs, easing = easing)
        ).togetherWith(
            slideOutHorizontally(
                targetOffsetX = { fullWidth -> -(fullWidth * 0.28f).toInt() },
                animationSpec = tween(durationMillis = durationMs, easing = easing)
            ) + fadeOut(
                animationSpec = tween(durationMillis = (durationMs * 0.9f).toInt(), easing = easing),
                targetAlpha = 0.88f
            )
        )
    } else {
        val exitDir = if (slideOutToLeft) -1 else 1
        ContentTransform(
            targetContentEnter = slideInHorizontally(
                initialOffsetX = { fullWidth -> -exitDir * (fullWidth * 0.28f).toInt() },
                animationSpec = tween(durationMillis = durationMs, easing = easing)
            ) + fadeIn(
                animationSpec = tween(durationMillis = (durationMs * 0.9f).toInt(), easing = easing),
                initialAlpha = 0.88f
            ),
            initialContentExit = slideOutHorizontally(
                targetOffsetX = { fullWidth -> exitDir * fullWidth },
                animationSpec = tween(durationMillis = durationMs, easing = easing)
            ),
            targetContentZIndex = -1f
        )
    }
}

/**
 * Builds a horizontal slide + fade [ContentTransform] for transparent sub-views sharing a backdrop.
 */
internal fun continuousOverlaySlideTransition(
    forward: Boolean,
    durationMs: Int = 260
): ContentTransform {
    val easing = FastOutSlowInEasing
    val dir = if (forward) 1 else -1
    return (slideInHorizontally(
        initialOffsetX = { fullWidth -> dir * (fullWidth * 0.42f).toInt() },
        animationSpec = tween(durationMillis = durationMs, easing = easing)
    ) + fadeIn(
        animationSpec = tween(durationMillis = durationMs, easing = easing)
    )).togetherWith(
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> -dir * (fullWidth * 0.28f).toInt() },
            animationSpec = tween(durationMillis = durationMs, easing = easing)
        ) + fadeOut(
            animationSpec = tween(durationMillis = (durationMs * 0.78f).toInt(), easing = easing)
        )
    )
}

