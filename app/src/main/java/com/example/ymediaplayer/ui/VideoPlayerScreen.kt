@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.ui

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.example.ymediaplayer.MainActivity
import com.example.ymediaplayer.R
import com.example.ymediaplayer.player.VideoPlaybackManager
import com.example.ymediaplayer.mycinema.service.TorrentEngine
import com.example.ymediaplayer.mycinema.service.TorrentScreenshotSampler
import com.example.ymediaplayer.mycinema.service.TorrentDownloadState
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import com.example.ymediaplayer.player.OnlineSubtitleManager
import com.example.ymediaplayer.player.OnlineSubtitle
import android.os.BatteryManager
import android.os.Build
import android.provider.MediaStore
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import android.graphics.Typeface
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.view.LayoutInflater
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.VideoFrameDecoder
import androidx.compose.foundation.lazy.items
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.ContentUris
import android.net.Uri
import com.example.ymediaplayer.data.AppPreferences
import com.example.ymediaplayer.data.FileManager
import com.example.ymediaplayer.data.FileOperationResult
import com.example.ymediaplayer.data.SortOrder
import com.example.ymediaplayer.data.VideoFolder
import com.example.ymediaplayer.data.VideoItem
import com.example.ymediaplayer.data.sortVideosWithOrder
import com.example.ymediaplayer.data.sortFoldersWithOrder
import com.example.ymediaplayer.data.VideoRepository
import com.example.ymediaplayer.theme.LocalAppColors
import com.example.ymediaplayer.theme.LocalThemeController
import com.example.ymediaplayer.service.MusicService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

// ─── Default Constants ────────────────────────────────────────────────────────
private const val VIDEO_NOTIFICATION_CHANNEL_ID = "video_playback_channel"
private const val VIDEO_NOTIFICATION_ID = 2001
private const val ACTION_VIDEO_PLAY_PAUSE = "com.example.ymediaplayer.ACTION_VIDEO_PLAY_PAUSE"
private const val ACTION_VIDEO_REWIND = "com.example.ymediaplayer.ACTION_VIDEO_REWIND"
private const val ACTION_VIDEO_FORWARD = "com.example.ymediaplayer.ACTION_VIDEO_FORWARD"
private const val ACTION_VIDEO_CLOSE = "com.example.ymediaplayer.ACTION_VIDEO_CLOSE"
private const val ACTION_PIP_PLAY_PAUSE = "com.example.ymediaplayer.ACTION_PIP_PLAY_PAUSE"
private const val ACTION_PIP_PREV = "com.example.ymediaplayer.ACTION_PIP_PREV"
private const val ACTION_PIP_NEXT = "com.example.ymediaplayer.ACTION_PIP_NEXT"
private const val ACTION_PIP_BG_PLAY = "com.example.ymediaplayer.ACTION_PIP_BG_PLAY"
private const val ACTION_PIP_REWIND = "com.example.ymediaplayer.ACTION_PIP_REWIND"
private const val ACTION_PIP_FORWARD = "com.example.ymediaplayer.ACTION_PIP_FORWARD"

private val QuickActionBg = Color(0x33FFFFFF)       // Circular quick action button background
private val QuickActionBorder = Color(0x44FFFFFF)   // Circular quick action border

// ─── Video Sound Profiles / Audio Modes (Acoustically Tuned for Video & Movies) ───
enum class VideoSoundMode(
    val id: String,
    val displayName: String,
    val shortName: String,
    val description: String,
    val bands: List<Float>, // 50Hz, 250Hz, 1kHz, 4kHz, 12kHz in dB
    val bassBoost: Float,   // 0.0f .. 1.0f
    val virtualizer: Float, // 0.0f .. 1.0f
    val icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    NORMAL(
        id = "NORMAL",
        displayName = "Balanced Pure",
        shortName = "Balanced",
        description = "Natural unaltered audio with flat acoustic response",
        bands = listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
        bassBoost = 0.0f,
        virtualizer = 0.0f,
        icon = Icons.Rounded.GraphicEq
    ),
    CINEMA(
        id = "CINEMA",
        displayName = "3D Spatial",
        shortName = "3D Spatial",
        description = "Wide holographic soundstage with immersive cinema depth",
        bands = listOf(4.0f, 1.5f, 0.0f, 3.5f, 5.0f),
        bassBoost = 0.40f,
        virtualizer = 0.40f,
        icon = Icons.Rounded.SpatialAudio
    ),
    CLEAR_VOICE(
        id = "CLEAR_VOICE",
        displayName = "Vocal Clarity",
        shortName = "Vocal Boost",
        description = "Crisp, up-front vocals & dialogue clarity",
        bands = listOf(-4.0f, -1.0f, 6.0f, 4.5f, 1.5f),
        bassBoost = 0.0f,
        virtualizer = 0.10f,
        icon = Icons.Rounded.RecordVoiceOver
    ),
    ACTION_PUNCH(
        id = "ACTION_PUNCH",
        displayName = "Bass Punch",
        shortName = "Bass Punch",
        description = "Deep sub-bass impact with punchy low-end energy",
        bands = listOf(4.5f, 2.5f, -0.5f, 1.5f, 2.0f),
        bassBoost = 0.35f,
        virtualizer = 0.25f,
        icon = Icons.Rounded.Bolt
    ),
    NIGHT_MODE(
        id = "NIGHT_MODE",
        displayName = "Night Mode",
        shortName = "Night",
        description = "Reduced bass and clearer dialogue for quieter listening",
        bands = listOf(-5.0f, -2.0f, 2.0f, 1.0f, -1.0f),
        bassBoost = 0.0f,
        virtualizer = 0.05f,
        icon = Icons.Rounded.NightsStay
    );

    fun next(): VideoSoundMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    /** Cycles cleanly through the 4 signature equalizer sound modes (matching Music player). */
    fun nextEqualizerMode(): VideoSoundMode = when (this) {
        NORMAL -> ACTION_PUNCH
        ACTION_PUNCH -> CLEAR_VOICE
        CLEAR_VOICE -> CINEMA
        CINEMA -> NORMAL
        NIGHT_MODE -> NORMAL
    }

    companion object {
        fun fromId(id: String?): VideoSoundMode {
            return entries.find { it.id.equals(id, ignoreCase = true) } ?: NORMAL
        }
    }
}

// ─── Video Picture Profiles (Calibrated Color Enhancement without Sharpness Alteration) ───
enum class VideoColorProfile(
    val id: String,
    val displayName: String,
    val shortName: String,
    val description: String,
    val contrast: Float,
    val saturation: Float,
    val brightness: Float,
    val warmth: Float,
    val icon: ImageVector
) {
    NORMAL(
        id = "NORMAL",
        displayName = "Natural",
        shortName = "Natural",
        description = "Untouched original video colors & natural dynamic range",
        contrast = 1.0f,
        saturation = 1.0f,
        brightness = 0.0f,
        warmth = 0.0f,
        icon = Icons.Rounded.Tune
    ),
    HDR_DYNAMIC(
        id = "HDR_DYNAMIC",
        displayName = "Dynamic",
        shortName = "Dynamic",
        description = "Brighter picture with gentle contrast and richer color",
        contrast = 1.04f,
        saturation = 1.12f,
        brightness = 0.04f,
        warmth = 0.0f,
        icon = Icons.Rounded.HdrOn
    ),
    VIVID_POP(
        id = "VIVID_POP",
        displayName = "Vivid Pop",
        shortName = "Vivid",
        description = "Vibrant rich colors & punchy clarity without crushing details",
        contrast = 1.07f,
        saturation = 1.18f,
        brightness = 0.02f,
        warmth = 0.0f,
        icon = Icons.Rounded.AutoFixHigh
    ),
    NIGHT_CLARITY(
        id = "NIGHT_CLARITY",
        displayName = "Low Light",
        shortName = "Night",
        description = "Boosts dark scenes & shadows so hidden video details become visible",
        contrast = 1.02f,
        saturation = 1.06f,
        brightness = 0.07f,
        warmth = 0.0f,
        icon = Icons.Rounded.BrightnessMedium
    );

    fun next(): VideoColorProfile {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromId(id: String?): VideoColorProfile {
            return when (id?.uppercase()) {
                "HDR_DYNAMIC" -> HDR_DYNAMIC
                "VIVID_POP", "VIVID_PUNCH" -> VIVID_POP
                "NIGHT_CLARITY", "AMOLED_CONTRAST" -> NIGHT_CLARITY
                "CINEMA_WARM" -> HDR_DYNAMIC
                "NORMAL" -> NORMAL
                else -> entries.find { it.id.equals(id, ignoreCase = true) } ?: NORMAL
            }
        }
    }
}

// ─── Video Sharpness Levels (AGSL Luminance Unsharp Mask) ───
enum class VideoSharpnessLevel(
    val id: String,
    val displayName: String,
    val shortName: String,
    val description: String,
    val intensity: Float,
    val icon: ImageVector
) {
    OFF(
        id = "OFF",
        displayName = "Sharpness: Off",
        shortName = "Off",
        description = "Original unaltered video sharpness",
        intensity = 0.0f,
        icon = Icons.Rounded.BlurOff
    ),
    SUBTLE(
        id = "SUBTLE",
        displayName = "Sharpness: 5% (Subtle)",
        shortName = "5%",
        description = "Delicate 5% edge clarity polish without noise or harsh halos",
        intensity = 0.05f,
        icon = Icons.Rounded.Details
    ),
    ENHANCED(
        id = "ENHANCED",
        displayName = "Sharpness: 15% (Enhanced)",
        shortName = "15%",
        description = "Crisp definition enhancing facial textures, hair & details",
        intensity = 0.15f,
        icon = Icons.Rounded.HighQuality
    ),
    ULTRA(
        id = "ULTRA",
        displayName = "Sharpness: 25% (Ultra)",
        shortName = "25%",
        description = "High-definition edge punch & fine detail texture recovery",
        intensity = 0.25f,
        icon = Icons.Rounded.CenterFocusStrong
    );

    fun next(): VideoSharpnessLevel {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromId(id: String?): VideoSharpnessLevel {
            return entries.find { it.id.equals(id, ignoreCase = true) } ?: OFF
        }
    }
}

private const val AGSL_LUMA_UNSHARP_SHADER = """
    uniform shader image;
    uniform float sharpness;

    half4 main(float2 fragCoord) {
        half4 c = image.eval(fragCoord);
        if (sharpness <= 0.005) {
            return c;
        }
        
        // Adaptive multi-tap kernel sampling across bilinear filter space
        const float step = 1.35;
        const float diag = 0.95;
        
        half4 up    = image.eval(fragCoord + float2(0.0, -step));
        half4 down  = image.eval(fragCoord + float2(0.0, step));
        half4 left  = image.eval(fragCoord + float2(-step, 0.0));
        half4 right = image.eval(fragCoord + float2(step, 0.0));
        
        half4 ul    = image.eval(fragCoord + float2(-diag, -diag));
        half4 ur    = image.eval(fragCoord + float2(diag, -diag));
        half4 dl    = image.eval(fragCoord + float2(-diag, diag));
        half4 dr    = image.eval(fragCoord + float2(diag, diag));
        
        const half3 lumaWeight = half3(0.2126, 0.7152, 0.0722);
        half cLuma      = dot(c.rgb, lumaWeight);
        half cardLuma   = dot(up.rgb + down.rgb + left.rgb + right.rgb, lumaWeight);
        half cornerLuma = dot(ul.rgb + ur.rgb + dl.rgb + dr.rgb, lumaWeight);
        
        // 9-tap Laplacian weighted filter (cardinals weighted 1.0, corners weighted 0.707)
        half blurLuma = (cardLuma + cornerLuma * 0.7071) / (4.0 + 4.0 * 0.7071);
        half lumaDiff = cLuma - blurLuma;
        half absDiff  = abs(lumaDiff);
        
        // Soft noise gate to avoid amplifying sensor grain/compression artifacts
        half edgeMask = smoothstep(0.003, 0.025, absDiff);
        // Anti-ringing boundary damping for high-contrast edges
        half boundaryDamping = clamp(1.0 - (absDiff - 0.05) * 8.0, 0.35, 1.0);
        // Scaled high-frequency boost clamped strictly to sharpness limit (e.g. +/- 0.05 for 5%)
        half boost = clamp(lumaDiff * (sharpness * 5.0) * edgeMask * boundaryDamping, -sharpness, sharpness);
        half3 sharpRgb = c.rgb + half3(boost);
        
        return half4(clamp(sharpRgb, half3(0.0), half3(1.0)), c.a);
    }
"""

// Enhanced Mode SDR spatial enhancement: multiscale texture definition, dynamic contrast and intelligent vibrance.
// Internal visibility lets device tests compile the actual production shader.
internal const val SMART_CLARITY_SHADER = """
    uniform shader image;
    uniform float aiStrength;

    half4 main(float2 coord) {
        half4 c = image.eval(coord);
        if (aiStrength <= 0.01 || c.a <= 0.001) return c;
        const half3 lumaW = half3(0.2126, 0.7152, 0.0722);
        half y = dot(c.rgb, lumaW);
        half n = dot(image.eval(coord + float2(0.0, -1.0)).rgb, lumaW);
        half s = dot(image.eval(coord + float2(0.0,  1.0)).rgb, lumaW);
        half w = dot(image.eval(coord + float2(-1.0, 0.0)).rgb, lumaW);
        half e = dot(image.eval(coord + float2( 1.0, 0.0)).rgb, lumaW);
        half nw = dot(image.eval(coord + float2(-1.0, -1.0)).rgb, lumaW);
        half ne = dot(image.eval(coord + float2( 1.0, -1.0)).rgb, lumaW);
        half sw = dot(image.eval(coord + float2(-1.0,  1.0)).rgb, lumaW);
        half se = dot(image.eval(coord + float2( 1.0,  1.0)).rgb, lumaW);
        half nearMean = (n + s + w + e) * 0.25;
        half wideMean = (dot(image.eval(coord + float2(-2.0, 0.0)).rgb, lumaW)
                       + dot(image.eval(coord + float2( 2.0, 0.0)).rgb, lumaW)
                       + dot(image.eval(coord + float2(0.0, -2.0)).rgb, lumaW)
                       + dot(image.eval(coord + float2(0.0,  2.0)).rgb, lumaW)) * 0.25;
        half localMin = min(y, min(min(n, s), min(w, e)));
        half localMax = max(y, max(max(n, s), max(w, e)));
        half range = localMax - localMin;
        half fine = y - (nearMean * 0.75 + (nw + ne + sw + se) * 0.0625);
        // Gate tiny fluctuations and isolated noise; dark regions get less sharpening.
        half edge = max(abs(e - w), abs(s - n));
        half coherence = smoothstep(0.004, 0.045, edge);
        half noiseGate = smoothstep(0.003, 0.020, abs(fine));
        half shadowGuard = 0.50 + 0.50 * smoothstep(0.02, 0.16, y);
        half edgeGuard = 1.0 - 0.45 * smoothstep(0.15, 0.55, range);
        // Multiscale detail extraction: crisp texture, facial features and fabric definition
        half detail = (fine * 1.85 + (nearMean - wideMean) * 0.55)
                    * noiseGate * coherence * shadowGuard * edgeGuard * aiStrength;
        // Bounded extrema strictly within local envelope - zero halo, zero whitening
        half detailedY = clamp(y + clamp(detail, -0.09, 0.09), localMin, localMax);
        // Zero-DC micro-contrast curve: keeps blacks deep and highlights crisp without lifting shadow luma
        half microContrast = (y - 0.5) * y * (1.0 - y) * 0.20 * aiStrength;
        half targetY = clamp(detailedY + microContrast, 0.0, c.a);
        half3 rgb = c.rgb + half3(targetY - y);
        half chroma = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
        half skin = (c.r > c.g && c.g > c.b && c.r - c.b > 0.06 && c.r - c.g < 0.32) ? 0.35 : 1.0;
        half vibrance = 0.15 * (1.0 - smoothstep(0.12, 0.70, chroma)) * skin * aiStrength;
        rgb = mix(half3(targetY), rgb, 1.0 + vibrance);
        return half4(clamp(rgb, half3(0.0), half3(c.a)), c.a);
    }
"""

fun buildVideoColorMatrix(contrast: Float, saturation: Float, brightness: Float, warmth: Float): ColorMatrix {
    val matrix = ColorMatrix()
    matrix.setSaturation(saturation.coerceIn(0.0f, 2.5f))
    
    val c = contrast.coerceIn(0.5f, 2.5f)
    val b = brightness.coerceIn(-0.5f, 0.5f)
    val offset = (-0.5f * c + 0.5f + b) * 255.0f
    val contrastMatrix = ColorMatrix(floatArrayOf(
        c, 0f, 0f, 0f, offset,
        0f, c, 0f, 0f, offset,
        0f, 0f, c, 0f, offset,
        0f, 0f, 0f, 1f, 0f
    ))
    matrix.postConcat(contrastMatrix)
    
    val w = warmth.coerceIn(-1.0f, 1.0f)
    if (Math.abs(w) > 0.005f) {
        val rScale = 1.0f + w * 0.15f
        val gScale = 1.0f + w * 0.04f
        val bScale = 1.0f - w * 0.15f
        val warmthMatrix = ColorMatrix(floatArrayOf(
            rScale, 0f, 0f, 0f, 0f,
            0f, gScale, 0f, 0f, 0f,
            0f, 0f, bScale, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
        matrix.postConcat(warmthMatrix)
    }
    return matrix
}

// Shadow lift tapers toward white rather than adding a flat offset to every pixel.
private const val AGSL_PICTURE_SHADER = """
    uniform shader image;
    uniform float contrast;
    uniform float saturation;
    uniform float brightness;
    uniform float warmth;
    half4 main(float2 coord) {
        half4 source = image.eval(coord);
        half3 rgb = source.rgb;
        half luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
        half lift = brightness * (1.0 - luma) * (1.0 - luma);
        rgb += half3(lift);
        // A bounded S-curve increases separation without clipping highlights.
        rgb += (contrast - 1.0) * (rgb - half3(0.5)) * 4.0 * rgb * (half3(1.0) - rgb);
        luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
        half chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
        half amount = 1.0 + (saturation - 1.0) * (1.0 - chroma);
        rgb = mix(half3(luma), rgb, amount);
        rgb *= half3(1.0 + warmth * 0.15, 1.0 + warmth * 0.04, 1.0 - warmth * 0.15);
        return half4(clamp(rgb, half3(0.0), half3(1.0)), source.a);
    }
"""

private object VideoAgslShaderCache {
    @Suppress("NewApi")
    val smartClarityShader: android.graphics.RuntimeShader? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { android.graphics.RuntimeShader(SMART_CLARITY_SHADER) }.getOrNull()
        } else null
    }
    @Suppress("NewApi")
    val pictureShader: android.graphics.RuntimeShader? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { android.graphics.RuntimeShader(AGSL_PICTURE_SHADER) }.getOrNull()
        } else null
    }
    @Suppress("NewApi")
    val unsharpShader: android.graphics.RuntimeShader? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { android.graphics.RuntimeShader(AGSL_LUMA_UNSHARP_SHADER) }.getOrNull()
        } else null
    }
}

fun createVideoRenderEffect(
    contrast: Float,
    saturation: Float,
    brightness: Float,
    warmth: Float,
    sharpness: Float,
    isSuperAi: Boolean = false
): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return null
    }

    if (isSuperAi) {
        // Enhanced Mode:
        // 1. Saturation boosted (+14%) for punchy, vibrant cinematic colors
        // 2. Subtle warmth boost of +2% (+0.02f) for pleasant skin tones & golden depth
        // 3. Crisp micro-contrast boost (+3%) with strictly ZERO whitening (brightness = 0.0f)
        val effectiveWarmth = (warmth + 0.02f).coerceIn(-1.0f, 1.0f)
        val effectiveSaturation = (saturation * 1.14f).coerceIn(0.5f, 2.5f)
        val effectiveContrast = (contrast * 1.03f).coerceIn(0.5f, 2.5f)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val aiShader = VideoAgslShaderCache.smartClarityShader ?: RuntimeShader(SMART_CLARITY_SHADER)
                val aiEffect = synchronized(VideoAgslShaderCache) {
                    aiShader.setFloatUniform("aiStrength", 1.30f)
                    RenderEffect.createRuntimeShaderEffect(aiShader, "image")
                }

                val cm = buildVideoColorMatrix(
                    contrast = effectiveContrast,
                    saturation = effectiveSaturation,
                    brightness = 0.0f,
                    warmth = effectiveWarmth
                )
                val colorEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                return RenderEffect.createChainEffect(colorEffect, aiEffect)
            } catch (_: Throwable) {}
        }

        // Fallback for API 31-32: Calibrated Enhanced Mode Color Matrix (crisp contrast + punchy saturation + 2% warmth, strictly zero whitening)
        val aiCm = buildVideoColorMatrix(
            contrast = 1.05f,
            saturation = 1.15f,
            brightness = 0.0f,
            warmth = effectiveWarmth
        )
        return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(aiCm))
    }

    val isColorModified = Math.abs(contrast - 1.0f) > 0.01f ||
            Math.abs(saturation - 1.0f) > 0.01f ||
            Math.abs(brightness) > 0.005f ||
            Math.abs(warmth) > 0.005f

    val colorEffect = if (isColorModified) {
        val fallback = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(
            buildVideoColorMatrix(contrast, saturation, brightness, warmth)))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val shader = VideoAgslShaderCache.pictureShader ?: RuntimeShader(AGSL_PICTURE_SHADER)
                synchronized(VideoAgslShaderCache) {
                    shader.setFloatUniform("contrast", contrast.coerceIn(0.5f, 2.5f))
                    shader.setFloatUniform("saturation", saturation.coerceIn(0f, 2.5f))
                    shader.setFloatUniform("brightness", brightness.coerceIn(-0.5f, 0.5f))
                    shader.setFloatUniform("warmth", warmth.coerceIn(-1f, 1f))
                    RenderEffect.createRuntimeShaderEffect(shader, "image")
                }
            } catch (_: IllegalArgumentException) { fallback }
        } else fallback
    } else null

    var sharpnessEffect: RenderEffect? = null
    if (sharpness > 0.005f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        try {
            val shader = VideoAgslShaderCache.unsharpShader ?: RuntimeShader(AGSL_LUMA_UNSHARP_SHADER)
            sharpnessEffect = synchronized(VideoAgslShaderCache) {
                shader.setFloatUniform("sharpness", sharpness)
                RenderEffect.createRuntimeShaderEffect(shader, "image")
            }
        } catch (_: Throwable) {}
    }

    return when {
        sharpnessEffect != null && colorEffect != null -> {
            RenderEffect.createChainEffect(colorEffect, sharpnessEffect)
        }
        sharpnessEffect != null -> sharpnessEffect
        colorEffect != null -> colorEffect
        else -> null
    }
}

fun applyVideoEffectsToPlayerView(pv: PlayerView?, effect: RenderEffect?) {
    if (pv == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    try {
        if (pv.tag === effect) return
        pv.tag = effect
        // Process only video pixels; subtitles and player overlays retain their original appearance.
        pv.setRenderEffect(null)
        (pv.videoSurfaceView as? android.view.TextureView)?.setRenderEffect(effect)
    } catch (_: Throwable) {}
}

private enum class PlayerGestureMode {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    SPEED_HOLD,
    ORIENTATION_SWIPE,
    PINCH_ZOOM,
    IGNORED_DRAG
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    videoUrl: String,
    streamTorrentHash: String? = null,
    streamTitle: String = "",
    streamPosterUrl: String = "",
    streamBackdropUrl: String = "",
    streamLogoUrl: String = "",
    cinemaShowId: Int = 0,
    cinemaSeason: Int = 0,
    cinemaEpisode: Int = 0,
    cinemaIsSeries: Boolean = false,
    preferredAudioLanguage: String? = null,
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val activity = context as? Activity
    val componentActivity = context as? androidx.activity.ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val appPreferences = remember { AppPreferences(context) }
    val repository = remember { VideoRepository(context) }
    val themeController = LocalThemeController.current
    val haptic = LocalHapticFeedback.current

    // ─── Dynamic Player Theme ─────────────────────────────────────────────────
    val activeTheme = themeController.colorTheme
    val isWhiteTheme = activeTheme == PlayerTheme.WHITE
    val primaryAccent = activeTheme.primaryAccent
    val secondaryAccent = activeTheme.secondaryAccent
    val gestureBrush = activeTheme.gestureBrush
    val glowColor = activeTheme.glowColor

    // iOS 2-Shade White Theme palette & dark text tokens
    val whiteShade1 = Color(0xFFFFFFFF)        // Shade 1: Crisp Snow White
    val whiteShade2 = Color(0xFFF1F5F9)        // Shade 2: Soft Frosted Pearl White
    val darkTextPrimary = Color(0xFF0F172A)    // Deep Slate / Charcoal
    val darkTextSecondary = Color(0xFF475569)  // Muted Slate
    val darkTextHint = Color(0xFF94A3B8)       // Subtle Silver Slate

    // ─── Playlist & Current Video State ───────────────────────────────────────
    var currentUrl by remember { mutableStateOf(videoUrl) }
    var allFolders by remember { mutableStateOf<List<VideoFolder>>(emptyList()) }
    var playlistVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var currentVideoIndex by remember { mutableIntStateOf(-1) }
    var videoTitle by remember {
        mutableStateOf(
            if (streamTitle.isNotBlank()) streamTitle
            else videoUrl.substringAfterLast("/").substringBeforeLast(".")
        )
    }

    var isStreamReady by remember(streamTorrentHash) {
        mutableStateOf(
            streamTorrentHash == null || (videoUrl.isNotBlank() && com.example.ymediaplayer.mycinema.service.TorrentEngine.isStreamBufferReady(context, streamTorrentHash))
        )
    }

    val cinemaDownloads by TorrentEngine.downloads.collectAsState()

    // Load playlist (supports custom active queue or folder playlist)
    LaunchedEffect(videoUrl, streamTorrentHash) {
        currentUrl = videoUrl
        if (streamTorrentHash != null) {
            playlistVideos = emptyList()
            currentVideoIndex = 0
            if (streamTitle.isNotBlank()) {
                videoTitle = streamTitle
            }
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            val normTarget = videoUrl.removePrefix("file://")
            val targetUri = try { android.net.Uri.parse(videoUrl) } catch (_: Exception) { null }
            val customQueue = VideoPlaybackManager.activePlaylistQueue
            var resolvedFolders: List<VideoFolder> = allFolders
            val resolvedPlaylist: List<VideoItem>
            if (!customQueue.isNullOrEmpty() && customQueue.any {
                it.uri.toString().removePrefix("file://") == normTarget || (targetUri != null && it.uri == targetUri)
            }) {
                resolvedPlaylist = customQueue
            } else {
                val folders = repository.getFoldersWithVideos()
                resolvedFolders = folders
                val parentFolder = folders.find { folder ->
                    folder.id != "all_videos" && folder.videos.any { v ->
                        v.uri.toString().removePrefix("file://") == normTarget || (targetUri != null && v.uri == targetUri)
                    }
                } ?: folders.find { folder ->
                    folder.videos.any { v ->
                        v.uri.toString().removePrefix("file://") == normTarget || (targetUri != null && v.uri == targetUri)
                    }
                }

                resolvedPlaylist = when {
                    parentFolder != null -> parentFolder.videos
                    !customQueue.isNullOrEmpty() -> customQueue
                    else -> folders.flatMap { it.videos }.distinctBy { it.id }
                }
            }

            val index = resolvedPlaylist.indexOfFirst {
                it.uri.toString().removePrefix("file://") == normTarget || (targetUri != null && it.uri == targetUri)
            }
            val title = when {
                index >= 0 -> if (streamTitle.isNotBlank()) streamTitle else resolvedPlaylist[index].title.substringBeforeLast(".")
                streamTitle.isNotBlank() -> streamTitle
                else -> java.io.File(normTarget).nameWithoutExtension
            }
            Triple(resolvedFolders, resolvedPlaylist, (if (index >= 0) index else 0) to title)
        }
        allFolders = loaded.first
        playlistVideos = loaded.second
        currentVideoIndex = loaded.third.first
        videoTitle = loaded.third.second
    }

    // ─── ExoPlayer Setup ──────────────────────────────────────────────────────
    val initialPlaybackSpeed = remember {
        if (appPreferences.isRememberPlaybackSpeed()) appPreferences.getLastPlaybackSpeed() else 1.0f
    }
    val initialRepeatMode = remember { appPreferences.getPlayerRepeatMode() }
    val initialMuted = remember { appPreferences.isPlayerMuted() }
    val preferredAudioLang = remember(preferredAudioLanguage) {
        preferredAudioLanguage?.trim()?.takeIf { it.isNotEmpty() }
            ?: appPreferences.getPreferredAudioLanguage()
    }
    val enforcedAudioLanguage = remember(preferredAudioLanguage) {
        preferredAudioLanguage?.trim().orEmpty()
    }
    val preferredSubLang = remember { appPreferences.getPreferredSubtitleLanguage() }
    val subtitlesEnabled = remember { appPreferences.isSubtitlesEnabled() }

    remember(streamTorrentHash) {
        VideoPlaybackManager.activeStreamingHash = streamTorrentHash
    }

    val exoPlayer = remember(videoUrl) {
        val initialProgress = appPreferences.getVideoStartPosition(videoUrl)
        val shouldPreload = streamTorrentHash == null || isStreamReady
        VideoPlaybackManager.getOrCreatePlayer(
            context = context,
            url = if (shouldPreload) videoUrl else "",
            title = videoTitle,
            initialProgress = initialProgress,
            playbackSpeed = initialPlaybackSpeed,
            repeatMode = initialRepeatMode,
            isMuted = initialMuted,
            preferredAudioLang = preferredAudioLang,
            preferredSubLang = preferredSubLang,
            subtitlesEnabled = subtitlesEnabled
        )
    }

    LaunchedEffect(Unit) {
        com.example.ymediaplayer.service.MusicService.pauseMusic()
    }

    var hasRenderedFirstFrame by remember(streamTorrentHash) {
        mutableStateOf(streamTorrentHash == null)
    }

    DisposableEffect(exoPlayer, streamTorrentHash) {
        if (streamTorrentHash == null) {
            hasRenderedFirstFrame = true
            return@DisposableEffect onDispose {}
        }
        if (exoPlayer.playbackState == Player.STATE_READY && (exoPlayer.playWhenReady || exoPlayer.isPlaying)) {
            hasRenderedFirstFrame = true
        }
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && (exoPlayer.playWhenReady || exoPlayer.isPlaying)) {
                    hasRenderedFirstFrame = true
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    hasRenderedFirstFrame = true
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    val safePlaybackMode by VideoPlaybackManager.safeModeActive
    val playbackRecoveryMessage by VideoPlaybackManager.recoveryMessage
    val compatibilityFallback by VideoPlaybackManager.compatibilityFallbackRequest
    val vlcFallback = remember { com.example.ymediaplayer.player.VlcVideoFallbackController() }
    val isVlcFallbackActive by vlcFallback.isActive
    var vlcLayoutView by remember { mutableStateOf<org.videolan.libvlc.util.VLCVideoLayout?>(null) }
    var resizeMode by remember(currentUrl) { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    DisposableEffect(vlcFallback) {
        VideoPlaybackManager.onFallbackPause = {
            if (vlcFallback.isActive.value) {
                vlcFallback.pause()
            }
        }
        VideoPlaybackManager.onFallbackPlay = {
            if (vlcFallback.isActive.value) {
                vlcFallback.play()
                true
            } else {
                false
            }
        }
        onDispose {
            VideoPlaybackManager.onFallbackPause = null
            VideoPlaybackManager.onFallbackPlay = null
            vlcFallback.detachView()
            vlcFallback.stopAndReset()
        }
    }

    LaunchedEffect(streamTorrentHash) {
        val hash = streamTorrentHash ?: return@LaunchedEffect
        com.example.ymediaplayer.player.VideoPlaybackManager.activeStreamingHash = hash
        var tick = 0
        while (!isStreamReady) {
            val readyPath = withContext(Dispatchers.IO) {
                if (com.example.ymediaplayer.mycinema.service.TorrentEngine.isStreamBufferReady(context, hash)) {
                    val path = com.example.ymediaplayer.mycinema.service.TorrentEngine.getFilePath(context, hash)
                    if (path != null && java.io.File(path).exists()) {
                        com.example.ymediaplayer.mycinema.service.TorrentEngine.updateStreamSlidingWindow(hash, 0.0, 6600L)
                        path
                    } else null
                } else {
                    if (tick % 6 == 0) {
                        com.example.ymediaplayer.mycinema.service.TorrentEngine.prioritizeStreamHeadIfNeeded(hash, context)
                    }
                    null
                }
            }
            if (readyPath != null) {
                android.util.Log.i("StreamDebug", "Stream buffer ready. Starting ExoPlayer with path: $readyPath")
                currentUrl = readyPath
                com.example.ymediaplayer.player.VideoPlaybackManager.currentVideoUrl.value = readyPath
                if (streamTitle.isNotBlank()) {
                    videoTitle = streamTitle
                    com.example.ymediaplayer.player.VideoPlaybackManager.currentVideoTitle.value = streamTitle
                }
                val alreadyPreparedSameMedia = exoPlayer.currentMediaItem?.localConfiguration?.uri?.path == readyPath &&
                    exoPlayer.playbackState != Player.STATE_IDLE
                if (!alreadyPreparedSameMedia) {
                    val mItem = androidx.media3.common.MediaItem.Builder()
                        .setUri(android.net.Uri.fromFile(java.io.File(readyPath)))
                        .setMediaMetadata(
                            androidx.media3.common.MediaMetadata.Builder()
                                .setTitle(if (streamTitle.isNotBlank()) streamTitle else videoTitle)
                                .setArtist("Cinema")
                                .build()
                        )
                        .build()
                    exoPlayer.setMediaItem(mItem)
                    exoPlayer.prepare()
                }
                if (!VideoPlaybackManager.isManuallyPaused) {
                    exoPlayer.playWhenReady = true
                    VideoPlaybackManager.manualPlay()
                }
                isStreamReady = true
                break
            }
            tick++
            kotlinx.coroutines.delay(250)
        }

        // Guard auto-start after buffer readiness until the first decoded video frame/STATE_READY clears the overlay
        while (!hasRenderedFirstFrame) {
            if (isVlcFallbackActive) {
                if (vlcFallback.isPlaying.value) {
                    hasRenderedFirstFrame = true
                    break
                }
            } else {
                if (!VideoPlaybackManager.isManuallyPaused && !exoPlayer.playWhenReady &&
                    exoPlayer.playbackState != Player.STATE_IDLE
                ) {
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
                if ((exoPlayer.playbackState == Player.STATE_READY && (exoPlayer.playWhenReady || exoPlayer.isPlaying)) ||
                    exoPlayer.isPlaying
                ) {
                    hasRenderedFirstFrame = true
                    break
                }
            }
            kotlinx.coroutines.delay(200)
        }
    }

    LaunchedEffect(compatibilityFallback?.requestId) {
        val request = compatibilityFallback ?: return@LaunchedEffect
        // Ensure ExoPlayer is stopped and cleared so LibVLC has exclusive hardware decoders and AudioTrack
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        // Stay inside VideoPlayerScreen with all gestures/controls by switching to in-screen LibVLC fallback.
        vlcFallback.start(
            context = context,
            uriString = request.uri,
            startPositionMs = request.positionMs,
            speed = exoPlayer.playbackParameters.speed,
            isMuted = exoPlayer.volume <= 0.01f,
            resizeMode = resizeMode,
            forceSoftware = true
        )
        VideoPlaybackManager.consumeCompatibilityFallback(request.requestId)
    }

    val vlcW by vlcFallback.videoWidth
    val vlcH by vlcFallback.videoHeight
    LaunchedEffect(vlcW, vlcH, isVlcFallbackActive) {
        if (isVlcFallbackActive && vlcW > 0 && vlcH > 0) {
            VideoPlaybackManager.videoWidth.value = vlcW
            VideoPlaybackManager.videoHeight.value = vlcH
            if (streamTorrentHash != null) {
                hasRenderedFirstFrame = true
            }
        }
    }

    val vlcStatusNote by vlcFallback.statusNote
    LaunchedEffect(vlcStatusNote) {
        val note = vlcStatusNote
        if (!note.isNullOrBlank() &&
            !note.contains("recovery", ignoreCase = true) &&
            !note.contains("compatibility engine", ignoreCase = true)
        ) {
            AppToast.show(context, note)
        }
    }

    val allVideos = remember(allFolders) { allFolders.flatMap { it.videos } }

    val playVideoItem: (VideoItem) -> Unit = { item ->
        val curPos = if (isVlcFallbackActive) vlcFallback.positionMs.longValue else exoPlayer.currentPosition
        val curDur = if (isVlcFallbackActive) vlcFallback.durationMs.longValue else exoPlayer.duration.coerceAtLeast(0L)
        if (curPos > 1000L) {
            appPreferences.saveVideoProgress(currentUrl, curPos, curDur)
        }
        vlcFallback.stopAndReset()
        currentUrl = item.uri.toString()
        videoTitle = item.title.substringBeforeLast(".")
        val itemProgress = appPreferences.getVideoStartPosition(item.uri.toString())
        if (itemProgress > 0L) {
            exoPlayer.setMediaItem(MediaItem.fromUri(item.uri), itemProgress)
        } else {
            exoPlayer.setMediaItem(MediaItem.fromUri(item.uri))
        }
        exoPlayer.prepare()
        VideoPlaybackManager.manualPlay()
        val idx = playlistVideos.indexOfFirst { it.uri == item.uri }
        if (idx >= 0) {
            currentVideoIndex = idx
        } else {
            val parent = allFolders.find { f -> f.videos.any { it.uri == item.uri } }
            if (parent != null) {
                playlistVideos = parent.videos
                currentVideoIndex = playlistVideos.indexOfFirst { it.uri == item.uri }
            }
        }
    }

    // Resolve title from ContentResolver if needed
    LaunchedEffect(currentUrl) {
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.query(
                    currentUrl.toUri(),
                    arrayOf(MediaStore.Video.Media.DISPLAY_NAME),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.let { videoTitle = it.substringBeforeLast(".") }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(currentUrl, videoTitle) {
        VideoPlaybackManager.currentVideoUrl.value = currentUrl
        VideoPlaybackManager.currentVideoTitle.value = videoTitle
        val poster = streamPosterUrl.ifBlank { appPreferences.getCinemaPoster(videoTitle) ?: "" }
        VideoPlaybackManager.currentPosterUrl.value = poster
        com.example.ymediaplayer.service.VideoPlaybackService.notifyPlayerUpdated()
    }

    // Auto-detect exotic codecs (e.g. HEVC 4:4:4, VC1, RV40) and seamlessly route to software decoder
    LaunchedEffect(currentUrl) {
        if (currentUrl.isNotBlank() && streamTorrentHash == null) {
            val lower = (currentUrl + " " + videoTitle).lowercase()
            val isExoticCodec = Regex("""(?:^|[^0-9a-z])(4:4:4|444p|yuv444|hi444pp|hevc[-_]444|vc1|rv40)(?:[^0-9a-z]|$)""")
                .containsMatchIn(lower)
            if (isExoticCodec && !isVlcFallbackActive) {
                VideoPlaybackManager.triggerCompatibilityFallback(
                    context,
                    exoPlayer,
                    "Automatic software decoder (Content: HEVC 4:4:4 / Exotic Format)"
                )
            }
        }
    }

    // ─── Player State ─────────────────────────────────────────────────────────
    var isFavorite by remember(currentUrl) {
        mutableStateOf(if (currentUrl.isNotBlank()) appPreferences.isFavorite(currentUrl) else false)
    }
    var showFavoriteAnimation by remember { mutableStateOf(false) }
    var favoriteAnimationTrigger by remember { mutableLongStateOf(0L) }
    var isPlaying by remember(exoPlayer) { mutableStateOf(exoPlayer.isPlaying) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var downloadedRanges by remember(currentUrl) { mutableStateOf<List<ClosedFloatingPointRange<Float>>>(emptyList()) }
    var duration by remember(exoPlayer) {
        val d = exoPlayer.duration
        mutableLongStateOf(if (d > 0L) d else 0L)
    }
    var showControls by remember { mutableStateOf(true) }
    var isTouchingControls by remember { mutableStateOf(false) }
    var controlsInteractionTimestamp by remember { mutableLongStateOf(0L) }
    val optionsScrollState = rememberScrollState()
    var isMuted by remember { mutableStateOf(initialMuted) }
    var playbackSpeed by remember(exoPlayer) { mutableFloatStateOf(exoPlayer.playbackParameters.speed) }
    val configuration = LocalConfiguration.current
    val adaptive = rememberAdaptiveLayout()
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    var topBarContentHeightPx by remember { mutableIntStateOf(0) }
    var bottomBarContentHeightPx by remember { mutableIntStateOf(0) }

    // Physical hardware insets as reliable baseline fallback (vital for devices where WindowInsets reports 0 when transient/hidden)
    val statusBarResId = remember(context) { context.resources.getIdentifier("status_bar_height", "dimen", "android") }
    val hardwareStatusBarDp = remember(statusBarResId, density) {
        if (statusBarResId > 0) {
            with(density) { context.resources.getDimensionPixelSize(statusBarResId).toDp() }
        } else 32.dp
    }

    val navBarResId = remember(context) { context.resources.getIdentifier("navigation_bar_height", "dimen", "android") }
    val hardwareNavBarDp = remember(navBarResId, density) {
        if (navBarResId > 0) {
            with(density) { context.resources.getDimensionPixelSize(navBarResId).toDp() }
        } else 48.dp
    }

    val statusBarsTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val displayCutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val safeDrawingBottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()

    // Top inset: In landscape on phones/tablets, the status bar is hidden and side cutouts use safeStart/safeEnd,
    // so do not force hardwareStatusBarDp vertically (keep top controls flush near the top edge).
    val safeTopPadding = if (isLandscape) {
        maxOf(statusBarsTop, displayCutoutTop) + (if (adaptive.isTablet) 12.dp else 8.dp)
    } else {
        maxOf(statusBarsTop, displayCutoutTop, hardwareStatusBarDp) + 14.dp
    }

    // Bottom inset: Ensures controls are NEVER under the 3-button navigation (Back/Home/Recents) or gesture bar
    val safeBottomPadding = if (isLandscape) {
        maxOf(navBarsBottom, safeDrawingBottom) + (if (adaptive.isTablet) 10.dp else 6.dp)
    } else {
        maxOf(navBarsBottom, safeDrawingBottom, hardwareNavBarDp) + 18.dp
    }

    // Horizontal insets: Respect side cutouts and landscape navigation bar on either side
    val safeStartPadding = maxOf(
        WindowInsets.displayCutout.asPaddingValues().calculateStartPadding(layoutDir),
        WindowInsets.navigationBars.asPaddingValues().calculateStartPadding(layoutDir),
        if (isLandscape) 16.dp else 10.dp
    )
    val safeEndPadding = maxOf(
        WindowInsets.displayCutout.asPaddingValues().calculateEndPadding(layoutDir),
        WindowInsets.navigationBars.asPaddingValues().calculateEndPadding(layoutDir),
        if (isLandscape) 16.dp else 10.dp
    )
    val c = LocalAppColors.current
    val coroutineScope = rememberCoroutineScope()
    var isLocked by remember { mutableStateOf(false) }
    var isNightMode by remember { mutableStateOf(appPreferences.isNightMode()) }
    var isBackgroundAudio by remember { mutableStateOf(appPreferences.isBackgroundPlayEnabled()) }
    val setBackgroundAudioEnabled: (Boolean) -> Unit = { enabled ->
        isBackgroundAudio = enabled
        appPreferences.setBackgroundPlayEnabled(enabled)
        if (!enabled) {
            com.example.ymediaplayer.service.VideoPlaybackService.stopService(context)
        } else if (activity?.isInPictureInPictureMode == true ||
            !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        ) {
            com.example.ymediaplayer.service.VideoPlaybackService.startService(context)
            com.example.ymediaplayer.service.VideoPlaybackService.notifyPlayerUpdated()
        }
    }
    LaunchedEffect(resizeMode, isVlcFallbackActive) {
        if (isVlcFallbackActive) {
            vlcFallback.applyResizeMode(resizeMode)
        }
    }
    var ambientMode by remember { mutableStateOf(VideoAmbientMode.fromPref(appPreferences.getVideoAmbientMode())) }
    var ambientIntensity by remember { mutableFloatStateOf(appPreferences.getAmbientGlowStrength().coerceIn(0.2f, 1.8f)) }
    var ambientSpread by remember { mutableFloatStateOf(appPreferences.getVideoAmbientSpread()) }
    var ambientSaturation by remember { mutableFloatStateOf(appPreferences.getVideoAmbientSaturation()) }
    var ambientBatterySaver by remember { mutableStateOf(appPreferences.isVideoAmbientBatterySaver()) }
    var showAmbientSettings by remember { mutableStateOf(false) }

    var isAutoPlayEnabled by remember { mutableStateOf(appPreferences.isAutoPlayNextEnabled()) }
    val toggleAutoPlay: () -> Unit = {
        view.performHaptic(HapticType.LIGHT)
        val newState = !isAutoPlayEnabled
        isAutoPlayEnabled = newState
        appPreferences.setAutoPlayNextEnabled(newState)
    }

    // ─── Stop background music when video player is opened ─────────────────
    LaunchedEffect(Unit) {
        MusicService.pauseMusic()
    }

    // Ensure screen capture and flags are always cleared (Privacy Shield removed)
    DisposableEffect(Unit) {
        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (appPreferences.isKeepScreenAwake()) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // ─── Press-Hold Speed Boost State ─────────────────────────────────────────
    var isSpeedHolding by remember { mutableStateOf(false) }
    var speedHoldDisplaySpeed by remember { mutableFloatStateOf(appPreferences.getPressHoldSpeed()) }
    var preHoldSpeed by remember { mutableFloatStateOf(1.0f) }
    var lastCustomSpeedBeforeNormal by remember { mutableFloatStateOf(appPreferences.getPressHoldSpeed()) }

    // ─── Resume Playback Prompt State (Disabled - no prompt asking for Start Over) ───
    var resumePromptPosition by remember(currentUrl) { mutableLongStateOf(0L) }

    // ─── A-B Looping State ───────────────────────────────────────────────────
    var loopStartMs by remember(currentUrl) { mutableStateOf<Long?>(null) }
    var loopEndMs by remember(currentUrl) { mutableStateOf<Long?>(null) }

    // ─── Bookmarks State ─────────────────────────────────────────────────────
    var bookmarksList by remember(currentUrl) { mutableStateOf(appPreferences.getBookmarks(currentUrl)) }

    // ─── Resolution Badge Intro Overlay (Disabled per user request) ──────────
    var showResolutionBadgeIntro by remember(currentUrl) { mutableStateOf(false) }
    var isQuickActionsExpanded by rememberSaveable { mutableStateOf(false) }

    var lastSeekMilestone by remember { mutableIntStateOf(-1) }
    var showRewindJumpMenu by remember { mutableStateOf(false) }
    var showForwardJumpMenu by remember { mutableStateOf(false) }


    // ─── Fat Vertical Gesture Bars State ──────────────────────────────────────
    // Brightness on Left (0.01f..1f)
    var isAutoBrightness by remember {
        mutableStateOf(appPreferences.isAutoBrightnessEnabled())
    }
    val savedBrightness = remember { appPreferences.getLastPlayerBrightness() }
    var brightnessPct by remember {
        val lp = activity?.window?.attributes
        val currentVal = lp?.screenBrightness?.takeIf { it in 0.005f..1f }
        mutableFloatStateOf(
            if (!isAutoBrightness && savedBrightness in 0.01f..1.0f) savedBrightness
            else if (currentVal != null) screenBrightnessToSlider(currentVal)
            else getSystemBrightness(context)
        )
    }
    var showBrightnessBar by remember { mutableStateOf(false) }
    var brightnessTouchTrigger by remember { mutableLongStateOf(0L) }
    var isBrightnessBarInteracting by remember { mutableStateOf(false) }
    var hasUserAdjustedBrightness by remember { mutableStateOf(!isAutoBrightness && savedBrightness in 0.01f..1.0f) }

    // When auto brightness is enabled, ensure window follows phone's system brightness
    LaunchedEffect(isAutoBrightness) {
        val act = activity ?: return@LaunchedEffect
        val lp = act.window?.attributes ?: return@LaunchedEffect
        if (isAutoBrightness) {
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            act.window?.attributes = lp
            brightnessPct = getSystemBrightness(context)
        }
    }

    // Smooth screen brightness batch updater using perceptual gamma curve (alters brightness when user changes it)
    LaunchedEffect(brightnessPct, hasUserAdjustedBrightness, isAutoBrightness) {
        if (isAutoBrightness || !hasUserAdjustedBrightness) return@LaunchedEffect
        val act = activity ?: return@LaunchedEffect
        val lp = act.window?.attributes ?: return@LaunchedEffect
        val targetHardware = sliderToScreenBrightness(brightnessPct)
        if (lp.screenBrightness != targetHardware) {
            lp.screenBrightness = targetHardware
            act.window?.attributes = lp
        }
    }

    val toggleAutoBrightness: () -> Unit = {
        val nextAuto = !isAutoBrightness
        isAutoBrightness = nextAuto
        appPreferences.setAutoBrightnessEnabled(nextAuto)
        val act = activity
        val lp = act?.window?.attributes
        if (nextAuto) {
            if (lp != null) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                act.window?.attributes = lp
            }
            hasUserAdjustedBrightness = false
            brightnessPct = getSystemBrightness(context)
        } else {
            val restored = appPreferences.getLastPlayerBrightness().takeIf { it in 0.01f..1f } ?: brightnessPct
            brightnessPct = restored
            hasUserAdjustedBrightness = true
            if (lp != null) {
                lp.screenBrightness = sliderToScreenBrightness(restored)
                act.window?.attributes = lp
            }
        }
        showBrightnessBar = true
        if (!isBrightnessBarInteracting) {
            brightnessTouchTrigger = System.currentTimeMillis()
        }
    }

    // Media Volume (strictly 0% to 100%, keeping system stream smooth and predictable)
    var volumePct by remember {
        val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf((vol.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f))
    }
    var showVolumeBar by remember { mutableStateOf(false) }
    var volumeTouchTrigger by remember { mutableLongStateOf(0L) }
    var isVolumeBarInteracting by remember { mutableStateOf(false) }
    var lastVolumeDragMs by remember { mutableLongStateOf(0L) }

    // Wake volume bar for 2 seconds only when the user actually changes media volume via hardware keys
    DisposableEffect(audioManager, maxVolume) {
        var lastObservedStreamVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val streamType = intent?.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC)
                    ?: AudioManager.STREAM_MUSIC
                if (streamType != AudioManager.STREAM_MUSIC) return
                val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (vol == lastObservedStreamVol) return
                lastObservedStreamVol = vol
                if (!isVolumeBarInteracting && android.os.SystemClock.elapsedRealtime() - lastVolumeDragMs > 500L) {
                    volumePct = (vol.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
                    if (vol <= 0) {
                        exoPlayer.volume = 0f
                        if (isVlcFallbackActive) vlcFallback.setMuted(true)
                    } else if (!isMuted) {
                        exoPlayer.volume = 1f
                        if (isVlcFallbackActive) vlcFallback.setMuted(false)
                    }
                    showVolumeBar = true
                    volumeTouchTrigger = System.currentTimeMillis()
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    fun applyVideoVolume(ratio: Float) {
        val clampedRatio = if (ratio < 0.005f) 0f else ratio.coerceIn(0f, 1.0f)
        volumePct = clampedRatio
        lastVolumeDragMs = android.os.SystemClock.elapsedRealtime()
        if (clampedRatio <= 0f) {
            exoPlayer.volume = 0f
            if (isVlcFallbackActive) vlcFallback.setMuted(true)
            runCatching {
                if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) != 0) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    !audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
                ) {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                }
            }
        } else {
            if (exoPlayer.volume < 1f) {
                exoPlayer.volume = 1f
            }
            if (isVlcFallbackActive) {
                vlcFallback.setMuted(false)
            }
            val newVol = (clampedRatio * maxVolume).roundToInt().coerceIn(1, maxVolume)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
                ) {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                }
                if (newVol != audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                }
            }
        }
    }

    // Seek Gestures
    var isDraggingSeek by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    var lastManualSeekAtMs by remember { mutableLongStateOf(0L) }
    var lastManualSeekTargetMs by remember { mutableLongStateOf(0L) }
    var currentDragSeekTarget by remember { mutableLongStateOf(0L) }
    var activeGestureMode by remember { mutableStateOf(PlayerGestureMode.NONE) }
    var doubleTapSeekSeconds by remember { mutableIntStateOf(0) }
    var doubleTapIsForward by remember { mutableStateOf(true) }
    var doubleTapRipples by remember { mutableStateOf<List<DoubleTapRippleEvent>>(emptyList()) }
    var centerDoubleTapPlayPause by remember { mutableStateOf<Boolean?>(null) }
    var centerDoubleTapKey by remember { mutableLongStateOf(0L) }
    var showRemainingTime by rememberSaveable { mutableStateOf(false) }

    // Center Seek HUD
    var centerSeekText by remember { mutableStateOf<String?>(null) }
    var centerSeekIcon by remember { mutableStateOf<ImageVector?>(null) }

    // Sheets & Dialogs
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showSettingsOverlay by remember { mutableStateOf(false) }
    var isMoreExpanded by rememberSaveable { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showAudioTrackSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showSubtitleTools by remember { mutableStateOf(false) }
    var showThemePickerSheet by remember { mutableStateOf(false) }
    var showVideoInfoSheet by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    val fileManager = remember { FileManager(context) }
    var modePicker by remember { mutableStateOf<String?>(null) }
    var showQuickControlsBar by remember { mutableStateOf(false) }
    var subtitleDesign by remember { mutableIntStateOf(appPreferences.getSubtitleDesign()) }
    var isShuffleOn by remember { mutableStateOf(false) }
    var activeElementTooltip by remember { mutableStateOf<ElementTooltipData?>(null) }
    LaunchedEffect(activeElementTooltip) {
        if (activeElementTooltip != null) {
            delay(2000L)
            activeElementTooltip = null
        }
    }

    // ─── HDR Video Stream Detection & Hardware Color Mode ─────────────────────
    var currentVideoFormat by remember { mutableStateOf<Format?>(null) }
    var requestedAudioWarningShown by remember(exoPlayer, enforcedAudioLanguage) { mutableStateOf(false) }
    DisposableEffect(exoPlayer) {
        val formatListener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                currentVideoFormat = exoPlayer.videoFormat
                val d = exoPlayer.duration
                if (d > 0L) duration = d

                val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                if (audioGroups.isNotEmpty()) {
                    val hasSelectedAudio = audioGroups.any { group ->
                        (0 until group.length).any { group.isTrackSelected(it) }
                    }
                    val requestedTrack = enforcedAudioLanguage
                        .takeUnless { it.equals("default", ignoreCase = true) || it.isBlank() || it.equals("dual", ignoreCase = true) }
                        ?.let { requested ->
                            audioGroups.asSequence()
                                .flatMap { group ->
                                    (0 until group.length).asSequence()
                                        .filter { group.isTrackSupported(it) }
                                        .map { index -> group to index }
                                }
                                .firstOrNull { (group, index) ->
                                    audioTrackMatchesRequestedLanguage(group.getTrackFormat(index), requested)
                                }
                        }

                    val requiresDualAudio = enforcedAudioLanguage.equals("dual", ignoreCase = true)
                    val hasDualAudio = audioGroups.sumOf { it.length } >= 2

                    if (requestedTrack != null) {
                        val (targetGroup, trackIdx) = requestedTrack
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(targetGroup.mediaTrackGroup, trackIdx))
                            .build()
                    } else if ((requiresDualAudio && !hasDualAudio) ||
                        (enforcedAudioLanguage.isNotBlank() && !enforcedAudioLanguage.equals("default", ignoreCase = true) && !requiresDualAudio)) {
                        // Do not silently play a different language when this source
                        // was selected through a language-specific MyCinema filter.
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                            .build()
                        if (!requestedAudioWarningShown) {
                            requestedAudioWarningShown = true
                            AppToast.showLong(
                                context,
                                "${audioLanguageDisplayName(enforcedAudioLanguage)} audio is not available in this source. Choose another source."
                            )
                        }
                    } else if (!hasSelectedAudio) {
                        val targetGroup = audioGroups.firstOrNull { it.isSupported } ?: audioGroups.first()
                        val trackIdx = (0 until targetGroup.length).firstOrNull { targetGroup.isTrackSupported(it) } ?: 0
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(targetGroup.mediaTrackGroup, trackIdx))
                            .build()
                    }
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                val d = exoPlayer.duration
                if (d > 0L) duration = d
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                val d = exoPlayer.duration
                if (d > 0L) duration = d
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                currentVideoFormat = exoPlayer.videoFormat
            }
            override fun onEvents(player: Player, events: Player.Events) {
                if (currentVideoFormat != exoPlayer.videoFormat) {
                    currentVideoFormat = exoPlayer.videoFormat
                }
            }
        }
        exoPlayer.addListener(formatListener)
        currentVideoFormat = exoPlayer.videoFormat
        onDispose {
            exoPlayer.removeListener(formatListener)
        }
    }

    val isHdrVideo = remember(currentVideoFormat, appPreferences.isHdrEnabled()) {
        if (!appPreferences.isHdrEnabled()) return@remember false
        val format = currentVideoFormat ?: exoPlayer.videoFormat
        val colorInfo = format?.colorInfo
        val isTransferHdr = colorInfo != null && ColorInfo.isTransferHdr(colorInfo)
        val isDolby = format?.sampleMimeType?.contains("dolby", ignoreCase = true) == true
        val isHdrTransfer = colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 || colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG
        isTransferHdr || isDolby || isHdrTransfer
    }

    val hdrTypeLabel = remember(currentVideoFormat) {
        val format = currentVideoFormat ?: exoPlayer.videoFormat
        val colorInfo = format?.colorInfo
        when {
            format?.sampleMimeType?.contains("dolby", ignoreCase = true) == true -> "Dolby Vision"
            colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
            colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
            colorInfo != null && ColorInfo.isTransferHdr(colorInfo) -> "HDR"
            else -> null
        }
    }

    // Dynamic Hardware Window Color Mode for True 10-bit HDR Playback (Zero Yellow Tint)
    DisposableEffect(isHdrVideo) {
        val act = context as? android.app.Activity ?: (context as? android.content.ContextWrapper)?.baseContext as? android.app.Activity
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && act != null) {
            act.window.colorMode = if (isHdrVideo) ActivityInfo.COLOR_MODE_HDR else ActivityInfo.COLOR_MODE_DEFAULT
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && act != null) {
                act.window.colorMode = ActivityInfo.COLOR_MODE_DEFAULT
            }
        }
    }

    val initialUseTexturePipeline = remember(isHdrVideo, safePlaybackMode) {
        // Use TextureView on SDR (API 31+) so Liquid Glass samples live 60/120fps frames without recreating PlayerView.
        // HDR and compatibility mode stay on hardware SurfaceView (COLOR_MODE_HDR).
        !isHdrVideo && !safePlaybackMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }
    var useTexturePipeline by remember(exoPlayer, isHdrVideo, safePlaybackMode) { mutableStateOf(initialUseTexturePipeline) }

    val playerView = remember(context, isHdrVideo, useTexturePipeline, exoPlayer) {
        val pv = if (isHdrVideo || !useTexturePipeline) {
            // Pure hardware SurfaceView pipeline for HDR & compatibility/older APIs (supports HWC & Surface.setFrameRate)
            PlayerView(context)
        } else {
            // TextureView pipeline for SDR Liquid Glass & real-time AGSL color/sharpness effects
            try {
                LayoutInflater.from(context).inflate(com.example.ymediaplayer.R.layout.player_texture_view, null) as PlayerView
            } catch (_: Throwable) {
                PlayerView(context)
            }
        }
        pv.apply {
            player = exoPlayer
            useController = false
            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            applySubtitleDesign(this, subtitleDesign, appPreferences, activeTheme.primaryAccent.toArgb())
        }
    }

    DisposableEffect(playerView, exoPlayer) {
        if (playerView.player !== exoPlayer) {
            playerView.player = exoPlayer
        }
        onDispose {
            if (playerView.player === exoPlayer) {
                playerView.player = null
            }
        }
    }

    LaunchedEffect(subtitleDesign, playerView, activeTheme) {
        applySubtitleDesign(playerView, subtitleDesign, appPreferences, activeTheme.primaryAccent.toArgb())
    }

    var isExoSubtitleSelected by remember(currentUrl) { mutableStateOf(false) }
    DisposableEffect(exoPlayer, currentUrl) {
        fun refreshSubtitleFlag() {
            val disabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) ||
                exoPlayer.trackSelectionParameters.ignoredTextSelectionFlags == C.SELECTION_FLAG_DEFAULT
            val selected = !disabled && exoPlayer.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
            isExoSubtitleSelected = selected
        }
        refreshSubtitleFlag()
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { refreshSubtitleFlag() }
            override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) { refreshSubtitleFlag() }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    val captureAndPersistResumeThumbnail: (Long) -> Unit = { curPos ->
        if (curPos > 1000L && currentUrl.isNotBlank()) {
            val sv = playerView.videoSurfaceView
            val bmp = if (sv is android.view.TextureView) {
                try { sv.getBitmap(360, 240) } catch (_: Throwable) { null }
            } else null
            val targetUrl = currentUrl
            val ctx = context.applicationContext
            coroutineScope.launch(Dispatchers.IO) {
                if (bmp != null) {
                    saveFrameThumbnail(ctx, targetUrl, curPos, bmp)
                } else {
                    var mmr: android.media.MediaMetadataRetriever? = null
                    try {
                        mmr = android.media.MediaMetadataRetriever()
                        if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                            mmr.setDataSource(targetUrl, emptyMap())
                        } else {
                            mmr.setDataSource(ctx, targetUrl.toUri())
                        }
                        val frame = mmr.getFrameAtTime(curPos * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null) {
                            saveFrameThumbnail(ctx, targetUrl, curPos, frame)
                        }
                    } catch (_: Throwable) {
                    } finally {
                        runCatching { mmr?.release() }
                    }
                }
            }
        }
    }

    // Sleep Timer: derive minute count so root VideoPlayerScreen recomposes at most once per minute
    val sleepTimerMinutes by remember {
        derivedStateOf {
            (VideoPlaybackManager.sleepTimerSecondsRemaining.value + 59) / 60
        }
    }

    // Picture in Picture
    var isInPiP by remember { mutableStateOf(false) }
    val externalSubtitleView = remember(context) { androidx.media3.ui.SubtitleView(context) }
    LaunchedEffect(externalSubtitleView, subtitleDesign, activeTheme) {
        styleSubtitleView(externalSubtitleView, subtitleDesign, appPreferences, activeTheme.primaryAccent.toArgb())
    }
    val subtitleState = rememberVideoSubtitles(currentUrl, exoPlayer, externalSubtitleView, appPreferences, isInPiP) {
        if (isVlcFallbackActive) vlcFallback.positionMs.longValue else exoPlayer.currentPosition
    }
    LaunchedEffect(subtitleState.lines.isNotEmpty(), subtitleState.uri, isInPiP) {
        vlcFallback.setExternalSubtitlesActive(isInPiP || (subtitleState.lines.isNotEmpty() && subtitleState.uri != null))
    }
    var prePipSubtitleFlags by remember { mutableIntStateOf(-1) }
    var prePipSubtitlesDisabled by remember { mutableStateOf(false) } // stores subtitle flags before PiP entry

    // Pinch-to-Zoom & Pan
    var videoZoomScale by remember(currentUrl) { mutableFloatStateOf(1f) }
    var videoPanX by remember(currentUrl) { mutableFloatStateOf(0f) }
    var videoPanY by remember(currentUrl) { mutableFloatStateOf(0f) }
    var showZoomHUD by remember { mutableStateOf(false) }
    var zoomHUDText by remember { mutableStateOf("") }

    // Keep zoomed pan centered inside bounds smoothly across any 4-way orientation change
    LaunchedEffect(configuration.screenWidthDp, configuration.screenHeightDp) {
        if (videoZoomScale > VideoZoomMath.FIT_ZOOM_SCALE) {
            val vw = with(density) { configuration.screenWidthDp.dp.toPx() }
            val vh = with(density) { configuration.screenHeightDp.dp.toPx() }
            val contentView = if (isVlcFallbackActive) {
                vlcLayoutView
            } else {
                playerView.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_content_frame)
            }
            val cw = contentView?.width?.takeIf { it > 0 }?.toFloat() ?: vw
            val ch = contentView?.height?.takeIf { it > 0 }?.toFloat() ?: vh
            val (clampedX, clampedY) = VideoZoomMath.clampPan(videoZoomScale, videoPanX, videoPanY, vw, vh, cw, ch)
            videoPanX = clampedX
            videoPanY = clampedY
        } else {
            videoPanX = 0f
            videoPanY = 0f
        }
    }

    val applyLivePlaybackSpeed: (Float) -> Unit = { targetSpeed ->
        val clamped = targetSpeed.coerceIn(0.2f, 4.0f)
        if (kotlin.math.abs(exoPlayer.playbackParameters.speed - clamped) >= 0.005f) {
            exoPlayer.setPlaybackSpeed(clamped)
        }
        if (isVlcFallbackActive) {
            vlcFallback.setSpeed(clamped)
        }
    }

    // Coalesce rapid horizontal finger slides during hold-to-speed so SonicAudioProcessor
    // smoothly steps without spamming AudioSink or stuttering audio.
    LaunchedEffect(isSpeedHolding, speedHoldDisplaySpeed) {
        if (isSpeedHolding) {
            val target = speedHoldDisplaySpeed.coerceIn(0.2f, 4.0f)
            if (kotlin.math.abs(exoPlayer.playbackParameters.speed - target) >= 0.005f) {
                kotlinx.coroutines.delay(38L)
                applyLivePlaybackSpeed(target)
            }
        }
    }

    var speedBeforeReset by remember(currentUrl) { mutableStateOf<Float?>(null) }

    val resetSpeedToOne: () -> Unit = {
        view.performHaptic(HapticType.MEDIUM)
        if (speedBeforeReset == null) {
            speedBeforeReset = playbackSpeed
            playbackSpeed = 1.0f
        } else {
            playbackSpeed = speedBeforeReset!!
            speedBeforeReset = null
        }
        applyLivePlaybackSpeed(playbackSpeed)
        if (appPreferences.isRememberPlaybackSpeed()) {
            appPreferences.setLastPlaybackSpeed(playbackSpeed)
        }
    }

    // Repeat Mode (0: Off, 1: One, 2: All)
    var repeatMode by remember { mutableIntStateOf(initialRepeatMode) }
    val latestRepeatMode by rememberUpdatedState(repeatMode)
    val latestIsAutoPlayEnabled by rememberUpdatedState(isAutoPlayEnabled)
    LaunchedEffect(exoPlayer, repeatMode, playlistVideos.size) {
        exoPlayer.repeatMode = if (repeatMode == Player.REPEAT_MODE_ONE || (repeatMode == Player.REPEAT_MODE_ALL && playlistVideos.size <= 1)) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    // ─── Video Sound Profiles & Hardware Audio Effects ────────────────────────
    val activeAudioSessionId by remember { VideoPlaybackManager.currentAudioSessionId }
    val audioRoute = rememberVideoAudioRoute(audioManager)
    var videoSoundMode by remember(audioRoute) { mutableStateOf(VideoSoundMode.fromId(appPreferences.getVideoRouteSoundMode(audioRoute))) }
    var audioStrength by remember(audioRoute) { mutableFloatStateOf(appPreferences.getVideoRouteSoundStrength(audioRoute)) }
    var volumeLeveling by remember(audioRoute) { mutableStateOf(appPreferences.isVideoVolumeLevelingEnabled(audioRoute)) }
    var pictureStrength by remember { mutableFloatStateOf(appPreferences.getVideoModeStrength("picture")) }
    var sharpnessStrength by remember { mutableFloatStateOf(appPreferences.getVideoModeStrength("sharpness")) }
    var previewOriginal by remember { mutableStateOf(false) }

    var videoColorProfile by remember { mutableStateOf(VideoColorProfile.fromId(appPreferences.getVideoColorProfile())) }
    var videoSharpnessLevel by remember { mutableStateOf(VideoSharpnessLevel.fromId(appPreferences.getVideoSharpnessLevel())) }

    // Instant HUD Indicator (Shared across Sound, Picture, and Sharpness controls)
    var quickHUDText by remember { mutableStateOf<String?>(null) }
    var quickHUDSubtext by remember { mutableStateOf<String?>(null) }
    var quickHUDJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val showQuickHUD: (String, String, androidx.compose.ui.graphics.vector.ImageVector) -> Unit = { text, subtext, _ ->
        quickHUDJob?.cancel()
        quickHUDText = text
        quickHUDSubtext = subtext
        quickHUDJob = coroutineScope.launch {
            delay(1800)
            quickHUDText = null
            quickHUDSubtext = null
        }
    }

    val toggleAmbientMode: () -> Unit = {
        view.performHaptic(HapticType.LIGHT)
        val nextMode = ambientMode.next()
        ambientMode = nextMode
        appPreferences.setVideoAmbientMode(nextMode.prefValue)
        showQuickHUD(
            nextMode.label,
            when (nextMode) {
                VideoAmbientMode.BRIGHT -> "Vibrant borderless cinema reflection"
                VideoAmbientMode.DARK -> "Dimmed cinema reflection for dark rooms"
                VideoAmbientMode.OFF -> "Classic black letterbox borders"
            },
            if (nextMode == VideoAmbientMode.OFF) Icons.Rounded.BlurOff else Icons.Rounded.BlurOn
        )
    }

    val cycleVideoRepeatMode: () -> Unit = {
        val nextMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        repeatMode = nextMode
        appPreferences.setPlayerRepeatMode(nextMode)
        val effectiveExoRepeat = if (nextMode == Player.REPEAT_MODE_ONE || (nextMode == Player.REPEAT_MODE_ALL && playlistVideos.size <= 1)) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
        exoPlayer.repeatMode = effectiveExoRepeat
        if (nextMode != Player.REPEAT_MODE_OFF && !VideoPlaybackManager.isManuallyPaused) {
            if (isVlcFallbackActive && vlcFallback.hasEnded.value) {
                vlcFallback.seekTo(0L)
                vlcFallback.play()
            } else if (!isVlcFallbackActive && exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0L)
                VideoPlaybackManager.manualPlay()
            }
        }
        val (title, desc, icon) = when (nextMode) {
            Player.REPEAT_MODE_ONE -> Triple("Loop 1", "Repeating current video", Icons.Rounded.RepeatOne)
            Player.REPEAT_MODE_ALL -> Triple("Loop All", "Repeating playlist videos", Icons.Rounded.Repeat)
            else -> Triple("Loop Off", "Video repeat turned off", Icons.Rounded.Repeat)
        }
        showQuickHUD(title, desc, icon)
    }

    LaunchedEffect(playbackRecoveryMessage) {
        playbackRecoveryMessage?.let { message ->
            showQuickHUD(
                if (safePlaybackMode) "Compatibility mode" else "Playback recovery",
                message,
                Icons.Rounded.HealthAndSafety
            )
        }
    }

    // Dynamic Video RenderEffect (Color Profile + AGSL Luminance Unsharp Mask + Super AI Engine)
    var currentContrast by remember { mutableStateOf(appPreferences.getVideoCustomContrast()) }
    var currentSaturation by remember { mutableStateOf(appPreferences.getVideoCustomSaturation()) }
    var currentBrightness by remember { mutableStateOf(appPreferences.getVideoCustomBrightness()) }
    var currentWarmth by remember { mutableStateOf(appPreferences.getVideoCustomWarmth()) }
    var currentSharpness by remember { mutableStateOf(appPreferences.getVideoCustomSharpness()) }

    // Smart Clarity: adaptive spatial detail, bounded shadow lift and restrained colour.
    var isSuperAiEnhance by remember { mutableStateOf(appPreferences.isSuperAiEnhanceEnabled()) }

    val currentVideoRenderEffect = remember(currentContrast, currentSaturation, currentBrightness, currentWarmth, currentSharpness, isSuperAiEnhance, safePlaybackMode, previewOriginal, pictureStrength, sharpnessStrength, isHdrVideo) {
        if (safePlaybackMode || previewOriginal || isHdrVideo) {
            null
        } else {
            createVideoRenderEffect(
                contrast = 1f + (currentContrast - 1f) * pictureStrength,
                saturation = 1f + (currentSaturation - 1f) * pictureStrength,
                brightness = currentBrightness * pictureStrength,
                warmth = currentWarmth * pictureStrength,
                sharpness = currentSharpness * sharpnessStrength,
                isSuperAi = isSuperAiEnhance
            )
        }
    }

    LaunchedEffect(currentVideoRenderEffect, isHdrVideo, safePlaybackMode) {
        if (!isHdrVideo && !safePlaybackMode && currentVideoRenderEffect != null && !useTexturePipeline) {
            useTexturePipeline = true
        }
    }

    LaunchedEffect(currentVideoRenderEffect, playerView) {
        applyVideoEffectsToPlayerView(playerView, currentVideoRenderEffect)
    }

    val toggleSuperAiEnhance: () -> Unit = {
        view.performHaptic(HapticType.MEDIUM)
        val newState = !isSuperAiEnhance
        if (newState && (isHdrVideo || safePlaybackMode || Build.VERSION.SDK_INT < 31)) {
            showQuickHUD("Enhanced mode unavailable", "Available for SDR playback on Android 12 or newer", Icons.Rounded.Info)
        } else {
            isSuperAiEnhance = newState
            appPreferences.setSuperAiEnhanceEnabled(newState)

            if (newState) {
                if (isNightMode) {
                    isNightMode = false
                    appPreferences.setNightMode(false)
                }

                showQuickHUD(
                    "Enhanced mode: ON",
                    "Crisp detail • Punchy color • Gentle warmth",
                    Icons.Rounded.AutoAwesome
                )
            } else {

                showQuickHUD(
                    "Enhanced mode: OFF",
                    "Standard video playback restored",
                    Icons.Rounded.AutoAwesome
                )
            }
        }
    }

    var isVideoHaptics by remember { mutableStateOf(appPreferences.isVideoHapticsEnabled()) }
    var showHapticTuning by remember { mutableStateOf(false) }
    val hapticRoute = rememberHapticRoute(audioManager)
    LaunchedEffect(hapticRoute, exoPlayer) {
        VideoPlaybackManager.setHapticTuning(appPreferences.getVideoHapticStrength(hapticRoute),
            appPreferences.getVideoHapticSyncMs(hapticRoute))
    }
    if (showHapticTuning) {
        val tuningRoute = remember(hapticRoute) { com.example.ymediaplayer.player.currentHapticRoute(audioManager) }
        HapticTuningDialog(
            route = tuningRoute,
            initialStrength = appPreferences.getVideoHapticStrength(tuningRoute),
            initialOffsetMs = appPreferences.getVideoHapticSyncMs(tuningRoute),
            onApply = { strength, offset ->
                appPreferences.setVideoHapticTuning(tuningRoute, strength, offset)
                VideoPlaybackManager.setHapticTuning(strength, offset)
            },
            onDismiss = { showHapticTuning = false },
            initialTuning = appPreferences.getVideoHapticTuning(tuningRoute),
            onTuningChanged = {
                appPreferences.setVideoHapticTuning(tuningRoute, it)
                VideoPlaybackManager.applyHapticTuning(tuningRoute, it)
            }
        )
    }
    val toggleVideoHaptics: () -> Unit = {
        view.performHaptic(HapticType.MEDIUM)
        if (!VideoPlaybackManager.hasHapticSupport(context)) {
            showQuickHUD("Haptics unavailable", "Device vibrator is not available", Icons.Rounded.Vibration)
        } else {
            val newState = !isVideoHaptics
            isVideoHaptics = newState
            appPreferences.setVideoHapticsEnabled(newState)
            VideoPlaybackManager.setHapticsEnabled(newState)
            if (newState) {
                showQuickHUD(
                    "Haptics: ON",
                    "Audio-reactive tactile feedback enabled",
                    Icons.Rounded.Vibration
                )
            } else {
                showQuickHUD(
                    "Haptics: OFF",
                    "Audio-reactive haptics disabled",
                    Icons.Rounded.Vibration
                )
            }
        }
    }

    val selectVideoColorProfile: (VideoColorProfile) -> Unit = { nextProfile ->
        videoColorProfile = nextProfile
        appPreferences.setVideoColorProfile(nextProfile.id)
        currentContrast = nextProfile.contrast
        currentSaturation = nextProfile.saturation
        currentBrightness = nextProfile.brightness
        currentWarmth = nextProfile.warmth
        appPreferences.setVideoCustomContrast(nextProfile.contrast)
        appPreferences.setVideoCustomSaturation(nextProfile.saturation)
        appPreferences.setVideoCustomBrightness(nextProfile.brightness)
        appPreferences.setVideoCustomWarmth(nextProfile.warmth)
        showQuickHUD(nextProfile.displayName, nextProfile.description, nextProfile.icon)
    }

    val selectVideoSharpness: (VideoSharpnessLevel) -> Unit = { nextLevel ->
        videoSharpnessLevel = nextLevel
        appPreferences.setVideoSharpnessLevel(nextLevel.id)
        currentSharpness = nextLevel.intensity
        appPreferences.setVideoCustomSharpness(nextLevel.intensity)
        showQuickHUD(nextLevel.displayName, nextLevel.description, nextLevel.icon)
    }

    // Warm audio effects once per session for optional headphone surround without toggling latency
    val allowAudioEffects = !safePlaybackMode
    val audioEffects = remember(activeAudioSessionId, allowAudioEffects) {
        if (activeAudioSessionId <= 0 || !allowAudioEffects) {
            Triple(null, null, null)
        } else {
            var virt: Virtualizer? = null
            try { virt = Virtualizer(0, activeAudioSessionId) } catch (_: Exception) {}
            Triple<Equalizer?, BassBoost?, Virtualizer?>(null, null, virt)
        }
    }

    DisposableEffect(audioEffects) {
        onDispose {
            val (eq, bass, virt) = audioEffects
            try { eq?.release() } catch (_: Exception) {}
            try { bass?.release() } catch (_: Exception) {}
            try { virt?.release() } catch (_: Exception) {}
        }
    }

    val applyAcoustics: (VideoSoundMode, Float, Boolean, Boolean) -> Unit = remember(audioEffects, audioRoute) {
        { mode, strength, leveling, safeMode ->
            if (safeMode) {
                VideoPlaybackManager.setAudioSoundMode(VideoSoundMode.NORMAL.id, 1.0f)
                VideoPlaybackManager.setAudioDynamics(0f, false)
                try { audioEffects.third?.enabled = false } catch (_: Exception) {}
            } else {
                // Direct in-pipeline PCM shaping reflects immediately without Binder/AudioEffect lag.
                VideoPlaybackManager.setAudioSoundMode(mode.id, strength)
                VideoPlaybackManager.setAudioDynamics(
                    if (mode == VideoSoundMode.NIGHT_MODE) strength else 0f,
                    leveling
                )
                val virt = audioEffects.third
                if (virt != null) {
                    try {
                        virt.setStrength((mode.virtualizer * strength * 1000).toInt().toShort())
                        virt.enabled = (mode.virtualizer > 0f && audioRoute == "headphones")
                    } catch (_: Exception) {}
                }
            }
        }
    }

    LaunchedEffect(audioEffects, videoSoundMode, audioStrength, volumeLeveling, previewOriginal, safePlaybackMode, exoPlayer) {
        val activeMode = if (previewOriginal) VideoSoundMode.NORMAL else videoSoundMode
        applyAcoustics(activeMode, audioStrength, volumeLeveling && !previewOriginal, safePlaybackMode)
    }

    val selectVideoSoundMode: (VideoSoundMode) -> Unit = { nextMode ->
        videoSoundMode = nextMode
        applyAcoustics(if (previewOriginal) VideoSoundMode.NORMAL else nextMode, audioStrength, volumeLeveling && !previewOriginal, safePlaybackMode)
        appPreferences.setVideoRouteSoundMode(audioRoute, nextMode.id)
        showQuickHUD(nextMode.displayName, nextMode.description, nextMode.icon)
    }


    val configuredSeekStepSec = remember { appPreferences.getDoubleTapSeekSeconds().coerceAtLeast(1) }
    val configuredSeekStepMs = remember(configuredSeekStepSec) { configuredSeekStepSec * 1000L }

    val activeTorrentHash = remember(videoUrl, streamTorrentHash, currentUrl) {
        streamTorrentHash
            ?: com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(videoUrl)
            ?: com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(currentUrl)
    }
    LaunchedEffect(activeTorrentHash) {
        val hash = activeTorrentHash ?: return@LaunchedEffect
        com.example.ymediaplayer.mycinema.service.TorrentEngine.setSequential(hash, true)
    }

    // ─── Sliding Buffer Window for Torrent Streaming ──────────────────────────
    LaunchedEffect(activeTorrentHash, isStreamReady) {
        val hash = activeTorrentHash ?: return@LaunchedEffect
        if (streamTorrentHash == null && cinemaDownloads[hash]?.isStream != true) return@LaunchedEffect
        while (true) {
            if (isStreamReady) {
                val durSec = if (duration > 0) duration / 1000L else 6600L
                val frac = if (duration > 0) (currentPosition.toDouble() / duration.toDouble()).coerceIn(0.0, 1.0) else 0.0
                withContext(Dispatchers.IO) {
                    com.example.ymediaplayer.mycinema.service.TorrentEngine.updateStreamSlidingWindow(hash, frac, durSec)
                }
            }
            kotlinx.coroutines.delay(2000L)
        }
    }
    var torrentSeekBufferingTarget by remember { mutableStateOf<Long?>(null) }
    var torrentSeekJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var resumeAfterTorrentSeek by remember { mutableStateOf(false) }
    var pendingForwardSeekTarget by remember { mutableStateOf<Long?>(null) }
    var pendingForwardSeekAtMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(currentUrl) {
        torrentSeekJob?.cancel()
        torrentSeekBufferingTarget = null
        resumeAfterTorrentSeek = false
        pendingForwardSeekTarget = null
        pendingForwardSeekAtMs = 0L
    }

    // ─── Helper Functions ─────────────────────────────────────────────────────
    fun activePositionMs(): Long = if (isVlcFallbackActive) {
        vlcFallback.positionMs.longValue
    } else {
        exoPlayer.currentPosition
    }

    fun activeDurationMs(): Long = if (isVlcFallbackActive) {
        vlcFallback.durationMs.longValue
    } else {
        exoPlayer.duration.coerceAtLeast(0L)
    }

    fun seekFromBar(requestMs: Long) {
        val durationMs = maxOf(duration, activeDurationMs())
        val download = activeTorrentHash?.let { TorrentEngine.downloads.value[it] }
        val partial = download != null && download.status != TorrentDownloadState.Status.FINISHED &&
            download.status != TorrentDownloadState.Status.ERROR
        val target = if (partial) {
            SeekBarMath.downloadedTargetMs(requestMs, durationMs, downloadedRanges)
        } else requestMs
        if (partial && !isVlcFallbackActive && !exoPlayer.isCurrentMediaItemSeekable) {
            val hash = activeTorrentHash ?: return
            torrentSeekJob?.cancel()
            torrentSeekBufferingTarget = requestMs
            torrentSeekJob = coroutineScope.launch {
                try {
                    val ranges = withContext(Dispatchers.IO) {
                        val index = TorrentScreenshotSampler.downloadedSeekMap(context, hash, fetchMissing = true)
                            ?: return@withContext emptyList<ClosedFloatingPointRange<Float>>()
                        TorrentEngine.getDownloadedRanges(hash) { offset ->
                            (TorrentScreenshotSampler.firstTimeAtOffset(index, offset).toDouble() / index.durationUs).toFloat()
                        }
                    }
                    if (hash != activeTorrentHash) return@launch
                    val position = SeekBarMath.downloadedTargetMs(requestMs, durationMs, ranges)
                    if (position == null) {
                        AppToast.show(context, "No seekable video at this position yet")
                    } else if (exoPlayer.isCurrentMediaItemSeekable) {
                        exoPlayer.seekTo(position)
                    } else {
                        val media = exoPlayer.currentMediaItem ?: return@launch
                        exoPlayer.setMediaItem(media, position)
                        exoPlayer.prepare()
                    }
                } finally {
                    if (isActive) torrentSeekBufferingTarget = null
                }
            }
            return
        }
        if (target == null) {
            currentPosition = activePositionMs()
            scrubPosition = currentPosition.toFloat()
            AppToast.show(context, "No seekable video at this position yet")
            return
        }
        val resume = torrentSeekJob?.isActive == true && resumeAfterTorrentSeek
        torrentSeekJob?.cancel()
        torrentSeekBufferingTarget = null
        pendingForwardSeekTarget = null
        resumeAfterTorrentSeek = false
        lastManualSeekAtMs = android.os.SystemClock.elapsedRealtime()
        lastManualSeekTargetMs = target
        currentPosition = target
        scrubPosition = target.toFloat()
        if (isVlcFallbackActive) {
            vlcFallback.seekTo(target)
        } else {
            exoPlayer.seekTo(target)
            if (resume) VideoPlaybackManager.manualPlay()
        }
    }

    fun safeSeek(targetMs: Long) {
        val maxDur = maxOf(duration, activeDurationMs())
        val target = if (maxDur > 0L) targetMs.coerceIn(0L, maxDur) else targetMs.coerceAtLeast(0L)
        if (isVlcFallbackActive) {
            torrentSeekJob?.cancel()
            torrentSeekBufferingTarget = null
            lastManualSeekTargetMs = target
            lastManualSeekAtMs = android.os.SystemClock.elapsedRealtime()
            vlcFallback.seekTo(target)
            currentPosition = target
            resumeAfterTorrentSeek = false
            return
        }
        val hash = activeTorrentHash

        // Only guard and wait for pieces if this is an actively downloading/streaming torrent
        val isActivelyDownloading = hash != null && run {
            val download = cinemaDownloads[hash]
            download != null &&
                (download.status == com.example.ymediaplayer.mycinema.service.TorrentDownloadState.Status.DOWNLOADING ||
                 download.status == com.example.ymediaplayer.mycinema.service.TorrentDownloadState.Status.STREAMING) &&
                download.progress < 0.99f
        }

        if (isActivelyDownloading && hash != null && maxDur > 0L) {
            val frac = (target.toDouble() / maxDur.toDouble()).coerceIn(0.0, 1.0)
            if (!com.example.ymediaplayer.mycinema.service.TorrentEngine.isPieceAvailable(hash, frac)) {
                val current = activePositionMs()
                val isForwardSeek = target > current + 1_500L
                if (isForwardSeek) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    val repeatedTarget = pendingForwardSeekTarget?.let { previous ->
                        kotlin.math.abs(previous - target) <= 5_000L && now - pendingForwardSeekAtMs <= 5_000L
                    } == true
                    if (!repeatedTarget) {
                        pendingForwardSeekTarget = target
                        pendingForwardSeekAtMs = now
                        AppToast.show(
                            context,
                            "This part is not downloaded yet. Tap the progress bar again to start buffering."
                        )
                        return
                    }
                    pendingForwardSeekTarget = null
                    pendingForwardSeekAtMs = 0L
                } else {
                    pendingForwardSeekTarget = null
                    pendingForwardSeekAtMs = 0L
                }
                val sourceUrl = currentUrl
                val shouldResume = if (torrentSeekJob?.isActive == true) resumeAfterTorrentSeek else exoPlayer.playWhenReady
                exoPlayer.pause()
                torrentSeekBufferingTarget = target
                currentPosition = target
                val durSec = if (maxDur > 0) maxDur / 1000L else 6600L
                com.example.ymediaplayer.mycinema.service.TorrentEngine.prioritizeStreamSeek(hash, frac, durSec)
                torrentSeekJob?.cancel()
                resumeAfterTorrentSeek = shouldResume
                torrentSeekJob = coroutineScope.launch {
                    val startWait = System.currentTimeMillis()
                    while (System.currentTimeMillis() - startWait < 15_000L) {
                        if (com.example.ymediaplayer.mycinema.service.TorrentEngine.isSeekBufferReady(hash, frac)) {
                            break
                        }
                        kotlinx.coroutines.delay(150L)
                    }
                    if (currentUrl != sourceUrl) return@launch
                    exoPlayer.seekTo(target)
                    currentPosition = target
                    torrentSeekBufferingTarget = null
                    if (resumeAfterTorrentSeek) VideoPlaybackManager.manualPlay()
                    resumeAfterTorrentSeek = false
                }
                return
            }
        }
        torrentSeekJob?.cancel()
        torrentSeekBufferingTarget = null
        pendingForwardSeekTarget = null
        pendingForwardSeekAtMs = 0L
        lastManualSeekTargetMs = target
        lastManualSeekAtMs = android.os.SystemClock.elapsedRealtime()
        exoPlayer.seekTo(target)
        currentPosition = target
        resumeAfterTorrentSeek = false
    }

    fun seekBy(deltaMs: Long) {
        safeSeek(activePositionMs() + deltaMs)
    }

    val togglePlayPause: () -> Unit = {
        val actuallyPlaying = if (isVlcFallbackActive) {
            vlcFallback.isPlaying.value || isPlaying
        } else {
            isPlaying || exoPlayer.isPlaying || exoPlayer.playWhenReady ||
                (torrentSeekJob?.isActive == true && resumeAfterTorrentSeek)
        }
        if (actuallyPlaying) {
            resumeAfterTorrentSeek = false
            isPlaying = false
            VideoPlaybackManager.manualPause()
            val curPos = activePositionMs()
            val curDur = activeDurationMs()
            if (curPos > 1000L) {
                coroutineScope.launch {
                    withFrameNanos { }
                    captureAndPersistResumeThumbnail(curPos)
                    withContext(Dispatchers.IO) {
                        appPreferences.saveVideoProgress(currentUrl, curPos, curDur)
                        if (cinemaShowId > 0 && cinemaIsSeries && cinemaSeason > 0 && cinemaEpisode > 0) {
                            appPreferences.saveEpisodeProgress(cinemaShowId, cinemaSeason, cinemaEpisode, curPos, curDur)
                        }
                    }
                }
            }
        } else {
            val curPos = activePositionMs()
            val isAtEnd = if (isVlcFallbackActive) {
                vlcFallback.hasEnded.value || (duration > 0L && curPos >= duration - 500L)
            } else {
                exoPlayer.playbackState == Player.STATE_ENDED || (duration > 0L && curPos >= duration - 500L)
            }
            if (isAtEnd) {
                safeSeek(0L)
            }
            isPlaying = true
            if (torrentSeekJob?.isActive == true) {
                resumeAfterTorrentSeek = true
            } else {
                VideoPlaybackManager.manualPlay()
            }
            com.example.ymediaplayer.service.MusicService.pauseMusic()
            try {
                com.example.ymediaplayer.service.VideoPlaybackService.notifyPlayerUpdated()
            } catch (_: Exception) {}
        }
    }

    val playNextVideo: () -> Unit = {
        val nextIndex = com.example.ymediaplayer.player.VideoQueueNavigation.resolveNextIndex(
            currentIndex = currentVideoIndex,
            size = playlistVideos.size,
            repeatMode = latestRepeatMode,
            isShuffleOn = isShuffleOn
        )
        if (nextIndex >= 0) {
            val curPos = activePositionMs()
            if (curPos > 1000L) {
                appPreferences.saveVideoProgress(currentUrl, curPos, activeDurationMs())
            }
            vlcFallback.stopAndReset()
            val nextVideo = playlistVideos[nextIndex]
            currentVideoIndex = nextIndex
            currentUrl = nextVideo.uri.toString()
            videoTitle = nextVideo.title.substringBeforeLast(".")
            VideoPlaybackManager.currentVideoUrl.value = currentUrl
            VideoPlaybackManager.currentVideoTitle.value = videoTitle
            val nextProgress = appPreferences.getVideoStartPosition(nextVideo.uri.toString())
            val isNextCompleted = appPreferences.isCompleted(nextVideo.uri.toString())

            val initialMeta = androidx.media3.common.MediaMetadata.Builder()
                .setTitle(videoTitle)
                .setArtist("Video")
                .build()
            val mItem = androidx.media3.common.MediaItem.Builder()
                .setUri(nextVideo.uri)
                .setMediaMetadata(initialMeta)
                .build()

            if (nextProgress > 3000L && !isNextCompleted) {
                exoPlayer.setMediaItem(mItem, nextProgress)
            } else {
                exoPlayer.setMediaItem(mItem, 0L)
            }
            exoPlayer.prepare()
            VideoPlaybackManager.manualPlay()

            val targetNextUri = nextVideo.uri
            coroutineScope.launch(Dispatchers.IO) {
                val thumbBytes = try {
                    com.example.ymediaplayer.util.MediaArtworkHelper.getVideoThumbnailBytes(context, targetNextUri)
                } catch (_: Throwable) { null }
                if (thumbBytes != null) {
                    withContext(Dispatchers.Main) {
                        if (currentUrl == targetNextUri.toString()) {
                            val enrichedMeta = initialMeta.buildUpon()
                                .setArtworkData(thumbBytes, androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                                .build()
                            val updatedItem = mItem.buildUpon().setMediaMetadata(enrichedMeta).build()
                            val curIdx = exoPlayer.currentMediaItemIndex
                            if (curIdx >= 0 && curIdx < exoPlayer.mediaItemCount) {
                                exoPlayer.replaceMediaItem(curIdx, updatedItem)
                            }
                        }
                    }
                }
            }
        }
    }

    val playPreviousVideo: () -> Unit = {
        val prevIndex = com.example.ymediaplayer.player.VideoQueueNavigation.resolvePreviousIndex(
            currentIndex = currentVideoIndex,
            size = playlistVideos.size,
            repeatMode = latestRepeatMode
        )
        if (prevIndex >= 0) {
            val curPos = activePositionMs()
            if (curPos > 1000L) {
                appPreferences.saveVideoProgress(currentUrl, curPos, activeDurationMs())
            }
            vlcFallback.stopAndReset()
            val prevVideo = playlistVideos[prevIndex]
            currentVideoIndex = prevIndex
            currentUrl = prevVideo.uri.toString()
            videoTitle = prevVideo.title.substringBeforeLast(".")
            VideoPlaybackManager.currentVideoUrl.value = currentUrl
            VideoPlaybackManager.currentVideoTitle.value = videoTitle
            val prevProgress = appPreferences.getVideoStartPosition(prevVideo.uri.toString())
            val isPrevCompleted = appPreferences.isCompleted(prevVideo.uri.toString())

            val initialPrevMeta = androidx.media3.common.MediaMetadata.Builder()
                .setTitle(videoTitle)
                .setArtist("Video")
                .build()
            val mItem = androidx.media3.common.MediaItem.Builder()
                .setUri(prevVideo.uri)
                .setMediaMetadata(initialPrevMeta)
                .build()

            if (prevProgress > 3000L && !isPrevCompleted) {
                exoPlayer.setMediaItem(mItem, prevProgress)
            } else {
                exoPlayer.setMediaItem(mItem, 0L)
            }
            exoPlayer.prepare()
            VideoPlaybackManager.manualPlay()

            val targetPrevUri = prevVideo.uri
            coroutineScope.launch(Dispatchers.IO) {
                val thumbBytes = try {
                    com.example.ymediaplayer.util.MediaArtworkHelper.getVideoThumbnailBytes(context, targetPrevUri)
                } catch (_: Throwable) { null }
                if (thumbBytes != null) {
                    withContext(Dispatchers.Main) {
                        if (currentUrl == targetPrevUri.toString()) {
                            val enrichedMeta = initialPrevMeta.buildUpon()
                                .setArtworkData(thumbBytes, androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                                .build()
                            val updatedItem = mItem.buildUpon().setMediaMetadata(enrichedMeta).build()
                            val curIdx = exoPlayer.currentMediaItemIndex
                            if (curIdx >= 0 && curIdx < exoPlayer.mediaItemCount) {
                                exoPlayer.replaceMediaItem(curIdx, updatedItem)
                            }
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(playNextVideo, playPreviousVideo) {
        VideoPlaybackManager.onPlayNextAction = playNextVideo
        VideoPlaybackManager.onPlayPrevAction = playPreviousVideo
        onDispose {
            VideoPlaybackManager.onPlayNextAction = null
            VideoPlaybackManager.onPlayPrevAction = null
        }
    }

    val toggleMute: () -> Unit = {
        isMuted = !isMuted
        exoPlayer.volume = if (isMuted) 0f else 1f
        if (isVlcFallbackActive) {
            vlcFallback.setMuted(isMuted)
        }
        appPreferences.setPlayerMuted(isMuted)
        if (!isMuted) {
            volumePct = (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()).coerceIn(0.05f, 1f)
        }
        showVolumeBar = true
        volumeTouchTrigger = System.currentTimeMillis()
    }

    val cycleResizeMode: () -> Unit = {
        view.performHaptic(HapticType.LIGHT)
        if (abs(videoZoomScale - 1f) > 0.01f || abs(videoPanX) > 1f || abs(videoPanY) > 1f) {
            videoZoomScale = 1f
            videoPanX = 0f
            videoPanY = 0f
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            zoomHUDText = "100%"
            showZoomHUD = true
        } else {
            resizeMode = when (resizeMode) {
                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            val label = when (resizeMode) {
                AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Original (Fit)"
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Crop / Zoom"
                AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch (Fill)"
                AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH -> "100%"
                else -> "Original (Fit)"
            }
            zoomHUDText = label
            showZoomHUD = true
        }
    }

    // ─── Video Ratio & Orientation Detection ──────────────────────────────────
    val initialCachedDim = remember(currentUrl) {
        VideoPlaybackManager.videoWidth.value.takeIf { it > 0 }?.let { w ->
            Pair(w, VideoPlaybackManager.videoHeight.value)
        } ?: VideoRepository.getCachedVideoDimensions(currentUrl)
    }
    var videoWidth by remember(currentUrl) { mutableIntStateOf(initialCachedDim?.first ?: 0) }
    var videoHeight by remember(currentUrl) { mutableIntStateOf(initialCachedDim?.second ?: 0) }
    val isVerticalVideo = remember(videoWidth, videoHeight) {
        videoHeight > 0 && videoWidth > 0 && videoHeight > videoWidth
    }
    var resolvedFileSize by remember(currentUrl) { mutableLongStateOf(0L) }
    var retrievedFps by remember(currentUrl) { mutableFloatStateOf(0f) }

    val playlistItemSize = remember(playlistVideos, currentVideoIndex, currentUrl) {
        playlistVideos.getOrNull(currentVideoIndex)?.size?.takeIf { it > 0L }
            ?: playlistVideos.firstOrNull {
                it.uri.toString() == currentUrl || it.uri.toString().removePrefix("file://") == currentUrl.removePrefix("file://")
            }?.size?.takeIf { it > 0L }
            ?: 0L
    }
    val torrentItemSize = activeTorrentHash?.let { cinemaDownloads[it]?.totalBytes }?.takeIf { it > 0L } ?: 0L
    val effectiveFileSize = when {
        playlistItemSize > 0L -> playlistItemSize
        resolvedFileSize > 0L -> resolvedFileSize
        torrentItemSize > 0L -> torrentItemSize
        else -> 0L
    }
    val effectiveFps = remember(currentVideoFormat, exoPlayer, retrievedFps) {
        currentVideoFormat?.frameRate?.takeIf { it > 0f }
            ?: exoPlayer.videoFormat?.frameRate?.takeIf { it > 0f }
            ?: retrievedFps.takeIf { it > 0f }
            ?: 0f
    }
    val resolutionBadge = remember(videoWidth, videoHeight, effectiveFps, effectiveFileSize) {
        VideoZoomMath.formatVideoSpecLine(
            width = videoWidth,
            height = videoHeight,
            frameRate = effectiveFps,
            fileSizeBytes = effectiveFileSize
        )
    }
    val observedPlaybackRefreshRate = rememberObservedUiRefreshRate(
        videoFps = effectiveFps,
        playbackSpeed = playbackSpeed
    )
    DisposableEffect(playerView, effectiveFps, playbackSpeed) {
        val sv = playerView.videoSurfaceView as? android.view.SurfaceView
        if (sv == null) {
            onDispose {}
        } else {
            sv.holder.surface?.takeIf { it.isValid }?.let { surface ->
                DisplayRefreshRateHelper.applyVideoSurfaceFrameRate(surface, effectiveFps, playbackSpeed)
            }
            val callback = object : android.view.SurfaceHolder.Callback {
                override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                    DisplayRefreshRateHelper.applyVideoSurfaceFrameRate(holder.surface, effectiveFps, playbackSpeed)
                }
                override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {}
                override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {}
            }
            sv.holder.addCallback(callback)
            onDispose { sv.holder.removeCallback(callback) }
        }
    }

    // Extract video dimensions, FPS fallback, and file size asynchronously off main thread
    LaunchedEffect(currentUrl) {
        withContext(Dispatchers.IO) {
            try {
                if (currentUrl.startsWith("content://")) {
                    val uri = android.net.Uri.parse(currentUrl)
                    context.contentResolver.query(
                        uri,
                        arrayOf(MediaStore.Video.Media.SIZE, android.provider.OpenableColumns.SIZE),
                        null, null, null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val sizeIdx = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                            val openableIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                            val sz = when {
                                sizeIdx >= 0 && !cursor.isNull(sizeIdx) -> cursor.getLong(sizeIdx)
                                openableIdx >= 0 && !cursor.isNull(openableIdx) -> cursor.getLong(openableIdx)
                                else -> 0L
                            }
                            if (sz > 0L) resolvedFileSize = sz
                        }
                    }
                } else if (currentUrl.startsWith("file://") || currentUrl.startsWith("/")) {
                    val file = java.io.File(if (currentUrl.startsWith("file://")) android.net.Uri.parse(currentUrl).path.orEmpty() else currentUrl)
                    if (file.exists()) {
                        val sz = file.length()
                        if (sz > 0L) resolvedFileSize = sz
                    }
                }
            } catch (_: Exception) {}

            try {
                val isLocalOrLoopback = currentUrl.startsWith("content://") ||
                    currentUrl.startsWith("file://") ||
                    currentUrl.startsWith("/") ||
                    currentUrl.startsWith("http://127.0.0.1") ||
                    currentUrl.startsWith("http://localhost")
                if (!isLocalOrLoopback) return@withContext
                val isStreamingSparseFile = streamTorrentHash != null ||
                    com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(currentUrl) != null
                if (isStreamingSparseFile) return@withContext

                val r = android.media.MediaMetadataRetriever()
                try {
                    if (currentUrl.startsWith("content://")) {
                        r.setDataSource(context, android.net.Uri.parse(currentUrl))
                    } else if (currentUrl.startsWith("file://")) {
                        r.setDataSource(android.net.Uri.parse(currentUrl).path)
                    } else {
                        r.setDataSource(currentUrl)
                    }
                    val wStr = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    val hStr = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    val rotStr = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    val captureFps = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                    val calculatedFps = if ((captureFps == null || captureFps <= 0f) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val frames = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toDoubleOrNull()
                        val durMs = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toDoubleOrNull()
                        if (frames != null && durMs != null && frames > 0.0 && durMs > 0.0) {
                            (frames * 1000.0 / durMs).toFloat()
                        } else 0f
                    } else {
                        captureFps ?: 0f
                    }
                    val rawW = wStr?.toIntOrNull() ?: 0
                    val rawH = hStr?.toIntOrNull() ?: 0
                    val rot = rotStr?.toIntOrNull() ?: 0
                    val effectiveW = if (rot == 90 || rot == 270) rawH else rawW
                    val effectiveH = if (rot == 90 || rot == 270) rawW else rawH
                    if (effectiveW > 0 && effectiveH > 0) {
                        VideoRepository.cacheVideoDimensions(currentUrl, effectiveW, effectiveH)
                        videoWidth = effectiveW
                        videoHeight = effectiveH
                    }
                    var finalFps = calculatedFps
                    if (finalFps <= 0f) {
                        finalFps = extractAccurateFrameRate(context, currentUrl)
                    }
                    if (finalFps > 0f && finalFps <= 240f) {
                        retrievedFps = finalFps
                    }
                } finally { runCatching { r.release() } }
            } catch (_: Exception) {}
        }
    }

    // Also update from ExoPlayer decoded video size
    DisposableEffect(exoPlayer) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                val rot = videoSize.unappliedRotationDegrees
                val rawW = videoSize.width
                val rawH = videoSize.height
                val effectiveW = if (rot == 90 || rot == 270) rawH else rawW
                val effectiveH = if (rot == 90 || rot == 270) rawW else rawH
                if (effectiveW > 0 && effectiveH > 0) {
                    videoWidth = effectiveW
                    videoHeight = effectiveH
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    appPreferences.markCompleted(currentUrl, true)
                    val endDur = exoPlayer.duration.coerceAtLeast(0L)
                    val endPos = if (endDur > 0L) endDur else exoPlayer.currentPosition.coerceAtLeast(0L)
                    if (cinemaShowId > 0 && cinemaIsSeries && cinemaSeason > 0 && cinemaEpisode > 0 && endPos > 0L) {
                        appPreferences.saveEpisodeProgress(cinemaShowId, cinemaSeason, cinemaEpisode, endPos, endDur)
                    }
                    isPlaying = false
                    val curRepeat = latestRepeatMode
                    if (curRepeat == Player.REPEAT_MODE_ONE && !VideoPlaybackManager.isManuallyPaused) {
                        exoPlayer.seekTo(0)
                        VideoPlaybackManager.manualPlay()
                    } else if ((latestIsAutoPlayEnabled || curRepeat == Player.REPEAT_MODE_ALL) && !VideoPlaybackManager.isManuallyPaused) {
                        if (playlistVideos.isNotEmpty()) {
                            val isLast = currentVideoIndex >= playlistVideos.size - 1
                            if (!isLast || curRepeat == Player.REPEAT_MODE_ALL) {
                                playNextVideo()
                            } else {
                                showControls = true
                            }
                        } else if (curRepeat == Player.REPEAT_MODE_ALL) {
                            exoPlayer.seekTo(0)
                            VideoPlaybackManager.manualPlay()
                        } else {
                            showControls = true
                        }
                    } else {
                        showControls = true
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                VideoPlaybackManager.isPlaying.value = playing
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    isPlaying = false
                    VideoPlaybackManager.isPlaying.value = false
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    // ─── Fluid 4-Direction Sensor Rotation (Up, Down, Left, Right) ──────────
    var manualOrientationOverride by remember { mutableStateOf<VideoOrientationPolicy.ManualOrientation?>(null) }
    var overrideAnchorQuadrant by remember { mutableIntStateOf(VideoOrientationPolicy.QUADRANT_UNKNOWN) }
    var lastPhysicalQuadrant by remember { mutableIntStateOf(VideoOrientationPolicy.QUADRANT_UNKNOWN) }

    val orientationEventListener = remember(context) {
        object : android.view.OrientationEventListener(context, android.hardware.SensorManager.SENSOR_DELAY_UI) {
            override fun onOrientationChanged(orientation: Int) {
                val quadrant = VideoOrientationPolicy.quadrantForDegrees(orientation)
                if (quadrant == VideoOrientationPolicy.QUADRANT_UNKNOWN) return
                lastPhysicalQuadrant = quadrant

                val currentOverride = manualOrientationOverride
                if (currentOverride != null) {
                    val (nextOverride, updatedAnchor) = VideoOrientationPolicy.updateManualOverrideOnSensor(
                        manualOverride = currentOverride,
                        anchorQuadrant = overrideAnchorQuadrant,
                        sensorQuadrant = quadrant
                    )
                    overrideAnchorQuadrant = updatedAnchor
                    if (nextOverride != currentOverride) {
                        manualOrientationOverride = nextOverride
                    }
                }
            }
        }
    }

    val requestedPlayerOrientation = VideoOrientationPolicy.resolveRequestedOrientation(
        isLocked = isLocked,
        manualOverride = manualOrientationOverride
    )
    LaunchedEffect(activity, requestedPlayerOrientation) {
        val act = activity ?: return@LaunchedEffect
        if (act.requestedOrientation != requestedPlayerOrientation) {
            act.requestedOrientation = requestedPlayerOrientation
        }
    }

    val insetsController = remember(activity) {
        activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val prevRotationAnimation = window?.attributes?.rotationAnimation
        if (window != null) {
            window.attributes = window.attributes.apply {
                // Standard smooth hardware rotation animation across all 4 directions without stall/cut
                rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_ROTATE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
        }
        insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        if (orientationEventListener.canDetectOrientation()) {
            orientationEventListener.enable()
        }
        onDispose {
            orientationEventListener.disable()
            activity?.requestedOrientation = if (activity is VideoPlayerActivity) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                VideoOrientationPolicy.resolveAppScreenOrientation(appPreferences.isAppLandscapeOrientationEnabled())
            }
            if (window != null && prevRotationAnimation != null) {
                window.attributes = window.attributes.apply {
                    rotationAnimation = prevRotationAnimation
                }
            }
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            val lp = activity?.window?.attributes
            if (lp != null && lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                activity?.window?.attributes = lp
            }
        }
    }

    // ─── PiP Subtitle Hiding: Completely suppress subtitles in PiP mode ────────
    LaunchedEffect(isInPiP) {
        if (isInPiP) {
            playerView.subtitleView?.visibility = android.view.View.GONE
            playerView.subtitleView?.setCues(emptyList())
            playerView.subtitleView?.alpha = 0f
        } else {
            playerView.subtitleView?.visibility = android.view.View.VISIBLE
            playerView.subtitleView?.alpha = 1f
        }
    }

    // ─── PiP Callback (Subtitle disable/restore + remote actions) ──────────────
    DisposableEffect(componentActivity, exoPlayer, playerView) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPiP = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                // Entering PiP: physically hide subtitle view, clear cues, and disable text tracks
                playerView.subtitleView?.visibility = android.view.View.GONE
                playerView.subtitleView?.setCues(emptyList())
                playerView.subtitleView?.alpha = 0f
                prePipSubtitlesDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                prePipSubtitleFlags = exoPlayer.trackSelectionParameters.ignoredTextSelectionFlags
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            } else {
                // Exiting PiP: restore subtitle view and state
                playerView.subtitleView?.visibility = android.view.View.VISIBLE
                playerView.subtitleView?.alpha = 1f
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, prePipSubtitlesDisabled)
                    .build()
                if (prePipSubtitleFlags >= 0) {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setIgnoredTextSelectionFlags(prePipSubtitleFlags)
                        .build()
                    prePipSubtitleFlags = -1
                }
            }
        }
        componentActivity?.addOnPictureInPictureModeChangedListener(listener)

        // PiP remote action receiver
        val pipReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    ACTION_PIP_PLAY_PAUSE -> {
                        togglePlayPause()
                    }
                    ACTION_PIP_PREV -> {
                        playPreviousVideo()
                    }
                    ACTION_PIP_NEXT -> {
                        playNextVideo()
                    }
                    ACTION_PIP_BG_PLAY -> {
                        setBackgroundAudioEnabled(true)
                        try {
                            activity?.moveTaskToBack(true)
                        } catch (_: Exception) {}
                    }
                    ACTION_PIP_REWIND -> {
                        safeSeek((activePositionMs() - 10000L).coerceAtLeast(0L))
                    }
                    ACTION_PIP_FORWARD -> {
                        val maxDur = activeDurationMs()
                        val target = if (maxDur > 0L) (activePositionMs() + 10000L).coerceAtMost(maxDur) else (activePositionMs() + 10000L)
                        safeSeek(target)
                    }
                }
            }
        }
        val pipFilter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_PREV)
            addAction(ACTION_PIP_NEXT)
            addAction(ACTION_PIP_BG_PLAY)
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_FORWARD)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            pipReceiver,
            pipFilter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        onDispose {
            componentActivity?.removeOnPictureInPictureModeChangedListener(listener)
            try { context.unregisterReceiver(pipReceiver) } catch (_: Exception) {}
        }
    }

    // ─── PiP Params Builder (clamped aspect ratio, remote actions, auto-enter) ─
    val buildPipParams = remember(exoPlayer, videoWidth, videoHeight, isPlaying, isVerticalVideo, currentVideoIndex, playlistVideos, currentUrl) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    val vs = exoPlayer.videoSize
                    val rot = vs.unappliedRotationDegrees
                    val exoW = if (rot == 90 || rot == 270) vs.height else vs.width
                    val exoH = if (rot == 90 || rot == 270) vs.width else vs.height
                    val aspectW = if (videoWidth > 0) videoWidth else (exoW.takeIf { it > 0 } ?: (if (isVerticalVideo) 9 else 16))
                    val aspectH = if (videoHeight > 0) videoHeight else (exoH.takeIf { it > 0 } ?: (if (isVerticalVideo) 16 else 9))
                    val rawRatio = aspectW.toFloat() / aspectH.toFloat()
                    val clampedRatio = rawRatio.coerceIn(0.41841f, 2.39f)
                    val rational = if (clampedRatio < 1f) {
                        android.util.Rational((clampedRatio * 10000).toInt(), 10000)
                    } else {
                        android.util.Rational(10000, (10000 / clampedRatio).toInt())
                    }

                    val prevPendingIntent = PendingIntent.getBroadcast(
                        context, 201,
                        Intent(ACTION_PIP_PREV).setPackage(context.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val playPausePendingIntent = PendingIntent.getBroadcast(
                        context, 202,
                        Intent(ACTION_PIP_PLAY_PAUSE).setPackage(context.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val nextPendingIntent = PendingIntent.getBroadcast(
                        context, 203,
                        Intent(ACTION_PIP_NEXT).setPackage(context.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val bgPlayPendingIntent = PendingIntent.getBroadcast(
                        context, 204,
                        Intent(ACTION_PIP_BG_PLAY).setPackage(context.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val canPrev = playlistVideos.isNotEmpty() && currentVideoIndex > 0
                    val canNext = playlistVideos.isNotEmpty() && currentVideoIndex < playlistVideos.size - 1

                    val prevAction = android.app.RemoteAction(
                        android.graphics.drawable.Icon.createWithResource(context, android.R.drawable.ic_media_previous),
                        "Previous",
                        "Play previous video",
                        prevPendingIntent
                    ).apply { isEnabled = canPrev }

                    val playPauseAction = android.app.RemoteAction(
                        android.graphics.drawable.Icon.createWithResource(
                            context,
                            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                        ),
                        if (isPlaying) "Pause" else "Play",
                        if (isPlaying) "Pause playback" else "Resume playback",
                        playPausePendingIntent
                    )

                    val nextAction = android.app.RemoteAction(
                        android.graphics.drawable.Icon.createWithResource(context, android.R.drawable.ic_media_next),
                        "Next",
                        "Play next video",
                        nextPendingIntent
                    ).apply { isEnabled = canNext }

                    val bgPlayAction = android.app.RemoteAction(
                        android.graphics.drawable.Icon.createWithResource(context, com.example.ymediaplayer.R.drawable.ic_pip_bg_play),
                        "BG Play",
                        "Play in background",
                        bgPlayPendingIntent
                    )

                    val maxAllowed = try {
                        activity?.maxNumPictureInPictureActions ?: 3
                    } catch (_: Exception) { 3 }

                    val actionsList = mutableListOf<android.app.RemoteAction>()
                    if (maxAllowed >= 4) {
                        if (canPrev) actionsList.add(prevAction)
                        actionsList.add(playPauseAction)
                        if (canNext) actionsList.add(nextAction)
                        actionsList.add(bgPlayAction)
                    } else if (maxAllowed == 3) {
                        if (canPrev && canNext) {
                            actionsList.add(prevAction)
                            actionsList.add(playPauseAction)
                            actionsList.add(nextAction)
                        } else if (canPrev) {
                            actionsList.add(prevAction)
                            actionsList.add(playPauseAction)
                            actionsList.add(bgPlayAction)
                        } else if (canNext) {
                            actionsList.add(bgPlayAction)
                            actionsList.add(playPauseAction)
                            actionsList.add(nextAction)
                        } else {
                            actionsList.add(bgPlayAction)
                            actionsList.add(playPauseAction)
                        }
                    } else {
                        actionsList.add(playPauseAction)
                    }

                    val paramsBuilder = android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(rational)
                        .setActions(actionsList.take(maxAllowed))

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        paramsBuilder.setAutoEnterEnabled(appPreferences.isAutoPipEnabled())
                        paramsBuilder.setSeamlessResizeEnabled(true)
                    }

                    try {
                        val rect = android.graphics.Rect()
                        playerView.getGlobalVisibleRect(rect)
                        if (!rect.isEmpty) {
                            paramsBuilder.setSourceRectHint(rect)
                        }
                    } catch (_: Exception) {}

                    paramsBuilder.build()
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        }
    }

    // Proactively set PiP params so auto-enter & mini controls are pre-registered
    LaunchedEffect(videoWidth, videoHeight, isPlaying, isVerticalVideo, currentVideoIndex, currentUrl) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val act = activity ?: return@LaunchedEffect
            val params = buildPipParams()
            if (params != null) {
                try {
                    act.setPictureInPictureParams(params)
                } catch (_: Exception) {}
            }
        }
    }

    // Connect to onUserLeaveHintListener so pressing Home button enters PiP on all Android versions
    DisposableEffect(exoPlayer, isPlaying, buildPipParams) {
        val leaveHintHandler = {
            if (appPreferences.isAutoPipEnabled() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val act = activity
                if (act != null && !act.isInPictureInPictureMode) {
                    try {
                        playerView.subtitleView?.visibility = android.view.View.GONE
                        playerView.subtitleView?.setCues(emptyList())
                        playerView.subtitleView?.alpha = 0f
                        val params = buildPipParams()
                        if (params != null) {
                            act.enterPictureInPictureMode(params)
                        } else {
                            @Suppress("DEPRECATION")
                            act.enterPictureInPictureMode()
                        }
                    } catch (_: Exception) {}
                }
            }
        }
        if (activity is MainActivity) {
            MainActivity.onUserLeaveHintListener = leaveHintHandler
        } else {
            VideoPlayerActivity.onUserLeaveHintListener = leaveHintHandler
        }
        onDispose {
            if (activity is MainActivity) {
                if (MainActivity.onUserLeaveHintListener === leaveHintHandler) {
                    MainActivity.onUserLeaveHintListener = null
                }
            } else if (VideoPlayerActivity.onUserLeaveHintListener === leaveHintHandler) {
                VideoPlayerActivity.onUserLeaveHintListener = null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    activity?.setPictureInPictureParams(
                        android.app.PictureInPictureParams.Builder()
                            .setAutoEnterEnabled(false)
                            .build()
                    )
                } catch (_: Exception) {}
            }
        }
    }

    val enterPiP: () -> Unit = {
        view.performHaptic(HapticType.MEDIUM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                playerView.subtitleView?.visibility = android.view.View.GONE
                playerView.subtitleView?.setCues(emptyList())
                playerView.subtitleView?.alpha = 0f
                val params = buildPipParams()
                if (params != null) {
                    activity?.enterPictureInPictureMode(params)
                } else {
                    @Suppress("DEPRECATION")
                    activity?.enterPictureInPictureMode()
                }
            } catch (e: Exception) {
                AppToast.show(context, "Could not enter Picture-in-Picture")
            }
        } else {
            AppToast.show(context, "Picture-in-Picture requires Android 8.0+")
        }
    }

    // Live growing-download monitor: if playback reaches the downloaded frontier while a browser
    // download is paused/slow, automatically resume when new bytes arrive or the file finalizes.
    LaunchedEffect(currentUrl, streamTorrentHash, exoPlayer) {
        if (streamTorrentHash != null || currentUrl.isBlank()) return@LaunchedEffect
        val parsedUri = runCatching {
            if (currentUrl.startsWith("/")) android.net.Uri.fromFile(java.io.File(currentUrl))
            else android.net.Uri.parse(currentUrl)
        }.getOrNull() ?: return@LaunchedEffect
        val rawPath = com.example.ymediaplayer.player.GrowingDownloadHelper.resolveLocalFilePath(context, parsedUri)
            ?: return@LaunchedEffect
        val isActiveOrTemp = com.example.ymediaplayer.data.ActiveDownloadScanner.hasActiveDownloadNaming(rawPath) ||
            com.example.ymediaplayer.player.GrowingDownloadHelper.shouldUseGrowingDataSource(context, parsedUri)
        if (!isActiveOrTemp) return@LaunchedEffect

        var sizeAtEnded = -1L
        var positionAtEnded = 0L
        while (isActive) {
            delay(1_000L)
            val resolvedFile = withContext(Dispatchers.IO) {
                com.example.ymediaplayer.data.ActiveDownloadScanner.resolveCurrentOrFinalizedFile(rawPath)
            }
            if (!resolvedFile.exists()) continue

            val currentFileLen = resolvedFile.length()
            val stateEnded = !isVlcFallbackActive && exoPlayer.playbackState == Player.STATE_ENDED
            if (stateEnded) {
                if (sizeAtEnded < 0L) {
                    sizeAtEnded = currentFileLen
                    positionAtEnded = exoPlayer.currentPosition.coerceAtLeast(0L)
                } else if (currentFileLen > sizeAtEnded && !VideoPlaybackManager.isManuallyPaused) {
                    val resumePos = positionAtEnded
                    sizeAtEnded = -1L
                    val meta = exoPlayer.currentMediaItem?.mediaMetadata
                        ?: androidx.media3.common.MediaMetadata.Builder().setTitle(videoTitle).build()
                    val targetUri = android.net.Uri.fromFile(resolvedFile)
                    val refreshedItem = androidx.media3.common.MediaItem.Builder()
                        .setUri(targetUri)
                        .setMediaMetadata(meta)
                        .build()
                    exoPlayer.setMediaItem(refreshedItem, resumePos)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    VideoPlaybackManager.manualPlay()
                    showQuickHUD(
                        "Continuing playback",
                        "New downloaded video data ready",
                        Icons.Rounded.PlayArrow
                    )
                }
            } else {
                sizeAtEnded = -1L
            }
        }
    }

    // Piece maps cross the native boundary for every piece. Keep this work off the frame loop.
    LaunchedEffect(activeTorrentHash, currentUrl) {
        val hash = activeTorrentHash
        if (hash == null) {
            downloadedRanges = emptyList()
            return@LaunchedEffect
        }
        var timeFraction: ((Long) -> Float)? = null
        var indexAttempts = 0
        while (isActive) {
            val tryIndex = timeFraction == null && duration > 0 && (indexAttempts < 3 || indexAttempts % 20 == 0)
            downloadedRanges = withContext(Dispatchers.IO) {
                val state = TorrentEngine.downloads.value[hash]
                val downloading = state != null && state.status != TorrentDownloadState.Status.FINISHED &&
                    state.status != TorrentDownloadState.Status.ERROR
                if (!downloading) return@withContext emptyList()
                if (timeFraction == null && duration > 0) indexAttempts++
                if (tryIndex) {
                    val index = TorrentScreenshotSampler.downloadedSeekMap(context, hash)
                    if (index != null) {
                        val cache = android.util.LruCache<Long, Float>(2048)
                        timeFraction = { offset ->
                            cache.get(offset) ?: run {
                                val time = TorrentScreenshotSampler.firstTimeAtOffset(index, offset)
                                (time.toDouble() / index.durationUs).toFloat().also { cache.put(offset, it) }
                            }
                        }
                    }
                }
                TorrentEngine.getDownloadedRanges(hash, timeFraction)
            }
            delay(500)
        }
    }

    // ─── Progress Loop & A-B Looping Check (lifecycle-gated, avoids 62Hz root recomposition) ──
    val playerLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(exoPlayer, isVlcFallbackActive, loopStartMs, loopEndMs, showControls, playerLifecycle) {
        var lastHandledVlcEnd = false
        playerLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (isActive) {
                val isPlayingNow = if (isVlcFallbackActive) vlcFallback.isPlaying.value else exoPlayer.isPlaying
                isPlaying = isPlayingNow
                if (!isDraggingSeek) {
                    val rawPos = torrentSeekBufferingTarget ?: activePositionMs()
                    val nowElapsed = android.os.SystemClock.elapsedRealtime()
                    val withinSettleWindow = (nowElapsed - lastManualSeekAtMs) < 550L
                    val targetSettled = kotlin.math.abs(rawPos - lastManualSeekTargetMs) < 2_500L
                    currentPosition = if (withinSettleWindow && !targetSettled && torrentSeekBufferingTarget == null) {
                        lastManualSeekTargetMs
                    } else {
                        if (targetSettled) {
                            lastManualSeekAtMs = 0L
                        }
                        rawPos
                    }
                    duration = activeDurationMs()
                }
                if (isVlcFallbackActive) {
                    val ended = vlcFallback.hasEnded.value
                    if (ended && !lastHandledVlcEnd) {
                        lastHandledVlcEnd = true
                        appPreferences.markCompleted(currentUrl, true)
                        val curRepeat = latestRepeatMode
                        if (curRepeat == Player.REPEAT_MODE_ONE && !VideoPlaybackManager.isManuallyPaused) {
                            vlcFallback.seekTo(0L)
                            vlcFallback.play()
                        } else if ((latestIsAutoPlayEnabled || curRepeat == Player.REPEAT_MODE_ALL) && !VideoPlaybackManager.isManuallyPaused && playlistVideos.isNotEmpty()) {
                            val isLast = currentVideoIndex >= playlistVideos.size - 1
                            if (!isLast || curRepeat == Player.REPEAT_MODE_ALL) {
                                playNextVideo()
                            } else {
                                showControls = true
                            }
                        } else if (curRepeat == Player.REPEAT_MODE_ALL && !VideoPlaybackManager.isManuallyPaused) {
                            vlcFallback.seekTo(0L)
                            vlcFallback.play()
                        } else {
                            showControls = true
                        }
                    } else if (!ended) {
                        lastHandledVlcEnd = false
                    }
                }
                val lStart = loopStartMs
                val lEnd = loopEndMs
                if (lStart != null && lEnd != null && lEnd > lStart && currentPosition >= lEnd) {
                    safeSeek(lStart)
                }
                val pollDelay = when {
                    lStart != null && lEnd != null -> 40.milliseconds
                    isPlayingNow && showControls -> 150.milliseconds
                    else -> 500.milliseconds
                }
                delay(pollDelay)
            }
        }
    }

    // ─── Periodic Progress Auto-Save (Every 4s while playing) ─────────────────
    LaunchedEffect(currentUrl, cinemaShowId, cinemaSeason, cinemaEpisode, isVlcFallbackActive) {
        while (true) {
            delay(4000.milliseconds)
            val activelyPlaying = if (isVlcFallbackActive) vlcFallback.isPlaying.value else exoPlayer.isPlaying
            if (activelyPlaying) {
                val pos = activePositionMs()
                val dur = activeDurationMs()
                if (pos > 1000L) {
                    appPreferences.saveVideoProgress(currentUrl, pos, dur)
                    if (cinemaShowId > 0 && cinemaIsSeries && cinemaSeason > 0 && cinemaEpisode > 0) {
                        appPreferences.saveEpisodeProgress(cinemaShowId, cinemaSeason, cinemaEpisode, pos, dur)
                    }
                    if (streamTorrentHash != null || cinemaShowId > 0) {
                        val historyList = appPreferences.getCinemaWatchHistory()
                        val existing = if (cinemaShowId > 0) {
                            historyList.find { it.id == cinemaShowId && it.isSeries == cinemaIsSeries }
                        } else {
                            val cleanStreamTitle = streamTitle.replace(Regex("""\s+[Ss]\d{1,2}[Ee]\d{1,3}$"""), "").trim()
                            historyList.find {
                                it.title.equals(cleanStreamTitle, ignoreCase = true) ||
                                it.title.equals(streamTitle, ignoreCase = true) ||
                                it.title.equals(videoTitle, ignoreCase = true)
                            }
                        }
                        if (existing != null) {
                            appPreferences.saveCinemaWatchHistory(
                                id = existing.id,
                                title = existing.title,
                                posterUrl = existing.posterUrl ?: streamPosterUrl,
                                isSeries = existing.isSeries,
                                year = existing.year,
                                progressMs = pos,
                                durationMs = dur
                            )
                        }
                    }
                }
            }
        }
    }

    // ─── Auto-hide Controls (Stay visible while touching, dragging, dialogs open, or paused) ──
    val isAnySheetOrMenuOpen = showHapticTuning || showSubtitleTools || showAmbientSettings || modePicker != null || showPlaylistSheet ||
            showSettingsOverlay ||
            isMoreExpanded ||
            showDeleteConfirmDialog ||
            showSpeedSheet ||
            showSleepTimerSheet ||
            showAudioTrackSheet ||
            showSubtitleSheet ||
            showThemePickerSheet ||
            showVideoInfoSheet ||
            showRewindJumpMenu ||
            showForwardJumpMenu

    val isControlsBusy = isDraggingSeek || isTouchingControls ||
            isAnySheetOrMenuOpen

    val autoHideTimeoutMs = remember { appPreferences.getControlsAutoHideTimeoutMs() }

    val windowFocusEvent by VideoPlaybackManager.windowFocusEvent
    LaunchedEffect(windowFocusEvent) {
        if (windowFocusEvent > 0L) {
            isDraggingSeek = false
            centerSeekText = null
            centerSeekIcon = null
            isSpeedHolding = false
            showBrightnessBar = false
            showVolumeBar = false
            activeGestureMode = PlayerGestureMode.NONE
            isTouchingControls = false
            controlsInteractionTimestamp = System.currentTimeMillis()
            if (isAutoBrightness) {
                val lp = activity?.window?.attributes
                if (lp != null && lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    activity?.window?.attributes = lp
                }
                brightnessPct = getSystemBrightness(context)
            }
            if (isLandscape || isVerticalVideo) {
                insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController?.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(
        showControls,
        isPlaying,
        isLocked,
        isControlsBusy,
        controlsInteractionTimestamp
    ) {
        if (isLocked || !showControls || isControlsBusy || !isPlaying) {
            return@LaunchedEffect
        }
        val timeout = if (autoHideTimeoutMs > 0L) autoHideTimeoutMs else 3000L
        delay(timeout.milliseconds)
        isQuickActionsExpanded = false
        isMoreExpanded = false
        showControls = false
    }

    LaunchedEffect(showControls) {
        if (!showControls) {
            isMoreExpanded = false
        }
    }

    // ─── Auto-hide Vertical Gesture Bars (2s auto-dismiss after touch removal) ──
    LaunchedEffect(brightnessTouchTrigger, isBrightnessBarInteracting) {
        if (!isBrightnessBarInteracting && brightnessTouchTrigger > 0L) {
            delay(2000L)
            showBrightnessBar = false
        }
    }

    LaunchedEffect(volumeTouchTrigger, isVolumeBarInteracting) {
        if (!isVolumeBarInteracting && volumeTouchTrigger > 0L) {
            delay(2000L)
            showVolumeBar = false
        }
    }

    // ─── Reset Double Tap Feedback ────────────────────────────────────────────
    LaunchedEffect(doubleTapSeekSeconds) {
        if (doubleTapSeekSeconds > 0) {
            delay(800.milliseconds)
            doubleTapSeekSeconds = 0
        }
    }

    LaunchedEffect(doubleTapRipples) {
        if (doubleTapRipples.isNotEmpty()) {
            delay(560.milliseconds)
            doubleTapRipples = emptyList()
        }
    }

    LaunchedEffect(centerDoubleTapKey) {
        if (centerDoubleTapKey > 0L) {
            delay(750.milliseconds)
            centerDoubleTapPlayPause = null
        }
    }

    var isAppInBackground by remember { mutableStateOf(false) }

    // ─── Lifecycle Handling ───────────────────────────────────────────────────
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    previewOriginal = false
                    if (isSpeedHolding) {
                        isSpeedHolding = false
                        val restoreSpeed = if (preHoldSpeed > 0.1f) preHoldSpeed else 1.0f
                        applyLivePlaybackSpeed(restoreSpeed)
                    }
                    // In Android, ON_PAUSE is called during PiP transitions and multi-window.
                    // Do NOT pause playback here so PiP continues smoothly!
                    val pos = activePositionMs()
                    if (pos > 1000L) {
                        val dur = activeDurationMs()
                        appPreferences.saveVideoProgress(currentUrl, pos, dur)
                        if (cinemaShowId > 0 && cinemaIsSeries && cinemaSeason > 0 && cinemaEpisode > 0) {
                            appPreferences.saveEpisodeProgress(cinemaShowId, cinemaSeason, cinemaEpisode, pos, dur)
                        }
                        captureAndPersistResumeThumbnail(pos)
                    }
                    val isActivityInPip = activity?.isInPictureInPictureMode == true || isInPiP
                    val allowBg = isBackgroundAudio || appPreferences.isBackgroundPlayEnabled()
                    val activelyPlaying = if (isVlcFallbackActive) vlcFallback.isPlaying.value else (exoPlayer.isPlaying || exoPlayer.playWhenReady)
                    if (!isActivityInPip && allowBg && activelyPlaying && activity?.isFinishing != true) {
                        com.example.ymediaplayer.service.VideoPlaybackService.startService(context)
                        com.example.ymediaplayer.service.VideoPlaybackService.notifyPlayerUpdated()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (isSpeedHolding) {
                        isSpeedHolding = false
                        val restoreSpeed = if (preHoldSpeed > 0.1f) preHoldSpeed else 1.0f
                        applyLivePlaybackSpeed(restoreSpeed)
                    }
                    isAppInBackground = true
                    val pos = activePositionMs()
                    if (pos > 1000L) {
                        val dur = activeDurationMs()
                        appPreferences.saveVideoProgress(currentUrl, pos, dur)
                        if (cinemaShowId > 0 && cinemaIsSeries && cinemaSeason > 0 && cinemaEpisode > 0) {
                            appPreferences.saveEpisodeProgress(cinemaShowId, cinemaSeason, cinemaEpisode, pos, dur)
                        }
                        captureAndPersistResumeThumbnail(pos)
                    }
                    val isActivityInPip = activity?.isInPictureInPictureMode == true || isInPiP
                    val allowBg = isBackgroundAudio || appPreferences.isBackgroundPlayEnabled()
                    if (!allowBg && !isActivityInPip) {
                        VideoPlaybackManager.manualPause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    isAppInBackground = false
                    isBackgroundAudio = appPreferences.isBackgroundPlayEnabled()
                    if (!isInPiP && activity?.isInPictureInPictureMode != true && !VideoPlaybackManager.isMiniPlayerActive.value) {
                        com.example.ymediaplayer.service.VideoPlaybackService.stopService(context)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        buildPipParams()?.let { params ->
                            try { activity?.setPictureInPictureParams(params) } catch (_: Exception) {}
                        }
                    }
                    ambientIntensity = appPreferences.getAmbientGlowStrength().coerceIn(0.2f, 1.8f)
                    ambientSpread = appPreferences.getVideoAmbientSpread()
                    ambientSaturation = appPreferences.getVideoAmbientSaturation()
                    ambientBatterySaver = appPreferences.isVideoAmbientBatterySaver()
                    // Re-apply settings on resume (preserve current video's resizeMode)
                    ambientMode = VideoAmbientMode.fromPref(appPreferences.getVideoAmbientMode())
                    isNightMode = appPreferences.isNightMode()
                    if (appPreferences.isKeepScreenAwake()) {
                        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    val lp = activity?.window?.attributes
                    if (isAutoBrightness) {
                        if (lp != null && lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            activity?.window?.attributes = lp
                        }
                        brightnessPct = getSystemBrightness(context)
                    } else {
                        val currentB = lp?.screenBrightness?.takeIf { it in 0.005f..1f }
                        val savedB = appPreferences.getLastPlayerBrightness().takeIf { it in 0.01f..1f }
                        val resolvedB = when {
                            savedB != null -> savedB
                            currentB != null -> screenBrightnessToSlider(currentB)
                            else -> brightnessPct
                        }
                        brightnessPct = resolvedB
                        hasUserAdjustedBrightness = true
                    }
                    val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    volumePct = vol.toFloat() / maxVolume.toFloat()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            // Save progress
            val pos = activePositionMs()
            if (pos > 1000L) {
                val dur = activeDurationMs()
                appPreferences.saveVideoProgress(currentUrl, pos, dur)
                if (cinemaShowId > 0 && cinemaIsSeries && cinemaSeason > 0 && cinemaEpisode > 0) {
                    appPreferences.saveEpisodeProgress(cinemaShowId, cinemaSeason, cinemaEpisode, pos, dur)
                }
                captureAndPersistResumeThumbnail(pos)
            }
            vlcFallback.detachView()
            vlcFallback.stopAndReset()
            if (activity?.isFinishing == true && !VideoPlaybackManager.isMiniPlayerActive.value) {
                VideoPlaybackManager.releasePlayer()
            }
            val lp = activity?.window?.attributes
            if (lp != null && lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                activity?.window?.attributes = lp
            }
        }
    }

    // ─── Back Press & Exit Handling ──────────────────────────────────────────
    var isExitingToMiniPlayer by remember { mutableStateOf(false) }
    var isCurrentVideoDeleted by remember { mutableStateOf(false) }
    val wasPlayingBeforeDeleteDialog = remember { mutableStateOf(false) }

    val handleExit: () -> Unit = {
        if (!isExitingToMiniPlayer) {
            isExitingToMiniPlayer = true
            val hash = activeTorrentHash ?: streamTorrentHash
            if (hash != null) {
                if (streamTorrentHash != null || cinemaDownloads[hash]?.isStream == true) {
                    com.example.ymediaplayer.player.VideoPlaybackManager.activeStreamingHash = null
                    // cleanupStream resolves and deletes stream_cache files before cancelling the native handle
                    com.example.ymediaplayer.mycinema.service.TorrentEngine.cleanupStream(context, hash)
                }
            }
            // Immediately stop audio & playback with zero delay
            val pos = activePositionMs()
            val dur = activeDurationMs()
            try {
                vlcFallback.detachView()
                vlcFallback.stopAndReset()
                exoPlayer.volume = 0f
                VideoPlaybackManager.manualPause()
                exoPlayer.stop()
            } catch (_: Exception) {}
            try {
                (playerView.parent as? ViewGroup)?.removeView(playerView)
                playerView.player = null
            } catch (_: Exception) {}
            if (!isCurrentVideoDeleted && pos > 1000L) {
                appPreferences.saveVideoProgress(currentUrl, pos, dur)
                if (cinemaShowId > 0 && cinemaIsSeries && cinemaSeason > 0 && cinemaEpisode > 0) {
                    appPreferences.saveEpisodeProgress(cinemaShowId, cinemaSeason, cinemaEpisode, pos, dur)
                }
                captureAndPersistResumeThumbnail(pos)
            }
            if (!VideoPlaybackManager.isMiniPlayerActive.value) {
                VideoPlaybackManager.releasePlayer()
            }
            onBack()
        }
    }

    val onVideoDeletedSuccessfully: () -> Unit = {
        AppToast.show(context, "Video deleted")
        val deletedUrl = currentUrl
        isCurrentVideoDeleted = true
        appPreferences.clearVideoProgress(deletedUrl)
        VideoRepository.invalidateCache()

        val normCurrent = deletedUrl.removePrefix("file://")
        val actualIndex = playlistVideos.indexOfFirst {
            it.uri.toString().removePrefix("file://") == normCurrent ||
            it.uri.toString() == deletedUrl
        }.let { if (it >= 0) it else currentVideoIndex }

        val remaining = if (actualIndex in playlistVideos.indices) {
            playlistVideos.filterIndexed { index, _ -> index != actualIndex }
        } else {
            playlistVideos.filter {
                it.uri.toString().removePrefix("file://") != normCurrent &&
                it.uri.toString() != deletedUrl
            }
        }

        VideoPlaybackManager.activePlaylistQueue = remaining.ifEmpty { null }
        if (remaining.isNotEmpty()) {
            isCurrentVideoDeleted = false
            vlcFallback.stopAndReset()
            playlistVideos = remaining
            val nextIdx = actualIndex.coerceIn(0, remaining.size - 1)
            val nextVideo = remaining[nextIdx]
            currentVideoIndex = nextIdx
            currentUrl = nextVideo.uri.toString()
            videoTitle = nextVideo.title.substringBeforeLast(".")
            VideoPlaybackManager.currentVideoUrl.value = currentUrl
            VideoPlaybackManager.currentVideoTitle.value = videoTitle
            val nextProgress = appPreferences.getVideoStartPosition(nextVideo.uri.toString())
            val isNextCompleted = appPreferences.isCompleted(nextVideo.uri.toString())

            val initialMeta = androidx.media3.common.MediaMetadata.Builder()
                .setTitle(videoTitle)
                .setArtist("Video")
                .build()
            val mItem = androidx.media3.common.MediaItem.Builder()
                .setUri(nextVideo.uri)
                .setMediaMetadata(initialMeta)
                .build()

            if (nextProgress > 3000L && !isNextCompleted) {
                exoPlayer.setMediaItem(mItem, nextProgress)
            } else {
                exoPlayer.setMediaItem(mItem, 0L)
            }
            exoPlayer.prepare()
            VideoPlaybackManager.manualPlay()

            val targetNextUri = nextVideo.uri
            coroutineScope.launch(Dispatchers.IO) {
                val thumbBytes = try {
                    com.example.ymediaplayer.util.MediaArtworkHelper.getVideoThumbnailBytes(context, targetNextUri)
                } catch (_: Throwable) { null }
                if (thumbBytes != null) {
                    withContext(Dispatchers.Main) {
                        if (currentUrl == targetNextUri.toString()) {
                            val enrichedMeta = initialMeta.buildUpon()
                                .setArtworkData(thumbBytes, androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                                .build()
                            val updatedItem = mItem.buildUpon().setMediaMetadata(enrichedMeta).build()
                            val curIdx = exoPlayer.currentMediaItemIndex
                            if (curIdx >= 0 && curIdx < exoPlayer.mediaItemCount) {
                                exoPlayer.replaceMediaItem(curIdx, updatedItem)
                            }
                        }
                    }
                }
            }
        } else {
            handleExit()
        }
    }

    val handleFileOperation = rememberFileOperationHandler(
        onSuccess = {
            onVideoDeletedSuccessfully()
        },
        onFailure = { errorMsg ->
            AppToast.show(context, errorMsg)
            if (wasPlayingBeforeDeleteDialog.value) VideoPlaybackManager.manualPlay()
        },
        onCancelled = { if (wasPlayingBeforeDeleteDialog.value) VideoPlaybackManager.manualPlay() }
    )

    val executeShareCurrentVideo: () -> Unit = {
        coroutineScope.launch {
            try {
                val normCurrent = currentUrl.removePrefix("file://")
                val videoItem = playlistVideos.firstOrNull {
                    it.uri.toString().removePrefix("file://") == normCurrent ||
                    it.uri.toString() == currentUrl
                } ?: if (currentVideoIndex in playlistVideos.indices) playlistVideos[currentVideoIndex] else null

                var targetUri: Uri? = videoItem?.uri

                if (targetUri == null || (targetUri.scheme != "content" && targetUri.authority != "media")) {
                    targetUri = try {
                        if (currentUrl.startsWith("content://")) {
                            val parsed = Uri.parse(currentUrl)
                            if (parsed.authority == "com.android.providers.media.documents") {
                                val docId = android.provider.DocumentsContract.getDocumentId(parsed)
                                val id = docId.split(":").getOrNull(1)?.toLongOrNull()
                                if (id != null) {
                                    ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                                } else parsed
                            } else parsed
                        } else {
                            val cleanPath = Uri.decode(currentUrl.removePrefix("file://"))
                            val file = java.io.File(cleanPath)
                            val proj = arrayOf(MediaStore.Video.Media._ID)
                            val sel = "${MediaStore.Video.Media.DATA} = ?"
                            val args = arrayOf(file.absolutePath)
                            var foundUri: Uri? = null
                            context.contentResolver.query(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                proj, sel, args, null
                            )?.use { cur ->
                                if (cur.moveToFirst()) {
                                    val id = cur.getLong(cur.getColumnIndexOrThrow(MediaStore.Video.Media._ID))
                                    foundUri = ContentUris.withAppendedId(
                                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                                    )
                                }
                            }
                            foundUri ?: if (file.exists()) {
                                androidx.core.content.FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.provider",
                                    file
                                )
                            } else Uri.parse(currentUrl)
                        }
                    } catch (_: Exception) {
                        Uri.parse(currentUrl)
                    }
                }

                if (targetUri != null) {
                    val shareIntent = fileManager.buildShareIntent(targetUri)
                    context.startActivity(Intent.createChooser(shareIntent, "Share video"))
                } else {
                    AppToast.show(context, "Could not resolve video to share")
                }
            } catch (e: Exception) {
                AppToast.show(context, "Could not share video: ${e.message}")
            }
        }
    }

    val executeDeleteCurrentVideo: () -> Unit = {
        coroutineScope.launch {
            val hash = activeTorrentHash
            if (hash != null) {
                TorrentEngine.cancel(hash)
                TorrentEngine.cleanupStream(context, hash)
                onVideoDeletedSuccessfully()
                return@launch
            }

            val normCurrent = currentUrl.removePrefix("file://")
            val videoItem = playlistVideos.firstOrNull {
                it.uri.toString().removePrefix("file://") == normCurrent ||
                it.uri.toString() == currentUrl
            } ?: if (currentVideoIndex in playlistVideos.indices) playlistVideos[currentVideoIndex] else null

            var targetUri: Uri? = videoItem?.uri

            if (targetUri == null || (targetUri.scheme != "content" && targetUri.authority != "media")) {
                targetUri = try {
                    if (currentUrl.startsWith("content://")) {
                        val parsed = Uri.parse(currentUrl)
                        if (parsed.authority == "com.android.providers.media.documents") {
                            val docId = android.provider.DocumentsContract.getDocumentId(parsed)
                            val id = docId.split(":").getOrNull(1)?.toLongOrNull()
                            if (id != null) {
                                ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                            } else parsed
                        } else parsed
                    } else {
                        val cleanPath = Uri.decode(currentUrl.removePrefix("file://"))
                        val file = java.io.File(cleanPath)
                        val proj = arrayOf(MediaStore.Video.Media._ID)
                        val sel = "${MediaStore.Video.Media.DATA} = ?"
                        val args = arrayOf(file.absolutePath)
                        var foundUri: Uri? = null
                        context.contentResolver.query(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            proj, sel, args, null
                        )?.use { cur ->
                            if (cur.moveToFirst()) {
                                val id = cur.getLong(cur.getColumnIndexOrThrow(MediaStore.Video.Media._ID))
                                foundUri = ContentUris.withAppendedId(
                                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                                )
                            }
                        }
                        foundUri ?: Uri.fromFile(file)
                    }
                } catch (_: Exception) {
                    null
                }
            }

            if (targetUri != null) {
                if (targetUri.scheme == "content") {
                    val result = fileManager.deleteVideos(listOf(targetUri))
                    handleFileOperation(result)
                } else {
                    val cleanPath = Uri.decode(targetUri.path ?: currentUrl.removePrefix("file://"))
                    val f = java.io.File(cleanPath)
                    if (f.exists() && f.delete()) {
                        onVideoDeletedSuccessfully()
                    } else {
                        AppToast.show(context, "Could not delete video file")
                    }
                }
            } else {
                AppToast.show(context, "Video file not found")
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            streamTorrentHash != null && (!isStreamReady || !hasRenderedFirstFrame) -> handleExit()
            isLocked -> isLocked = false
            showDeleteConfirmDialog -> showDeleteConfirmDialog = false
            showQuickControlsBar -> showQuickControlsBar = false
            showSettingsOverlay -> showSettingsOverlay = false
            showSubtitleTools -> showSubtitleTools = false
            showAmbientSettings -> showAmbientSettings = false
            modePicker != null -> { previewOriginal = false; modePicker = null }
            showPlaylistSheet -> showPlaylistSheet = false
            isMoreExpanded -> isMoreExpanded = false
            showSpeedSheet -> showSpeedSheet = false
            showHapticTuning -> showHapticTuning = false
            showSleepTimerSheet -> showSleepTimerSheet = false
            showAudioTrackSheet -> showAudioTrackSheet = false
            showSubtitleSheet -> showSubtitleSheet = false
            showThemePickerSheet -> showThemePickerSheet = false
            showVideoInfoSheet -> showVideoInfoSheet = false
            isLandscape && !isVerticalVideo -> {
                overrideAnchorQuadrant = lastPhysicalQuadrant
                manualOrientationOverride = VideoOrientationPolicy.ManualOrientation.PORTRAIT
            }
            else -> handleExit()
        }
    }

    val controlsTouchModifier = Modifier.pointerInput(windowFocusEvent) {
        awaitPointerEventScope {
            var lastTouchResetTime = 0L
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val anyPressed = event.changes.any { it.pressed }
                    if (isTouchingControls != anyPressed) {
                        isTouchingControls = anyPressed
                    }
                    val now = System.currentTimeMillis()
                    if (anyPressed && now - lastTouchResetTime > 1000L) {
                        lastTouchResetTime = now
                        controlsInteractionTimestamp = now
                    }
                }
            } finally {
                isTouchingControls = false
            }
        }
    }

    val currentPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val currentDuration by rememberUpdatedState(duration)
    val currentIsLandscape by rememberUpdatedState(isLandscape)
    val currentIsVerticalVideo by rememberUpdatedState(isVerticalVideo)
    val currentIsMoreExpanded by rememberUpdatedState(isMoreExpanded)
    val currentShowControls by rememberUpdatedState(showControls)
    val currentIsVlcFallbackActive by rememberUpdatedState(isVlcFallbackActive)

    fun applyViewZoomTransform(view: android.view.View, scale: Float, panX: Float, panY: Float) {
        if (view.width > 0 && view.height > 0) {
            val px = view.width / 2f
            val py = view.height / 2f
            if (view.pivotX != px) view.pivotX = px
            if (view.pivotY != py) view.pivotY = py
        }
        if (view.scaleX != scale) view.scaleX = scale
        if (view.scaleY != scale) view.scaleY = scale
        if (view.translationX != panX) view.translationX = panX
        if (view.translationY != panY) view.translationY = panY
    }

    fun resetChildViewTransforms(root: android.view.ViewGroup) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            applyViewZoomTransform(child, 1f, 0f, 0f)
            if (child is android.view.ViewGroup) {
                resetChildViewTransforms(child)
            }
        }
    }

    fun resolveActiveContentDimensions(viewportWidth: Float, viewportHeight: Float): Pair<Float, Float> {
        if (currentIsVlcFallbackActive) {
            val vw = vlcFallback.videoWidth.intValue.toFloat()
            val vh = vlcFallback.videoHeight.intValue.toFloat()
            if (vw > 0f && vh > 0f && viewportWidth > 0f && viewportHeight > 0f) {
                val vidAspect = (vw / vh).coerceIn(0.1f, 10f)
                val rect = VideoAmbientMath.computeRenderedVideoRect(
                    screenW = viewportWidth,
                    screenH = viewportHeight,
                    videoAspect = vidAspect,
                    resizeMode = resizeMode
                )
                val cw = (rect.vidRight - rect.vidLeft).coerceAtLeast(1f)
                val ch = (rect.vidBottom - rect.vidTop).coerceAtLeast(1f)
                return cw to ch
            }
            val layout = vlcLayoutView
            val cw = layout?.width?.takeIf { it > 0 }?.toFloat() ?: viewportWidth
            val ch = layout?.height?.takeIf { it > 0 }?.toFloat() ?: viewportHeight
            return cw to ch
        }
        val contentView = playerView.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_content_frame)
        val cw = contentView?.width?.takeIf { it > 0 }?.toFloat() ?: viewportWidth
        val ch = contentView?.height?.takeIf { it > 0 }?.toFloat() ?: viewportHeight
        return cw to ch
    }

    fun syncActiveVideoZoomTransform() {
        if (currentIsVlcFallbackActive) {
            val layout = vlcLayoutView ?: return
            layout.clipChildren = false
            layout.clipToPadding = false
            resetChildViewTransforms(layout)
            applyViewZoomTransform(layout, videoZoomScale, videoPanX, videoPanY)
        } else {
            val contentFrame = playerView.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_content_frame)
            val surfaceView = playerView.videoSurfaceView
            (contentFrame as? ViewGroup)?.apply {
                clipChildren = false
                clipToPadding = false
            }
            if (surfaceView is android.view.SurfaceView) {
                contentFrame?.let { applyViewZoomTransform(it, 1f, 0f, 0f) }
                applyViewZoomTransform(surfaceView, videoZoomScale, videoPanX, videoPanY)
            } else {
                val target = contentFrame ?: surfaceView
                if (target != null) {
                    applyViewZoomTransform(target, videoZoomScale, videoPanX, videoPanY)
                }
            }
        }
    }

    val playerGestureModifier = Modifier.pointerInput(isLocked, windowFocusEvent) {
        if (isLocked) {
            detectTapGestures(
                onTap = { showControls = !showControls }
            )
            return@pointerInput
        }

        var lastTapTime = 0L
        var lastTapX = 0f
        var lastTapY = 0f
        var preTapShowControls = showControls

        awaitEachGesture {
            preTapShowControls = showControls
            var didActivateSpeedHold = false
            var speedHoldPreSpeed = currentPlaybackSpeed
            try {
                val down = awaitFirstDown(requireUnconsumed = false)
                var wasConsumed = down.isConsumed
                val downTime = System.currentTimeMillis()
                val startX = down.position.x
                val startY = down.position.y
                val screenWidth = size.width.toFloat().coerceAtLeast(1f)
                val screenHeight = size.height.toFloat().coerceAtLeast(1f)

                val safeTopPx = with(density) { safeTopPadding.toPx() }
                val safeBottomPx = with(density) { safeBottomPadding.toPx() }
                val touchSlopPx = 14f * density.density
                val measuredTopZonePx = if (topBarContentHeightPx > 0) {
                    safeTopPx + topBarContentHeightPx + 6f * density.density
                } else {
                    safeTopPx + 56f * density.density
                }
                val measuredBottomZonePx = if (bottomBarContentHeightPx > 0) {
                    safeBottomPx + bottomBarContentHeightPx + 6f * density.density
                } else {
                    safeBottomPx + 72f * density.density
                }
                val inTopControlsZone = startY <= measuredTopZonePx
                val inBottomControlsZone = startY >= screenHeight - measuredBottomZonePx
                val isControlsTouch = (currentShowControls && (inTopControlsZone || inBottomControlsZone)) || currentIsMoreExpanded

                val isDoubleTap = (downTime - lastTapTime < 320L) &&
                        (abs(startX - lastTapX) < 90f && abs(startY - lastTapY) < 90f)

                var gestureMode = PlayerGestureMode.NONE
                var isThreeFingerIgnored = false
                var hasMoved = false
                val startBrightness = if (isAutoBrightness) {
                    getSystemBrightness(context).also { brightnessPct = it }
                } else {
                    brightnessPct
                }
                val startVolumeRatio = if (isMuted) {
                    0f
                } else {
                    val liveVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    (liveVol.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f).also { volumePct = it }
                }
                val startPosition = if (currentIsVlcFallbackActive) vlcFallback.positionMs.longValue else exoPlayer.currentPosition
                currentDragSeekTarget = startPosition
                var lastHapticBrightnessStep = ((startBrightness * 100f) / 5f).roundToInt().coerceIn(0, 20)
                var lastHapticVolumeStep = ((startVolumeRatio * 100f) / 5f).roundToInt().coerceIn(0, 20)
                var lastHapticSeekStep = (startPosition / 5000L).toInt()
                var lastSeekX = startX
                var accumulatedSeek = startPosition.toDouble()
                var lastHoldX = startX
                var speedHoldAccumulatorX = 0f
                var finalDiffX = 0f
                var finalDiffY = 0f
                var currentX = startX
                var currentY = startY
                var pendingOrientationAction: (() -> Unit)? = null
                var lastPinchDist = 0f
                var lastPinchCentroid = Offset.Zero
                var wasTwoFingers = false
                var activePanPointerId: PointerId = down.id
                var lastPanX = startX
                var lastPanY = startY

                while (true) {
                    val elapsed = System.currentTimeMillis() - downTime

                    // ─── 0.5-Second Speed Hold Activation (Only when unzoomed & stationary) ───
                    if (gestureMode == PlayerGestureMode.NONE &&
                        !wasConsumed &&
                        !isControlsTouch &&
                        videoZoomScale <= VideoZoomMath.SNAP_TO_FIT_THRESHOLD &&
                        abs(currentX - startX) < touchSlopPx &&
                        abs(currentY - startY) < touchSlopPx &&
                        elapsed >= 450L &&
                        !isDoubleTap
                    ) {
                        gestureMode = PlayerGestureMode.SPEED_HOLD
                        activeGestureMode = gestureMode
                        didActivateSpeedHold = true
                        speedHoldPreSpeed = currentPlaybackSpeed
                        preHoldSpeed = currentPlaybackSpeed

                        val targetHoldSpeed = appPreferences.getPressHoldSpeed().let { if (it > 0.1f) it else 2.0f }

                        speedHoldDisplaySpeed = targetHoldSpeed
                        speedHoldAccumulatorX = 0f
                        isSpeedHolding = true
                        showControls = false
                        applyLivePlaybackSpeed(targetHoldSpeed)
                        lastHoldX = currentX
                        view.performHaptic(HapticType.HEAVY)
                    }

                    val remainingMs = if (gestureMode == PlayerGestureMode.NONE &&
                        !isDoubleTap &&
                        !didActivateSpeedHold &&
                        videoZoomScale <= VideoZoomMath.SNAP_TO_FIT_THRESHOLD
                    ) {
                        (500L - elapsed).coerceAtLeast(1L)
                    } else {
                        Long.MAX_VALUE
                    }

                val event = if (remainingMs < 5000L) {
                    withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                } else {
                    awaitPointerEvent()
                }

                if (event != null && event.changes.any { it.isConsumed }) {
                    wasConsumed = true
                }

                if (event == null) {
                    // Exactly 0.5 second reached while finger is held stationary
                    continue
                }

                // ─── Check for 3 or More Fingers: IGNORE COMPLETELY ───
                val pressedPointers = event.changes.filter { it.pressed }
                // ACTION_UP/ACTION_CANCEL must end ignored system gestures too.
                // Otherwise IGNORED_DRAG keeps eating every subsequent tap.
                if (pressedPointers.isEmpty()) break
                if (pressedPointers.size >= 3) {
                    lastTapTime = 0L
                    if (gestureMode == PlayerGestureMode.SPEED_HOLD && didActivateSpeedHold) {
                        isSpeedHolding = false
                        val restoreSpeed = if (preHoldSpeed > 0.1f) preHoldSpeed else 1.0f
                        applyLivePlaybackSpeed(restoreSpeed)
                        didActivateSpeedHold = false
                    }
                    wasTwoFingers = false
                    lastPinchDist = 0f
                    isDraggingSeek = false
                    centerSeekText = null
                    centerSeekIcon = null
                    isBrightnessBarInteracting = false
                    isVolumeBarInteracting = false
                    showBrightnessBar = false
                    showVolumeBar = false
                    isThreeFingerIgnored = true
                    gestureMode = PlayerGestureMode.IGNORED_DRAG
                    activeGestureMode = PlayerGestureMode.NONE
                    controlsInteractionTimestamp = System.currentTimeMillis()
                    // Do NOT consume pointers so system gestures (e.g. 3-finger screenshot) pass through cleanly!
                    continue
                }

                if (isThreeFingerIgnored) {
                    // Ongoing 3-finger ignored gesture - do nothing
                    continue
                }

                // ─── Gallery-Style Multi-touch Pinch-to-Zoom & Focal Pan (2 fingers) ───
                if (pressedPointers.size == 2) {
                    if (gestureMode == PlayerGestureMode.SPEED_HOLD && didActivateSpeedHold) {
                        isSpeedHolding = false
                        val restoreSpeed = if (preHoldSpeed > 0.1f) preHoldSpeed else 1.0f
                        applyLivePlaybackSpeed(restoreSpeed)
                        didActivateSpeedHold = false
                    }
                    isDraggingSeek = false
                    centerSeekText = null
                    centerSeekIcon = null
                    isBrightnessBarInteracting = false
                    isVolumeBarInteracting = false
                    showBrightnessBar = false
                    showVolumeBar = false
                    gestureMode = PlayerGestureMode.PINCH_ZOOM
                    activeGestureMode = gestureMode
                    hasMoved = true

                    val p1 = pressedPointers[0].position
                    val p2 = pressedPointers[1].position
                    val currentDist = kotlin.math.hypot(p1.x - p2.x, p1.y - p2.y)
                    val currentCentroid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)

                    if (!wasTwoFingers || lastPinchDist <= 0f) {
                        wasTwoFingers = true
                        lastPinchDist = currentDist
                        lastPinchCentroid = currentCentroid
                    } else if (currentDist > 1f && lastPinchDist > 1f) {
                        val (cw, ch) = resolveActiveContentDimensions(screenWidth, screenHeight)
                        val zoomFactor = currentDist / lastPinchDist
                        val nextZoom = VideoZoomMath.applyPinchStep(
                            current = VideoZoomMath.ZoomState(videoZoomScale, videoPanX, videoPanY),
                            zoomFactor = zoomFactor,
                            previousCentroidX = lastPinchCentroid.x,
                            previousCentroidY = lastPinchCentroid.y,
                            currentCentroidX = currentCentroid.x,
                            currentCentroidY = currentCentroid.y,
                            viewportWidth = screenWidth,
                            viewportHeight = screenHeight,
                            contentWidth = cw,
                            contentHeight = ch
                        )
                        videoZoomScale = nextZoom.scale
                        videoPanX = nextZoom.panX
                        videoPanY = nextZoom.panY
                        syncActiveVideoZoomTransform()

                        val pct = (nextZoom.scale * 100f).roundToInt().coerceIn(100, 500)
                        zoomHUDText = "$pct%"
                        showZoomHUD = true
                    }

                    lastPinchDist = currentDist
                    lastPinchCentroid = currentCentroid
                    pressedPointers.forEach { it.consume() }
                    continue
                }

                if (gestureMode == PlayerGestureMode.IGNORED_DRAG) {
                    // Single-finger drag started on controls; keep ignoring single-finger drag
                    // (while still allowing a 2nd finger above to start pinch-to-zoom).
                    continue
                }

                // Handoff smoothly when transitioning from 2 fingers down to 1 finger
                val primaryPointer = pressedPointers.firstOrNull { it.id == activePanPointerId }
                val change = if (wasTwoFingers || primaryPointer == null) {
                    val remaining = pressedPointers.first()
                    activePanPointerId = remaining.id
                    lastPanX = remaining.position.x
                    lastPanY = remaining.position.y
                    if (wasTwoFingers) {
                        wasTwoFingers = false
                        lastPinchDist = 0f
                        // Stay in PINCH_ZOOM so settleAfterRelease always runs when the last finger lifts
                        gestureMode = PlayerGestureMode.PINCH_ZOOM
                        activeGestureMode = gestureMode
                        remaining.consume()
                        continue
                    }
                    remaining
                } else {
                    primaryPointer
                }

                currentX = change.position.x
                currentY = change.position.y
                val diffX = currentX - startX
                val diffY = currentY - startY
                finalDiffX = diffX
                finalDiffY = diffY

                // Step 1: Detect mode if still NONE
                if (gestureMode == PlayerGestureMode.NONE) {
                    if (wasConsumed || event.changes.any { it.isConsumed } || isControlsTouch) {
                        gestureMode = PlayerGestureMode.IGNORED_DRAG
                        activeGestureMode = PlayerGestureMode.NONE
                        continue
                    }

                    val moveDistX = abs(diffX)
                    val moveDistY = abs(diffY)

                    val isZoomedIn = videoZoomScale > VideoZoomMath.SNAP_TO_FIT_THRESHOLD
                    val edgeFraction = if (isZoomedIn) 0.25f else 0.35f
                    val verticalBias = if (isZoomedIn) 1.3f else 1.15f
                    val isExtremeLeft = startX <= screenWidth * edgeFraction
                    val isExtremeRight = startX >= screenWidth * (1f - edgeFraction)
                    val isCenterArea = startX in (screenWidth * 0.35f)..(screenWidth * 0.65f)

                    if (isExtremeLeft && moveDistY > touchSlopPx && moveDistY > moveDistX * verticalBias && appPreferences.isBrightnessGestureEnabled()) {
                        hasMoved = true
                        gestureMode = PlayerGestureMode.BRIGHTNESS
                        activeGestureMode = gestureMode
                        change.consume()
                    } else if (isExtremeRight && moveDistY > touchSlopPx && moveDistY > moveDistX * verticalBias && appPreferences.isVolumeGestureEnabled()) {
                        hasMoved = true
                        gestureMode = PlayerGestureMode.VOLUME
                        activeGestureMode = gestureMode
                        change.consume()
                    } else if (isZoomedIn && (moveDistX > 12f || moveDistY > 12f)) {
                        // When zoomed in, 1-finger drag pans smoothly across the video while side vertical edges still control brightness/volume
                        hasMoved = true
                        gestureMode = PlayerGestureMode.PINCH_ZOOM
                        activeGestureMode = gestureMode
                        lastPanX = currentX
                        lastPanY = currentY
                        change.consume()
                    } else if (moveDistX > 45f || moveDistY > 45f) {
                        hasMoved = true
                        if (isCenterArea && diffY > 50f && moveDistY > moveDistX * 1.3f && currentIsLandscape && !currentIsVerticalVideo) {
                            // Center downward swipe in landscape returns to portrait
                            gestureMode = PlayerGestureMode.ORIENTATION_SWIPE
                            activeGestureMode = gestureMode
                            pendingOrientationAction = {
                                overrideAnchorQuadrant = lastPhysicalQuadrant
                                manualOrientationOverride = VideoOrientationPolicy.ManualOrientation.PORTRAIT
                            }
                            change.consume()
                        } else if (moveDistX > 45f && moveDistX > moveDistY * 1.2f) {
                            // Horizontal swipe anywhere on the screen = SEEK with preview!
                            if (appPreferences.isSeekGestureEnabled()) {
                                gestureMode = PlayerGestureMode.SEEK
                                activeGestureMode = gestureMode
                                isDraggingSeek = true
                                showControls = true
                                scrubPosition = startPosition.toFloat()
                                change.consume()
                            }
                        }
                    }
                }

                // Step 2: Handle ongoing active gesture mode
                when (gestureMode) {
                    PlayerGestureMode.BRIGHTNESS -> {
                        val dragRatio = -diffY / screenHeight
                        val newB = (startBrightness + dragRatio * 2.2f).coerceIn(0.01f, 1f)
                        brightnessPct = newB
                        hasUserAdjustedBrightness = true
                        if (isAutoBrightness) {
                            isAutoBrightness = false
                            appPreferences.setAutoBrightnessEnabled(false)
                        }
                        isBrightnessBarInteracting = true
                        isVolumeBarInteracting = false
                        showBrightnessBar = true
                        showVolumeBar = false
                        brightnessTouchTrigger = 0L

                        val bStep = ((newB * 100f) / 5f).roundToInt().coerceIn(0, 20)
                        if (bStep != lastHapticBrightnessStep) {
                            lastHapticBrightnessStep = bStep
                            if (bStep == 0) {
                                view.performHaptic(HapticType.LIGHT)
                            } else if (bStep == 20) {
                                view.performHaptic(HapticType.HEAVY)
                            } else {
                                val dynamicLevel = (bStep / 20f).coerceIn(0.05f, 1.0f)
                                view.performLevelHaptic(dynamicLevel)
                            }
                        }
                        change.consume()
                    }
                    PlayerGestureMode.VOLUME -> {
                        val dragRatio = -diffY / screenHeight
                        val newVolRatio = (startVolumeRatio + dragRatio * 1.5f).coerceIn(0f, 1.0f)
                        if (newVolRatio > 0f && isMuted) {
                            isMuted = false
                            exoPlayer.volume = 1f
                            if (currentIsVlcFallbackActive) vlcFallback.setMuted(false)
                            appPreferences.setPlayerMuted(false)
                        }
                        applyVideoVolume(newVolRatio)
                        val vStep = ((newVolRatio * 100f) / 5f).roundToInt().coerceIn(0, 20)
                        if (vStep != lastHapticVolumeStep) {
                            lastHapticVolumeStep = vStep
                            if (vStep == 0) {
                                view.performHaptic(HapticType.LIGHT)
                            } else if (vStep == 20) {
                                view.performHaptic(HapticType.HEAVY)
                            } else {
                                val dynamicLevel = (vStep / 20f).coerceIn(0.05f, 1.0f)
                                view.performLevelHaptic(dynamicLevel)
                            }
                        }
                        isVolumeBarInteracting = true
                        isBrightnessBarInteracting = false
                        showVolumeBar = true
                        showBrightnessBar = false
                        volumeTouchTrigger = 0L
                        change.consume()
                    }
                    PlayerGestureMode.SEEK -> {
                        val fineSeek = currentY < startY - 80f * view.resources.displayMetrics.density
                        val dragRatio = (currentX - lastSeekX) / screenWidth
                        lastSeekX = currentX
                        val fullScreenSeekMs = if (currentDuration > 0L) (currentDuration * 0.25f).toLong().coerceIn(60000L, 600000L) else 120000L
                        val nextSeek = (accumulatedSeek + dragRatio * fullScreenSeekMs * if (fineSeek) 0.1 else 1.0)
                        accumulatedSeek = (if (nextSeek.isFinite()) nextSeek else startPosition.toDouble())
                            .coerceIn(0.0, currentDuration.coerceAtLeast(0L).toDouble())
                        currentDragSeekTarget = accumulatedSeek.toLong()
                        val delta = currentDragSeekTarget - startPosition
                        scrubPosition = currentDragSeekTarget.toFloat()
                        isDraggingSeek = true
                        showControls = true
                        centerSeekIcon = if (delta >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind
                        val sign = if (delta >= 0) "+" else "-"
                        val absDeltaSec = abs(delta) / 1000L
                        centerSeekText = "${formatTime(currentDragSeekTarget)} (${sign}${absDeltaSec}s)"

                        val seekStep = (currentDragSeekTarget / 5000L).toInt()
                        if (seekStep != lastHapticSeekStep) {
                            lastHapticSeekStep = seekStep
                            view.performHaptic(HapticType.TICK)
                        }
                        change.consume()
                    }
                    PlayerGestureMode.SPEED_HOLD -> {
                        val deltaX = currentX - lastHoldX
                        lastHoldX = currentX
                        speedHoldAccumulatorX += deltaX

                        // Each ~48px of horizontal slide adjusts speed by 0.1x
                        val stepPx = 48f
                        if (kotlin.math.abs(speedHoldAccumulatorX) >= stepPx) {
                            val steps = (speedHoldAccumulatorX / stepPx).toInt()
                            speedHoldAccumulatorX -= steps * stepPx

                            val currentSpeed10 = kotlin.math.round(speedHoldDisplaySpeed * 10f).toInt()
                            val newSpeed10 = (currentSpeed10 + steps).coerceIn(2, 40) // 0.2x to 4.0x
                            val newSpeed = newSpeed10 / 10f

                            if (kotlin.math.abs(newSpeed - speedHoldDisplaySpeed) >= 0.05f) {
                                speedHoldDisplaySpeed = newSpeed
                                if (kotlin.math.abs(newSpeed - 1.0f) > 0.05f) {
                                    lastCustomSpeedBeforeNormal = newSpeed
                                }
                                view.performHaptic(HapticType.LIGHT)
                            }
                        }
                        change.consume()
                    }
                    PlayerGestureMode.PINCH_ZOOM -> {
                        val deltaX = currentX - lastPanX
                        val deltaY = currentY - lastPanY
                        lastPanX = currentX
                        lastPanY = currentY
                        val (cw, ch) = resolveActiveContentDimensions(screenWidth, screenHeight)
                        val panned = VideoZoomMath.applyPanStep(
                            current = VideoZoomMath.ZoomState(videoZoomScale, videoPanX, videoPanY),
                            deltaX = deltaX,
                            deltaY = deltaY,
                            viewportWidth = screenWidth,
                            viewportHeight = screenHeight,
                            contentWidth = cw,
                            contentHeight = ch
                        )
                        videoPanX = panned.panX
                        videoPanY = panned.panY
                        syncActiveVideoZoomTransform()
                        change.consume()
                    }
                    PlayerGestureMode.NONE, PlayerGestureMode.ORIENTATION_SWIPE, PlayerGestureMode.IGNORED_DRAG -> {
                        // Awaiting move or hold timeout or orientation change
                    }
                }
            }

            // Pointer lifted / up: Finalize gesture
            activeGestureMode = PlayerGestureMode.NONE
            when (gestureMode) {
                PlayerGestureMode.PINCH_ZOOM -> {
                    val (cw, ch) = resolveActiveContentDimensions(screenWidth, screenHeight)
                    val settled = VideoZoomMath.settleAfterRelease(
                        current = VideoZoomMath.ZoomState(videoZoomScale, videoPanX, videoPanY),
                        viewportWidth = screenWidth,
                        viewportHeight = screenHeight,
                        contentWidth = cw,
                        contentHeight = ch
                    )
                    videoZoomScale = settled.scale
                    videoPanX = settled.panX
                    videoPanY = settled.panY
                    syncActiveVideoZoomTransform()
                    if (showZoomHUD) {
                        val pct = (settled.scale * 100f).roundToInt().coerceIn(100, 500)
                        zoomHUDText = "$pct%"
                    }
                }
                PlayerGestureMode.BRIGHTNESS -> {
                    isBrightnessBarInteracting = false
                    brightnessTouchTrigger = System.currentTimeMillis()
                    appPreferences.setLastPlayerBrightness(brightnessPct)
                }
                PlayerGestureMode.VOLUME -> {
                    isVolumeBarInteracting = false
                    volumeTouchTrigger = System.currentTimeMillis()
                }
                PlayerGestureMode.SPEED_HOLD -> {
                    if (didActivateSpeedHold) {
                        isSpeedHolding = false
                        val restoreSpeed = if (preHoldSpeed > 0.1f) preHoldSpeed else 1.0f
                        applyLivePlaybackSpeed(restoreSpeed)
                        didActivateSpeedHold = false
                    }
                }
                PlayerGestureMode.SEEK -> {
                    safeSeek(currentDragSeekTarget)
                    isDraggingSeek = false
                    centerSeekText = null
                    centerSeekIcon = null
                }
                PlayerGestureMode.ORIENTATION_SWIPE -> {
                    pendingOrientationAction?.invoke()
                    pendingOrientationAction = null
                }
                PlayerGestureMode.IGNORED_DRAG -> {
                    // Ignored drag - do not trigger tap
                }
                PlayerGestureMode.NONE -> {
                    if (!wasConsumed && !hasMoved && !didActivateSpeedHold) {
                        // Quick stationary tap!
                        if (isDoubleTap) {
                            lastTapTime = 0L // consume double tap
                            showControls = preTapShowControls // Restore controls state so seeking doesn't flash the UI
                            if (abs(videoZoomScale - VideoZoomMath.FIT_ZOOM_SCALE) > 0.01f) {
                                videoZoomScale = VideoZoomMath.FIT_ZOOM_SCALE
                                videoPanX = 0f
                                videoPanY = 0f
                                syncActiveVideoZoomTransform()
                                zoomHUDText = "100%"
                                showZoomHUD = true
                                view.performHaptic(HapticType.MEDIUM)
                            } else {
                                val isCenter = startX in (screenWidth * 0.35f)..(screenWidth * 0.65f)
                                if (isCenter) {
                                    if (appPreferences.isDoubleTapCenterPlayPauseEnabled()) {
                                        togglePlayPause()
                                        centerDoubleTapPlayPause = !isPlaying
                                        centerDoubleTapKey = System.currentTimeMillis()
                                        if (appPreferences.isHapticsEnabled()) {
                                            view.performHaptic(HapticType.LIGHT)
                                        }
                                    }
                                } else {
                                    val isRightSide = startX > screenWidth * 0.65f
                                    val seekStepSec = appPreferences.getDoubleTapSeekSeconds()
                                    val stepMs = seekStepSec * 1000L
                                    if (isRightSide) {
                                        seekBy(stepMs)
                                        doubleTapIsForward = true
                                    } else {
                                        seekBy(-stepMs)
                                        doubleTapIsForward = false
                                    }
                                    doubleTapSeekSeconds += seekStepSec
                                    val ripple = DoubleTapRippleEvent(
                                        id = System.nanoTime(),
                                        tapX = startX,
                                        tapY = startY,
                                        isForward = isRightSide
                                    )
                                    doubleTapRipples = (doubleTapRipples + ripple).takeLast(4)
                                    if (appPreferences.isHapticsEnabled()) {
                                        view.performHaptic(HapticType.LIGHT)
                                    }
                                }
                            }
                        } else {
                            preTapShowControls = showControls
                            lastTapTime = downTime
                            lastTapX = startX
                            lastTapY = startY
                            showControls = !showControls
                            controlsInteractionTimestamp = System.currentTimeMillis()
                        }
                    }
                }
                else -> {}
            }
        } finally {
            if (isSpeedHolding || didActivateSpeedHold) {
                isSpeedHolding = false
                val restoreSpeed = if (preHoldSpeed > 0.1f) preHoldSpeed else speedHoldPreSpeed
                applyLivePlaybackSpeed(if (restoreSpeed > 0.1f) restoreSpeed else 1.0f)
                didActivateSpeedHold = false
            }
            if (activeGestureMode == PlayerGestureMode.SEEK) {
                isDraggingSeek = false
            }
            centerSeekText = null
            centerSeekIcon = null
            activeGestureMode = PlayerGestureMode.NONE
            isTouchingControls = false
            if (isBrightnessBarInteracting) {
                isBrightnessBarInteracting = false
                brightnessTouchTrigger = System.currentTimeMillis()
            }
            if (isVolumeBarInteracting) {
                isVolumeBarInteracting = false
                volumeTouchTrigger = System.currentTimeMillis()
            }
        }
    }
}

    LaunchedEffect(showZoomHUD, zoomHUDText) {
        if (showZoomHUD) {
            delay(1500L)
            showZoomHUD = false
        }
    }

    // ─── Fast Exit Check to Prevent Double Screen Overlay ─────────────────────
    if (isExitingToMiniPlayer) {
        Box(modifier = Modifier.fillMaxSize().background(c.baseBackground))
        return
    }

    // ─── PiP PURE VIDEO MODE: SHOW ONLY VIDEO SURFACE (NO SUBTITLES) ──────────
    if (isInPiP) {
        if (isVlcFallbackActive) {
            AndroidView(
                factory = { ctx ->
                    org.videolan.libvlc.util.VLCVideoLayout(ctx).apply {
                        scaleX = 1f; scaleY = 1f; translationX = 0f; translationY = 0f
                        vlcFallback.attachView(this)
                    }
                },
                update = { layout ->
                    layout.scaleX = 1f; layout.scaleY = 1f; layout.translationX = 0f; layout.translationY = 0f
                    vlcFallback.attachView(layout)
                },
                onRelease = {
                    vlcFallback.detachView()
                },
                modifier = Modifier.fillMaxSize()
            )
            return
        }
        androidx.compose.runtime.key(playerView) {
            AndroidView(
                factory = { _ ->
                    (playerView.parent as? ViewGroup)?.removeView(playerView)
                    playerView.subtitleView?.visibility = android.view.View.GONE
                    playerView.subtitleView?.setCues(emptyList())
                    playerView.subtitleView?.alpha = 0f
                    val contentFrame = playerView.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_content_frame)
                    contentFrame?.apply { scaleX = 1f; scaleY = 1f; translationX = 0f; translationY = 0f }
                    playerView.videoSurfaceView?.apply { scaleX = 1f; scaleY = 1f; translationX = 0f; translationY = 0f }
                    playerView
                },
                update = { pv ->
                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                    pv.resizeMode = resizeMode
                    pv.subtitleView?.visibility = android.view.View.GONE
                    pv.subtitleView?.setCues(emptyList())
                    pv.subtitleView?.alpha = 0f
                    val contentFrame = pv.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_content_frame)
                    contentFrame?.apply { scaleX = 1f; scaleY = 1f; translationX = 0f; translationY = 0f }
                    pv.videoSurfaceView?.apply { scaleX = 1f; scaleY = 1f; translationX = 0f; translationY = 0f }
                    applyVideoEffectsToPlayerView(pv, currentVideoRenderEffect)
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    LaunchedEffect(videoZoomScale, videoPanX, videoPanY, playerView, vlcLayoutView, isVlcFallbackActive, resizeMode) {
        syncActiveVideoZoomTransform()
    }

    val controlsVisibleForCorridor = showControls && !isLocked && !isInPiP
    val targetCorridorTopDp = if (controlsVisibleForCorridor) {
        safeTopPadding + (if (topBarContentHeightPx > 0) with(density) { topBarContentHeightPx.toDp() } else if (isLandscape) 44.dp else 92.dp) + 8.dp
    } else {
        safeTopPadding + 14.dp
    }
    val targetCorridorBottomDp = if (controlsVisibleForCorridor) {
        safeBottomPadding + (if (bottomBarContentHeightPx > 0) with(density) { bottomBarContentHeightPx.toDp() } else if (isLandscape) 104.dp else 132.dp) + 8.dp
    } else {
        safeBottomPadding + 14.dp
    }
    val sliderCorridorTopDp by animateDpAsState(
        targetValue = targetCorridorTopDp,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "sliderCorridorTop"
    )
    val sliderCorridorBottomDp by animateDpAsState(
        targetValue = targetCorridorBottomDp,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "sliderCorridorBottom"
    )
    val activeTopOverlayDp = safeTopPadding + if (showControls && !isLocked && topBarContentHeightPx > 0) {
        with(density) { topBarContentHeightPx.toDp() } + 10.dp
    } else {
        14.dp
    }
    val hudTopOffsetDp by animateDpAsState(
        targetValue = activeTopOverlayDp,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "videoHudTopOffset"
    )

    val rawNeedsVideoBlur = !isInPiP && !isLocked && (showControls || showBrightnessBar || showVolumeBar)
    var needsVideoBlur by remember { mutableStateOf(rawNeedsVideoBlur) }
    LaunchedEffect(rawNeedsVideoBlur, isInPiP, isLocked) {
        if (isInPiP || isLocked) {
            needsVideoBlur = false
        } else if (rawNeedsVideoBlur) {
            needsVideoBlur = true
        } else {
            // Keep backdrop active through the 250ms fadeOut so glass exits smoothly with zero idle cost afterwards.
            kotlinx.coroutines.delay(280L)
            needsVideoBlur = false
        }
    }
    val usesSurfaceViewPipeline = isVlcFallbackActive || isHdrVideo || !useTexturePipeline
    val surfaceBackdropSnapshot by rememberSurfaceBackdropSnapshot(
        enabled = needsVideoBlur && usesSurfaceViewPipeline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        playerView = playerView,
        vlcLayoutView = vlcLayoutView,
        isVlcActive = isVlcFallbackActive,
        isPlaying = isPlaying
    )
    val currentSurfaceSnapshot by rememberUpdatedState(surfaceBackdropSnapshot)
    val currentUsesSurfaceView by rememberUpdatedState(usesSurfaceViewPipeline)
    val currentResizeMode by rememberUpdatedState(resizeMode)
    val currentZoomScale by rememberUpdatedState(videoZoomScale)
    val currentPanX by rememberUpdatedState(videoPanX)
    val currentPanY by rememberUpdatedState(videoPanY)
    val currentNightMode by rememberUpdatedState(isNightMode)

    val videoBackdrop = rememberLayerBackdrop {
        val snap = currentSurfaceSnapshot
        if (currentUsesSurfaceView && snap != null) {
            drawSurfaceBackdropSnapshot(
                snapshot = snap,
                resizeMode = currentResizeMode,
                videoZoomScale = currentZoomScale,
                videoPanX = currentPanX,
                videoPanY = currentPanY,
                isNightMode = currentNightMode
            )
        } else {
            drawContent()
        }
    }
    val activeVideoBackdrop: Backdrop? = if (needsVideoBlur) videoBackdrop else null

    CompositionLocalProvider(
        LocalObservedRefreshRate provides observedPlaybackRefreshRate,
        LocalElementTooltipHandler provides { name, desc, icon ->
            activeElementTooltip = ElementTooltipData(name, desc, icon)
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // ─── FULLSCREEN VIDEO PLAYER (Landscape & Portrait) ───
            Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .then(playerGestureModifier)
        ) {
            // Capture rendered video frames behind overlay buttons & sliders ONLY when overlays are visible.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (needsVideoBlur) {
                            Modifier.layerBackdrop(videoBackdrop)
                        } else {
                            Modifier
                        }
                    )
            ) {
                // ─── 1. Video Surface with Gallery-Style Pinch-to-Zoom & Pan ──────────
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                ) {
                    if (isVlcFallbackActive) {
                        AndroidView(
                            factory = { ctx ->
                                org.videolan.libvlc.util.VLCVideoLayout(ctx).also { layout ->
                                    vlcLayoutView = layout
                                    vlcFallback.attachView(layout)
                                }
                            },
                            update = { layout ->
                                vlcLayoutView = layout
                                vlcFallback.attachView(layout)
                                syncActiveVideoZoomTransform()
                            },
                            onRelease = {
                                vlcFallback.detachView()
                                vlcLayoutView = null
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        androidx.compose.runtime.key(playerView) {
                            AndroidView(
                                factory = { _ ->
                                    (playerView.parent as? ViewGroup)?.removeView(playerView)
                                    playerView.clipChildren = true
                                    playerView.clipToPadding = true
                                    playerView
                                },
                                update = { pv ->
                                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                                    pv.resizeMode = resizeMode
                                    syncActiveVideoZoomTransform()
                                    if (!isInPiP) {
                                        pv.subtitleView?.visibility = android.view.View.VISIBLE
                                        pv.subtitleView?.alpha = 1f
                                    }
                                    applyVideoEffectsToPlayerView(pv, currentVideoRenderEffect)
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        // Force TextureView composition into Compose's GraphicsLayer while Liquid Glass samples frames.
                                        alpha = if (needsVideoBlur && !usesSurfaceViewPipeline) 0.999f else 1f
                                    }
                            )
                        }
                    }
                }

                // Sample the displayed surface and render ambient bars strictly OUTSIDE the fitted video rect,
                // so both TextureView and hardware SurfaceView / LibVLC bars glow seamlessly without dark borders.
                if (ambientMode != VideoAmbientMode.OFF && !isInPiP) {
                    VideoAmbientBackdrop(
                        playerView = playerView,
                        mediaUrl = currentUrl,
                        ambientMode = ambientMode,
                        isPlaying = isPlaying,
                        glowStrength = ambientIntensity,
                        spread = ambientSpread,
                        saturation = ambientSaturation,
                        batterySaver = ambientBatterySaver,
                        resizeMode = resizeMode,
                        zoomScale = videoZoomScale,
                        panX = videoPanX,
                        panY = videoPanY,
                        vlcLayoutView = vlcLayoutView,
                        isVlcFallbackActive = isVlcFallbackActive,
                        vlcVideoWidth = vlcFallback.videoWidth.intValue,
                        vlcVideoHeight = vlcFallback.videoHeight.intValue,
                        vlcPositionMs = vlcFallback.positionMs.longValue
                    )
                }

                // ─── 2. Night Mode Tint Overlay ───────────────────────────────────────
                if (isNightMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f))
                    )
                }
            }

        if (subtitleState.lines.isNotEmpty() && subtitleState.uri != null) {
            AndroidView(factory = { externalSubtitleView }, modifier = Modifier.matchParentSize())
        }

        // ─── 3 & 4. Vertical Gesture Sliders moved into bounded non-overlapping corridor after Main Controls Overlay ──

        // ─── 5. Horizontal Seek Center HUD ────────────────────────────────────
        AnimatedVisibility(
            visible = centerSeekText != null && !isDraggingSeek,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    text = centerSeekText ?: "",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // ─── 6. Double Tap Ripple Indicator (TouchEffectView + MX/YouTube Seek HUD) ─────────
        if (!isInPiP) {
            TouchEffectView(
                events = doubleTapRipples,
                accentColor = primaryAccent,
                modifier = Modifier.fillMaxSize()
            )
        }
        AnimatedVisibility(
            visible = doubleTapSeekSeconds > 0 && !isInPiP,
            enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.85f, animationSpec = tween(120)),
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.88f, animationSpec = tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                val align = if (doubleTapIsForward) Alignment.CenterEnd else Alignment.CenterStart
                val sidePadding = if (isLandscape) {
                    if (configuration.screenWidthDp >= 840) 140.dp else 96.dp
                } else {
                    if (configuration.screenWidthDp >= 600) 48.dp else 28.dp
                }
                val padding = if (doubleTapIsForward) {
                    PaddingValues(end = sidePadding)
                } else {
                    PaddingValues(start = sidePadding)
                }
                DoubleTapSeekRippleIndicator(
                    seconds = doubleTapSeekSeconds,
                    isForward = doubleTapIsForward,
                    accentColor = primaryAccent,
                    modifier = Modifier
                        .align(align)
                        .padding(padding)
                )
            }
        }

        // ─── 6a. Center Double-Tap Play/Pause Ripple Indicator (Disabled per user request) ───

        // ─── 6c. Pinch-to-Zoom HUD Indicator ──────────────────────────────────
        AnimatedVisibility(
            visible = showZoomHUD && !isInPiP,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.85f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = hudTopOffsetDp, start = 20.dp, end = 20.dp)
        ) {
            TextOnlyPlayerFeedback(zoomHUDText)
        }

        // ─── 6d. Quick HUD Indicator (Instant Feedback for Picture, Audio & Sharpness) ─
        AnimatedVisibility(
            visible = quickHUDText != null && !isInPiP,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.85f),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = hudTopOffsetDp, start = 20.dp, end = 20.dp)
                .testTag("video_quick_hud")
        ) {
            TextOnlyPlayerFeedback(quickHUDText.orEmpty(), quickHUDSubtext)
        }

        // ─── Torrent Stream Seek Buffering HUD ─────────────────────────────
        AnimatedVisibility(
            visible = torrentSeekBufferingTarget != null && !isInPiP,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.90f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.90f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 100.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .border(1.2.dp, Color(0xFF00E676).copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color(0xFF00E676),
                        strokeWidth = 2.5.dp
                    )
                    Column {
                        Text(
                            text = "Buffering stream at ${formatTime(torrentSeekBufferingTarget ?: 0L)}",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val speedStr = activeTorrentHash?.let { com.example.ymediaplayer.mycinema.service.TorrentEngine.getDownloadSpeedFormatted(it) } ?: "Connecting..."
                        Text(
                            text = "Downloading pieces • $speedStr",
                            color = Color(0xFF00E676),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }


        // ─── 6b. Press-Hold Speed HUD (Animated Pill with Cascading Chevrons & Speed Morph) ───
        AnimatedVisibility(
            visible = isSpeedHolding && !isInPiP,
            enter = fadeIn(tween(150)) +
                scaleIn(
                    initialScale = 0.84f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
                ) +
                slideInVertically(initialOffsetY = { -it / 3 }),
            exit = fadeOut(tween(180)) +
                scaleOut(targetScale = 0.88f) +
                slideOutVertically(targetOffsetY = { -it / 4 }),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = hudTopOffsetDp, start = 20.dp, end = 20.dp)
        ) {
            TemporarySpeedHoldBadge(
                speed = speedHoldDisplaySpeed,
                accentColor = primaryAccent,
                modifier = Modifier.clickable {
                    isSpeedHolding = false
                    val restoreSpeed = if (preHoldSpeed > 0.1f) preHoldSpeed else 1.0f
                    applyLivePlaybackSpeed(restoreSpeed)
                }
            )
        }

        // ─── 7. Main Controls Overlay ─────────────────────────────────────────
        AnimatedVisibility(
            visible = showControls && !isInPiP,
            enter = fadeIn(animationSpec = tween(250, easing = LinearOutSlowInEasing)),
            exit = fadeOut(animationSpec = tween(250, easing = FastOutLinearInEasing)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize().then(controlsTouchModifier)) {
                // Top Clean Black Gradient Scrim (No colored washes)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(
                            safeTopPadding + maxOf(
                                with(density) { topBarContentHeightPx.toDp() } + 24.dp,
                                if (isLandscape) 64.dp else 112.dp
                            )
                        )
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.85f),
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Bottom Clean Black Gradient Scrim (No colored washes)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(safeBottomPadding + (if (isLandscape) 120.dp else 160.dp))
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Black.copy(alpha = 0.90f)
                                )
                            )
                        )
                )

                if (!isLocked) {
                    // Fullscreen dismiss backdrop when More Options column is open
                    if (isMoreExpanded) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = {
                                            isMoreExpanded = false
                                        }
                                    )
                                }
                        )
                    }

                    // ─── TOP BAR (Landscape: single Row 1 with ellipsis title + controls; Portrait: Row 1 above Row 2) ───
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(
                                top = safeTopPadding,
                                start = safeStartPadding,
                                end = safeEndPadding
                            )
                            .onSizeChanged { topBarContentHeightPx = it.height },
                        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp)
                    ) {
                        val topBtnSize = when {
                            isLandscape -> 36.dp
                            adaptive.isCompactNarrow -> 34.dp
                            else -> 36.dp
                        } * 1.01f
                        val topIconSize = (if (isLandscape) 19.dp else 18.dp) * 1.01f
                        val inactiveStyle = resolveTopBarControlStyle(
                            isActive = false,
                            isWhiteTheme = isWhiteTheme,
                            accentColor = primaryAccent,
                            darkTextPrimary = darkTextPrimary
                        )

                        val renderTopPrimaryOptions: @Composable RowScope.() -> Unit = {
                            // 1. Background Audio Play (continues listening as audio even when screen turns off)
                            val bgPlayStyle = resolveTopBarControlStyle(
                                isActive = isBackgroundAudio,
                                isWhiteTheme = isWhiteTheme,
                                accentColor = primaryAccent,
                                darkTextPrimary = darkTextPrimary
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(min = topBtnSize)
                            ) {
                                PlayerIconButton(
                                    name = if (isBackgroundAudio) "Background play on" else "Background play",
                                    description = "Keep playing video audio in the background even when screen is off",
                                    enforceMinTouchTarget = false,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        val nextBg = !isBackgroundAudio
                                        setBackgroundAudioEnabled(nextBg)
                                        showQuickHUD(
                                            if (nextBg) "Background Play ON" else "Background Play OFF",
                                            if (nextBg) "Continues playing as audio with screen off" else "Playback pauses when screen turns off",
                                            Icons.Rounded.Headphones
                                        )
                                    },
                                    icon = Icons.Rounded.Headphones,
                                    modifier = Modifier
                                        .testTag("video_top_bg_play")
                                        .size(topBtnSize)
                                        .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                                        .clip(CircleShape)
                                        .background(bgPlayStyle.background)
                                        .border(1.2.dp, bgPlayStyle.border, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Rounded.Headphones,
                                        contentDescription = if (isBackgroundAudio) "Background play on" else "Background play",
                                        tint = bgPlayStyle.contentTint,
                                        modifier = Modifier.size(topIconSize)
                                    )
                                }
                                PlayerControlLabel(
                                    visible = isMoreExpanded,
                                    label = if (isBackgroundAudio) "BG ON" else "BG Play",
                                    color = if (isBackgroundAudio) primaryAccent else Color.White.copy(alpha = 0.85f),
                                    isBold = isBackgroundAudio
                                )
                            }

                            // 2. Playback Speed (Shows set speed in expanded form if set or custom)
                            val isCustomSpeed = playbackSpeed != 1.0f
                            val isSpeedActive = isCustomSpeed || showSpeedSheet
                            val speedStyle = resolveTopBarControlStyle(
                                isActive = isSpeedActive,
                                isWhiteTheme = isWhiteTheme,
                                accentColor = primaryAccent,
                                darkTextPrimary = darkTextPrimary
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(min = topBtnSize)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(topBtnSize)
                                        .defaultMinSize(minWidth = topBtnSize)
                                        .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                                        .clip(CircleShape)
                                        .background(speedStyle.background)
                                        .border(1.2.dp, speedStyle.border, CircleShape)
                                        .pointerInput(playbackSpeed) {
                                            detectTapGestures(
                                                onTap = {
                                                    isMoreExpanded = false
                                                    showSpeedSheet = true
                                                },
                                                onLongPress = {
                                                    view.performHaptic(HapticType.MEDIUM)
                                                    activeElementTooltip = ElementTooltipData(
                                                        name = "Playback speed",
                                                        description = "Adjust video playback speed (${playbackSpeed}x)",
                                                        icon = Icons.Rounded.Speed
                                                    )
                                                }
                                            )
                                        }
                                        .padding(horizontal = if (isCustomSpeed) 8.dp else 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Speed,
                                        contentDescription = "Playback speed",
                                        tint = speedStyle.contentTint,
                                        modifier = Modifier.size(topIconSize)
                                    )
                                    if (isCustomSpeed) {
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = "${playbackSpeed}x",
                                            color = speedStyle.contentTint,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                PlayerControlLabel(
                                    visible = isMoreExpanded,
                                    label = "Speed",
                                    color = if (isSpeedActive) primaryAccent else Color.White.copy(alpha = 0.85f),
                                    isBold = isSpeedActive
                                )
                            }

                            // 3. Audio Tracks
                            val isAudioActive = showAudioTrackSheet || videoSoundMode != VideoSoundMode.NORMAL
                            val audioStyle = resolveTopBarControlStyle(
                                isActive = isAudioActive,
                                isWhiteTheme = isWhiteTheme,
                                accentColor = primaryAccent,
                                darkTextPrimary = darkTextPrimary
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(min = topBtnSize)
                            ) {
                                PlayerIconButton(
                                    name = "Audio tracks",
                                    description = "Select multi-language audio or alternate audio stream",
                                    enforceMinTouchTarget = false,
                                    onClick = {
                                        isMoreExpanded = false
                                        showAudioTrackSheet = true
                                    },
                                    icon = Icons.Rounded.MusicNote,
                                    modifier = Modifier
                                        .size(topBtnSize)
                                        .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                                        .clip(CircleShape)
                                        .background(audioStyle.background)
                                        .border(1.2.dp, audioStyle.border, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Rounded.MusicNote,
                                        contentDescription = "Audio track",
                                        tint = audioStyle.contentTint,
                                        modifier = Modifier.size(topIconSize)
                                    )
                                }
                                PlayerControlLabel(
                                    visible = isMoreExpanded,
                                    label = "Audio",
                                    color = if (isAudioActive) primaryAccent else Color.White.copy(alpha = 0.85f),
                                    isBold = isAudioActive
                                )
                            }

                            // 4. Subtitles
                            val isSubtitlesActive = showSubtitleSheet || subtitleState.lines.isNotEmpty() || (!isVlcFallbackActive && isExoSubtitleSelected)
                            val subStyle = resolveTopBarControlStyle(
                                isActive = isSubtitlesActive,
                                isWhiteTheme = isWhiteTheme,
                                accentColor = primaryAccent,
                                darkTextPrimary = darkTextPrimary
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(min = topBtnSize)
                            ) {
                                PlayerIconButton(
                                    name = "Subtitles",
                                    description = "Choose embedded subtitles or load external subtitle file",
                                    enforceMinTouchTarget = false,
                                    onClick = {
                                        isMoreExpanded = false
                                        showSubtitleSheet = true
                                    },
                                    icon = Icons.Rounded.Subtitles,
                                    modifier = Modifier
                                        .size(topBtnSize)
                                        .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                                        .clip(CircleShape)
                                        .background(subStyle.background)
                                        .border(1.2.dp, subStyle.border, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Rounded.Subtitles,
                                        contentDescription = "Subtitles",
                                        tint = subStyle.contentTint,
                                        modifier = Modifier.size(topIconSize)
                                    )
                                }
                                PlayerControlLabel(
                                    visible = isMoreExpanded,
                                    label = "Subtitles",
                                    color = if (isSubtitlesActive) primaryAccent else Color.White.copy(alpha = 0.85f),
                                    isBold = isSubtitlesActive
                                )
                            }

                            // 5. Favorite / Like
                            val favStyle = resolveTopBarControlStyle(
                                isActive = isFavorite,
                                isWhiteTheme = isWhiteTheme,
                                accentColor = primaryAccent,
                                darkTextPrimary = darkTextPrimary
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(min = topBtnSize)
                            ) {
                                PlayerIconButton(
                                    name = if (isFavorite) "Remove from favorites" else "Add to favorites",
                                    description = "Save or remove this video from Favorites",
                                    enforceMinTouchTarget = false,
                                    onClick = {
                                        val newFav = !isFavorite
                                        appPreferences.toggleFavorite(currentUrl)
                                        isFavorite = newFav
                                        view.performHaptic(HapticType.MEDIUM)
                                        if (newFav) {
                                            favoriteAnimationTrigger = System.currentTimeMillis()
                                            showFavoriteAnimation = true
                                        } else {
                                            showQuickHUD("Removed from Favorites", "Removed from your favorite videos", Icons.Rounded.FavoriteBorder)
                                        }
                                    },
                                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    modifier = Modifier
                                        .testTag("video_top_favorite")
                                        .size(topBtnSize)
                                        .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                                        .clip(CircleShape)
                                        .background(favStyle.background)
                                        .border(1.2.dp, favStyle.border, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                                        tint = favStyle.contentTint,
                                        modifier = Modifier.size(topIconSize)
                                    )
                                }
                                PlayerControlLabel(
                                    visible = isMoreExpanded,
                                    label = if (isFavorite) "Liked" else "Like",
                                    color = if (isFavorite) primaryAccent else Color.White.copy(alpha = 0.85f),
                                    isBold = isFavorite
                                )
                            }

                            // 6. More Options
                            val moreStyle = resolveTopBarControlStyle(
                                isActive = isMoreExpanded,
                                isWhiteTheme = isWhiteTheme,
                                accentColor = primaryAccent,
                                darkTextPrimary = darkTextPrimary
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(min = topBtnSize)
                            ) {
                                PlayerIconButton(
                                    name = if (isMoreExpanded) "Close options" else "More options",
                                    description = "Toggle player options, timer, theme and settings",
                                    enforceMinTouchTarget = false,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = !isMoreExpanded
                                    },
                                    icon = Icons.Default.MoreVert,
                                    modifier = Modifier
                                        .size(topBtnSize)
                                        .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                                        .clip(CircleShape)
                                        .background(moreStyle.background)
                                        .border(1.2.dp, moreStyle.border, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "More",
                                        tint = moreStyle.contentTint,
                                        modifier = Modifier.size(topIconSize)
                                    )
                                }
                                PlayerControlLabel(
                                    visible = isMoreExpanded,
                                    label = "More",
                                    color = if (isMoreExpanded) primaryAccent else Color.White.copy(alpha = 0.85f),
                                    isBold = isMoreExpanded
                                )
                            }
                        }

                        // Row 1: Back + Video Name (truncated with ...) + [Landscape: Primary Controls]
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val rowMaxWidth = maxWidth
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                verticalAlignment = if (isLandscape) Alignment.Top else Alignment.CenterVertically
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.widthIn(min = topBtnSize)
                                ) {
                                    PlayerIconButton(
                                        name = "Back",
                                        description = "Exit video player and return to media list",
                                        enforceMinTouchTarget = false,
                                        onClick = {
                                            view.performHaptic(HapticType.LIGHT)
                                            handleExit()
                                        },
                                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                        modifier = Modifier
                                            .size(topBtnSize)
                                            .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                                            .clip(CircleShape)
                                            .background(inactiveStyle.background)
                                            .border(1.2.dp, inactiveStyle.border, CircleShape)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back",
                                            tint = inactiveStyle.contentTint,
                                            modifier = Modifier.size(if (isLandscape) 20.dp else 18.dp)
                                        )
                                    }
                                    PlayerControlLabel(visible = isMoreExpanded, label = "Back", color = Color.White.copy(alpha = 0.85f))
                                }
                                Spacer(Modifier.width(if (isLandscape) 10.dp else 8.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = topBtnSize),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = videoTitle,
                                            color = Color.White,
                                            fontSize = when {
                                                isLandscape -> 14.5.sp
                                                adaptive.isCompactNarrow -> 13.5.sp
                                                else -> 14.5.sp
                                            },
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isHdrVideo) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = Color(0xFFFF9800).copy(alpha = 0.22f),
                                                border = BorderStroke(0.8.dp, Color(0xFFFFB74D).copy(alpha = 0.8f))
                                            ) {
                                                Text(
                                                    text = hdrTypeLabel ?: "HDR",
                                                    color = Color(0xFFFFCC80),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (resolutionBadge != null) {
                                        Text(
                                            text = resolutionBadge,
                                            color = Color.White.copy(alpha = 0.68f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isLandscape) {
                                    Spacer(Modifier.width(10.dp))
                                    Row(
                                        modifier = Modifier
                                            .testTag("video_top_options_row")
                                            .widthIn(max = (rowMaxWidth * 0.60f).coerceAtLeast(220.dp))
                                            .horizontalScroll(rememberScrollState()),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        renderTopPrimaryOptions()
                                    }
                                }
                            }
                        }

                        if (!isLandscape) {
                            // Row 2 (Portrait): Dedicated Options Row (Background Play, Speed, Audio, Subtitles, Favorite, More)
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val optionsHorizontalArrangement = if (adaptive.isTablet) {
                                    Arrangement.spacedBy(12.dp, Alignment.End)
                                } else {
                                    Arrangement.SpaceBetween
                                }
                                Row(
                                    modifier = Modifier
                                        .testTag("video_top_options_row")
                                        .horizontalScroll(rememberScrollState())
                                        .widthIn(min = maxWidth)
                                        .padding(horizontal = if (adaptive.isTablet) 0.dp else 4.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = optionsHorizontalArrangement
                                ) {
                                    renderTopPrimaryOptions()
                                }
                            }
                        }

                        // ─── TOP OPTIONS ROW (Horizontal row of circular buttons in Accent) ───
                        AnimatedVisibility(
                            visible = isMoreExpanded,
                            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                            exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 10.dp else 8.dp, Alignment.End),
                                verticalAlignment = Alignment.Top
                            ) {
                                // 0. Equalizer / Audio Mode (swapped with Playlist)
                                TopBarOptionButton(
                                    icon = videoSoundMode.icon,
                                    label = videoSoundMode.shortName,
                                    isActive = videoSoundMode != VideoSoundMode.NORMAL,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        selectVideoSoundMode(videoSoundMode.nextEqualizerMode())
                                    },
                                    onLongClick = {
                                        view.performHaptic(HapticType.MEDIUM)
                                        isMoreExpanded = false
                                        modePicker = "Audio"
                                    }
                                )

                                // 1. Open in Folder (swapped with Repeat)
                                TopBarOptionButton(
                                    icon = Icons.Rounded.FolderOpen,
                                    label = "In Folder",
                                    isActive = false,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        openContainingFolder(context, currentUrl)
                                    }
                                )

                                // 2. Autoplay Toggle
                                TopBarOptionButton(
                                    icon = Icons.Rounded.Autorenew,
                                    label = if (isAutoPlayEnabled) "Auto ON" else "Auto OFF",
                                    isActive = isAutoPlayEnabled,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        toggleAutoPlay()
                                    }
                                )

                                // 3. Share Video (swapped with Night Mode)
                                TopBarOptionButton(
                                    icon = Icons.Rounded.Share,
                                    label = "Share",
                                    isActive = false,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        executeShareCurrentVideo()
                                    }
                                )

                                // 4. Delete Video (swapped with Sleep Timer)
                                TopBarOptionButton(
                                    icon = Icons.Rounded.Delete,
                                    label = "Delete",
                                    isActive = false,
                                    accentColor = primaryAccent,
                                    isDestructive = true,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        val currentlyPlayingBeforeDel = if (isVlcFallbackActive) vlcFallback.isPlaying.value else (exoPlayer.isPlaying || exoPlayer.playWhenReady)
                                        wasPlayingBeforeDeleteDialog.value = currentlyPlayingBeforeDel
                                        if (currentlyPlayingBeforeDel) {
                                            VideoPlaybackManager.manualPause()
                                        }
                                        if (appPreferences.isConfirmDeleteEnabled()) showDeleteConfirmDialog = true
                                        else executeDeleteCurrentVideo()
                                    }
                                )

                                // 5. Video Media Info (swapped with Ambient)
                                TopBarOptionButton(
                                    icon = Icons.Rounded.Info,
                                    label = "Media Info",
                                    isActive = false,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        showVideoInfoSheet = true
                                    }
                                )

                                // 6. Dynamic Theme
                                TopBarOptionButton(
                                    icon = Icons.Rounded.Palette,
                                    label = activeTheme.displayName,
                                    isActive = true,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        themeController.cycleColorTheme()
                                    },
                                    onLongClick = {
                                        view.performHaptic(HapticType.MEDIUM)
                                        isMoreExpanded = false
                                        showThemePickerSheet = true
                                    }
                                )

                                // 7. Playlist / Queue (swapped with Audio Mode)
                                TopBarOptionButton(
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    label = "Playlist",
                                    isActive = showPlaylistSheet,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    modifier = Modifier.testTag("video_more_playlist"),
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        showPlaylistSheet = true
                                    }
                                )

                                // 8. Repeat / Loop Toggle (swapped with In Folder)
                                TopBarOptionButton(
                                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    label = when (repeatMode) {
                                        Player.REPEAT_MODE_ONE -> "Loop 1"
                                        Player.REPEAT_MODE_ALL -> "Loop All"
                                        else -> "Repeat"
                                    },
                                    isActive = repeatMode != Player.REPEAT_MODE_OFF,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        cycleVideoRepeatMode()
                                    }
                                )

                                // 9. Favorite Toggle with Futuristic iOS 27 Animation
                                TopBarOptionButton(
                                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    label = if (isFavorite) "Favorited" else "Favorite",
                                    isActive = isFavorite,
                                    accentColor = Color(0xFFFF2A6D),
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        val newFav = !isFavorite
                                        appPreferences.toggleFavorite(currentUrl)
                                        isFavorite = newFav
                                        view.performHaptic(HapticType.MEDIUM)
                                        if (newFav) {
                                            favoriteAnimationTrigger = System.currentTimeMillis()
                                            showFavoriteAnimation = true
                                        } else {
                                            showQuickHUD("Removed from Favorites", "Removed from your favorite videos", Icons.Rounded.FavoriteBorder)
                                        }
                                    }
                                )

                                // 10. Ambient Background (3 modes: Bright -> Dark -> Off)
                                TopBarOptionButton(
                                    icon = if (ambientMode != VideoAmbientMode.OFF) Icons.Rounded.BlurOn else Icons.Rounded.BlurOff,
                                    label = when (ambientMode) {
                                        VideoAmbientMode.BRIGHT -> "Ambient Bright"
                                        VideoAmbientMode.DARK -> "Ambient Dark"
                                        VideoAmbientMode.OFF -> "Ambient OFF"
                                    },
                                    isActive = ambientMode != VideoAmbientMode.OFF,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        toggleAmbientMode()
                                    },
                                    onLongClick = {
                                        view.performHaptic(HapticType.MEDIUM)
                                        isMoreExpanded = false
                                        showAmbientSettings = true
                                    }
                                )

                                // 11. Night Mode (swapped with Share)
                                TopBarOptionButton(
                                    icon = Icons.Rounded.DarkMode,
                                    label = if (isNightMode) "Night ON" else "Night Mode",
                                    isActive = isNightMode,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isNightMode = !isNightMode
                                        appPreferences.setNightMode(isNightMode)
                                    }
                                )

                                // 12. Sleep Timer (swapped with Delete)
                                TopBarOptionButton(
                                    icon = Icons.Rounded.Timer,
                                    label = if (sleepTimerMinutes > 0) "${sleepTimerMinutes}m" else "Sleep Timer",
                                    isActive = sleepTimerMinutes > 0,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        showSleepTimerSheet = true
                                    }
                                )

                                // 13. Player Settings
                                TopBarOptionButton(
                                    icon = Icons.Rounded.Settings,
                                    label = "Settings",
                                    isActive = false,
                                    accentColor = primaryAccent,
                                    isWhiteTheme = isWhiteTheme,
                                    darkTextPrimary = darkTextPrimary,
                                    buttonSize = topBtnSize,
                                    iconSize = topIconSize,
                                    onClick = {
                                        view.performHaptic(HapticType.LIGHT)
                                        isMoreExpanded = false
                                        showSettingsOverlay = true
                                    }
                                )
                            }
                        }
                    }

                    // ─── CENTER PLAYBACK CONTROLS (Centered on Active Video Frame) ─
                    if (centerSeekText == null && doubleTapSeekSeconds == 0) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(
                                when {
                                    isLandscape -> 36.dp
                                    adaptive.isCompactNarrow -> 20.dp
                                    else -> 28.dp
                                }
                            )
                        ) {
                            // Previous Video (clean borderless icon with snappy directional spring animation)
                            val prevNudge = remember { Animatable(0f) }
                            val prevScale = remember { Animatable(1f) }
                            Box(
                                modifier = Modifier.size(52.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                    val canPlayPrev = com.example.ymediaplayer.player.VideoQueueNavigation.resolvePreviousIndex(
                                        currentIndex = currentVideoIndex,
                                        size = playlistVideos.size,
                                        repeatMode = repeatMode
                                    ) >= 0
                                    PlayerIconButton(
                                    name = "Previous video",
                                    description = "Play previous video in playlist queue",
                                    enforceMinTouchTarget = false,
                                    onClick = {
                                        if (!canPlayPrev) return@PlayerIconButton
                                        coroutineScope.launch {
                                            launch {
                                                prevNudge.snapTo(-10f)
                                                prevNudge.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 520f))
                                            }
                                            launch {
                                                prevScale.snapTo(0.76f)
                                                prevScale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 560f))
                                            }
                                        }
                                        playPreviousVideo()
                                    },
                                    icon = Icons.Rounded.SkipPrevious,
                                    enabled = canPlayPrev,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous video",
                                        tint = if (canPlayPrev) (if (isWhiteTheme) Color.White else primaryAccent) else (if (isWhiteTheme) Color.White.copy(alpha = 0.35f) else primaryAccent.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .graphicsLayer {
                                                translationX = prevNudge.value
                                                scaleX = prevScale.value
                                                scaleY = prevScale.value
                                            }
                                    )
                                }
                            }

                            // Play/Pause (clean borderless icon with spring scale-morph + pulse ring)
                            val activePosForEnd = activePositionMs()
                            val isEnded = if (isVlcFallbackActive) {
                                vlcFallback.hasEnded.value || (duration > 0L && activePosForEnd >= duration - 500L)
                            } else {
                                exoPlayer.playbackState == Player.STATE_ENDED || (duration > 0L && activePosForEnd >= duration - 500L)
                            }
                            val centerPlayPauseIcon = if (isPlaying) Icons.Rounded.Pause else if (isEnded) Icons.Rounded.Replay else Icons.Rounded.PlayArrow
                            val videoPlayBounce = rememberPlayPauseBounceScale(centerPlayPauseIcon)
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .graphicsLayer {
                                        scaleX = videoPlayBounce
                                        scaleY = videoPlayBounce
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                PlayerIconButton(
                                    name = if (isPlaying) "Pause" else "Play",
                                    description = if (isPlaying) "Pause video playback" else "Resume video playback",
                                    enforceMinTouchTarget = false,
                                    onClick = togglePlayPause,
                                    icon = centerPlayPauseIcon,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    AnimatedPlayPauseIcon(
                                        icon = centerPlayPauseIcon,
                                        contentDescription = "Play/Pause",
                                        tint = if (isWhiteTheme) Color.White else primaryAccent,
                                        iconSize = 46.dp,
                                        ringColor = if (isWhiteTheme) Color.White else primaryAccent
                                    )
                                }
                            }

                            // Next Video (clean borderless icon with snappy directional spring animation)
                            val nextNudge = remember { Animatable(0f) }
                            val nextScale = remember { Animatable(1f) }
                            Box(
                                modifier = Modifier.size(52.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                    val canPlayNext = com.example.ymediaplayer.player.VideoQueueNavigation.resolveNextIndex(
                                        currentIndex = currentVideoIndex,
                                        size = playlistVideos.size,
                                        repeatMode = repeatMode,
                                        isShuffleOn = isShuffleOn
                                    ) >= 0
                                    PlayerIconButton(
                                    name = "Next video",
                                    description = "Play next video in playlist queue",
                                    enforceMinTouchTarget = false,
                                    onClick = {
                                        if (!canPlayNext) return@PlayerIconButton
                                        coroutineScope.launch {
                                            launch {
                                                nextNudge.snapTo(10f)
                                                nextNudge.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 520f))
                                            }
                                            launch {
                                                nextScale.snapTo(0.76f)
                                                nextScale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 560f))
                                            }
                                        }
                                        playNextVideo()
                                    },
                                    icon = Icons.Rounded.SkipNext,
                                    enabled = canPlayNext,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipNext,
                                        contentDescription = "Next video",
                                        tint = if (canPlayNext) (if (isWhiteTheme) Color.White else primaryAccent) else (if (isWhiteTheme) Color.White.copy(alpha = 0.35f) else primaryAccent.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .graphicsLayer {
                                                translationX = nextNudge.value
                                                scaleX = nextScale.value
                                                scaleY = nextScale.value
                                            }
                                    )
                                }
                            }
                        }
                    }

                    // ─── BOTTOM SECTION: Time/Rotate, Progress Bar & Media Control Buttons ──
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(
                                start = safeStartPadding,
                                end = safeEndPadding,
                                bottom = safeBottomPadding
                            )
                            .onSizeChanged { bottomBarContentHeightPx = it.height },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {

                        // Above Seekbar Row: Left has clickable elapsed/remaining timestamp, Right has Enhanced Mode Button
                        val effectiveDuration = maxOf(duration, activeDurationMs()).toFloat().coerceAtLeast(1f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            PlaybackTimeLabel(
                                positionMs = { if (isDraggingSeek) scrubPosition.toLong() else currentPosition },
                                durationMs = maxOf(duration, activeDurationMs()),
                                showRemaining = showRemainingTime,
                                onClick = {
                                    view.performHaptic(HapticType.LIGHT)
                                    showRemainingTime = !showRemainingTime
                                }
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Haptics toggle button (immediately left of Enhanced mode)
                                val hapticsStyle = resolveTopBarControlStyle(
                                    isActive = isVideoHaptics,
                                    isWhiteTheme = isWhiteTheme,
                                    accentColor = primaryAccent,
                                    darkTextPrimary = darkTextPrimary
                                )
                                val bottomMiniBtnSize = if (isLandscape) 32.dp else 36.dp
                                val bottomMiniIconSize = if (isLandscape) 17.dp else 19.dp
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    PlayerIconButton(
                                        name = "Haptics",
                                        description = if (isVideoHaptics) "Adaptive haptics enabled" else "Adaptive haptics disabled",
                                        enforceMinTouchTarget = !isLandscape,
                                        onClick = toggleVideoHaptics,
                                        onLongClick = { showHapticTuning = true },
                                        icon = Icons.Rounded.Vibration,
                                        modifier = Modifier
                                            .size(bottomMiniBtnSize)
                                            .shadow(
                                                elevation = if (isVideoHaptics) 8.dp else 4.dp,
                                                shape = CircleShape,
                                                ambientColor = if (isVideoHaptics) primaryAccent.copy(alpha = 0.65f) else Color.Black.copy(0.4f),
                                                spotColor = if (isVideoHaptics) primaryAccent.copy(alpha = 0.65f) else Color.Black.copy(0.4f)
                                            )
                                            .clip(CircleShape)
                                            .background(hapticsStyle.background)
                                            .border(
                                                width = if (isVideoHaptics) 1.4.dp else 1.2.dp,
                                                brush = hapticsStyle.border,
                                                shape = CircleShape
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Vibration,
                                            contentDescription = "Haptics",
                                            tint = hapticsStyle.contentTint,
                                            modifier = Modifier.size(bottomMiniIconSize)
                                        )
                                    }
                                    PlayerControlLabel(
                                        visible = isMoreExpanded,
                                        label = "Haptics",
                                        color = if (isVideoHaptics) primaryAccent else Color.White.copy(alpha = 0.85f),
                                        isBold = isVideoHaptics
                                    )
                                }

                                // Enhanced mode toggle with original-picture comparison.
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    PlayerIconButton(
                                        name = "Enhanced mode",
                                        description = "Crisp detail, deep dynamic range, and rich cinematic color",
                                        enforceMinTouchTarget = !isLandscape,
                                        onClick = toggleSuperAiEnhance,
                                        icon = Icons.Rounded.AutoAwesome,
                                        modifier = Modifier
                                            .size(bottomMiniBtnSize)
                                            .shadow(
                                                elevation = if (isSuperAiEnhance) 8.dp else 4.dp,
                                                shape = CircleShape,
                                                ambientColor = if (isSuperAiEnhance) Color(0xFF00F5D4).copy(alpha = 0.65f) else Color.Black.copy(0.4f),
                                                spotColor = if (isSuperAiEnhance) Color(0xFF00BBF9).copy(alpha = 0.65f) else Color.Black.copy(0.4f)
                                            )
                                            .clip(CircleShape)
                                            .background(
                                                if (isSuperAiEnhance) {
                                                    Brush.sweepGradient(
                                                        listOf(
                                                            Color(0xFF00F5D4),
                                                            Color(0xFF00BBF9),
                                                            Color(0xFF9B5DE5),
                                                            Color(0xFFF15BB5),
                                                            Color(0xFF00F5D4)
                                                        )
                                                    )
                                                } else {
                                                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.35f)))
                                                }
                                            )
                                            .border(
                                                width = if (isSuperAiEnhance) 1.6.dp else 1.2.dp,
                                                brush = if (isSuperAiEnhance) {
                                                    Brush.linearGradient(listOf(Color.White, Color(0xFF00F5D4)))
                                                } else {
                                                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.40f), primaryAccent.copy(alpha = 0.35f)))
                                                },
                                                shape = CircleShape
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "Enhanced mode",
                                            tint = if (isSuperAiEnhance) Color.White else Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(bottomMiniIconSize)
                                        )
                                    }
                                    PlayerControlLabel(
                                        visible = isMoreExpanded,
                                        label = if (isSuperAiEnhance) "Enhanced" else "Enhance",
                                        color = if (isSuperAiEnhance) Color(0xFF00F5D4) else Color.White.copy(alpha = 0.85f),
                                        isBold = isSuperAiEnhance
                                    )
                                }
                            }
                        }

                        // Full-Width Direct Seekbar with Instant Tap-to-Seek + VSync 60/120Hz Interpolation
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 28.dp) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp)
                            ) {
                                val totalWidth = maxWidth
                                val isRtl = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                                var smoothSeekMs by remember(currentUrl) {
                                    mutableLongStateOf(currentPosition)
                                }
                                LaunchedEffect(currentPosition, isPlaying, isDraggingSeek, effectiveDuration) {
                                    if (!isDraggingSeek) {
                                        smoothSeekMs = currentPosition.coerceIn(0L, effectiveDuration.toLong().coerceAtLeast(1L))
                                    }
                                    if (isPlaying && !isDraggingSeek && effectiveDuration > 1f) {
                                        val maxDurLong = effectiveDuration.toLong()
                                        val basePos = currentPosition.coerceIn(0L, maxDurLong)
                                        val baseClock = android.os.SystemClock.elapsedRealtime()
                                        val latestSpeed = playbackSpeed
                                        while (isActive) {
                                            androidx.compose.runtime.withFrameMillis { _ ->
                                                val elapsed = ((android.os.SystemClock.elapsedRealtime() - baseClock) * latestSpeed).toLong()
                                                smoothSeekMs = (basePos + elapsed).coerceIn(0L, maxDurLong)
                                            }
                                        }
                                    }
                                }
                                val rawSliderVal = if (isDraggingSeek) scrubPosition else smoothSeekMs.toFloat()
                                val curVal = (if (rawSliderVal.isFinite()) rawSliderVal else 0f).coerceIn(0f, effectiveDuration)
                                val playFraction = (curVal / effectiveDuration.coerceAtLeast(1f)).coerceIn(0f, 1f)

                                // Finger seeking preview directly above the slider circle (moves with the slider thumb)
                                if (isDraggingSeek && !isInPiP) {
                                    val cardLeft = (totalWidth * playFraction - 75.dp).coerceIn(0.dp, (totalWidth - 150.dp).coerceAtLeast(0.dp))
                                    val pointerOffset = (totalWidth * playFraction - cardLeft).coerceIn(10.dp, 140.dp)
                                    Box(
                                        modifier = Modifier
                                            .layout { measurable, constraints ->
                                                val placeable = measurable.measure(constraints)
                                                layout(0, 0) {
                                                    placeable.placeRelative(cardLeft.roundToPx(), (-124).dp.roundToPx())
                                                }
                                            }
                                            .width(150.dp)
                                            .zIndex(20f)
                                    ) {
                                        VideoSeekPreview(
                                            url = currentUrl,
                                            positionMs = scrubPosition.toLong(),
                                            primaryAccent = primaryAccent,
                                            pointerOffset = pointerOffset
                                        )
                                    }
                                }

                                val latestEffectiveDuration by rememberUpdatedState(effectiveDuration)
                                val latestBarSeek by rememberUpdatedState(::seekFromBar)
                                val trackHorizontalInsetDp = 7.dp
                                val thumbVisualSize = if (isDraggingSeek) 18.dp else 14.dp

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .smoothFrameRate(LocalObservedRefreshRate.current)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Playback seek bar"
                                            progressBarRangeInfo = ProgressBarRangeInfo(curVal, 0f..effectiveDuration)
                                            setProgress { targetValue ->
                                                val clampedMs = targetValue.toLong()
                                                    .coerceIn(0L, effectiveDuration.toLong().coerceAtLeast(1L))
                                                latestBarSeek(clampedMs)
                                                smoothSeekMs = currentPosition
                                                true
                                            }
                                        }
                                        .pointerInput(currentUrl, isRtl) {
                                            val touchSlopPx = viewConfiguration.touchSlop
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()

                                                val widthPx = size.width.toFloat().coerceAtLeast(1f)
                                                val thumbRadiusPx = with(density) { trackHorizontalInsetDp.toPx() }
                                                val durMs = latestEffectiveDuration

                                                fun computeTargetMs(x: Float): Long = SeekBarMath.positionMsFromTouchX(
                                                    touchX = x,
                                                    widthPx = widthPx,
                                                    durationMs = durMs,
                                                    thumbRadiusPx = thumbRadiusPx,
                                                    isRtl = isRtl
                                                )

                                                var latestTargetMs = computeTargetMs(down.position.x)
                                                var hasMoved = false
                                                isDraggingSeek = true
                                                isTouchingControls = true
                                                scrubPosition = latestTargetMs.toFloat()
                                                controlsInteractionTimestamp = System.currentTimeMillis()
                                                lastSeekMilestone = if (durMs > 0f) ((latestTargetMs / durMs) * 4f).toInt() else -1

                                                var completedCleanly = false
                                                try {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!change.pressed) {
                                                            if (hasMoved && !change.isConsumed && change.position.x.isFinite()) {
                                                                latestTargetMs = computeTargetMs(change.position.x)
                                                            }
                                                            change.consume()
                                                            completedCleanly = true
                                                            break
                                                        }
                                                        val dx = abs(change.position.x - down.position.x)
                                                        if (hasMoved || dx > touchSlopPx) {
                                                            hasMoved = true
                                                        }
                                                        val movedMs = computeTargetMs(change.position.x)
                                                        latestTargetMs = movedMs
                                                        scrubPosition = movedMs.toFloat()
                                                        controlsInteractionTimestamp = System.currentTimeMillis()
                                                        if (durMs > 0f) {
                                                            val milestone = ((movedMs / durMs) * 4f).toInt()
                                                            if (milestone != lastSeekMilestone) {
                                                                lastSeekMilestone = milestone
                                                                view.performHaptic(HapticType.LIGHT)
                                                            }
                                                        }
                                                        change.consume()
                                                    }
                                                } finally {
                                                    if (completedCleanly) {
                                                        isDraggingSeek = false
                                                        isTouchingControls = false
                                                        controlsInteractionTimestamp = System.currentTimeMillis()
                                                        if (!hasMoved) {
                                                            view.performHaptic(HapticType.TICK)
                                                        }
                                                        latestBarSeek(latestTargetMs)
                                                        smoothSeekMs = currentPosition
                                                    } else {
                                                        isDraggingSeek = false
                                                        isTouchingControls = false
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = trackHorizontalInsetDp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.22f))
                                            .drawBehind {
                                                val dur = effectiveDuration
                                                val trackVal = (if (isDraggingSeek) scrubPosition else smoothSeekMs.toFloat()).coerceIn(0f, dur)
                                                val trackFraction = (trackVal / dur).coerceIn(0f, 1f)
                                                // Draw true downloaded piece portions in YELLOW
                                                for (range in downloadedRanges) {
                                                    val left = if (isRtl) size.width * (1f - range.endInclusive) else size.width * range.start
                                                    val right = if (isRtl) size.width * (1f - range.start) else size.width * range.endInclusive
                                                    if (right > left) {
                                                        drawRect(
                                                            color = Color(0xFFFFD600).copy(alpha = 0.90f),
                                                            topLeft = Offset(left, 0f),
                                                            size = Size(right - left, size.height)
                                                        )
                                                    }
                                                }
                                                // Draw active played track in primaryAccent
                                                if (trackFraction > 0f) {
                                                    val fillWidth = size.width * trackFraction
                                                    val leftX = if (isRtl) size.width - fillWidth else 0f
                                                    drawRect(
                                                        color = if (isWhiteTheme) whiteShade1 else primaryAccent,
                                                        topLeft = Offset(leftX, 0f),
                                                        size = Size(fillWidth, size.height)
                                                    )
                                                }
                                            }
                                    )

                                    val thumbOffsetX = (totalWidth - trackHorizontalInsetDp * 2) * playFraction
                                    Box(
                                        modifier = Modifier
                                            .offset(x = thumbOffsetX + trackHorizontalInsetDp - thumbVisualSize / 2)
                                            .size(thumbVisualSize)
                                            .shadow(4.dp, CircleShape, ambientColor = Color.Black.copy(0.4f))
                                            .clip(CircleShape)
                                            .background(if (isWhiteTheme) whiteShade1 else primaryAccent)
                                            .border(
                                                2.dp,
                                                if (isWhiteTheme) darkTextPrimary else Color.White,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }

                        // Bottom controls: Lock, Aspect Ratio and Picture-in-Picture.
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .widthIn(min = maxWidth)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Top
                            ) {
                            val bottomIconTint = if (isWhiteTheme) Color.White else primaryAccent
                            val bottomCircleBg = if (isWhiteTheme) {
                                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.08f)))
                            } else {
                                Brush.verticalGradient(listOf(Color(0xFF252636), Color(0xFF11121C)))
                            }
                            val bottomCircleBorder = if (isWhiteTheme) {
                                BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f)).brush
                            } else {
                                Brush.verticalGradient(listOf(primaryAccent.copy(0.6f), primaryAccent.copy(0.2f)))
                            }
                            val bottomActionBtnSize = if (isLandscape) 38.dp else 42.dp
                            val bottomActionIconSize = if (isLandscape) 20.dp else 22.dp
                            // 1. Lock Controls
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                PlayerIconButton(
                                    name = "Lock controls",
                                    description = "Prevent accidental touches on screen during playback",
                                    enforceMinTouchTarget = !isLandscape,
                                    onClick = {
                                        view.performHaptic(HapticType.MEDIUM)
                                        isLocked = true
                                    },
                                    icon = Icons.Rounded.LockOpen,
                                    modifier = Modifier
                                        .size(bottomActionBtnSize)
                                        .clip(CircleShape)
                                        .background(bottomCircleBg)
                                        .border(1.2.dp, bottomCircleBorder, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Rounded.LockOpen,
                                        contentDescription = "Lock controls",
                                        tint = bottomIconTint,
                                        modifier = Modifier.size(bottomActionIconSize)
                                    )
                                }
                                PlayerControlLabel(visible = isMoreExpanded, label = "Lock", color = Color.White.copy(alpha = 0.85f))
                            }

                            // 2. Rotate Screen (Swapped with Aspect Ratio)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                PlayerIconButton(
                                    name = "Rotate screen",
                                    description = "Toggle landscape and portrait video orientation",
                                    enforceMinTouchTarget = !isLandscape,
                                    onClick = {
                                        overrideAnchorQuadrant = lastPhysicalQuadrant
                                        manualOrientationOverride = if (isLandscape) {
                                            VideoOrientationPolicy.ManualOrientation.PORTRAIT
                                        } else {
                                            VideoOrientationPolicy.ManualOrientation.LANDSCAPE
                                        }
                                    },
                                    icon = Icons.Rounded.ScreenRotation,
                                    modifier = Modifier
                                        .size(bottomActionBtnSize)
                                        .clip(CircleShape)
                                        .background(bottomCircleBg)
                                        .border(1.2.dp, bottomCircleBorder, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Rounded.ScreenRotation,
                                        contentDescription = "Rotate Screen",
                                        tint = bottomIconTint,
                                        modifier = Modifier.size(bottomActionIconSize)
                                    )
                                }
                                PlayerControlLabel(visible = isMoreExpanded, label = "Rotate", color = Color.White.copy(alpha = 0.85f))
                            }

                            // 3. Picture-in-Picture
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                PlayerIconButton(
                                    name = "Picture-in-Picture",
                                    description = "Continue watching video in floating window over other apps",
                                    enforceMinTouchTarget = !isLandscape,
                                    onClick = enterPiP,
                                    icon = Icons.Rounded.PictureInPicture,
                                    modifier = Modifier
                                        .size(bottomActionBtnSize)
                                        .clip(CircleShape)
                                        .background(bottomCircleBg)
                                        .border(1.2.dp, bottomCircleBorder, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Rounded.PictureInPicture,
                                        contentDescription = "PiP",
                                        tint = bottomIconTint,
                                        modifier = Modifier.size(bottomActionIconSize)
                                    )
                                }
                                PlayerControlLabel(visible = isMoreExpanded, label = "PiP", color = Color.White.copy(alpha = 0.85f))
                            }

                            // 4. Aspect Ratio / Fit Screen (Swapped with Rotate Screen)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                PlayerIconButton(
                                    name = "Aspect ratio",
                                    description = "Cycle fit screen, zoom, stretch, and 16:9 / 4:3 ratios",
                                    enforceMinTouchTarget = !isLandscape,
                                    onClick = cycleResizeMode,
                                    icon = Icons.Rounded.FitScreen,
                                    modifier = Modifier
                                        .size(bottomActionBtnSize)
                                        .clip(CircleShape)
                                        .background(bottomCircleBg)
                                        .border(1.2.dp, bottomCircleBorder, CircleShape)
                                ) {
                                    Icon(
                                        Icons.Rounded.FitScreen,
                                        contentDescription = "Aspect ratio",
                                        tint = bottomIconTint,
                                        modifier = Modifier.size(bottomActionIconSize)
                                    )
                                }
                                PlayerControlLabel(visible = isMoreExpanded, label = "Aspect", color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                        }
                    }
                }

                // ─── Screen Locked Floating Unlock Button ─────────────────────
                if (isLocked) {
                    PlayerIconButton(
                        name = "Unlock controls",
                        description = "Restore touch gestures and on-screen playback controls",
                        onClick = { 
                            view.performHaptic(HapticType.MEDIUM)
                            isLocked = false 
                        },
                        icon = Icons.Rounded.Lock,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                start = safeStartPadding + 16.dp,
                                bottom = safeBottomPadding + 12.dp
                            )
                            .size(54.dp)
                            .shadow(14.dp, CircleShape, ambientColor = primaryAccent, spotColor = primaryAccent)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(Color(0xFF28293B), Color(0xFF101118))))
                            .border(2.dp, primaryAccent, CircleShape)
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Unlock",
                            tint = if (isWhiteTheme) Color.White else primaryAccent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
        }
            // ─── Bounded Corridor for Brightness & Volume Gesture Sliders (Strictly Zero Overlap) ───
            if (!isLocked && !isInPiP) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = sliderCorridorTopDp, bottom = sliderCorridorBottomDp)
                        .zIndex(20f)
                ) {
                    val corridorHeightDp = maxHeight
                    val preferredBarHeight = when {
                        adaptive.isTablet -> if (isLandscape) 260.dp else 280.dp
                        isLandscape -> 236.dp
                        adaptive.isCompactNarrow -> 212.dp
                        else -> 232.dp
                    }
                    // Give both Brightness and Volume sliders full available corridor height across phones & tablets
                    val barHeight = minOf(preferredBarHeight, (corridorHeightDp - 8.dp).coerceAtLeast(112.dp))
                    val volumeBarHeight = barHeight
                    val brightnessBarHeight = barHeight
                    val sliderSideInset = maxOf(
                        if (isLandscape) 20.dp else if (adaptive.isCompactNarrow) 8.dp else 12.dp,
                        safeStartPadding
                    )
                    val sliderEndInset = maxOf(
                        if (isLandscape) 20.dp else if (adaptive.isCompactNarrow) 8.dp else 12.dp,
                        safeEndPadding
                    )

                    // ─── Brightness Slider + Companion Auto-Brightness Toggle (Left Side) ───
                    AnimatedVisibility(
                        visible = showBrightnessBar,
                        enter = fadeIn(tween(140)) + slideInHorizontally(initialOffsetX = { -it / 2 }),
                        exit = fadeOut(tween(250)) + slideOutHorizontally(targetOffsetX = { -it / 2 }),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = sliderSideInset)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VerticalGestureBar(
                                icon = if (isAutoBrightness) Icons.Rounded.BrightnessAuto else Icons.Rounded.LightMode,
                                percentage = brightnessPct,
                                label = "${(brightnessPct * 100).roundToInt()}%",
                                gradient = gestureBrush,
                                glowColor = glowColor,
                                barHeight = brightnessBarHeight,
                                backdrop = activeVideoBackdrop,
                                modifier = Modifier.testTag("video_brightness_bar"),
                                onDragStateChange = { touching ->
                                    isBrightnessBarInteracting = touching
                                    if (touching) {
                                        showBrightnessBar = true
                                        brightnessTouchTrigger = 0L
                                    } else {
                                        brightnessTouchTrigger = System.currentTimeMillis()
                                        appPreferences.setLastPlayerBrightness(brightnessPct)
                                    }
                                },
                                onHeaderClick = toggleAutoBrightness,
                                onValueChange = {
                                    brightnessPct = it.coerceIn(0.01f, 1f)
                                    hasUserAdjustedBrightness = true
                                    if (isAutoBrightness) {
                                        isAutoBrightness = false
                                        appPreferences.setAutoBrightnessEnabled(false)
                                    }
                                    showBrightnessBar = true
                                    if (!isBrightnessBarInteracting) {
                                        brightnessTouchTrigger = System.currentTimeMillis()
                                    }
                                }
                            )

                            Box(
                                modifier = Modifier
                                    .testTag("video_brightness_auto_button")
                                    .size(32.dp)
                                    .shadow(4.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.55f))
                                    .clip(CircleShape)
                                    .background(
                                        if (isAutoBrightness) {
                                            if (isWhiteTheme) Color.White.copy(alpha = 0.92f) else primaryAccent.copy(alpha = 0.30f)
                                        } else {
                                            Color.Black.copy(alpha = 0.58f)
                                        }
                                    )
                                    .border(
                                        width = 1.1.dp,
                                        color = if (isAutoBrightness) {
                                            if (isWhiteTheme) Color.White else primaryAccent.copy(alpha = 0.95f)
                                        } else {
                                            Color.White.copy(alpha = 0.32f)
                                        },
                                        shape = CircleShape
                                    )
                                    .semantics {
                                        contentDescription = if (isAutoBrightness) {
                                            "Phone system brightness on"
                                        } else {
                                            "Phone system brightness off"
                                        }
                                    }
                                    .combinedClickable(
                                        role = Role.Button,
                                        onClick = {
                                            view.performHaptic(HapticType.TICK)
                                            toggleAutoBrightness()
                                        },
                                        onLongClick = {
                                            view.performHaptic(HapticType.MEDIUM)
                                            activeElementTooltip = ElementTooltipData(
                                                name = "System Brightness",
                                                description = if (isAutoBrightness) {
                                                    "Using phone system brightness (tap to switch to manual)"
                                                } else {
                                                    "Manual video brightness (tap to follow phone system brightness)"
                                                },
                                                icon = Icons.Rounded.BrightnessAuto
                                            )
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BrightnessAuto,
                                    contentDescription = null,
                                    tint = if (isAutoBrightness) {
                                        if (isWhiteTheme) darkTextPrimary else primaryAccent
                                    } else {
                                        Color.White.copy(alpha = 0.85f)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // ─── Volume Slider (Right Side) ────────────────────────────────────────
                    AnimatedVisibility(
                        visible = showVolumeBar,
                        enter = fadeIn(tween(140)) + slideInHorizontally(initialOffsetX = { it / 2 }),
                        exit = fadeOut(tween(250)) + slideOutHorizontally(targetOffsetX = { it / 2 }),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = sliderEndInset)
                    ) {
                        val displayVolPct = volumePct.coerceIn(0f, 1.0f)
                        VerticalGestureBar(
                            icon = if (isMuted || displayVolPct <= 0f) Icons.AutoMirrored.Rounded.VolumeOff else if (displayVolPct < 0.5f) Icons.AutoMirrored.Rounded.VolumeDown else Icons.AutoMirrored.Rounded.VolumeUp,
                            percentage = if (isMuted) 0f else displayVolPct,
                            maxPercentage = 1.0f,
                            label = if (isMuted) "Muted" else "${(displayVolPct * 100).roundToInt()}%",
                            gradient = gestureBrush,
                            glowColor = glowColor,
                            barHeight = volumeBarHeight,
                            backdrop = activeVideoBackdrop,
                            modifier = Modifier.testTag("video_volume_bar"),
                            onDragStateChange = { touching ->
                                isVolumeBarInteracting = touching
                                lastVolumeDragMs = android.os.SystemClock.elapsedRealtime()
                                if (touching) {
                                    showVolumeBar = true
                                    volumeTouchTrigger = 0L
                                } else {
                                    volumeTouchTrigger = System.currentTimeMillis()
                                }
                            },
                            onValueChange = {
                                if (isMuted) {
                                    isMuted = false
                                    exoPlayer.volume = 1f
                                    if (isVlcFallbackActive) vlcFallback.setMuted(false)
                                    appPreferences.setPlayerMuted(false)
                                }
                                applyVideoVolume(it)
                                showVolumeBar = true
                                if (!isVolumeBarInteracting) {
                                    volumeTouchTrigger = System.currentTimeMillis()
                                }
                            }
                        )
                    }
                }
            }
            // ─── Sleek Instant Element Tooltip HUD Badge (Auto-Collapses in 2 Seconds) ───
            AnimatedVisibility(
                visible = activeElementTooltip != null,
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.90f, animationSpec = tween(140)),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.90f, animationSpec = tween(180)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = hudTopOffsetDp, start = 20.dp, end = 20.dp)
                    .zIndex(9999f)
            ) {
                activeElementTooltip?.let { tooltip ->
                    ElementTooltipPill(tooltip, primaryAccent)
                }
            }
        } // End of outer Box

    // ─── Settings In-Player Overlay (Preserves video playback & supports PiP anywhere) ───
    if (showSettingsOverlay && !isInPiP) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showSettingsOverlay = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = c.baseBackground
            ) {
                SettingsScreen(
                    onBack = { showSettingsOverlay = false }
                )
            }
        }
    }

    LaunchedEffect(showSettingsOverlay) {
        if (!showSettingsOverlay) {
            ambientMode = VideoAmbientMode.fromPref(appPreferences.getVideoAmbientMode())
            ambientIntensity = appPreferences.getAmbientGlowStrength().coerceIn(0.2f, 1.8f)
            ambientSpread = appPreferences.getVideoAmbientSpread()
            ambientBatterySaver = appPreferences.isVideoAmbientBatterySaver()
            pictureStrength = appPreferences.getVideoModeStrength("picture")
            sharpnessStrength = appPreferences.getVideoModeStrength("sharpness")
            videoColorProfile = VideoColorProfile.fromId(appPreferences.getVideoColorProfile())
            videoSharpnessLevel = VideoSharpnessLevel.fromId(appPreferences.getVideoSharpnessLevel())
            currentContrast = appPreferences.getVideoCustomContrast()
            currentSaturation = appPreferences.getVideoCustomSaturation()
            currentBrightness = appPreferences.getVideoCustomBrightness()
            currentWarmth = appPreferences.getVideoCustomWarmth()
            currentSharpness = appPreferences.getVideoCustomSharpness()
            isSuperAiEnhance = appPreferences.isSuperAiEnhanceEnabled()
            isVideoHaptics = appPreferences.isVideoHapticsEnabled()
            videoSoundMode = VideoSoundMode.fromId(appPreferences.getVideoRouteSoundMode(audioRoute))
            audioStrength = appPreferences.getVideoRouteSoundStrength(audioRoute)
            volumeLeveling = appPreferences.isVideoVolumeLevelingEnabled(audioRoute)
            isNightMode = appPreferences.isNightMode()
            isBackgroundAudio = appPreferences.isBackgroundPlayEnabled()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                buildPipParams()?.let { params ->
                    try { activity?.setPictureInPictureParams(params) } catch (_: Exception) {}
                }
            }
            resizeMode = appPreferences.getDefaultResizeMode()
            subtitleDesign = appPreferences.getSubtitleDesign()
            applySubtitleDesign(playerView, subtitleDesign, appPreferences, activeTheme.primaryAccent.toArgb())
            if (appPreferences.isKeepScreenAwake()) {
                activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

        // ─── Adaptive Playlist Sheet (Bottom Sheet in Portrait, Right Panel in Landscape) ───
        val playlistSheetController = rememberExpandableSheetController()
        val playlistSheetScope = rememberCoroutineScope()
        LaunchedEffect(showPlaylistSheet) {
            if (!showPlaylistSheet) {
                playlistSheetController.resetImmediate()
            }
        }
        AnimatedVisibility(
            visible = showPlaylistSheet,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180))
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = (0.65f + 0.25f * playlistSheetController.expansion.value)
                                .coerceIn(0f, 0.90f)
                        )
                    )
                    .pointerInput(Unit) {
                        detectTapGestures { showPlaylistSheet = false }
                    }
            ) {
                var playlistSheetTab by remember { mutableIntStateOf(0) }
                val density = LocalDensity.current
                val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val expansion = if (!isLandscape) playlistSheetController.expansion.value.coerceIn(0f, 1f) else 0f
                val dismissOffsetPx = if (!isLandscape) playlistSheetController.dismissOffsetPx.value.coerceAtLeast(0f) else 0f
                val fullHeightPx = constraints.maxHeight
                var collapsedHeightPx by remember { mutableIntStateOf(0) }
                val effectiveCollapsedPx = if (collapsedHeightPx > 0) collapsedHeightPx else (fullHeightPx * 0.72f).roundToInt()
                val dragRangePx = (fullHeightPx - effectiveCollapsedPx).coerceAtLeast(160).toFloat()
                val dismissThresholdPx = (effectiveCollapsedPx * 0.28f).coerceAtLeast(140f)
                val isExpanding = !isLandscape && (expansion > 0.001f || playlistSheetController.isDragging || playlistSheetController.expansion.isRunning)

                val panelEnter = if (isLandscape) {
                    slideInHorizontally(
                        initialOffsetX = { it },
                        animationSpec = tween(280, easing = FastOutSlowInEasing)
                    )
                } else {
                    slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = tween(280, easing = FastOutSlowInEasing)
                    )
                }

                val panelExit = if (isLandscape) {
                    slideOutHorizontally(
                        targetOffsetX = { it },
                        animationSpec = tween(220)
                    )
                } else {
                    slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(220)
                    )
                }

                val portraitCornerDp = (24f * (1f - expansion)).coerceAtLeast(0f).dp
                val panelShape = if (isLandscape) {
                    RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 0.dp, bottomEnd = 0.dp)
                } else {
                    RoundedCornerShape(topStart = portraitCornerDp, topEnd = portraitCornerDp, bottomStart = 0.dp, bottomEnd = 0.dp)
                }

                val portraitMaxWidthDp = if (maxWidth > 540.dp) {
                    androidx.compose.ui.unit.lerp(540.dp, maxWidth, expansion)
                } else {
                    maxWidth
                }
                val panelModifier = if (isLandscape) {
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .widthIn(min = 340.dp, max = 460.dp)
                        .fillMaxWidth(0.46f)
                        .padding(
                            top = safeTopPadding,
                            bottom = safeBottomPadding,
                            end = safeEndPadding
                        )
                } else {
                    val heightModifier = if (isExpanding) {
                        val hPx = ExpandableSheetMath.computeInterpolatedHeightPx(
                            collapsedHeightPx = effectiveCollapsedPx,
                            fullHeightPx = fullHeightPx,
                            expansionFraction = expansion
                        )
                        Modifier.height(with(density) { hPx.toDp() })
                    } else {
                        Modifier.fillMaxHeight(0.72f)
                    }
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .widthIn(max = portraitMaxWidthDp)
                        .padding(bottom = safeBottomPadding * (1f - expansion))
                        .then(heightModifier)
                        .onSizeChanged { size ->
                            if (!playlistSheetController.isDragging &&
                                playlistSheetController.expansion.value <= 0.001f &&
                                !playlistSheetController.expansion.isRunning &&
                                size.height > 0
                            ) {
                                collapsedHeightPx = size.height
                            }
                        }
                        .offset { androidx.compose.ui.unit.IntOffset(0, dismissOffsetPx.roundToInt()) }
                }

                val effectivePlaylistAppColors = if (isWhiteTheme) {
                    c.copy(
                        textPrimary = darkTextPrimary,
                        textSecondary = darkTextSecondary,
                        textHint = darkTextHint,
                        cardBgElevated = whiteShade2,
                        glassBgNested = Color(0xFFE2E8F0).copy(alpha = 0.75f),
                        glassBorder = Color(0xFFCBD5E1),
                        dropdownBg = Color(0xFFFFFFFF),
                        onAccent = darkTextPrimary
                    )
                } else c

                val playlistPanelBg = if (isWhiteTheme) {
                    Brush.linearGradient(
                        listOf(
                            Color(0xFFFFFFFF).copy(alpha = 0.96f),
                            Color(0xFFF8FAFC).copy(alpha = 0.97f),
                            Color(0xFFF1F5F9).copy(alpha = 0.98f)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF161824),
                            Color(0xFF10111A),
                            primaryAccent.copy(alpha = 0.14f)
                        )
                    )
                }

                val playlistPanelBorder = if (isWhiteTheme) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFFFFFFFF),
                            Color(0xFFE2E8F0).copy(alpha = 0.85f),
                            Color(0xFFCBD5E1).copy(alpha = 0.5f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(
                            primaryAccent.copy(alpha = 0.6f),
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent
                        )
                    )
                }

                AnimatedVisibility(
                    visible = showPlaylistSheet,
                    enter = panelEnter,
                    exit = panelExit,
                    modifier = if (isLandscape) Modifier.align(Alignment.CenterEnd) else Modifier.align(Alignment.BottomCenter)
                ) {
                    Box(
                        modifier = panelModifier
                            .background(playlistPanelBg, shape = panelShape)
                            .border(width = 1.2.dp, brush = playlistPanelBorder, shape = panelShape)
                            .clip(panelShape)
                            .pointerInput(Unit) {
                                detectTapGestures { /* consume taps inside drawer */ }
                            }
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = if (isLandscape) 14.dp else 4.dp,
                                bottom = if (isLandscape) 14.dp else (14.dp + safeBottomPadding * expansion)
                            )
                    ) {
                        CompositionLocalProvider(LocalAppColors provides effectivePlaylistAppColors) {
                            val playlistHeaderDragModifier = if (!isLandscape) {
                                Modifier.expandableSheetDragHandle(
                                    controller = playlistSheetController,
                                    scope = playlistSheetScope,
                                    dragRangePx = dragRangePx,
                                    allowDismissDragDown = true,
                                    dismissThresholdPx = dismissThresholdPx,
                                    onDismiss = { showPlaylistSheet = false },
                                    enableTapToggle = false
                                )
                            } else Modifier
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (!isLandscape) {
                                    ExpandableSheetPillHandle(
                                        modifier = Modifier.expandableSheetDragHandle(
                                            controller = playlistSheetController,
                                            scope = playlistSheetScope,
                                            dragRangePx = dragRangePx,
                                            allowDismissDragDown = true,
                                            dismissThresholdPx = dismissThresholdPx,
                                            onDismiss = { showPlaylistSheet = false },
                                            enableTapToggle = true
                                        ),
                                        tint = if (isWhiteTheme) Color(0xFFCBD5E1) else Color.White.copy(alpha = 0.36f),
                                        topStatusInsetDp = statusBarTopDp,
                                        baseTopPaddingDp = 10.dp,
                                        bottomPaddingDp = 8.dp,
                                        expansionFraction = expansion
                                    )
                                }
                                // Header
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(playlistHeaderDragModifier),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (playlistSheetTab == 0) "Playlist" else "Bookmarks",
                                            color = if (isWhiteTheme) darkTextPrimary else c.textPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (playlistSheetTab == 0) "${playlistVideos.size} videos" else "${bookmarksList.size} bookmarks",
                                            color = if (isWhiteTheme) darkTextSecondary else c.textSecondary,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    IconButton(
                                        onClick = { showPlaylistSheet = false },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Close",
                                            tint = if (isWhiteTheme) darkTextPrimary else c.textPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                var playlistSortOrder by remember { mutableStateOf(SortOrder.DATE) }
                                var showPlaylistSortMenu by remember { mutableStateOf(false) }
                                val sortedPlaylistVideos = remember(playlistVideos, playlistSortOrder) {
                                    playlistVideos.sortVideosWithOrder(playlistSortOrder)
                                }

                                // Tab selector & Sort button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (playlistSheetTab == 0) {
                                                        if (isWhiteTheme) whiteShade1 else primaryAccent
                                                    } else {
                                                        if (isWhiteTheme) whiteShade2 else c.glassBgNested
                                                    }
                                                )
                                                .then(
                                                    if (isWhiteTheme) {
                                                        Modifier
                                                            .border(
                                                                1.dp,
                                                                if (playlistSheetTab == 0) Color(0xFFCBD5E1) else Color(0xFFE2E8F0),
                                                                RoundedCornerShape(10.dp)
                                                            )
                                                            .shadow(if (playlistSheetTab == 0) 3.dp else 0.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black.copy(0.08f))
                                                    } else Modifier
                                                )
                                                .clickable { playlistSheetTab = 0 }
                                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "Videos (${playlistVideos.size})",
                                                color = if (playlistSheetTab == 0) {
                                                    if (isWhiteTheme) darkTextPrimary else Color.White
                                                } else {
                                                    if (isWhiteTheme) darkTextSecondary else c.textSecondary
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (playlistSheetTab == 1) {
                                                        if (isWhiteTheme) whiteShade1 else primaryAccent
                                                    } else {
                                                        if (isWhiteTheme) whiteShade2 else c.glassBgNested
                                                    }
                                                )
                                                .then(
                                                    if (isWhiteTheme) {
                                                        Modifier
                                                            .border(
                                                                1.dp,
                                                                if (playlistSheetTab == 1) Color(0xFFCBD5E1) else Color(0xFFE2E8F0),
                                                                RoundedCornerShape(10.dp)
                                                            )
                                                            .shadow(if (playlistSheetTab == 1) 3.dp else 0.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black.copy(0.08f))
                                                    } else Modifier
                                                )
                                                .clickable { playlistSheetTab = 1 }
                                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "Bookmarks (${bookmarksList.size})",
                                                color = if (playlistSheetTab == 1) {
                                                    if (isWhiteTheme) darkTextPrimary else Color.White
                                                } else {
                                                    if (isWhiteTheme) darkTextSecondary else c.textSecondary
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    if (playlistSheetTab == 0) {
                                        Box {
                                            IconButton(
                                                onClick = { showPlaylistSortMenu = true },
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isWhiteTheme) whiteShade2 else c.glassBgNested)
                                                    .border(1.dp, if (isWhiteTheme) Color(0xFFE2E8F0) else Color.Transparent, RoundedCornerShape(8.dp))
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.Sort,
                                                    contentDescription = "Sort",
                                                    tint = if (isWhiteTheme) darkTextPrimary else primaryAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }

                                            DropdownMenu(
                                                expanded = showPlaylistSortMenu,
                                                onDismissRequest = { showPlaylistSortMenu = false },
                                                containerColor = if (isWhiteTheme) Color(0xFFFFFFFF) else c.dropdownBg,
                                                modifier = Modifier.border(1.dp, if (isWhiteTheme) Color(0xFFE2E8F0) else c.glassBorder, RoundedCornerShape(12.dp))
                                            ) {
                                                Text(
                                                    "SORT PLAYLIST",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isWhiteTheme) darkTextHint else c.textHint,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                                )
                                                HorizontalDivider(color = if (isWhiteTheme) Color(0xFFE2E8F0) else c.glassBorder.copy(alpha = 0.5f))
                                                listOf(
                                                    SortOrder.DATE to ("Date Added (Newest)" to Icons.Rounded.Schedule),
                                                    SortOrder.DATE_ASC to ("Date Added (Oldest)" to Icons.Rounded.Schedule),
                                                    SortOrder.NAME to ("Name (A to Z)" to Icons.Rounded.SortByAlpha),
                                                    SortOrder.NAME_DESC to ("Name (Z to A)" to Icons.Rounded.SortByAlpha),
                                                    SortOrder.SIZE to ("Size (Largest)" to Icons.Rounded.Storage),
                                                    SortOrder.SIZE_ASC to ("Size (Smallest)" to Icons.Rounded.Storage),
                                                    SortOrder.DURATION to ("Duration (Longest)" to Icons.Rounded.Schedule),
                                                    SortOrder.DURATION_ASC to ("Duration (Shortest)" to Icons.Rounded.Schedule)
                                                ).forEach { (order, pair) ->
                                                    val (label, icon) = pair
                                                    val isSelected = playlistSortOrder == order
                                                    val itemAccent = if (isWhiteTheme) darkTextPrimary else primaryAccent
                                                    DropdownMenuItem(
                                                        leadingIcon = {
                                                            Icon(icon, contentDescription = null, tint = if (isSelected) itemAccent else if (isWhiteTheme) darkTextSecondary else c.textSecondary, modifier = Modifier.size(16.dp))
                                                        },
                                                        text = {
                                                            Text(label, color = if (isSelected) itemAccent else if (isWhiteTheme) darkTextPrimary else c.textPrimary, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                                                        },
                                                        trailingIcon = {
                                                            if (isSelected) {
                                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = itemAccent, modifier = Modifier.size(16.dp))
                                                            }
                                                        },
                                                        onClick = {
                                                            playlistSortOrder = order
                                                            showPlaylistSortMenu = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(12.dp))

                                if (playlistSheetTab == 0) {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(sortedPlaylistVideos, key = { index, item -> "${index}_${item.uri}" }) { index, item ->
                                            val isCurrent = item.uri.toString() == currentUrl
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (isWhiteTheme) {
                                                            if (isCurrent) whiteShade1 else whiteShade2.copy(alpha = 0.75f)
                                                        } else {
                                                            if (isCurrent) primaryAccent.copy(alpha = 0.22f) else c.cardBgElevated
                                                        }
                                                    )
                                                    .border(
                                                        width = if (isCurrent) 1.5.dp else 1.dp,
                                                        color = if (isWhiteTheme) {
                                                            if (isCurrent) Color(0xFF0F172A).copy(alpha = 0.20f) else Color(0xFFE2E8F0)
                                                        } else {
                                                            if (isCurrent) primaryAccent else c.glassBorder
                                                        },
                                                        shape = RoundedCornerShape(12.dp)
                                                    )
                                                    .then(
                                                        if (isWhiteTheme && isCurrent) {
                                                            Modifier.shadow(4.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black.copy(0.08f))
                                                        } else Modifier
                                                    )
                                                    .clickable {
                                                        playVideoItem(item)
                                                        showPlaylistSheet = false
                                                    }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // 0. Track Number
                                                Box(
                                                    modifier = Modifier.width(26.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${index + 1}",
                                                        color = if (isWhiteTheme) {
                                                            if (isCurrent) darkTextPrimary else darkTextSecondary
                                                        } else {
                                                            if (isCurrent) primaryAccent else c.textSecondary
                                                        },
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }

                                                Spacer(Modifier.width(4.dp))

                                                // 1. Video Thumbnail
                                                Box(
                                                    modifier = Modifier
                                                        .size(width = 76.dp, height = 48.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color.Black.copy(alpha = 0.5f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    AsyncImage(
                                                        model = remember(item.uri) {
                                                            buildVideoThumbnailRequest(context, item.uri, item.duration)
                                                        },
                                                        contentDescription = item.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                    if (isCurrent) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .background(Color.Black.copy(alpha = 0.45f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.PlayArrow,
                                                                contentDescription = "Playing",
                                                                tint = if (isWhiteTheme) whiteShade1 else primaryAccent,
                                                                modifier = Modifier.size(24.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                Spacer(Modifier.width(10.dp))

                                                // 2. Metadata: Name, Size, and Duration
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = item.title,
                                                        color = if (isWhiteTheme) {
                                                            if (isCurrent) darkTextPrimary else darkTextPrimary.copy(alpha = 0.88f)
                                                        } else {
                                                            if (isCurrent) primaryAccent else c.textPrimary
                                                        },
                                                        fontSize = 13.5.sp,
                                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(Modifier.height(3.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = formatSize(item.size),
                                                            color = if (isWhiteTheme) darkTextSecondary else c.textSecondary,
                                                            fontSize = 11.5.sp,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                        Text(
                                                            text = "•",
                                                            color = if (isWhiteTheme) darkTextHint else c.textHint,
                                                            fontSize = 11.5.sp
                                                        )
                                                        Text(
                                                            text = formatTime(item.duration),
                                                            color = if (isWhiteTheme) darkTextSecondary else c.textSecondary,
                                                            fontSize = 11.5.sp,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }

                                                    if (isCurrent && duration > 0) {
                                                        Spacer(Modifier.height(4.dp))
                                                        val barFillColor = if (isWhiteTheme) darkTextPrimary else primaryAccent
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(2.5.dp)
                                                                .clip(RoundedCornerShape(1.2.dp))
                                                                .background(if (isWhiteTheme) Color(0xFFE2E8F0) else c.glassBorder)
                                                                .drawBehind {
                                                                    val prog = (currentPosition.toFloat() / duration).coerceIn(0f, 1f)
                                                                    if (prog > 0f) {
                                                                        drawRect(
                                                                            color = barFillColor,
                                                                            size = Size(size.width * prog, size.height)
                                                                        )
                                                                    }
                                                                }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Bookmarks list
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        item {
                                            Button(
                                                onClick = {
                                                    appPreferences.saveBookmark(currentUrl, currentPosition, "")
                                                    bookmarksList = appPreferences.getBookmarks(currentUrl)
                                                    AppToast.show(context, "Bookmark added at ${formatTime(currentPosition)}")
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isWhiteTheme) whiteShade1 else primaryAccent,
                                                    contentColor = if (isWhiteTheme) darkTextPrimary else Color.White
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        if (isWhiteTheme) {
                                                            Modifier
                                                                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                                                                .shadow(3.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black.copy(0.08f))
                                                        } else Modifier
                                                    )
                                            ) {
                                                Icon(
                                                    Icons.Rounded.BookmarkAdd,
                                                    contentDescription = null,
                                                    tint = if (isWhiteTheme) darkTextPrimary else Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    "+ Add Bookmark at ${formatTime(currentPosition)}",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isWhiteTheme) darkTextPrimary else Color.White
                                                )
                                            }
                                        }
                                        if (bookmarksList.isEmpty()) {
                                            item {
                                                Box(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("No bookmarks saved yet", color = if (isWhiteTheme) darkTextHint else c.textHint, fontSize = 13.sp)
                                                }
                                            }
                                        } else {
                                            items(bookmarksList) { bookmark ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(if (isWhiteTheme) whiteShade1 else c.cardBgElevated)
                                                        .border(1.dp, if (isWhiteTheme) Color(0xFFE2E8F0) else c.glassBorder, RoundedCornerShape(12.dp))
                                                        .then(
                                                            if (isWhiteTheme) Modifier.shadow(2.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black.copy(0.05f))
                                                            else Modifier
                                                        )
                                                        .clickable {
                                                            safeSeek(bookmark.first)
                                                            showPlaylistSheet = false
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Bookmark,
                                                        contentDescription = null,
                                                        tint = if (isWhiteTheme) darkTextPrimary else primaryAccent,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = bookmark.second.ifBlank { "Bookmark" },
                                                            color = if (isWhiteTheme) darkTextPrimary else c.textPrimary,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = formatTime(bookmark.first),
                                                            color = if (isWhiteTheme) darkTextPrimary else primaryAccent,
                                                            fontSize = 12.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            appPreferences.deleteBookmark(currentUrl, bookmark.first)
                                                            bookmarksList = appPreferences.getBookmarks(currentUrl)
                                                        },
                                                        modifier = Modifier.size(30.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Delete",
                                                            tint = if (isWhiteTheme) Color(0xFFEF5350) else c.textSecondary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }



        // ─── Mini Playback Speed Dialog ──────────────────────────────────────
        if (showSpeedSheet) {
            MiniSpeedDialog(
                currentSpeed = playbackSpeed,
                onSpeedChange = { newSpeed ->
                    view.performHaptic(HapticType.LIGHT)
                    playbackSpeed = newSpeed
                    exoPlayer.playbackParameters = PlaybackParameters(newSpeed)
                    if (isVlcFallbackActive) vlcFallback.setSpeed(newSpeed)
                    if (appPreferences.isRememberPlaybackSpeed()) {
                        appPreferences.setLastPlaybackSpeed(newSpeed)
                    }
                },
                accentColor = primaryAccent,
                onDismiss = { showSpeedSheet = false }
            )
        }

        // ─── Mini Sleep Timer Dialog ──────────────────────────────────────────
        if (showSleepTimerSheet) {
            MiniSleepTimerDialog(
                currentMinutes = sleepTimerMinutes,
                onSelectTimer = { mins ->
                    VideoPlaybackManager.setSleepTimer(mins)
                    showSleepTimerSheet = false
                },
                accentColor = primaryAccent,
                onDismiss = { showSleepTimerSheet = false }
            )
        }

        // ─── Theme Picker Dialog (Right-Docked) ───────────────────────────────
        if (showThemePickerSheet) {
            RightSidePanelDialog(
                onDismiss = { showThemePickerSheet = false },
                accentColor = primaryAccent,
                title = "Player Themes",
                icon = Icons.Rounded.Palette,
                maxWidthDp = 350
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerTheme.entries.forEach { theme ->
                        val isSelected = activeTheme == theme
                        val isWhiteOption = theme == PlayerTheme.WHITE
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) {
                                        if (isWhiteTheme) whiteShade1 else theme.primaryAccent.copy(alpha = 0.18f)
                                    } else c.glassBgNested
                                )
                                .border(
                                    1.5.dp,
                                    if (isSelected) {
                                        if (isWhiteTheme) Color(0xFFCBD5E1) else theme.primaryAccent
                                    } else c.glassBorder,
                                    RoundedCornerShape(14.dp)
                                )
                                .then(
                                    if (isSelected && isWhiteTheme) Modifier.shadow(3.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black.copy(0.08f))
                                    else Modifier
                                )
                                .clickable {
                                    themeController.updateColorTheme(theme)
                                    showThemePickerSheet = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(theme.primaryAccent, theme.secondaryAccent)))
                                    .border(
                                        1.dp,
                                        if (isWhiteOption) Color(0xFFCBD5E1) else Color.Transparent,
                                        CircleShape
                                    )
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    theme.displayName,
                                    color = if (isSelected) {
                                        if (isWhiteTheme) darkTextPrimary else theme.primaryAccent
                                    } else c.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(theme.description, color = c.textSecondary, fontSize = 11.5.sp)
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isWhiteTheme) darkTextPrimary else theme.primaryAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ─── Audio Tracks & Language Dialog ───
        if (showAudioTrackSheet) {
            AudioTracksDialog(
                exoPlayer = exoPlayer,
                vlcFallback = vlcFallback.takeIf { isVlcFallbackActive },
                accentColor = primaryAccent,
                onDismiss = { showAudioTrackSheet = false }
            )
        }

        // ─── Subtitles & Captions Dialog (Tracks + Online Subtitles + Styles) ───
        if (showSubtitleSheet) {
            SubtitlesDialog(
                exoPlayer = exoPlayer,
                videoTitle = videoTitle,
                subtitleState = subtitleState,
                cinemaShowId = cinemaShowId,
                cinemaSeason = cinemaSeason,
                cinemaEpisode = cinemaEpisode,
                cinemaIsSeries = cinemaIsSeries,
                onOpenTools = { showSubtitleSheet = false; showSubtitleTools = true },
                onSelectEmbedded = { subtitleState.useEmbedded(preserveSelection = true) },
                subtitleDesign = subtitleDesign,
                onSubtitleDesignChange = { newDesign ->
                    subtitleDesign = newDesign
                    applySubtitleDesign(playerView, newDesign, appPreferences, activeTheme.primaryAccent.toArgb())
                    styleSubtitleView(externalSubtitleView, newDesign, appPreferences, activeTheme.primaryAccent.toArgb())
                    appPreferences.saveSubtitleDesign(newDesign)
                },
                accentColor = primaryAccent,
                onDismiss = { showSubtitleSheet = false }
            )
        }

        // ─── Mini Video Details Dialog ────────────────────────────────────────
        if (showSubtitleTools) {
            VideoSubtitleTools(subtitleState, playerView, externalSubtitleView, subtitleDesign,
                onSeek = { safeSeek(it) }, onDismiss = { showSubtitleTools = false })
        }

        if (showAmbientSettings) {
            PlayerAmbientSettings(
                ambientMode = ambientMode,
                intensity = ambientIntensity,
                spread = ambientSpread,
                saturation = ambientSaturation,
                batterySaver = ambientBatterySaver,
                onModeSelect = { mode ->
                    ambientMode = mode
                    appPreferences.setVideoAmbientMode(mode.prefValue)
                },
                onIntensity = { ambientIntensity = it; appPreferences.setAmbientGlowStrength(it) },
                onSpread = { ambientSpread = it; appPreferences.setVideoAmbientSpread(it) },
                onSaturation = { ambientSaturation = it; appPreferences.setVideoAmbientSaturation(it) },
                onBatterySaver = { ambientBatterySaver = it; appPreferences.setVideoAmbientBatterySaver(it) },
                onDismiss = { showAmbientSettings = false }
            )
        }

        modePicker?.let { category ->
            val unavailable = when {
                category == "Audio" -> null
                safePlaybackMode -> "Picture adjustments are unavailable in compatibility mode."
                isHdrVideo -> "Original HDR is preserved. Picture adjustments are available for SDR videos."
                isSuperAiEnhance -> "Turn off Enhanced mode to adjust these settings."
                Build.VERSION.SDK_INT < 31 -> "Picture adjustments require Android 12 or newer."
                category == "Sharpness" && Build.VERSION.SDK_INT < 33 -> "Sharpness requires Android 13 or newer."
                else -> null
            }
            val choices = when (category) {
                "Video" -> VideoColorProfile.entries.map { PlayerModeOption(it.id, it.displayName, it.description) }
                "Sharpness" -> VideoSharpnessLevel.entries.map { PlayerModeOption(it.id, it.displayName, it.description) }
                else -> VideoSoundMode.entries.map { PlayerModeOption(it.id, it.displayName, it.description, true) }
            }
            val selected = when (category) {
                "Video" -> videoColorProfile.id
                "Sharpness" -> videoSharpnessLevel.id
                else -> videoSoundMode.id
            }
            PlayerModePicker(category, choices, selected, primaryAccent, unavailable,
                onDismiss = { previewOriginal = false; modePicker = null },
                strength = when (category) { "Video" -> pictureStrength; "Sharpness" -> sharpnessStrength; else -> audioStrength },
                onStrengthChange = {
                    when (category) {
                        "Video" -> { pictureStrength = it; appPreferences.setVideoModeStrength("picture", it) }
                        "Sharpness" -> { sharpnessStrength = it; appPreferences.setVideoModeStrength("sharpness", it) }
                        else -> {
                            audioStrength = it
                            applyAcoustics(if (previewOriginal) VideoSoundMode.NORMAL else videoSoundMode, it, volumeLeveling && !previewOriginal, safePlaybackMode)
                            appPreferences.setVideoRouteSoundStrength(audioRoute, it)
                        }
                    }
                },
                onReset = {
                    previewOriginal = false
                    if (category != "Audio") {
                        isSuperAiEnhance = false
                        appPreferences.setSuperAiEnhanceEnabled(false)
                    }
                    when (category) {
                        "Video" -> { selectVideoColorProfile(VideoColorProfile.NORMAL); pictureStrength = 1f; appPreferences.setVideoModeStrength("picture", 1f) }
                        "Sharpness" -> { selectVideoSharpness(VideoSharpnessLevel.OFF); sharpnessStrength = 1f; appPreferences.setVideoModeStrength("sharpness", 1f) }
                        else -> {
                            audioStrength = 1f
                            volumeLeveling = false
                            selectVideoSoundMode(VideoSoundMode.NORMAL)
                            appPreferences.setVideoRouteSoundStrength(audioRoute, 1f)
                            appPreferences.setVideoVolumeLevelingEnabled(audioRoute, false)
                        }
                    }
                },
                previewOriginal = previewOriginal, onPreview = {
                    previewOriginal = it
                    if (category == "Audio") {
                        applyAcoustics(if (it) VideoSoundMode.NORMAL else videoSoundMode, audioStrength, volumeLeveling && !it, safePlaybackMode)
                    }
                },
                normalize = if (category == "Audio") volumeLeveling else null,
                onNormalizeChange = {
                    volumeLeveling = it
                    applyAcoustics(if (previewOriginal) VideoSoundMode.NORMAL else videoSoundMode, audioStrength, it && !previewOriginal, safePlaybackMode)
                    appPreferences.setVideoVolumeLevelingEnabled(audioRoute, it)
                },
                routeLabel = if (category == "Audio") audioRoute else "",
                onSelect = { id ->
                    view.performHaptic(HapticType.LIGHT)
                    when (category) {
                        "Video" -> selectVideoColorProfile(VideoColorProfile.fromId(id))
                        "Sharpness" -> selectVideoSharpness(VideoSharpnessLevel.fromId(id))
                        else -> selectVideoSoundMode(VideoSoundMode.fromId(id))
                    }
                })
        }

        if (showVideoInfoSheet) {
            MiniVideoDetailsDialog(
                exoPlayer = exoPlayer,
                title = videoTitle,
                currentUrl = currentUrl,
                durationMs = duration,
                accentColor = primaryAccent,
                fallbackFps = effectiveFps,
                isVlcActive = isVlcFallbackActive,
                vlcWidth = vlcW,
                vlcHeight = vlcH,
                vlcFps = vlcFallback.videoFps.floatValue,
                onDismiss = { showVideoInfoSheet = false }
            )
        }

        if (showDeleteConfirmDialog) {
            val hasRecycleBin = FileManager.supportsRecycleBin()
            AlertDialog(
                onDismissRequest = {
                    showDeleteConfirmDialog = false
                    if (wasPlayingBeforeDeleteDialog.value) {
                        VideoPlaybackManager.manualPlay()
                    }
                },
                title = {
                    Text(
                        if (hasRecycleBin) "Move to Recycle Bin?" else "Delete Video?",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        if (hasRecycleBin)
                            "\"$videoTitle\" will be moved to your device's Recycle Bin where it can be restored for a limited time."
                        else
                            "Are you sure you want to permanently delete \"$videoTitle\"? This action cannot be undone.",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteConfirmDialog = false
                            isMoreExpanded = false
                            executeDeleteCurrentVideo()
                        }
                    ) {
                        Text(
                            if (hasRecycleBin) "Move to Bin" else "Delete permanently",
                            color = Color(0xFFEF5350),
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showDeleteConfirmDialog = false
                        if (wasPlayingBeforeDeleteDialog.value) {
                            VideoPlaybackManager.manualPlay()
                        }
                    }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.70f))
                    }
                },
                containerColor = Color(0xFF1E202C),
                shape = RoundedCornerShape(20.dp)
            )
        }


        // ─── Pre-Roll Torrent Stream Buffering Overlay ────────────────────────
        val showStreamOverlay = streamTorrentHash != null && (!isStreamReady || !hasRenderedFirstFrame) && !isInPiP
        androidx.compose.animation.AnimatedVisibility(
            visible = showStreamOverlay,
            enter = androidx.compose.animation.fadeIn(animationSpec = androidx.compose.animation.core.tween(300)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(700))
        ) {
            StreamPreRollBufferingOverlay(
                title = if (streamTitle.isNotBlank()) streamTitle else videoTitle,
                posterUrl = streamPosterUrl,
                backdropUrl = streamBackdropUrl,
                logoUrl = streamLogoUrl,
                streamHash = streamTorrentHash ?: "",
                isStreamReady = isStreamReady,
                onCancel = { handleExit() }
            )
        }

        // ─── Futuristic iOS 27 Full-Screen Favorite Animation ─────────────────
        if (showFavoriteAnimation) {
            FuturisticIos27FavoriteAnimation(
                trigger = favoriteAnimationTrigger,
                onFinished = { showFavoriteAnimation = false }
            )
        }

    }
}

// ─── FUTURISTIC IOS 27 FAVORITE ANIMATION OVERLAY ────────────────────────────
@Composable
private fun FuturisticIos27FavoriteAnimation(
    trigger: Long,
    onFinished: () -> Unit
) {
    if (trigger <= 0L) return

    val animProgress = remember(trigger) { Animatable(0f) }

    LaunchedEffect(trigger) {
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1400, easing = LinearEasing)
        )
        onFinished()
    }

    val progress = animProgress.value

    val backdropAlpha = when {
        progress < 0.15f -> progress / 0.15f
        progress < 0.70f -> 1f
        else -> ((1f - progress) / 0.30f).coerceIn(0f, 1f)
    }.coerceIn(0f, 1f)

    val heartScale = when {
        progress < 0.25f -> {
            val t = progress / 0.25f
            1.35f * FastOutSlowInEasing.transform(t)
        }
        progress < 0.45f -> {
            val t = (progress - 0.25f) / 0.20f
            1.35f - (0.35f * t)
        }
        progress < 0.70f -> 1.0f + 0.04f * kotlin.math.sin((progress - 0.45f) * 20f)
        else -> {
            val t = (progress - 0.70f) / 0.30f
            1.0f + 0.25f * t
        }
    }

    val heartAlpha = when {
        progress < 0.08f -> progress / 0.08f
        progress < 0.72f -> 1f
        else -> ((1f - progress) / 0.28f).coerceIn(0f, 1f)
    }.coerceIn(0f, 1f)

    val ring1Progress = (progress / 0.65f).coerceIn(0f, 1f)
    val ring2Progress = ((progress - 0.08f) / 0.65f).coerceIn(0f, 1f)
    val ring3Progress = ((progress - 0.16f) / 0.65f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f),
        contentAlignment = Alignment.Center
    ) {
        // Holographic Backdrop with Cyber Neon Glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF2A6D).copy(alpha = 0.26f * backdropAlpha),
                            Color(0xFF9B5DE5).copy(alpha = 0.15f * backdropAlpha),
                            Color.Black.copy(alpha = 0.52f * backdropAlpha)
                        )
                    )
                )
        )

        // Custom Canvas for Shockwave Rings & Cyber Particle Burst
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = this.center

            // Ring 1 (Electric Neon Pink)
            if (ring1Progress > 0f) {
                val r1 = size.minDimension * 0.42f * ring1Progress
                val alpha1 = (1f - ring1Progress) * heartAlpha
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF2A6D).copy(alpha = alpha1 * 0.9f),
                            Color(0xFF00F5D4).copy(alpha = alpha1 * 0.4f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r1 + 8f
                    ),
                    center = center,
                    radius = r1,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx() * (1f - ring1Progress * 0.5f))
                )
            }

            // Ring 2 (Cyber Cyan & Electric Purple)
            if (ring2Progress > 0f) {
                val r2 = size.minDimension * 0.54f * ring2Progress
                val alpha2 = (1f - ring2Progress) * heartAlpha
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF00F5D4).copy(alpha = alpha2 * 0.85f),
                            Color(0xFF9B5DE5).copy(alpha = alpha2 * 0.35f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r2 + 6f
                    ),
                    center = center,
                    radius = r2,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx() * (1f - ring2Progress * 0.5f))
                )
            }

            // Ring 3 (Outer Sonic Halo)
            if (ring3Progress > 0f) {
                val r3 = size.minDimension * 0.65f * ring3Progress
                val alpha3 = (1f - ring3Progress) * heartAlpha
                drawCircle(
                    color = Color.White.copy(alpha = alpha3 * 0.65f),
                    center = center,
                    radius = r3,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                )
            }

            // 24 Cyber Holographic Particles Bursting in 360 Degrees
            val numParticles = 24
            for (i in 0 until numParticles) {
                val angle = (i.toFloat() / numParticles) * 2f * Math.PI.toFloat()
                val speed = 0.75f + ((i % 5) * 0.12f)
                val pProgress = (progress * speed).coerceIn(0f, 1f)
                val dist = size.minDimension * 0.38f * FastOutSlowInEasing.transform(pProgress)
                val px = center.x + kotlin.math.cos(angle) * dist
                val py = center.y + kotlin.math.sin(angle) * dist
                val pAlpha = (1f - pProgress) * heartAlpha
                if (pAlpha > 0f) {
                    val pColor = when (i % 4) {
                        0 -> Color(0xFFFF2A6D)
                        1 -> Color(0xFF00F5D4)
                        2 -> Color(0xFFFFB703)
                        else -> Color(0xFFFFFFFF)
                    }
                    val pSize = (4.dp.toPx() + (i % 3) * 1.5.dp.toPx()) * (1f - pProgress * 0.4f)
                    drawCircle(
                        color = pColor.copy(alpha = pAlpha),
                        center = Offset(px, py),
                        radius = pSize
                    )
                    drawCircle(
                        color = pColor.copy(alpha = pAlpha * 0.35f),
                        center = Offset(px, py),
                        radius = pSize * 2.2f
                    )
                }
            }
        }

        // Center Animated Content: Hologram Heart & Cyber Pill
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = heartScale
                    scaleY = heartScale
                    alpha = heartAlpha
                }
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(130.dp)
            ) {
                // Layer 1: Ambient Neon Glow Aura
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFF2A6D).copy(alpha = 0.55f),
                                    Color(0xFF9B5DE5).copy(alpha = 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Layer 2: Main Radiant Heart
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF2A6D),
                    modifier = Modifier
                        .size(92.dp)
                        .shadow(
                            elevation = 28.dp,
                            shape = CircleShape,
                            ambientColor = Color(0xFFFF2A6D),
                            spotColor = Color(0xFFFF007F)
                        )
                )

                // Layer 3: Inner Specular White Sheen
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.40f),
                    modifier = Modifier.size(76.dp)
                )
            }
        }
    }
}

// ─── CINEMATIC PRE-ROLL TORRENT STREAM BUFFERING OVERLAY (HOPE-STYLE) ───────
@Composable
private fun StreamPreRollBufferingOverlay(
    title: String,
    posterUrl: String,
    backdropUrl: String,
    logoUrl: String,
    streamHash: String,
    isStreamReady: Boolean = false,
    onCancel: () -> Unit
) {
    val allDownloads by TorrentEngine.downloads.collectAsState()
    val normalizedStreamHash = remember(streamHash) {
        TorrentEngine.normalizeInfoHash(streamHash) ?: streamHash.lowercase().trim()
    }
    val state = allDownloads[normalizedStreamHash] ?: allDownloads[streamHash]
    val dlBytes = state?.downloadedBytes ?: 0L
    var headBufferedBytes by remember(streamHash) { mutableLongStateOf(0L) }
    var targetBufferBytes by remember(streamHash) { mutableLongStateOf(TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES) }
    LaunchedEffect(streamHash, isStreamReady) {
        if (streamHash.isBlank()) return@LaunchedEffect
        if (isStreamReady) {
            targetBufferBytes = withContext(Dispatchers.IO) { TorrentEngine.getRequiredBufferBytes(streamHash) }
            headBufferedBytes = targetBufferBytes
            return@LaunchedEffect
        }
        while (true) {
            val (req, head) = withContext(Dispatchers.IO) {
                TorrentEngine.getRequiredBufferBytes(streamHash) to
                    TorrentEngine.getAvailableDownloadedBytesFrom(streamHash, 0L)
            }
            targetBufferBytes = req
            headBufferedBytes = head
            kotlinx.coroutines.delay(250)
        }
    }
    val displayBufferedBytes = if (isStreamReady) targetBufferBytes else headBufferedBytes.coerceAtMost(targetBufferBytes)
    val progressFraction = if (isStreamReady) 1f else (displayBufferedBytes.toFloat() / targetBufferBytes.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "streamBufferingProgress"
    )

    // Elapsed timer for stalled swarm detection
    var secondsWaiting by remember(streamHash) { mutableIntStateOf(0) }
    LaunchedEffect(streamHash) {
        secondsWaiting = 0
        while (true) {
            kotlinx.coroutines.delay(1000)
            secondsWaiting++
        }
    }

    val isSwarmStalled = secondsWaiting >= 15 && (state?.downloadedBytes ?: 0L) < 200_000L && (state?.downloadSpeed ?: 0L) == 0L && (state?.seeds ?: 0) == 0

    val infiniteTransition = rememberInfiniteTransition(label = "hopeScreenTransition")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.982f,
        targetValue = 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hopeLogoBreath"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.52f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hopeGlowAlpha"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "stalledWarningPulse"
    )

    val chromaticBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF00E5FF),
                Color(0xFF7C4DFF),
                Color(0xFFFF4081),
                Color(0xFFFFD54F),
                Color(0xFF00E5FF)
            )
        )
    }

    val bgImage = remember(backdropUrl, posterUrl) {
        if (backdropUrl.isNotBlank()) backdropUrl else posterUrl
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080D16))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        // 1. High-definition Blurred Backdrop (28dp blur, 32% alpha)
        if (bgImage.isNotBlank()) {
            AsyncImage(
                model = bgImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
                    .blur(28.dp)
            )
        }

        // 2. Cinematic Vignette Gradient Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.85f),
                        0.30f to Color.Black.copy(alpha = 0.35f),
                        0.70f to Color.Black.copy(alpha = 0.45f),
                        1.0f to Color.Black.copy(alpha = 0.95f)
                    )
                )
        )

        // 3. Ambient Center Radial Glow
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(380.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF00E5FF).copy(alpha = glowAlpha * 0.22f),
                            Color(0xFF7C4DFF).copy(alpha = glowAlpha * 0.14f),
                            Color.Transparent
                        )
                    )
                )
        )

        // 4. Top Glass Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.statusBars))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Cancel Stream",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "CINEMA STREAMING",
                    color = Color(0xFF00E5FF),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp
                )
            }

            // Audio & Subtitles badge
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Subtitles,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Subtitles",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 5. Center Cinematic Reveal Content
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Breathing Logo / Spaced Title Box
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = breathScale
                        scaleY = breathScale
                    }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                if (logoUrl.isNotBlank()) {
                    // TMDB Official Title Logo PNG
                    // Layer 1: Base Faded / Desaturated Layer (22% opacity)
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .heightIn(max = 130.dp)
                            .alpha(0.22f)
                    )
                    // Layer 2: Full Color Reveal Layer (Horizontal clip 0% -> 100%)
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .heightIn(max = 130.dp)
                            .drawWithContent {
                                clipRect(
                                    left = 0f,
                                    top = 0f,
                                    right = size.width * animatedProgress,
                                    bottom = size.height
                                ) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                    )
                } else {
                    // Styled Spaced Typography Title (e.g. H  O  P  E)
                    val spacedTitle = title.trim().uppercase().map { "$it " }.joinToString("").trim()
                    // Layer 1: Base Faded Translucent Lettering
                    Text(
                        text = spacedTitle,
                        color = Color.White.copy(alpha = 0.20f),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 6.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Layer 2: Prismatic Chromatic Reveal (Horizontal clip 0% -> 100%)
                    Text(
                        text = spacedTitle,
                        style = TextStyle(
                            brush = chromaticBrush,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 6.sp,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.drawWithContent {
                            clipRect(
                                left = 0f,
                                top = 0f,
                                right = size.width * animatedProgress,
                                bottom = size.height
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            // Linear Progress Bar (Matching friend's thin horizontal line)
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF), Color(0xFFFF4081))
                            )
                        )
                )
            }

            Spacer(Modifier.height(14.dp))

            // Telemetry Metric Row (Speed, Seeds, MB Ready, %)
            val mbBuffered = String.format(java.util.Locale.US, "%.1f", displayBufferedBytes / (1024.0 * 1024.0))
            val targetMb = String.format(java.util.Locale.US, "%.1f", targetBufferBytes / (1024.0 * 1024.0))
            Row(
                modifier = Modifier.fillMaxWidth(0.72f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Speed & Seeds
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = if ((state?.downloadSpeed ?: 0L) > 0) Color(0xFF00E676) else Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = state?.speedFormatted ?: "0 KB/s",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "•",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        tint = if ((state?.seeds ?: 0) > 0) Color(0xFF00E5FF) else Color(0xFFFF5252),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${state?.seeds ?: 0} Seeds",
                        color = if ((state?.seeds ?: 0) > 0) Color.White.copy(alpha = 0.9f) else Color(0xFFFF5252),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Buffer Progress & %
                Text(
                    text = "$mbBuffered / $targetMb MB (${(animatedProgress * 100).toInt()}%)",
                    color = Color(0xFF80D8FF),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(18.dp))

            // Swarm Status Text
            val statusText = when {
                isStreamReady ->
                    "Starting cinema playback..."
                state?.status == TorrentDownloadState.Status.ERROR ->
                    "Connection error: " + (state.error ?: "Stream error")
                isSwarmStalled ->
                    "Swarm inactive (0 seeds). Torrent may be stalled."
                headBufferedBytes >= targetBufferBytes ->
                    "Verifying video index for instant playback..."
                (state?.downloadSpeed ?: 0L) > 0L ->
                    "Buffering cinema stream chunks..."
                dlBytes > 0L ->
                    "Buffering cinema stream chunks..."
                state == null || state.seeds == 0 ->
                    "Connecting to swarm & finding peers..."
                else ->
                    "Connecting to high-speed seeders..."
            }

            Text(
                text = statusText.uppercase(),
                color = if (isSwarmStalled) Color(0xFFFFAB40).copy(alpha = pulseAlpha) else Color.White.copy(alpha = 0.6f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                textAlign = TextAlign.Center
            )

            // Stalled Swarm Warning Card & Choose Another Source Action
            if (isSwarmStalled) {
                Spacer(Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF2E1717).copy(alpha = 0.85f))
                        .border(1.dp, Color(0xFFFF5252).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "No Seeders Delivering Data",
                            color = Color(0xFFFF8A80),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "This torrent has no active peers online. Tap below to cancel and pick a different source.",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onCancel,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF5252),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Choose Another Source", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 6. Bottom Cancel Stream Button (if not showing stalled card)
        if (!isSwarmStalled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White.copy(alpha = 0.08f),
                        contentColor = Color.White.copy(alpha = 0.85f)
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel Streaming", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ─── DOUBLE TAP SEEK RIPPLE INDICATOR (MX/YouTube Style Pulse & Chevrons) ───
@Composable
private fun DoubleTapSeekRippleIndicator(
    seconds: Int,
    isForward: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "seekRipple")
    val chevronShift by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "chevronShift"
    )
    val textPulse by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "textPulse"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Pure text & animated symbol without any background card / pill / shadow box
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isForward) {
                Icon(
                    Icons.Rounded.FastRewind,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .size(34.dp)
                        .graphicsLayer { translationX = -chevronShift }
                )
                Text(
                    text = "-$seconds s",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.92f),
                            offset = Offset(2f, 2f),
                            blurRadius = 10f
                        )
                    ),
                    modifier = Modifier.graphicsLayer {
                        scaleX = textPulse
                        scaleY = textPulse
                    }
                )
            } else {
                Text(
                    text = "+$seconds s",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.92f),
                            offset = Offset(2f, 2f),
                            blurRadius = 10f
                        )
                    ),
                    modifier = Modifier.graphicsLayer {
                        scaleX = textPulse
                        scaleY = textPulse
                    }
                )
                Icon(
                    Icons.Rounded.FastForward,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .size(34.dp)
                        .graphicsLayer { translationX = chevronShift }
                )
            }
        }
    }
}

// ─── SLIM MODERN VERTICAL GESTURE BAR COMPONENT (0% to 100%, Liquid Glass Backdrop) ──
@Composable
private fun VerticalGestureBar(
    icon: ImageVector,
    percentage: Float,
    label: String,
    gradient: Brush,
    glowColor: Color,
    onValueChange: (Float) -> Unit,
    onHeaderClick: (() -> Unit)? = null,
    onDragStateChange: ((Boolean) -> Unit)? = null,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    maxPercentage: Float = 1.0f,
    barHeight: Dp = 168.dp
) {
    val view = androidx.compose.ui.platform.LocalView.current
    val clampedPct = percentage.coerceIn(0f, maxPercentage)
    val latestOnHeaderClick by rememberUpdatedState(onHeaderClick)
    val latestOnDragStateChange by rememberUpdatedState(onDragStateChange)
    val fillRatio = (clampedPct / maxPercentage).coerceIn(0f, 1f)
    var isDraggingBar by remember { mutableStateOf(false) }
    val idleAnimatedPct by animateFloatAsState(
        targetValue = fillRatio,
        animationSpec = spring(
            stiffness = Spring.StiffnessHigh,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "smoothGesturePct"
    )
    // Follow finger 1:1 while scrolling the bar; smoothly animate on external hardware button changes.
    val animatedPct = if (isDraggingBar) fillRatio else idleAnimatedPct

    var lastHapticMilestone by remember { mutableIntStateOf(((fillRatio * 100f) / 5f).roundToInt().coerceIn(0, 20)) }
    val updateValueWithHaptic: (Float) -> Boolean = { newVal ->
        val cl = newVal.coerceIn(0f, maxPercentage)
        val fRatio = (cl / maxPercentage).coerceIn(0f, 1f)
        val milestone = ((fRatio * 100f) / 5f).roundToInt().coerceIn(0, 20)
        val hapticFired = milestone != lastHapticMilestone
        if (hapticFired) {
            lastHapticMilestone = milestone
            if (milestone == 0) {
                view.performHaptic(HapticType.LIGHT)
            } else if (milestone == 20) {
                view.performHaptic(HapticType.HEAVY)
            } else {
                view.performLevelHaptic((milestone / 20f).coerceIn(0.05f, 1.0f))
            }
        }
        onValueChange(cl)
        hapticFired
    }

    val barWidth = 36.dp
    val cornerRadius = 18.dp

    // Outer touch area (48.dp wide, dynamic tall) - easy to target without visual clutter or overlapping controls
    Box(
        modifier = modifier
            .width(48.dp)
            .height(barHeight + 12.dp)
            .pointerInput(maxPercentage) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isDraggingBar = true
                    latestOnDragStateChange?.invoke(true)
                    try {
                        val downY = down.position.y
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val trackInsetPx = 6.dp.toPx()
                        val trackSpanPx = (heightPx - trackInsetPx * 2f).coerceAtLeast(1f)
                        fun pctForY(y: Float): Float =
                            ((1f - ((y - trackInsetPx) / trackSpanPx)) * maxPercentage).coerceIn(0f, maxPercentage)
                        var hasMoved = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break

                            val currentY = change.position.y
                            if (hasMoved || abs(currentY - downY) > 3f) {
                                hasMoved = true
                                updateValueWithHaptic(pctForY(currentY))
                                change.consume()
                            }
                        }

                        if (!hasMoved) {
                            val headerClick = latestOnHeaderClick
                            if (headerClick != null && downY < 40.dp.toPx()) {
                                view.performHaptic(HapticType.TICK)
                                headerClick()
                            } else {
                                if (!updateValueWithHaptic(pctForY(downY))) {
                                    view.performHaptic(HapticType.TICK)
                                }
                            }
                        }
                    } finally {
                        isDraggingBar = false
                        latestOnDragStateChange?.invoke(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Main Modern Liquid Glass Capsule with live video refraction & blur
        Box(
            modifier = Modifier
                .width(barWidth)
                .height(barHeight)
                .clip(RoundedCornerShape(cornerRadius))
                .liquidGlassCapsule(
                    backdrop = backdrop,
                    cornerRadius = cornerRadius,
                    blurRadius = 20.dp
                )
        ) {
            // Fluid Track Fill (Samsung One UI-style rounded pill curve on top & bottom)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(animatedPct)
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(gradient)
            )

            // High-Contrast Inner Typography (Top) & Icon (Bottom)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    style = TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color.Black.copy(alpha = 0.90f),
                            blurRadius = 3f
                        )
                    )
                )

                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (onHeaderClick != null) glowColor else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

internal object SeekBarMath {
    fun downloadedTargetMs(
        requestMs: Long,
        durationMs: Long,
        ranges: List<ClosedFloatingPointRange<Float>>
    ): Long? {
        if (durationMs <= 0) return null
        val target = requestMs.coerceIn(0L, durationMs - 1)
        val fraction = target.toDouble() / durationMs
        val range = ranges.lastOrNull { it.start <= fraction.toFloat() } ?: return null
        if (fraction.toFloat() < range.endInclusive || range.endInclusive == 1f) return target
        return kotlin.math.round(range.start.toDouble() * durationMs).toLong().coerceAtMost(target)
    }

    fun fractionFromTouchX(
        touchX: Float,
        widthPx: Float,
        thumbRadiusPx: Float = 0f,
        isRtl: Boolean = false
    ): Float {
        val usableWidth = (widthPx - thumbRadiusPx * 2f).coerceAtLeast(1f)
        val rawFraction = ((touchX - thumbRadiusPx) / usableWidth).coerceIn(0f, 1f)
        return if (isRtl) 1f - rawFraction else rawFraction
    }

    fun positionMsFromTouchX(
        touchX: Float,
        widthPx: Float,
        durationMs: Float,
        thumbRadiusPx: Float = 0f,
        isRtl: Boolean = false
    ): Long {
        val frac = fractionFromTouchX(touchX, widthPx, thumbRadiusPx, isRtl)
        return (frac * durationMs.coerceAtLeast(0f)).toLong().coerceAtLeast(0L)
    }
}

// ─── Temporary Press-Hold Speed Badge (Cascading Chevrons + Animated Speed Readout) ───
@Composable
private fun TemporarySpeedHoldBadge(
    speed: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val effectiveAccent = if (accentColor == Color.White || accentColor == Color(0xFFFFFFFF) || accentColor == Color(0xFFF8FAFC)) {
        Color(0xFF60A5FA)
    } else {
        accentColor
    }
    val isSlowMo = speed < 0.95f
    val infiniteTransition = rememberInfiniteTransition(label = "speedHoldChevrons")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "chevronWave"
    )
    val speedPulseScale = remember { Animatable(1f) }
    LaunchedEffect(speed) {
        speedPulseScale.snapTo(1.13f)
        speedPulseScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f)
        )
    }
    val formattedSpeed = String.format(LocalConfiguration.current.locales[0], "%.1f×", speed)

    Surface(
        modifier = modifier.shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.45f)),
        shape = CircleShape,
        color = Color(0xD90E111D),
        border = BorderStroke(1.dp, effectiveAccent.copy(alpha = 0.52f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            androidx.compose.foundation.Canvas(
                modifier = Modifier.size(width = 24.dp, height = 12.dp)
            ) {
                val chevronCount = 3
                val spacing = size.width / (chevronCount + 0.5f)
                val halfH = size.height * 0.42f
                val centerY = size.height * 0.5f
                val strokeWidth = 2.1.dp.toPx()

                for (i in 0 until chevronCount) {
                    val idx = if (isSlowMo) (chevronCount - 1 - i) else i
                    val dist = ((wavePhase * chevronCount - idx + chevronCount) % chevronCount) / chevronCount
                    val alpha = (1f - dist * 0.78f).coerceIn(0.22f, 1f)
                    val shiftX = if (isSlowMo) -(1f - dist) * 1.5f else (1f - dist) * 1.5f
                    val tipX = i * spacing + spacing * 0.65f + shiftX
                    val wingDx = size.height * 0.36f * if (isSlowMo) -1f else 1f
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(tipX - wingDx, centerY - halfH)
                        lineTo(tipX, centerY)
                        lineTo(tipX - wingDx, centerY + halfH)
                    }
                    drawPath(
                        path = path,
                        color = effectiveAccent.copy(alpha = alpha),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = strokeWidth,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round
                        )
                    )
                }
            }

            AnimatedContent(
                targetState = formattedSpeed,
                transitionSpec = {
                    val goingUp = targetState >= initialState
                    (fadeIn(tween(110)) + slideInVertically { if (goingUp) -it / 2 else it / 2 })
                        .togetherWith(fadeOut(tween(90)) + slideOutVertically { if (goingUp) it / 2 else -it / 2 })
                },
                label = "speedCounter",
                modifier = Modifier.graphicsLayer {
                    val s = speedPulseScale.value
                    scaleX = s
                    scaleY = s
                }
            ) { text ->
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )
            }

            Text(
                text = "◄ ►",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            )
        }
    }
}

// ─── Element Tooltip State & Provider ───────────────────────────────────────
data class ElementTooltipData(
    val name: String,
    val description: String? = null,
    val icon: ImageVector? = null,
    val timestamp: Long = System.currentTimeMillis()
)

// ─── Plain Text Element Tooltip HUD (No Boundary Card) ─────────────────────
@Composable
private fun ElementTooltipPill(
    tooltip: ElementTooltipData,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    TextOnlyPlayerFeedback(
        title = tooltip.name,
        detail = tooltip.description,
        modifier = modifier.padding(horizontal = 24.dp)
    )
}

val LocalElementTooltipHandler = staticCompositionLocalOf<((String, String?, ImageVector?) -> Unit)?> { null }

// ─── Reusable Icon Button with Instant Tap-and-Hold Tooltip / Name Display ────
@Composable
private fun PlayerIconButton(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    enforceMinTouchTarget: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val tooltipHandler = LocalElementTooltipHandler.current
    Box(
        modifier = (if (enforceMinTouchTarget) Modifier.minimumInteractiveComponentSize() else Modifier).then(modifier)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) { contentDescription = name }
            .combinedClickable(enabled = enabled, role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    view.performHaptic(HapticType.MEDIUM)
                    if (onLongClick != null) onLongClick() else tooltipHandler?.invoke(name, description, icon)
                }),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// ─── Compact Quick Action Pill (Close together & space efficient) ────────────
@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean = false,
    activeColor: Color = Color(0xFF22C55E),
    description: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val view = LocalView.current
    val tooltipHandler = LocalElementTooltipHandler.current
    val coroutineScope = rememberCoroutineScope()
    val contentColor = if (isActive) Color.White else Color.White.copy(alpha = 0.92f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .shadow(
                elevation = if (isActive) 5.dp else 2.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = if (isActive) activeColor.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.45f),
                spotColor = if (isActive) activeColor.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.45f)
            )
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isActive) Brush.horizontalGradient(
                    listOf(activeColor, activeColor.copy(alpha = 0.82f))
                )
                else Brush.verticalGradient(
                    listOf(Color(0xFF292C3A), Color(0xFF1E202B))
                )
            )
            .border(
                width = if (isActive) 1.dp else 0.8.dp,
                color = if (isActive) activeColor.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp)
            )
            .pointerInput(label, description, icon, onLongClick) {
                detectTapGestures(
                    onPress = {
                        var isHeld = false
                        val job = coroutineScope.launch {
                            delay(220L)
                            isHeld = true
                            view.performHaptic(HapticType.MEDIUM)
                            if (onLongClick != null) {
                                onLongClick()
                            } else {
                                tooltipHandler?.invoke(label, description, icon)
                            }
                        }
                        val released = tryAwaitRelease()
                        job.cancel()
                        if (released && !isHeld) {
                            onClick()
                        }
                    }
                )
            }
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        )
    }
}

// ─── Menu Item Helper ─────────────────────────────────────────────────────────
@Composable
private fun PlayerMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Color.White.copy(alpha = 0.60f), fontSize = 12.sp)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.40f),
            modifier = Modifier.size(20.dp)
        )
    }
}

// ─── Subtitle Style Applicator (Expanded Designs & Custom BG) ────────────────
fun applySubtitleDesign(
    playerView: PlayerView?,
    design: Int,
    appPreferences: AppPreferences? = null,
    dynamicAccentColor: Int? = null
) {
    val subtitleView = playerView?.subtitleView ?: return
    styleSubtitleView(subtitleView, design, appPreferences, dynamicAccentColor)
}

internal fun styleSubtitleView(
    subtitleView: androidx.media3.ui.SubtitleView,
    design: Int,
    appPreferences: AppPreferences?,
    dynamicAccentColor: Int?
) {
    subtitleView.setApplyEmbeddedStyles(false)
    subtitleView.setApplyEmbeddedFontSizes(false)
    val fontSize = appPreferences?.getSubtitleFontSize()?.toFloat() ?: 18f
    subtitleView.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fontSize)

    val isBgEnabled = appPreferences?.isSubtitleBackgroundEnabled() ?: false
    val textColor = appPreferences?.getSubtitleColor()?.toInt() ?: android.graphics.Color.WHITE
    val themeColorInt = dynamicAccentColor ?: PlayerTheme.fromId(appPreferences?.getPlayerTheme() ?: "PINK").primaryAccent.toArgb()
    val bgStyle = appPreferences?.getSubtitleBackgroundStyle() ?: 0
    val outlineStyle = appPreferences?.getSubtitleOutlineStyle() ?: 2

    val customBgColor = if (!isBgEnabled) {
        android.graphics.Color.TRANSPARENT
    } else {
        when (bgStyle) {
            0 -> android.graphics.Color.argb(165, 0, 0, 0) // Semi-transparent Black
            1 -> android.graphics.Color.argb(255, 0, 0, 0) // Solid Deep Black
            2 -> android.graphics.Color.argb(210, 20, 24, 38) // Frosted Dark Glass (Blur Effect)
            3 -> android.graphics.Color.argb(215, 15, 23, 42) // Slate Blue Glass
            4 -> android.graphics.Color.argb(215, 36, 26, 18) // Warm Amber Mist
            else -> android.graphics.Color.argb(165, 0, 0, 0)
        }
    }

    val edgeType = when (outlineStyle) {
        1 -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        0 -> CaptionStyleCompat.EDGE_TYPE_NONE
        else -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
    }
    val edgeColor = if (outlineStyle == 0) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK
    val resolvedBgColor = VideoZoomMath.resolveSubtitleBackgroundColor(design, isBgEnabled, customBgColor)

    val captionStyle = when (design) {
        // Design 0: Classic Cinema - Text only (always transparent bg, never a background card)
        0 -> CaptionStyleCompat(
            textColor,
            resolvedBgColor,
            android.graphics.Color.TRANSPARENT,
            if (outlineStyle == 0) CaptionStyleCompat.EDGE_TYPE_OUTLINE else edgeType,
            android.graphics.Color.BLACK,
            Typeface.DEFAULT_BOLD
        )
        // Design 1: Dark Box - Clean white text on translucent dark-grey box backing
        1 -> CaptionStyleCompat(
            android.graphics.Color.WHITE,
            resolvedBgColor,
            android.graphics.Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_NONE,
            android.graphics.Color.TRANSPARENT,
            Typeface.SANS_SERIF
        )
        // Design 2: Golden Film - Warm golden-yellow text with drop shadow
        2 -> CaptionStyleCompat(
            android.graphics.Color.rgb(255, 215, 0),
            resolvedBgColor,
            android.graphics.Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
            android.graphics.Color.argb(220, 0, 0, 0),
            Typeface.DEFAULT_BOLD
        )
        // Design 3: Dynamic Caption - Active color theme text with crisp black outline, NO background card
        3 -> CaptionStyleCompat(
            themeColorInt,
            resolvedBgColor,
            android.graphics.Color.TRANSPARENT,
            if (outlineStyle == 0) CaptionStyleCompat.EDGE_TYPE_OUTLINE else edgeType,
            android.graphics.Color.BLACK,
            Typeface.DEFAULT_BOLD
        )
        else -> CaptionStyleCompat(
            textColor,
            resolvedBgColor,
            android.graphics.Color.TRANSPARENT,
            edgeType,
            edgeColor,
            Typeface.DEFAULT_BOLD
        )
    }
    subtitleView.setBottomPaddingFraction(appPreferences?.getSubtitleBottomPadding() ?: 0.08f)
    subtitleView.setStyle(captionStyle)
}

// ─── Floating Player Controls Bar (Direct On-Screen Actions) ─────────────────
@Composable
private fun FloatingPlayerControlsBar(
    exoPlayer: ExoPlayer,
    scrollState: ScrollState = rememberScrollState(),
    isExpanded: Boolean = false,
    onToggleExpanded: () -> Unit = {},
    onOpenAudioDialog: () -> Unit,
    onOpenSubtitleDialog: () -> Unit,
    playbackSpeed: Float,
    onOpenSpeedDialog: () -> Unit,
    onResetSpeedToOne: () -> Unit = {},
    onEnterPiP: () -> Unit = {},
    repeatMode: Int,
    onCycleRepeatMode: () -> Unit,
    isNightMode: Boolean,
    onToggleNightMode: () -> Unit,
    sleepTimerMinutes: Int,
    onOpenSleepTimerDialog: () -> Unit,
    isBackgroundAudio: Boolean,
    onToggleBackgroundAudio: () -> Unit,
    onOpenVideoInfo: () -> Unit,
    loopStartMs: Long? = null,
    loopEndMs: Long? = null,
    onToggleLoop: () -> Unit = {},
    onAddBookmark: () -> Unit = {},
    primaryAccent: Color,
    onOpenSettings: (() -> Unit)? = null,
    isAmbientMode: Boolean = true,
    onToggleAmbientMode: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hasSubtitles = remember(exoPlayer.currentTracks) {
        exoPlayer.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
    }

    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            scrollState.animateScrollTo(0)
        } else {
            delay(50)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Row(
        modifier = modifier
            .animateContentSize(animationSpec = tween(240, easing = FastOutSlowInEasing))
            .horizontalScroll(scrollState)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Playback Speed (Press & hold resets to 1.0x)
        QuickActionButton(
            icon = Icons.Rounded.Speed,
            label = if (playbackSpeed != 1f) String.format(LocalConfiguration.current.locales[0], "%.2fx", playbackSpeed) else "Speed",
            isActive = playbackSpeed != 1f,
            activeColor = primaryAccent,
            onLongClick = onResetSpeedToOne,
            onClick = onOpenSpeedDialog
        )

        // 2. Audio Track / Language (Opens Mini Popup Dialog on Audio Tab)
        QuickActionButton(
            icon = Icons.Rounded.Audiotrack,
            label = "Audio",
            description = "Select multi-language audio or alternate audio stream",
            isActive = false,
            activeColor = primaryAccent,
            onClick = onOpenAudioDialog
        )

        // 3. Subtitles (Opens Mini Popup Dialog with 4 Styles Preview + Audio/Sub tracks)
        QuickActionButton(
            icon = Icons.Rounded.Subtitles,
            label = "Subtitles",
            description = "Choose embedded subtitles or load external subtitle file",
            isActive = hasSubtitles,
            activeColor = primaryAccent,
            onClick = onOpenSubtitleDialog
        )

        // 4. Video Details
        QuickActionButton(
            icon = Icons.Rounded.Info,
            label = "Details",
            description = "Display video resolution, codecs, and audio format",
            isActive = false,
            activeColor = primaryAccent,
            onClick = onOpenVideoInfo
        )

        // 5. Expand / Collapse '>' Button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .shadow(
                    elevation = if (isExpanded) 5.dp else 2.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = if (isExpanded) primaryAccent.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.45f),
                    spotColor = if (isExpanded) primaryAccent.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.45f)
                )
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isExpanded) Brush.horizontalGradient(
                        listOf(primaryAccent, primaryAccent.copy(alpha = 0.82f))
                    )
                    else Brush.verticalGradient(
                        listOf(Color(0xFF292C3A), Color(0xFF1E202B))
                    )
                )
                .border(
                    width = if (isExpanded) 1.dp else 0.8.dp,
                    color = if (isExpanded) primaryAccent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp)
                )
                .holdActionHint(forceDarkSurface = true) {
                    if (isExpanded) "Collapse extra player options" else "Expand more player options"
                }
                .clickable { onToggleExpanded() }
                .padding(horizontal = 11.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        // Rest of the buttons (shown when isExpanded == true)
        if (isExpanded) {
            // A-B Loop Button
            val isLoopActive = loopStartMs != null
            val loopLabel = when {
                loopStartMs != null && loopEndMs != null -> "A-B [${formatTime(loopStartMs)}-${formatTime(loopEndMs)}]"
                loopStartMs != null -> "Set B [${formatTime(loopStartMs)}]"
                else -> "A-B Loop"
            }
            QuickActionButton(
                icon = Icons.Rounded.AllInclusive,
                label = loopLabel,
                description = "Set point A and point B to loop a specific video section",
                isActive = isLoopActive,
                activeColor = primaryAccent,
                onClick = onToggleLoop
            )

            // Sleep Timer (Opens Mini Popup Dialog)
            QuickActionButton(
                icon = Icons.Rounded.Timer,
                label = if (sleepTimerMinutes > 0) "${sleepTimerMinutes}m" else "Timer",
                description = "Set countdown timer to pause video automatically",
                isActive = sleepTimerMinutes > 0,
                activeColor = primaryAccent,
                onClick = onOpenSleepTimerDialog
            )

            // Repeat / Loop Mode
            QuickActionButton(
                icon = when (repeatMode) {
                    Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne
                    Player.REPEAT_MODE_ALL -> Icons.Rounded.Repeat
                    else -> Icons.Rounded.Repeat
                },
                label = when (repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Loop 1"
                    Player.REPEAT_MODE_ALL -> "Loop All"
                    else -> "Loop"
                },
                description = "Toggle loop off, repeat single video, or repeat all",
                isActive = repeatMode != Player.REPEAT_MODE_OFF,
                activeColor = primaryAccent,
                onClick = onCycleRepeatMode
            )

            // Night Cinema Tint
            QuickActionButton(
                icon = Icons.Rounded.Bedtime,
                label = if (isNightMode) "Night ON" else "Night",
                description = "Reduce screen brightness and apply eye-care dark tint",
                isActive = isNightMode,
                activeColor = primaryAccent,
                onClick = onToggleNightMode
            )

            // Background Audio Playback
            QuickActionButton(
                icon = Icons.Rounded.Headphones,
                label = if (isBackgroundAudio) "BG ON" else "BG Play",
                description = "Continue audio playback when screen is turned off or app minimized",
                isActive = isBackgroundAudio,
                activeColor = primaryAccent,
                onClick = onToggleBackgroundAudio
            )

            // Dynamic Video Ambient Mode
            QuickActionButton(
                icon = if (isAmbientMode) Icons.Rounded.BlurOn else Icons.Rounded.BlurOff,
                label = if (isAmbientMode) "Ambient ON" else "Ambient",
                description = "Cast dynamic colorful glow around video borders",
                isActive = isAmbientMode,
                activeColor = primaryAccent,
                onClick = onToggleAmbientMode
            )

            // Settings
            if (onOpenSettings != null) {
                QuickActionButton(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    description = "Open media player settings and options",
                    isActive = false,
                    activeColor = primaryAccent,
                    onClick = onOpenSettings
                )
            }

            // Trailing collapse button (quick collapse after scrolling to end)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.45f))
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF292C3A), Color(0xFF1E202B))
                        )
                    )
                    .border(
                        width = 0.8.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onToggleExpanded() }
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Collapse",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// ─── Comprehensive ISO-639-1 & ISO-639-2 Language Dictionary ────────────────
private val ISO_639_LANG_MAP = mapOf(
    // Indian Languages
    "hin" to "Hindi", "hi" to "Hindi",
    "tam" to "Tamil", "ta" to "Tamil",
    "tel" to "Telugu", "te" to "Telugu",
    "kan" to "Kannada", "kn" to "Kannada",
    "mal" to "Malayalam", "ml" to "Malayalam",
    "ben" to "Bengali", "bn" to "Bengali",
    "guj" to "Gujarati", "gu" to "Gujarati",
    "mar" to "Marathi", "mr" to "Marathi",
    "pan" to "Punjabi", "pa" to "Punjabi",
    "urd" to "Urdu", "ur" to "Urdu",
    "ori" to "Odia", "or" to "Odia",
    "asm" to "Assamese", "as" to "Assamese",
    "nep" to "Nepali", "ne" to "Nepali",
    "san" to "Sanskrit", "sa" to "Sanskrit",
    "sin" to "Sinhala", "si" to "Sinhala",
    "bho" to "Bhojpuri", "mai" to "Maithili",

    // Major Global Languages
    "eng" to "English", "en" to "English",
    "spa" to "Spanish", "es" to "Spanish",
    "fre" to "French", "fra" to "French", "fr" to "French",
    "ger" to "German", "deu" to "German", "de" to "German",
    "ita" to "Italian", "it" to "Italian",
    "por" to "Portuguese", "pt" to "Portuguese",
    "rus" to "Russian", "ru" to "Russian",
    "jpn" to "Japanese", "ja" to "Japanese",
    "chi" to "Chinese", "zho" to "Chinese", "zh" to "Chinese",
    "kor" to "Korean", "ko" to "Korean",
    "ara" to "Arabic", "ar" to "Arabic",
    "tur" to "Turkish", "tr" to "Turkish",
    "vie" to "Vietnamese", "vi" to "Vietnamese",
    "tha" to "Thai", "th" to "Thai",
    "ind" to "Indonesian", "id" to "Indonesian",
    "may" to "Malay", "msa" to "Malay", "ms" to "Malay",
    "per" to "Persian", "fas" to "Persian", "fa" to "Persian",
    "nld" to "Dutch", "dut" to "Dutch", "nl" to "Dutch",
    "pol" to "Polish", "pl" to "Polish",
    "ukr" to "Ukrainian", "uk" to "Ukrainian",
    "ces" to "Czech", "cze" to "Czech", "cs" to "Czech",
    "slk" to "Slovak", "slo" to "Slovak", "sk" to "Slovak",
    "hun" to "Hungarian", "hu" to "Hungarian",
    "ron" to "Romanian", "rum" to "Romanian", "ro" to "Romanian",
    "bul" to "Bulgarian", "bg" to "Bulgarian",
    "ell" to "Greek", "gre" to "Greek", "el" to "Greek",
    "heb" to "Hebrew", "he" to "Hebrew",
    "swe" to "Swedish", "sv" to "Swedish",
    "nor" to "Norwegian", "no" to "Norwegian", "nob" to "Norwegian Bokmål", "nno" to "Norwegian Nynorsk",
    "dan" to "Danish", "da" to "Danish",
    "fin" to "Finnish", "fi" to "Finnish",
    "fil" to "Filipino", "tgl" to "Tagalog", "tl" to "Tagalog",
    "kat" to "Georgian", "geo" to "Georgian", "ka" to "Georgian",
    "hye" to "Armenian", "arm" to "Armenian", "hy" to "Armenian",
    "aze" to "Azerbaijani", "az" to "Azerbaijani",
    "kaz" to "Kazakh", "kk" to "Kazakh",
    "uzb" to "Uzbek", "uz" to "Uzbek",
    "mon" to "Mongolian", "mn" to "Mongolian",
    "mya" to "Burmese", "bur" to "Burmese", "my" to "Burmese",
    "khm" to "Khmer", "km" to "Khmer",
    "swa" to "Swahili", "sw" to "Swahili",
    "hau" to "Hausa", "ha" to "Hausa",
    "yor" to "Yoruba", "yo" to "Yoruba",
    "ibo" to "Igbo", "ig" to "Igbo",
    "zul" to "Zulu", "zu" to "Zulu",
    "afr" to "Afrikaans", "af" to "Afrikaans",
    "lat" to "Latin", "la" to "Latin",
    "cat" to "Catalan", "ca" to "Catalan",
    "glg" to "Galician", "gl" to "Galician",
    "eus" to "Basque", "baq" to "Basque", "eu" to "Basque",
    "cym" to "Welsh", "wel" to "Welsh", "cy" to "Welsh",
    "gle" to "Irish", "ga" to "Irish",
    "gla" to "Scottish Gaelic", "gd" to "Scottish Gaelic",
    "hrv" to "Croatian", "hr" to "Croatian",
    "srp" to "Serbian", "sr" to "Serbian",
    "bos" to "Bosnian", "bs" to "Bosnian",
    "slv" to "Slovenian", "sl" to "Slovenian",
    "mkd" to "Macedonian", "mac" to "Macedonian", "mk" to "Macedonian",
    "sqi" to "Albanian", "alb" to "Albanian", "sq" to "Albanian",
    "est" to "Estonian", "et" to "Estonian",
    "lav" to "Latvian", "lv" to "Latvian",
    "lit" to "Lithuanian", "lt" to "Lithuanian"
)

private fun resolveCleanLanguageName(langCode: String?): String? {
    if (langCode.isNullOrBlank()) return null
    val clean = langCode.trim().lowercase()
    if (clean == "und" || clean == "..." || clean == "zxx" || clean == "mis" || clean == "mul" || clean == "none") {
        return null
    }

    // Direct map lookup (covers 3-letter & 2-letter codes)
    ISO_639_LANG_MAP[clean]?.let { return it }

    // Strip dialect/region e.g. "en-US", "pt_BR", "zh-CN"
    val baseCode = clean.split('-', '_').firstOrNull()?.trim()
    if (!baseCode.isNullOrBlank()) {
        ISO_639_LANG_MAP[baseCode]?.let { baseName ->
            val region = clean.substringAfter('-', "").ifBlank { clean.substringAfter('_', "") }.uppercase()
            return if (region.isNotBlank() && region.length <= 4) "$baseName ($region)" else baseName
        }
    }

    // Fallback to Java Locale
    return runCatching {
        val localeFromTag = Locale.forLanguageTag(langCode)
        val name = localeFromTag.getDisplayLanguage(Locale.ENGLISH)
        if (name.isNotBlank() && !name.equals(langCode, ignoreCase = true)) {
            val country = localeFromTag.getDisplayCountry(Locale.ENGLISH)
            if (country.isNotBlank()) "$name ($country)" else name
        } else {
            val simpleLoc = Locale(langCode)
            val sName = simpleLoc.getDisplayLanguage(Locale.ENGLISH)
            if (sName.isNotBlank() && !sName.equals(langCode, ignoreCase = true)) sName else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: langCode.replaceFirstChar { it.uppercase() }
}

private fun audioLanguageDisplayName(language: String): String = when (language.lowercase().substringBefore('-').substringBefore('_')) {
    "dual" -> "Dual"
    "hi", "hin" -> "Hindi"
    "ko", "kor" -> "Korean"
    "ta", "tam" -> "Tamil"
    "te", "tel" -> "Telugu"
    "ml", "mal" -> "Malayalam"
    "kn", "kan" -> "Kannada"
    "bn", "ben" -> "Bangla"
    "en", "eng" -> "English"
    "id", "in", "ind" -> "Indonesian"
    else -> language
}

private fun audioTrackMatchesRequestedLanguage(format: Format, requestedLanguage: String): Boolean {
    val requested = requestedLanguage.lowercase().substringBefore('-').substringBefore('_')
    val languageAliases = when (requested) {
        "hi", "hin" -> setOf("hi", "hin")
        "ko", "kor" -> setOf("ko", "kor")
        "ta", "tam" -> setOf("ta", "tam")
        "te", "tel" -> setOf("te", "tel")
        "ml", "mal" -> setOf("ml", "mal")
        "kn", "kan" -> setOf("kn", "kan")
        "bn", "ben" -> setOf("bn", "ben")
        "en", "eng" -> setOf("en", "eng")
        "id", "in", "ind" -> setOf("id", "in", "ind")
        else -> setOf(requested)
    }
    val actualCode = format.language
        ?.lowercase()
        ?.substringBefore('-')
        ?.substringBefore('_')
    if (actualCode in languageAliases) return true

    val metadata = listOfNotNull(format.language, format.label, format.id)
        .joinToString(" ")
        .lowercase()
    val languageName = when (requested) {
        "hi", "hin" -> "hindi"
        "ko", "kor" -> "korean"
        "ta", "tam" -> "tamil"
        "te", "tel" -> "telugu"
        "ml", "mal" -> "malayalam"
        "kn", "kan" -> "kannada"
        "bn", "ben" -> "bangla|bengali"
        "en", "eng" -> "english"
        "id", "in", "ind" -> "indonesian|bahasa|indo"
        else -> requestedLanguage.lowercase()
    }
    return Regex("(?:^|[^a-z])($languageName)(?:$|[^a-z])").containsMatchIn(metadata)
}

private fun formatAudioCodec(sampleMimeType: String?, codecs: String?): String? {
    val mime = sampleMimeType?.lowercase() ?: ""
    val c = codecs?.lowercase() ?: ""
    return when {
        mime.contains("eac3-joc") || (mime.contains("eac3") && c.contains("joc")) -> "Dolby Atmos"
        mime.contains("eac3") -> "Dolby Digital Plus (E-AC-3)"
        mime.contains("ac3") -> "Dolby Digital (AC-3)"
        mime.contains("true-hd") || mime.contains("truehd") -> "Dolby TrueHD"
        mime.contains("dts-hd") || mime.contains("dtshd") -> "DTS-HD MA"
        mime.contains("dts") -> "DTS Audio"
        mime.contains("flac") -> "FLAC Lossless"
        mime.contains("opus") -> "Opus"
        mime.contains("vorbis") -> "Ogg Vorbis"
        mime.contains("mp4a") || mime.contains("aac") -> "AAC"
        mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
        mime.contains("raw") || mime.contains("pcm") || mime.contains("wav") -> "PCM Audio"
        mime.isNotBlank() -> mime.substringAfterLast("/").substringAfter("x-").uppercase()
        else -> null
    }
}

private fun formatAudioChannels(channels: Int): String? = when (channels) {
    1 -> "1.0 Mono"
    2 -> "2.0 Stereo"
    6 -> "5.1 Surround"
    8 -> "7.1 Surround"
    in 3..5 -> "$channels Ch"
    else -> if (channels > 0) "$channels Channels" else null
}

private fun formatSubtitleCodec(sampleMimeType: String?): String? {
    val mime = sampleMimeType?.lowercase() ?: ""
    return when {
        mime.contains("subrip") || mime.contains("x-subrip") || mime.contains("srt") -> "SubRip (.srt)"
        mime.contains("x-ssa") || mime.contains("ssa") -> "SubStation Alpha (.ssa)"
        mime.contains("x-ass") || mime.contains("ass") -> "Advanced SSA (.ass)"
        mime.contains("vtt") || mime.contains("webvtt") -> "WebVTT"
        mime.contains("pgs") || mime.contains("hdmv") -> "PGS (Blu-ray)"
        mime.contains("vobsub") || mime.contains("dvd") -> "VobSub (DVD)"
        mime.contains("ttml") || mime.contains("xml") -> "TTML"
        mime.contains("tx3g") || mime.contains("mov_text") -> "MP4 Timed Text"
        mime.isNotBlank() -> mime.substringAfterLast("/").substringAfter("x-").uppercase()
        else -> "Subtitles"
    }
}

private data class TrackDisplayMeta(
    val title: String,
    val details: String,
    val badges: List<String>
)

// ─── Track Resolution Helpers (Eliminates "..." and blank labels) ────────────
private fun resolveAudioTrackDetails(format: Format, trackIndex: Int): TrackDisplayMeta {
    val rawLabel = format.label?.trim()?.takeIf {
        it.isNotBlank() && it != "..." && it != "und" && !it.equals("unknown", ignoreCase = true)
    }
    val langDisplay = resolveCleanLanguageName(format.language)

    val title = when {
        !rawLabel.isNullOrBlank() && !langDisplay.isNullOrBlank() -> {
            if (rawLabel.contains(langDisplay, ignoreCase = true)) rawLabel
            else "$langDisplay ($rawLabel)"
        }
        !langDisplay.isNullOrBlank() -> langDisplay
        !rawLabel.isNullOrBlank() -> rawLabel
        else -> "Audio Track $trackIndex"
    }

    // Technical details
    val codec = formatAudioCodec(format.sampleMimeType, format.codecs)
    val channels = formatAudioChannels(format.channelCount)
    val sampleRate = format.sampleRate.takeIf { it > 0 }?.let { "${it / 1000} kHz" }
    val bitrate = format.bitrate.takeIf { it > 0 }?.let {
        if (it >= 1_000_000) String.format(Locale.getDefault(), "%.1f Mbps", it / 1_000_000f)
        else "${it / 1000} kbps"
    }

    val detailsList = mutableListOf<String>()
    codec?.let { detailsList.add(it) }
    channels?.let { detailsList.add(it) }
    sampleRate?.let { detailsList.add(it) }
    bitrate?.let { detailsList.add(it) }

    // Badges
    val badges = mutableListOf<String>()
    if ((format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0) {
        badges.add("DEFAULT")
    }
    if ((format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0) {
        badges.add("FORCED")
    }
    if ((format.roleFlags and C.ROLE_FLAG_DUB) != 0) {
        badges.add("DUBBED")
    }
    if ((format.roleFlags and C.ROLE_FLAG_COMMENTARY) != 0) {
        badges.add("COMMENTARY")
    }
    if ((format.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO) != 0) {
        badges.add("AUDIO DESC")
    }
    if ((format.roleFlags and C.ROLE_FLAG_ENHANCED_DIALOG_INTELLIGIBILITY) != 0) {
        badges.add("CLEAR VOICE")
    }

    val details = if (detailsList.isNotEmpty()) detailsList.joinToString(" • ") else "Embedded Audio"
    return TrackDisplayMeta(title = title, details = details, badges = badges)
}

private fun resolveSubtitleTrackDetails(format: Format, trackIndex: Int): TrackDisplayMeta {
    val rawLabel = format.label?.trim()?.takeIf {
        it.isNotBlank() && it != "..." && it != "und" && !it.equals("unknown", ignoreCase = true)
    }
    val langDisplay = resolveCleanLanguageName(format.language)

    val title = when {
        !rawLabel.isNullOrBlank() && !langDisplay.isNullOrBlank() -> {
            if (rawLabel.contains(langDisplay, ignoreCase = true)) rawLabel
            else "$langDisplay ($rawLabel)"
        }
        !langDisplay.isNullOrBlank() -> langDisplay
        !rawLabel.isNullOrBlank() -> rawLabel
        else -> "Subtitle Track $trackIndex"
    }

    val formatName = formatSubtitleCodec(format.sampleMimeType)

    val detailsList = mutableListOf<String>()
    formatName?.let { detailsList.add(it) }
    detailsList.add("Track #$trackIndex")

    // Badges
    val badges = mutableListOf<String>()
    if ((format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0) {
        badges.add("DEFAULT")
    }
    if ((format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0) {
        badges.add("FORCED")
    }
    val isSdh = rawLabel?.contains("sdh", ignoreCase = true) == true
    val isCc = (format.roleFlags and C.ROLE_FLAG_CAPTION) != 0 || rawLabel?.contains("cc", ignoreCase = true) == true
    if (isSdh) {
        badges.add("SDH")
    } else if (isCc) {
        badges.add("CC")
    }
    if ((format.roleFlags and C.ROLE_FLAG_COMMENTARY) != 0) {
        badges.add("COMMENTARY")
    }

    val details = detailsList.joinToString(" • ")
    return TrackDisplayMeta(title = title, details = details, badges = badges)
}

// ─── Control Button Expanding Label (Shown on 3-Dots Tap) ────────────────────
@Composable
private fun PlayerControlLabel(
    visible: Boolean,
    label: String,
    color: Color = Color.White.copy(alpha = 0.85f),
    isBold: Boolean = false
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + expandVertically(tween(180)),
        exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                color = color,
                fontSize = 9.5.sp,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

internal data class TopBarControlStyle(
    val background: Brush,
    val border: Brush,
    val contentTint: Color,
    val backgroundColor: Color
)

/** Swaps active circular button fill/icon polarity cleanly across every color theme. */
internal fun resolveTopBarControlStyle(
    isActive: Boolean,
    isDestructive: Boolean = false,
    isWhiteTheme: Boolean,
    accentColor: Color,
    darkTextPrimary: Color = Color(0xFF0A0B10)
): TopBarControlStyle {
    val effectiveColor = if (isDestructive) Color(0xFFEF5350) else accentColor
    val isLightAccent = isWhiteTheme ||
        effectiveColor == Color.White ||
        effectiveColor == Color(0xFFFFFFFF) ||
        effectiveColor == Color(0xFFF8FAFC)

    val bgColor = when {
        isDestructive -> Color(0xFF2E0D0D)
        isActive && isLightAccent -> Color(0xFFFFFFFF)
        isActive -> effectiveColor
        isWhiteTheme -> Color.White.copy(alpha = 0.16f)
        else -> Color(0xFF161722)
    }

    val background = when {
        isDestructive -> Brush.verticalGradient(listOf(Color(0xFF4A1515), Color(0xFF1E0A0A)))
        isActive && isLightAccent -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9)))
        isActive -> Brush.verticalGradient(listOf(effectiveColor, effectiveColor))
        isWhiteTheme -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.08f)))
        else -> Brush.verticalGradient(listOf(Color(0xFF252636), Color(0xFF11121C)))
    }

    val border = when {
        isDestructive -> BorderStroke(1.2.dp, Color(0xFFEF5350)).brush
        isActive && isLightAccent -> BorderStroke(1.2.dp, Color(0xFFCBD5E1)).brush
        isActive -> BorderStroke(1.2.dp, effectiveColor).brush
        isWhiteTheme -> BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f)).brush
        else -> Brush.verticalGradient(listOf(effectiveColor.copy(alpha = 0.60f), effectiveColor.copy(alpha = 0.20f)))
    }

    val contentTint = when {
        isDestructive -> Color(0xFFEF5350)
        isActive && isLightAccent -> darkTextPrimary
        isActive -> Color(0xFF0A0B10)
        isWhiteTheme -> Color.White
        else -> effectiveColor
    }

    return TopBarControlStyle(
        background = background,
        border = border,
        contentTint = contentTint,
        backgroundColor = bgColor
    )
}

// ─── Top Bar Option Button (Circular Dark Glass with Swapped Active Polarity) ────────────
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopBarOptionButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean = false,
    accentColor: Color,
    isDestructive: Boolean = false,
    isWhiteTheme: Boolean = false,
    darkTextPrimary: Color = Color(0xFF0F172A),
    buttonSize: Dp = 34.dp,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val effectiveColor = if (isDestructive) Color(0xFFEF5350) else accentColor
    val resolvedStyle = resolveTopBarControlStyle(
        isActive = isActive,
        isDestructive = isDestructive,
        isWhiteTheme = isWhiteTheme,
        accentColor = accentColor,
        darkTextPrimary = darkTextPrimary
    )
    val btnBg = resolvedStyle.background
    val btnBorder = resolvedStyle.border
    val contentTint = resolvedStyle.contentTint

    val tooltipHandler = LocalElementTooltipHandler.current
    val view = LocalView.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(min = buttonSize + 10.dp)
            .padding(horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(0.7f))
                .clip(CircleShape)
                .background(btnBg)
                .border(1.2.dp, btnBorder, CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = {
                        view.performHaptic(HapticType.MEDIUM)
                        if (onLongClick != null) {
                            onLongClick()
                        } else {
                            tooltipHandler?.invoke(
                                label,
                                if (isActive) "Active · Tap to adjust or toggle" else "Tap to turn ON or open",
                                icon
                            )
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(iconSize)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = when {
                isDestructive -> Color(0xFFEF5350)
                isActive -> effectiveColor
                else -> Color.White.copy(alpha = 0.85f)
            },
            fontSize = 9.5.sp,
            fontWeight = if (isActive || isDestructive) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

// ─── Adaptive Player Sheet Dialog (Bottom Sheet in Portrait, Right-Docked Panel in Landscape) ──
@Composable
private fun RightSidePanelDialog(
    onDismiss: () -> Unit,
    accentColor: Color,
    title: String,
    icon: ImageVector,
    maxWidthDp: Int = 340,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalAppColors.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isWhiteTheme = accentColor == Color.White || accentColor == Color(0xFFFFFFFF) || accentColor == Color(0xFFF8FAFC)

    val effectiveAppColors = if (isWhiteTheme) {
        c.copy(
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textHint = Color(0xFF94A3B8),
            cardBgElevated = Color(0xFFF1F5F9),
            glassBgNested = Color(0xFFE2E8F0).copy(alpha = 0.75f),
            glassBorder = Color(0xFFCBD5E1),
            dropdownBg = Color(0xFFFFFFFF),
            onAccent = Color(0xFF0F172A)
        )
    } else c

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val sheetController = rememberExpandableSheetController()
        val sheetScope = rememberCoroutineScope()
        val density = LocalDensity.current
        val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val expansion = if (!isLandscape) sheetController.expansion.value.coerceIn(0f, 1f) else 0f
        val dismissOffsetPx = if (!isLandscape) sheetController.dismissOffsetPx.value.coerceAtLeast(0f) else 0f
        val scrimAlpha = (0.55f + 0.30f * expansion) * (1f - (dismissOffsetPx / 600f).coerceIn(0f, 0.8f))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha.coerceIn(0f, 0.88f)))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        ) {
            val fullHeightPx = constraints.maxHeight
            var collapsedHeightPx by remember { mutableIntStateOf(0) }
            val dragRangePx = (fullHeightPx - collapsedHeightPx).coerceAtLeast(160).toFloat()
            val dismissThresholdPx = (collapsedHeightPx * 0.28f).coerceAtLeast(140f)
            val isExpanding = !isLandscape && (expansion > 0.001f || sheetController.isDragging || sheetController.expansion.isRunning)

            val portraitCornerDp = (24f * (1f - expansion)).coerceAtLeast(0f).dp
            val panelShape = if (isLandscape) {
                RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 0.dp, bottomEnd = 0.dp)
            } else {
                RoundedCornerShape(topStart = portraitCornerDp, topEnd = portraitCornerDp, bottomStart = 0.dp, bottomEnd = 0.dp)
            }

            val portraitMaxWidthDp = if (maxWidth > 520.dp) {
                androidx.compose.ui.unit.lerp(520.dp, maxWidth, expansion)
            } else {
                maxWidth
            }
            val panelModifier = if (isLandscape) {
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .widthIn(min = 280.dp, max = maxWidthDp.dp)
                    .fillMaxWidth(0.85f)
                    .systemBarsPadding()
            } else {
                val portraitHeightModifier = if (isExpanding && collapsedHeightPx > 0) {
                    val hPx = ExpandableSheetMath.computeInterpolatedHeightPx(
                        collapsedHeightPx = collapsedHeightPx,
                        fullHeightPx = fullHeightPx,
                        expansionFraction = expansion
                    )
                    Modifier.height(with(density) { hPx.toDp() })
                } else {
                    Modifier
                        .wrapContentHeight()
                        .heightIn(max = maxHeight * 0.75f)
                }
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = portraitMaxWidthDp)
                    .padding(bottom = navBarBottomDp * (1f - expansion))
                    .then(portraitHeightModifier)
                    .onSizeChanged { size ->
                        if (!sheetController.isDragging &&
                            sheetController.expansion.value <= 0.001f &&
                            !sheetController.expansion.isRunning &&
                            size.height > 0
                        ) {
                            collapsedHeightPx = size.height
                        }
                    }
                    .offset { androidx.compose.ui.unit.IntOffset(0, dismissOffsetPx.roundToInt()) }
            }

            val panelBg = if (isWhiteTheme) {
                Brush.linearGradient(
                    listOf(
                        Color(0xFFFFFFFF).copy(alpha = 0.96f),
                        Color(0xFFF8FAFC).copy(alpha = 0.97f),
                        Color(0xFFF1F5F9).copy(alpha = 0.98f)
                    )
                )
            } else {
                Brush.linearGradient(
                    listOf(
                        Color(0xFF161824),
                        Color(0xFF10111A),
                        accentColor.copy(alpha = 0.14f)
                    )
                )
            }

            val panelBorder = if (isWhiteTheme) {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFE2E8F0).copy(alpha = 0.85f),
                        Color(0xFFCBD5E1).copy(alpha = 0.5f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        accentColor.copy(alpha = 0.65f),
                        Color.White.copy(alpha = 0.18f),
                        Color.Transparent
                    )
                )
            }

            Box(
                modifier = panelModifier
                    .background(panelBg, shape = panelShape)
                    .border(1.2.dp, panelBorder, shape = panelShape)
                    .clip(panelShape)
                    .pointerInput(Unit) { detectTapGestures { /* consume inside */ } }
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        top = if (isLandscape) 16.dp else 4.dp,
                        bottom = if (isLandscape) 16.dp else (12.dp + navBarBottomDp * expansion)
                    )
            ) {
                CompositionLocalProvider(LocalAppColors provides effectiveAppColors) {
                    val portraitHeaderDragModifier = if (!isLandscape) {
                        Modifier.expandableSheetDragHandle(
                            controller = sheetController,
                            scope = sheetScope,
                            dragRangePx = dragRangePx,
                            allowDismissDragDown = true,
                            dismissThresholdPx = dismissThresholdPx,
                            onDismiss = onDismiss,
                            enableTapToggle = false
                        )
                    } else Modifier
                    Column(
                        modifier = if (isLandscape || isExpanding) Modifier.fillMaxSize() else Modifier.fillMaxWidth().wrapContentHeight()
                    ) {
                        // Top drag handle indicator in portrait (continuously expandable to full screen)
                        if (!isLandscape) {
                            ExpandableSheetPillHandle(
                                modifier = Modifier.expandableSheetDragHandle(
                                    controller = sheetController,
                                    scope = sheetScope,
                                    dragRangePx = dragRangePx,
                                    allowDismissDragDown = true,
                                    dismissThresholdPx = dismissThresholdPx,
                                    onDismiss = onDismiss,
                                    enableTapToggle = true
                                ),
                                tint = if (isWhiteTheme) Color(0xFFCBD5E1) else Color.White.copy(alpha = 0.36f),
                                topStatusInsetDp = statusBarTopDp,
                                baseTopPaddingDp = 8.dp,
                                bottomPaddingDp = 8.dp,
                                expansionFraction = expansion
                            )
                        }

                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(portraitHeaderDragModifier)
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = if (isWhiteTheme) Color(0xFF0F172A) else accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    title,
                                    color = if (isWhiteTheme) Color(0xFF0F172A) else c.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (headerAction != null) {
                                    headerAction()
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close",
                                        tint = if (isWhiteTheme) Color(0xFF0F172A) else c.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            color = if (isWhiteTheme) Color(0xFFE2E8F0) else c.glassBorder.copy(alpha = 0.6f),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        content()
                    }
                }
            }
        }
    }
}

// ─── Audio Tracks & Languages Dialog (Direct from Audio Button) ────────────────
private data class AudioTrackOption(
    val meta: TrackDisplayMeta,
    val isSelected: Boolean,
    val isSupported: Boolean,
    val select: () -> Boolean
)

@Composable
private fun AudioTracksDialog(
    exoPlayer: ExoPlayer,
    vlcFallback: com.example.ymediaplayer.player.VlcVideoFallbackController?,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val appPreferences = remember { AppPreferences(context) }
    var trackRevision by remember { mutableIntStateOf(0) }
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { trackRevision++ }
            override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) { trackRevision++ }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }
    val currentTracks = exoPlayer.currentTracks
    val vlcRevision = vlcFallback?.trackRevision?.intValue
    val options = remember(currentTracks, trackRevision, vlcFallback, vlcRevision) {
        if (vlcFallback != null) {
            vlcFallback.audioTracks().mapIndexed { index, track ->
                AudioTrackOption(
                    meta = TrackDisplayMeta(track.name?.takeIf { it.isNotBlank() } ?: "Audio Track ${index + 1}", "", emptyList()),
                    isSelected = vlcFallback.selectedAudioTrack() == track.id,
                    isSupported = true,
                    select = { vlcFallback.selectAudioTrack(track.id) }
                )
            }
        } else buildList {
            for (group in currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }) {
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    add(AudioTrackOption(
                        meta = resolveAudioTrackDetails(format, size + 1),
                        isSelected = group.isTrackSelected(i),
                        isSupported = group.isTrackSupported(i, true),
                        select = {
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                .build()
                            format.language?.let { appPreferences.setPreferredAudioLanguage(it) }
                            true
                        }
                    ))
                }
            }
        }
    }

    RightSidePanelDialog(
        onDismiss = onDismiss,
        accentColor = accentColor,
        title = "Audio Tracks",
        icon = Icons.Rounded.Audiotrack
    ) {
        if (options.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 30.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.Audiotrack,
                        contentDescription = null,
                        tint = c.textHint,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "No audio tracks detected",
                        color = c.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(options) { option ->
                    val isSelected = option.isSelected
                    val meta = option.meta
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) accentColor.copy(alpha = 0.18f)
                                else c.cardBgElevated
                            )
                            .border(
                                1.dp,
                                if (isSelected) accentColor.copy(alpha = 0.85f)
                                else c.glassBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = option.isSupported) {
                                if (option.select()) onDismiss()
                                else AppToast.show(context, "Could not switch audio tracks")
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = meta.title,
                                    color = if (isSelected) accentColor else c.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(accentColor)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            "ACTIVE",
                                            color = Color.White,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                meta.badges.forEach { badge ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(c.glassBgNested)
                                            .border(0.8.dp, c.glassBorder, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            badge,
                                            color = c.textSecondary,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            if (meta.details.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = meta.details,
                                    color = c.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            if (!option.isSupported) {
                                Text("Unsupported audio format", color = c.textSecondary, fontSize = 11.5.sp)
                            }
                        }

                        if (isSelected) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── Subtitles & Captions Dialog (Direct from Subtitles Button) ────────────────
@Composable
private fun SubtitlesDialog(
    exoPlayer: ExoPlayer,
    videoTitle: String = "",
    subtitleState: VideoSubtitleState,
    cinemaShowId: Int = 0,
    cinemaSeason: Int = 0,
    cinemaEpisode: Int = 0,
    cinemaIsSeries: Boolean = false,
    onOpenTools: () -> Unit,
    onSelectEmbedded: () -> Unit,
    subtitleDesign: Int,
    onSubtitleDesignChange: (Int) -> Unit,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val appPreferences = remember { AppPreferences(context) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var trackRevision by remember { mutableIntStateOf(0) }
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { trackRevision++ }
            override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) { trackRevision++ }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }
    @Suppress("UNUSED_VARIABLE") val revision = trackRevision
    val currentTracks = exoPlayer.currentTracks
    val textGroups = remember(currentTracks) {
        currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    }

    RightSidePanelDialog(
        onDismiss = onDismiss,
        accentColor = accentColor,
        title = "Subtitles & Captions",
        icon = Icons.Rounded.Subtitles,
        headerAction = {
            IconButton(
                onClick = onOpenTools,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Subtitle tools & timing", tint = accentColor, modifier = Modifier.size(20.dp))
            }
        }
    ) {

                // 3 Tabs: Tracks, Online Subtitles, Styles
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = c.cardBgElevated,
                    contentColor = accentColor,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)),
                    indicator = {}
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selectedTab == 0) accentColor.copy(alpha = 0.25f) else Color.Transparent),
                        text = {
                            Text(
                                "Tracks (${textGroups.sumOf { it.length }})",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == 0) accentColor else c.textSecondary
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selectedTab == 1) accentColor.copy(alpha = 0.25f) else Color.Transparent),
                        text = {
                            Text(
                                "Online 🌐",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == 1) accentColor else c.textSecondary
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selectedTab == 2) accentColor.copy(alpha = 0.25f) else Color.Transparent),
                        text = {
                            Text(
                                "Styles (4)",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == 2) accentColor else c.textSecondary
                            )
                        }
                    )
                }

                Spacer(Modifier.height(14.dp))

                when (selectedTab) {
                    0 -> {
                        // Tracks Tab
                        val externalActive = subtitleState.uri != null && subtitleState.lines.isNotEmpty()
                        val areDisabled = !externalActive && (exoPlayer.trackSelectionParameters.ignoredTextSelectionFlags == C.SELECTION_FLAG_DEFAULT ||
                                !textGroups.any { it.isSelected })

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (externalActive) item {
                                Text("External subtitles - Active", color = accentColor, modifier = Modifier.padding(12.dp))
                            }
                            // Subtitles Off Item
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (areDisabled) accentColor.copy(alpha = 0.18f)
                                            else c.cardBgElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (areDisabled) accentColor.copy(alpha = 0.85f)
                                            else c.glassBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                                .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                                .build()
                                            onSelectEmbedded()
                                            appPreferences.setSubtitlesEnabled(false)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Subtitles Off",
                                            color = if (areDisabled) accentColor else c.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (areDisabled) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Text(
                                            text = "Disable subtitle rendering",
                                            color = c.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (areDisabled) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Subtitle track items
                            var trackCounter = 1
                            textGroups.forEach { group ->
                                for (i in 0 until group.length) {
                                    val currentIdx = trackCounter++
                                    val isSelected = !externalActive && !areDisabled && group.isTrackSelected(i)
                                    val format = group.getTrackFormat(i)

                                    val meta = resolveSubtitleTrackDetails(format, currentIdx)

                                    item {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                if (isSelected) accentColor.copy(alpha = 0.18f)
                                                else c.cardBgElevated
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) accentColor.copy(alpha = 0.85f)
                                                else c.glassBorder,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                    .buildUpon()
                                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                                    .setIgnoredTextSelectionFlags(0)
                                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                                    .build()
                                                onSelectEmbedded()
                                                appPreferences.setSubtitlesEnabled(true)
                                                format.language?.let { appPreferences.setPreferredSubtitleLanguage(it) }
                                                onDismiss()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                @OptIn(ExperimentalLayoutApi::class)
                                                FlowRow(
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = meta.title,
                                                        color = if (isSelected) accentColor else c.textPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (isSelected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(4.dp))
                                                                .background(accentColor)
                                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                                        ) {
                                                            Text(
                                                                "ACTIVE",
                                                                color = Color.White,
                                                                fontSize = 8.5.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                maxLines = 1,
                                                                softWrap = false
                                                            )
                                                        }
                                                    }
                                                    meta.badges.forEach { badge ->
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(4.dp))
                                                                .background(c.glassBgNested)
                                                                .border(0.8.dp, c.glassBorder, RoundedCornerShape(4.dp))
                                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                                        ) {
                                                            Text(
                                                                badge,
                                                                color = c.textSecondary,
                                                                fontSize = 8.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                softWrap = false
                                                            )
                                                        }
                                                    }
                                                }
                                                if (meta.details.isNotBlank()) {
                                                    Spacer(Modifier.height(3.dp))
                                                    Text(
                                                        text = meta.details,
                                                        color = c.textSecondary,
                                                        fontSize = 11.5.sp
                                                    )
                                                }
                                            }

                                            if (isSelected) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = accentColor,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        // Online Subtitles Tab
                        var onlineQuery by remember(videoTitle) {
                            mutableStateOf(OnlineSubtitleManager.cleanMediaTitle(videoTitle))
                        }
                        var isSearching by remember { mutableStateOf(false) }
                        var searchResults by remember { mutableStateOf<List<OnlineSubtitle>>(emptyList()) }
                        var hasSearched by remember { mutableStateOf(false) }
                        var selectedLanguageFilter by remember { mutableStateOf("All") }
                        var downloadingId by remember { mutableStateOf<String?>(null) }
                        val scope = rememberCoroutineScope()

                        val performSearch = {
                            if (onlineQuery.isNotBlank() && !isSearching) {
                                isSearching = true
                                hasSearched = true
                                scope.launch {
                                    val list = OnlineSubtitleManager.searchOnlineSubtitles(
                                        title = onlineQuery,
                                        isSeries = cinemaIsSeries,
                                        season = cinemaSeason.takeIf { it > 0 },
                                        episode = cinemaEpisode.takeIf { it > 0 },
                                        tmdbId = cinemaShowId.takeIf { it > 0 }
                                    )
                                    searchResults = list
                                    isSearching = false
                                }
                            }
                        }

                        LaunchedEffect(Unit) {
                            if (!hasSearched && onlineQuery.isNotBlank()) {
                                performSearch()
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 290.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Search bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.cardBgElevated)
                                    .border(1.dp, c.glassBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = onlineQuery,
                                    onValueChange = { onlineQuery = it },
                                    textStyle = LocalTextStyle.current.copy(color = c.textPrimary, fontSize = 12.5.sp),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { performSearch() },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Search", tint = accentColor, modifier = Modifier.size(16.dp))
                                }
                            }

                            // Language Filter Section
                            if (searchResults.isNotEmpty()) {
                                val availableLangs = remember(searchResults) {
                                    val distinct = searchResults.map { it.languageName }.distinct()
                                    val priority = listOf(
                                        "English",
                                        "Hindi",
                                        "Tamil",
                                        "Telugu",
                                        "Malayalam",
                                        "Bengali",
                                        "Kannada",
                                        "Indonesian"
                                    ).filter { it in distinct }
                                    val remaining = distinct.filterNot { it in priority }.sorted()
                                    listOf("All") + priority + remaining
                                }
                                Text(
                                    text = "Languages (${availableLangs.size - 1})",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textSecondary
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(availableLangs) { lang ->
                                        val isChosen = selectedLanguageFilter == lang
                                        val langCount = if (lang == "All") searchResults.size else searchResults.count { it.languageName == lang }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isChosen) accentColor else c.cardBgElevated)
                                                .border(0.8.dp, if (isChosen) accentColor else c.glassBorder, RoundedCornerShape(8.dp))
                                                .clickable { selectedLanguageFilter = lang }
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = if (lang == "All") "All ($langCount)" else "$lang ($langCount)",
                                                fontSize = 10.sp,
                                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isChosen) Color.White else c.textSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            if (isSearching) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    color = accentColor,
                                    trackColor = c.glassBorder
                                )
                            }

                            val filteredResults = remember(searchResults, selectedLanguageFilter) {
                                if (selectedLanguageFilter == "All") searchResults
                                else searchResults.filter { it.languageName == selectedLanguageFilter }
                            }

                            if (!isSearching && hasSearched && filteredResults.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No subtitles found. Try editing the search title above.",
                                        fontSize = 11.5.sp,
                                        color = c.textSecondary
                                    )
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 210.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredResults) { sub ->
                                    val isDownloading = downloadingId == sub.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.cardBgElevated)
                                            .border(1.dp, c.glassBorder, RoundedCornerShape(10.dp))
                                            .clickable(enabled = downloadingId == null) {
                                                downloadingId = sub.id
                                                scope.launch {
                                                    val file = OnlineSubtitleManager.downloadSubtitle(context, sub, cinemaSeason, cinemaEpisode)
                                                    downloadingId = null
                                                    if (file != null) {
                                                        val uri = android.net.Uri.fromFile(file).toString()
                                                        subtitleState.uri = uri
                                                        subtitleState.prefs.setSubtitlesEnabled(true)
                                                        AppToast.show(context, "Applied: ${sub.languageName} Subtitles")
                                                        onDismiss()
                                                    } else {
                                                        AppToast.show(context, "Could not download a readable subtitle. Try another result.")
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(accentColor.copy(alpha = 0.2f))
                                                        .border(0.8.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        sub.languageName,
                                                        color = accentColor,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Text(
                                                    text = sub.fileName,
                                                    color = c.textPrimary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (!sub.releaseName.isNullOrBlank()) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = sub.releaseName,
                                                    color = c.textSecondary,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (isDownloading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = accentColor,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                Icons.Rounded.Download,
                                                contentDescription = "Download and Apply",
                                                tint = accentColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        // Styles Tab (4 Cinema Styles)
                        val subtitleStyles = listOf(
                            Triple(3, "Dynamic Caption", "Matches your active color theme with black outline"),
                            Triple(0, "Classic Cinema", "White text with solid black outline"),
                            Triple(1, "Dark Box", "Crisp white text with slate box backing"),
                            Triple(2, "Golden Film", "Cinematic gold text with drop shadow")
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 270.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(subtitleStyles) { (id, name, desc) ->
                                val isChosen = subtitleDesign == id
                                val isWhiteAccent = accentColor == Color.White || accentColor == Color(0xFFFFFFFF) || accentColor == Color(0xFFF8FAFC)
                                val displayAccent = if (isWhiteAccent) Color(0xFF0F172A) else accentColor
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSubtitleDesignChange(id) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isChosen) displayAccent.copy(alpha = 0.18f) else c.cardBgElevated
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isChosen) displayAccent else c.glassBorder
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = name,
                                                color = if (isChosen) displayAccent else c.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isChosen) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(displayAccent)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("ACTIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = desc,
                                            color = c.textSecondary,
                                            fontSize = 10.5.sp
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        // Visual Preview (Dynamic Caption, Classic Cinema & Golden Film show pure text only; Dark Box keeps its pill backing)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            when (id) {
                                                3 -> Text(
                                                    text = "Aa Subtitle Preview",
                                                    color = accentColor,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    style = TextStyle(
                                                        shadow = Shadow(
                                                            color = Color.Black,
                                                            offset = Offset(1f, 1f),
                                                            blurRadius = 4f
                                                        )
                                                    )
                                                )
                                                0 -> Text(
                                                    text = "Aa Subtitle Preview",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    style = TextStyle(
                                                        shadow = Shadow(
                                                            color = Color.Black,
                                                            offset = Offset(1f, 1f),
                                                            blurRadius = 4f
                                                        )
                                                    )
                                                )
                                                1 -> Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0xFF282A36))
                                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "Aa Subtitle Preview",
                                                        color = Color.White,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                                2 -> Text(
                                                    text = "Aa Subtitle Preview",
                                                    color = Color(0xFFFFD700),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    style = TextStyle(
                                                        shadow = Shadow(
                                                            color = Color.Black,
                                                            offset = Offset(1f, 1f),
                                                            blurRadius = 4f
                                                        )
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                }
            }
        }
    }

// ─── Video Info Bottom Sheet ──────────────────────────────────────────────────
// ─── Mini Playback Speed Dialog (User-Defined - / + Buttons & Presets) ────────
@Composable
private fun MiniSpeedDialog(
    currentSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val view = LocalView.current
    val isWhite = accentColor == Color.White || accentColor == Color(0xFFFFFFFF) || accentColor == Color(0xFFF8FAFC)

    RightSidePanelDialog(
        onDismiss = onDismiss,
        accentColor = accentColor,
        title = "Playback Speed",
        icon = Icons.Rounded.Speed,
        headerAction = {
            if (abs(currentSpeed - 1.0f) >= 0.01f) {
                TextButton(
                    onClick = {
                        view.performHaptic(HapticType.LIGHT)
                        onSpeedChange(1.0f)
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Reset 1.0x", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isWhite) Color(0xFF0F172A) else accentColor)
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // User Defined Speed with [-] and [+] Increment/Decrement Buttons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.cardBgElevated)
                    .border(1.dp, c.glassBorder, RoundedCornerShape(16.dp))
                    .padding(vertical = 10.dp, horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Decrement Button (-)
                    IconButton(
                        onClick = {
                            view.performHaptic(HapticType.LIGHT)
                            val newSpd = ((currentSpeed - 0.05f) * 100).roundToInt() / 100f
                            onSpeedChange(newSpd.coerceIn(0.25f, 3.0f))
                        },
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease speed", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                    }

                    // Speed Display (e.g. 1.25x)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = String.format(LocalConfiguration.current.locales[0], "%.2fx", currentSpeed),
                            color = if (isWhite) Color(0xFF0F172A) else accentColor,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = when {
                                abs(currentSpeed - 1.0f) < 0.01f -> "Normal Speed"
                                currentSpeed < 1.0f -> "Slower"
                                else -> "Faster"
                            },
                            color = c.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Increment Button (+)
                    IconButton(
                        onClick = {
                            view.performHaptic(HapticType.LIGHT)
                            val newSpd = ((currentSpeed + 0.05f) * 100).roundToInt() / 100f
                            onSpeedChange(newSpd.coerceIn(0.25f, 3.0f))
                        },
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase speed", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Smooth Continuous Slider with Round Thumb!
            AppSlider(
                value = currentSpeed.coerceIn(0.25f, 3.0f),
                onValueChange = {
                    val rounded = (it * 20).roundToInt() / 20f
                    if (abs(rounded - currentSpeed) >= 0.02f) {
                        view.performHaptic(HapticType.LIGHT)
                        onSpeedChange(rounded)
                    }
                },
                valueRange = 0.25f..3.0f,
                accentColor = if (isWhite) Color(0xFF0F172A) else accentColor,
                trackHeight = 5.dp,
                thumbSize = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("0.25x", fontSize = 10.sp, color = c.textSecondary)
                Text("1.0x", fontSize = 10.sp, color = if (abs(currentSpeed - 1.0f) < 0.05f) (if (isWhite) Color(0xFF0F172A) else accentColor) else c.textSecondary, fontWeight = FontWeight.Bold)
                Text("2.0x", fontSize = 10.sp, color = c.textSecondary)
                Text("3.0x", fontSize = 10.sp, color = c.textSecondary)
            }

            Spacer(Modifier.height(12.dp))

            // Presets Title & Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Presets",
                    color = c.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))

            val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = abs(currentSpeed - preset) < 0.01f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) {
                                    if (isWhite) Color.White else accentColor
                                } else c.cardBgElevated
                            )
                            .border(
                                1.dp,
                                if (isSelected) {
                                    if (isWhite) Color(0xFFCBD5E1) else accentColor
                                } else c.glassBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .then(
                                if (isSelected && isWhite) Modifier.shadow(3.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black.copy(0.08f))
                                else Modifier
                            )
                            .clickable {
                                view.performHaptic(HapticType.LIGHT)
                                onSpeedChange(preset)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${preset}x",
                            color = if (isSelected) (if (isWhite) Color(0xFF0F172A) else Color.White) else c.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

// ─── Mini Sleep Timer Dialog ──────────────────────────────────────────────────
@Composable
private fun MiniSleepTimerDialog(
    currentMinutes: Int,
    onSelectTimer: (Int) -> Unit,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val isWhite = accentColor == Color.White || accentColor == Color(0xFFFFFFFF) || accentColor == Color(0xFFF8FAFC)
    val options = listOf(
        0 to "Turn Off Timer",
        15 to "15 Minutes",
        30 to "30 Minutes",
        45 to "45 Minutes",
        60 to "60 Minutes",
        90 to "90 Minutes"
    )

    RightSidePanelDialog(
        onDismiss = onDismiss,
        accentColor = accentColor,
        title = "Sleep Timer",
        icon = Icons.Rounded.Timer
    ) {
        if (currentMinutes > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isWhite) Color(0xFFF1F5F9) else accentColor.copy(alpha = 0.18f))
                    .border(1.dp, if (isWhite) Color(0xFFCBD5E1) else accentColor, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (isWhite) Color(0xFF0F172A) else accentColor))
                    Text(
                        text = "Active: $currentMinutes min remaining",
                        color = if (isWhite) Color(0xFF0F172A) else accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (mins, label) ->
                val isSelected = currentMinutes == mins
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) {
                                if (isWhite) Color.White else accentColor.copy(alpha = 0.22f)
                            } else c.cardBgElevated
                        )
                        .border(
                            1.dp,
                            if (isSelected) {
                                if (isWhite) Color(0xFFCBD5E1) else accentColor
                            } else c.glassBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .then(
                            if (isSelected && isWhite) Modifier.shadow(3.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black.copy(0.06f))
                            else Modifier
                        )
                        .clickable { onSelectTimer(mins) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) (if (isWhite) Color(0xFF0F172A) else accentColor) else c.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (isWhite) Color(0xFF0F172A) else accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// ─── Mini Video Details Dialog (Comprehensive Metadata Popup) ─────────────────
@Composable
private fun MiniVideoDetailsDialog(
    exoPlayer: ExoPlayer,
    title: String,
    currentUrl: String,
    durationMs: Long,
    accentColor: Color,
    fallbackFps: Float = 0f,
    isVlcActive: Boolean = false,
    vlcWidth: Int = 0,
    vlcHeight: Int = 0,
    vlcFps: Float = 0f,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val videoFormat = exoPlayer.videoFormat
    val audioFormat = exoPlayer.audioFormat

    var fileSize by remember(currentUrl) { mutableLongStateOf(0L) }
    var filePath by remember(currentUrl) { mutableStateOf(currentUrl) }
    var retrievedDialogFps by remember(currentUrl) { mutableFloatStateOf(fallbackFps) }

    LaunchedEffect(currentUrl) {
        withContext(Dispatchers.IO) {
            try {
                if (currentUrl.startsWith("content://")) {
                    val uri = android.net.Uri.parse(currentUrl)
                    context.contentResolver.query(
                        uri,
                        arrayOf(
                            MediaStore.Video.Media.SIZE,
                            MediaStore.Video.Media.DATA
                        ),
                        null, null, null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val sizeIdx = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                            if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                            val dataIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                            if (dataIdx >= 0) cursor.getString(dataIdx)?.let { filePath = it }
                        }
                    }
                } else if (currentUrl.startsWith("file://") || currentUrl.startsWith("/")) {
                    val file = com.example.ymediaplayer.data.ActiveDownloadScanner.resolveCurrentOrFinalizedFile(
                        currentUrl.removePrefix("file://")
                    )
                    if (file.exists()) {
                        fileSize = file.length()
                        filePath = file.absolutePath
                    }
                }

                // If frame rate is missing or unknown from container header, retrieve accurately via MediaExtractor / MediaMetadataRetriever
                if (retrievedDialogFps <= 0f) {
                    val fps = extractAccurateFrameRate(context, currentUrl)
                    if (fps > 0f) {
                        retrievedDialogFps = fps
                    }
                }
            } catch (_: Exception) {}
        }
    }

    val resolvedFps = (if (isVlcActive && vlcFps > 0f) vlcFps else null)
        ?: videoFormat?.frameRate?.takeIf { it > 0f }
        ?: retrievedDialogFps.takeIf { it > 0f }
        ?: fallbackFps.takeIf { it > 0f }

    val fpsText = if (resolvedFps != null && resolvedFps > 0f) {
        formatFrameRate(resolvedFps)
    } else "24 fps"

    RightSidePanelDialog(
        onDismiss = onDismiss,
        accentColor = accentColor,
        title = "Video Details",
        icon = Icons.Rounded.Info,
        maxWidthDp = 380,
        headerAction = {
            IconButton(
                onClick = {
                    openContainingFolder(context, filePath)
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Rounded.FolderOpen,
                    contentDescription = "Open directory in File Manager",
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    ) {
        val resW = if (isVlcActive && vlcWidth > 0) vlcWidth else videoFormat?.width?.takeIf { it > 0 } ?: VideoPlaybackManager.videoWidth.value
        val resH = if (isVlcActive && vlcHeight > 0) vlcHeight else videoFormat?.height?.takeIf { it > 0 } ?: VideoPlaybackManager.videoHeight.value
        val resText = if (resW > 0 && resH > 0) "$resW × $resH" else "Auto"
        val vCodec = if (isVlcActive) {
            val mime = videoFormat?.sampleMimeType?.substringAfterLast("/")?.uppercase() ?: "HEVC"
            "$mime (SW / VLC)"
        } else {
            videoFormat?.sampleMimeType?.substringAfterLast("/")?.uppercase() ?: "Hardware Decoded (HW)"
        }
        val colorInfo = videoFormat?.colorInfo
        val isHdr = colorInfo != null && (ColorInfo.isTransferHdr(colorInfo) || colorInfo.colorTransfer == C.COLOR_TRANSFER_ST2084 || colorInfo.colorTransfer == C.COLOR_TRANSFER_HLG) || videoFormat?.sampleMimeType?.contains("dolby", ignoreCase = true) == true
        val hdrText = when {
            videoFormat?.sampleMimeType?.contains("dolby", ignoreCase = true) == true -> "Dolby Vision"
            colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG (BT.2020)"
            colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10 (ST2084 / BT.2020)"
            isHdr -> "HDR (Wide Color Gamut)"
            else -> "SDR (Standard Dynamic Range)"
        }
        val aCodec = audioFormat?.sampleMimeType?.substringAfterLast("/")?.uppercase() ?: "AAC / Auto"
        val channels = audioFormat?.channelCount?.let { if (it == 2) "Stereo (2ch)" else "$it Channels" } ?: "Stereo"
        val sampleRate = audioFormat?.sampleRate?.takeIf { it > 0 }?.let { "${it} Hz" } ?: "48,000 Hz"

        // Scrollable details list
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Title card
            DetailItemRow("Title", title, accentColor)

            // Specs in 2-column grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailSpecCell("Resolution", resText)
                DetailSpecCell("Frame Rate", fpsText)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailSpecCell("Duration", formatTime(durationMs))
                DetailSpecCell("File Size", if (fileSize > 0) formatSize(fileSize) else "—")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailSpecCell("Video Codec", vCodec)
                DetailSpecCell("Dynamic Range", hdrText)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailSpecCell("Audio Codec", aCodec)
                DetailSpecCell("Channels", channels)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailSpecCell("Sample Rate", sampleRate)
                val bitrateText = if (fileSize > 0 && durationMs > 0) "${(fileSize * 8) / durationMs} kbps" else "—"
                DetailSpecCell("Bitrate", bitrateText)
            }

            // Path Card
            DetailItemRow(
                label = "Storage Path",
                value = filePath,
                accentColor = accentColor,
                isPath = true,
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("File Location", filePath))
                    AppToast.show(context, "Location copied")
                }
            )
        }
    }
}

internal fun extractAccurateFrameRate(context: Context, url: String): Float {
    if (url.isBlank()) return 0f
    // 1. Try MediaMetadataRetriever
    try {
        val r = android.media.MediaMetadataRetriever()
        try {
            if (url.startsWith("content://")) {
                r.setDataSource(context, android.net.Uri.parse(url))
            } else {
                val f = com.example.ymediaplayer.data.ActiveDownloadScanner.resolveCurrentOrFinalizedFile(
                    url.removePrefix("file://")
                )
                if (f.exists() && f.isFile) {
                    java.io.FileInputStream(f).use { fis -> r.setDataSource(fis.fd) }
                } else {
                    r.setDataSource(url.removePrefix("file://"))
                }
            }
            val capFps = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
            if (capFps != null && capFps > 0f && capFps <= 240f) {
                return capFps
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val fCount = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toDoubleOrNull()
                val dMs = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toDoubleOrNull()
                if (fCount != null && dMs != null && fCount > 0.0 && dMs > 0.0) {
                    val calc = (fCount * 1000.0 / dMs).toFloat()
                    if (calc > 0f && calc <= 240f) return calc
                }
            }
        } finally {
            r.release()
        }
    } catch (_: Exception) {}

    // 2. Try MediaExtractor (works for MKV, MP4, WEBM without requiring hardware video decoders)
    try {
        val extractor = android.media.MediaExtractor()
        try {
            if (url.startsWith("content://")) {
                extractor.setDataSource(context, android.net.Uri.parse(url), null)
            } else {
                extractor.setDataSource(url.removePrefix("file://"))
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    if (format.containsKey(android.media.MediaFormat.KEY_FRAME_RATE)) {
                        val f = try {
                            format.getInteger(android.media.MediaFormat.KEY_FRAME_RATE).toFloat()
                        } catch (_: Exception) {
                            try { format.getFloat(android.media.MediaFormat.KEY_FRAME_RATE) } catch (_: Exception) { 0f }
                        }
                        if (f > 0f && f <= 240f) return f
                    }
                    // Sample timestamps for container files (like MKVs with DefaultDuration)
                    extractor.selectTrack(i)
                    val ptsList = mutableListOf<Long>()
                    var count = 0
                    while (count < 10 && extractor.sampleTime >= 0) {
                        val t = extractor.sampleTime
                        if (ptsList.isEmpty() || t > ptsList.last()) {
                            ptsList.add(t)
                        }
                        if (!extractor.advance()) break
                        count++
                    }
                    if (ptsList.size >= 2) {
                        val diffs = mutableListOf<Long>()
                        for (idx in 0 until ptsList.size - 1) {
                            val d = ptsList[idx + 1] - ptsList[idx]
                            if (d in 4000L..100000L) { // 10 fps to 250 fps
                                diffs.add(d)
                            }
                        }
                        if (diffs.isNotEmpty()) {
                            val avgUs = diffs.average()
                            if (avgUs > 0) {
                                val fps = (1_000_000.0 / avgUs).toFloat()
                                if (fps > 0f && fps <= 240f) return fps
                            }
                        }
                    }
                    break
                }
            }
        } finally {
            extractor.release()
        }
    } catch (_: Exception) {}

    return 0f
}

internal fun formatFrameRate(fps: Float): String {
    if (fps <= 0f) return "24 fps"
    val standard = when {
        fps in 23.80f..24.20f -> "24 fps"
        fps in 24.80f..25.20f -> "25 fps"
        fps in 29.80f..30.20f -> "30 fps"
        fps in 47.80f..48.20f -> "48 fps"
        fps in 49.80f..50.20f -> "50 fps"
        fps in 59.80f..60.20f -> "60 fps"
        fps in 119.80f..120.20f -> "120 fps"
        else -> null
    }
    return standard ?: String.format(java.util.Locale.US, "%.2f fps", fps)
}

private fun openContainingFolder(context: Context, filePath: String) {
    if (filePath.isBlank()) return
    var opened = false

    val rawPath = filePath.removePrefix("file://")
    val file = java.io.File(rawPath)
    val parent = if (file.isDirectory) file else (file.parentFile ?: file)
    val absPath = parent.absolutePath
    val isDownloadFolder = absPath.contains("/Download", ignoreCase = true)

    // Strategy 1: Explicitly target known system file managers with DocumentsUI Uri + highlight extra
    val relPath = when {
        absPath.startsWith("/storage/emulated/0/") -> absPath.removePrefix("/storage/emulated/0/")
        absPath.startsWith("/sdcard/") -> absPath.removePrefix("/sdcard/")
        absPath == "/storage/emulated/0" || absPath == "/sdcard" -> ""
        else -> null
    }

    val fileRelPath = when {
        file.absolutePath.startsWith("/storage/emulated/0/") -> file.absolutePath.removePrefix("/storage/emulated/0/")
        file.absolutePath.startsWith("/sdcard/") -> file.absolutePath.removePrefix("/sdcard/")
        else -> null
    }

    if (relPath != null) {
        val docId = if (relPath.isBlank()) "primary:" else "primary:${relPath.trim('/')}"
        val docUri = android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)

        val fileDocUri = if (fileRelPath != null) {
            val fDocId = "primary:${fileRelPath.trim('/')}"
            android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", fDocId)
        } else null

        val candidatePackages = listOf(
            "com.google.android.documentsui",
            "com.android.documentsui",
            "com.google.android.apps.nbu.files",
            "com.vivo.filemanager",
            "com.android.filemanager"
        )

        for (pkg in candidatePackages) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(docUri, "vnd.android.document/directory")
                    setPackage(pkg)
                    if (fileDocUri != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, fileDocUri)
                        }
                        putExtra("android.provider.extra.INITIAL_URI", fileDocUri)
                        putExtra("highlight_file", fileDocUri)
                        putExtra("com.android.documentsui.EXTRA_INITIAL_URI", fileDocUri)
                    }
                    putExtra("currentpath", parent.absolutePath)
                    putExtra("folder_path", parent.absolutePath)
                    putExtra("select_path", file.absolutePath)
                    putExtra("highlight_path", file.absolutePath)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    opened = true
                    break
                }
            } catch (_: Exception) {}
        }
    }

    // Strategy 2: If file/folder is in Downloads, try DownloadManager.ACTION_VIEW_DOWNLOADS
    if (!opened && isDownloadFolder) {
        try {
            val dlIntent = Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (dlIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(dlIntent)
                opened = true
            }
        } catch (_: Exception) {}
    }

    // Strategy 3: Try standard DocumentsUI Root with verified resolver
    if (!opened) {
        try {
            val rootUri = android.provider.DocumentsContract.buildRootUri("com.android.externalstorage.documents", "primary")
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(rootUri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                opened = true
            }
        } catch (_: Exception) {}
    }

    // Strategy 4: Launch installed File Manager app directly (Google Files, Vivo Files, etc.)
    if (!opened) {
        val fileManagerPackages = listOf(
            "com.google.android.apps.nbu.files",
            "com.vivo.filemanager",
            "com.android.filemanager",
            "com.sec.android.app.myfiles",
            "com.mi.android.globalFileexplorer"
        )
        for (pkg in fileManagerPackages) {
            try {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    opened = true
                    break
                }
            } catch (_: Exception) {}
        }
    }

    // Strategy 5: FileProvider directory viewer with verified resolver
    if (!opened && parent.exists()) {
        try {
            val authority = "${context.packageName}.provider"
            val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, parent)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                opened = true
            }
        } catch (_: Exception) {}
    }

    if (opened) {
        AppToast.show(context, "Opening folder in File Manager...")
    } else {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("File Path", parent.absolutePath))
        AppToast.showLong(context, "Location copied: ${parent.absolutePath}")
    }
}

@Composable
private fun RowScope.DetailSpecCell(label: String, value: String) {
    val c = LocalAppColors.current
    Box(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(c.cardBgElevated)
            .border(0.7.dp, c.glassBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Column {
            Text(label, color = c.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(value, color = c.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DetailItemRow(
    label: String,
    value: String,
    accentColor: Color,
    isPath: Boolean = false,
    onCopy: (() -> Unit)? = null
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.cardBgElevated)
            .border(0.6.dp, c.glassBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                color = c.textPrimary,
                fontSize = if (isPath) 11.sp else 13.sp,
                fontWeight = if (isPath) FontWeight.Normal else FontWeight.SemiBold,
                fontFamily = if (isPath) FontFamily.Monospace else FontFamily.Default,
                maxLines = if (isPath) 3 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onCopy != null) {
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// ─── Portrait App Explorer (YouTube Style: Browse App While Playing) ─────────
@Composable
private fun PortraitAppExplorer(
    currentUrl: String,
    videoTitle: String,
    duration: Long,
    playlistVideos: List<VideoItem>,
    allFolders: List<VideoFolder>,
    allVideos: List<VideoItem>,
    repeatMode: Int,
    onRepeatToggle: () -> Unit,
    playbackSpeed: Float,
    onSpeedClick: () -> Unit,
    onResetSpeedToOne: () -> Unit = {},
    isNightMode: Boolean,
    onNightModeToggle: () -> Unit,
    resizeMode: Int,
    onAspectToggle: () -> Unit,
    isMuted: Boolean,
    onMuteToggle: () -> Unit,
    onPiPClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onSelectVideo: (VideoItem) -> Unit,
    isAmbientMode: Boolean = true,
    onAmbientModeToggle: () -> Unit = {},
    primaryAccent: Color
) {
    val c = LocalAppColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<VideoFolder?>(null) }
    var explorerSortOrder by remember { mutableStateOf(SortOrder.DATE) }
    var showSortMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.baseBackground)
    ) {
        // Video Header Info
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = videoTitle,
                color = c.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatTime(duration),
                    color = c.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text("•", color = c.textHint, fontSize = 12.sp)
                Text(
                    text = "${playlistVideos.size} in playlist",
                    color = c.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        // Quick Action Row (Horizontal Scroll)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val repeatLabel = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> "1"
                Player.REPEAT_MODE_ALL -> "All"
                else -> "Off"
            }
            ExplorerActionPill(
                icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                label = "Loop: $repeatLabel",
                isActive = repeatMode != Player.REPEAT_MODE_OFF,
                accentColor = primaryAccent,
                onClick = onRepeatToggle
            )

            ExplorerActionPill(
                icon = Icons.Rounded.Speed,
                label = if (playbackSpeed == playbackSpeed.toInt().toFloat()) "${playbackSpeed.toInt()}x" else "${playbackSpeed}x",
                isActive = playbackSpeed != 1.0f,
                accentColor = primaryAccent,
                onLongClick = onResetSpeedToOne,
                onClick = onSpeedClick
            )

            ExplorerActionPill(
                icon = Icons.Rounded.Nightlight,
                label = "Night",
                isActive = isNightMode,
                accentColor = primaryAccent,
                onClick = onNightModeToggle
            )

            ExplorerActionPill(
                icon = Icons.Rounded.FitScreen,
                label = "Aspect",
                isActive = false,
                accentColor = primaryAccent,
                onClick = onAspectToggle
            )

            ExplorerActionPill(
                icon = Icons.Rounded.PictureInPicture,
                label = "PiP",
                isActive = false,
                accentColor = primaryAccent,
                onClick = onPiPClick
            )

            ExplorerActionPill(
                icon = if (isAmbientMode) Icons.Rounded.BlurOn else Icons.Rounded.BlurOff,
                label = if (isAmbientMode) "Ambient ON" else "Ambient",
                isActive = isAmbientMode,
                accentColor = primaryAccent,
                onClick = onAmbientModeToggle
            )

        }

        HorizontalDivider(color = c.glassBorder, thickness = 0.5.dp)

        // 3 Exploration Tabs: Queue, All Videos, Folders
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = c.dropdownBg,
            contentColor = primaryAccent,
            divider = {}
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (selectedTab == 0) primaryAccent else c.textSecondary
                        )
                        Text(
                            "Queue (${playlistVideos.size})",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 0) primaryAccent else c.textSecondary
                        )
                    }
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (selectedTab == 1) primaryAccent else c.textSecondary
                        )
                        Text(
                            "All Videos (${allVideos.size})",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 1) primaryAccent else c.textSecondary
                        )
                    }
                }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = {
                    selectedTab = 2
                    selectedFolder = null
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (selectedTab == 2) primaryAccent else c.textSecondary
                        )
                        Text(
                            "Folders (${allFolders.size})",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 2) primaryAccent else c.textSecondary
                        )
                    }
                }
            )
        }

        // Sort Sub-header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when (selectedTab) {
                    0 -> "${playlistVideos.size} in Queue"
                    1 -> "${allVideos.size} Total Videos"
                    2 -> if (selectedFolder != null) "${selectedFolder!!.videos.size} in ${selectedFolder!!.name}" else "${allFolders.size} Folders"
                    else -> ""
                },
                color = c.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )

            Box {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.glassBgNested,
                    border = BorderStroke(0.8.dp, c.glassBorder),
                    modifier = Modifier.clickable { showSortMenu = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort",
                            tint = primaryAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when (explorerSortOrder) {
                                SortOrder.NAME -> "Name (A-Z)"
                                SortOrder.NAME_DESC -> "Name (Z-A)"
                                SortOrder.DATE -> "Date (Newest)"
                                SortOrder.DATE_ASC -> "Date (Oldest)"
                                SortOrder.SIZE -> "Size (Largest)"
                                SortOrder.SIZE_ASC -> "Size (Smallest)"
                                SortOrder.DURATION -> "Duration (Long)"
                                SortOrder.DURATION_ASC -> "Duration (Short)"
                            },
                            color = c.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            Icons.Rounded.ArrowDropDown,
                            contentDescription = null,
                            tint = c.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    modifier = Modifier
                        .background(c.dropdownBg)
                        .border(1.dp, c.glassBorder, RoundedCornerShape(4.dp))
                ) {
                    Text(
                        "Sort by",
                        color = c.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    HorizontalDivider(color = c.glassBorder)
                    listOf(
                        SortOrder.DATE to ("Date Added (Newest)" to Icons.Rounded.Schedule),
                        SortOrder.DATE_ASC to ("Date Added (Oldest)" to Icons.Rounded.Schedule),
                        SortOrder.NAME to ("Name (A to Z)" to Icons.Rounded.SortByAlpha),
                        SortOrder.NAME_DESC to ("Name (Z to A)" to Icons.Rounded.SortByAlpha),
                        SortOrder.SIZE to ("Size (Largest)" to Icons.Rounded.Storage),
                        SortOrder.SIZE_ASC to ("Size (Smallest)" to Icons.Rounded.Storage),
                        SortOrder.DURATION to ("Duration (Longest)" to Icons.Rounded.Schedule),
                        SortOrder.DURATION_ASC to ("Duration (Shortest)" to Icons.Rounded.Schedule)
                    ).forEach { (order, pair) ->
                        val (label, icon) = pair
                        val isSelected = explorerSortOrder == order
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = if (isSelected) primaryAccent else c.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            text = {
                                Text(
                                    label,
                                    color = if (isSelected) primaryAccent else c.textPrimary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp
                                )
                            },
                            trailingIcon = {
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = primaryAccent, modifier = Modifier.size(16.dp))
                                }
                            },
                            onClick = {
                                explorerSortOrder = order
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        }

        // Tab Content
        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                0 -> {
                    // Queue / Playlist
                    val sortedPlaylist = remember(playlistVideos, explorerSortOrder) {
                        playlistVideos.sortVideosWithOrder(explorerSortOrder)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 32.dp)
                    ) {
                        itemsIndexed(sortedPlaylist, key = { index, video -> "${index}_${video.uri}" }) { _, video ->
                            ExplorerVideoRow(
                                video = video,
                                isCurrent = video.uri.toString() == currentUrl,
                                primaryAccent = primaryAccent,
                                onClick = { onSelectVideo(video) }
                            )
                        }
                    }
                }
                1 -> {
                    // All Videos (Searchable & Sortable)
                    val filteredVideos = remember(searchQuery, allVideos, explorerSortOrder) {
                        val base = if (searchQuery.isBlank()) allVideos
                        else allVideos.filter { it.title.contains(searchQuery, ignoreCase = true) }
                        base.sortVideosWithOrder(explorerSortOrder)
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    ambientColor = if (c.isDark) Color.Black.copy(alpha = 0.55f) else c.cardShadowColor,
                                    spotColor = if (c.isDark) Color.Black.copy(alpha = 0.45f) else c.cardShadowColor
                                )
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            if (c.isDark) c.cardBgElevated else Color.White,
                                            c.cardBg
                                        )
                                    )
                                )
                                .border(
                                    1.3.dp,
                                    if (searchQuery.isNotBlank()) {
                                        Brush.verticalGradient(listOf(primaryAccent, c.cardBorderHighlight, primaryAccent.copy(alpha = 0.4f)))
                                    } else {
                                        Brush.verticalGradient(listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow))
                                    },
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = if (searchQuery.isNotBlank()) primaryAccent else c.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(primaryAccent),
                                    textStyle = TextStyle(
                                        color = c.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { innerTextField ->
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                "Search videos...",
                                                color = c.textHint,
                                                fontSize = 13.5.sp
                                            )
                                        }
                                        innerTextField()
                                    }
                                )
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear",
                                            tint = c.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 32.dp)
                        ) {
                            itemsIndexed(filteredVideos, key = { idx, video -> "${idx}_${video.uri}" }) { _, video ->
                                ExplorerVideoRow(
                                    video = video,
                                    isCurrent = video.uri.toString() == currentUrl,
                                    primaryAccent = primaryAccent,
                                    onClick = { onSelectVideo(video) }
                                )
                            }
                        }
                    }
                }
                2 -> {
                    // Folders
                    val currentDrillFolder = selectedFolder
                    if (currentDrillFolder != null) {
                        val sortedDrillVideos = remember(currentDrillFolder.videos, explorerSortOrder) {
                            currentDrillFolder.videos.sortVideosWithOrder(explorerSortOrder)
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFolder = null }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = currentDrillFolder.name,
                                    color = c.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "(${currentDrillFolder.videos.size})",
                                    color = c.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                            HorizontalDivider(color = c.glassBorder, thickness = 0.5.dp)

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 32.dp)
                            ) {
                                itemsIndexed(sortedDrillVideos, key = { idx, video -> "${idx}_${video.uri}" }) { _, video ->
                                    ExplorerVideoRow(
                                        video = video,
                                        isCurrent = video.uri.toString() == currentUrl,
                                        primaryAccent = primaryAccent,
                                        onClick = { onSelectVideo(video) }
                                    )
                                }
                            }
                        }
                    } else {
                        val sortedFolders = remember(allFolders, explorerSortOrder) {
                            allFolders.sortFoldersWithOrder(explorerSortOrder)
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 32.dp)
                        ) {
                            items(sortedFolders, key = { it.id }) { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedFolder = folder }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(primaryAccent.copy(alpha = 0.15f))
                                            .border(1.dp, primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = primaryAccent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.name,
                                            color = c.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${folder.videos.size} videos",
                                            color = c.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                        contentDescription = null,
                                        tint = c.textHint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                HorizontalDivider(color = c.glassBorder, thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerActionPill(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    accentColor: Color,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val tooltipHandler = LocalElementTooltipHandler.current
    val view = LocalView.current
    val c = LocalAppColors.current
    val contentColor = if (isActive) Color.White else c.textPrimary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (isActive) accentColor else c.cardBgElevated)
            .border(
                1.dp,
                if (isActive) accentColor else c.glassBorder,
                RoundedCornerShape(20.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    view.performHaptic(HapticType.MEDIUM)
                    if (onLongClick != null) {
                        onLongClick()
                    } else {
                        tooltipHandler?.invoke(
                            label,
                            if (isActive) "Active · Tap to adjust" else "Tap to turn ON or open",
                            icon
                        )
                    }
                }
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ExplorerVideoRow(
    video: VideoItem,
    isCurrent: Boolean,
    primaryAccent: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) primaryAccent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(62.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.cardBgElevated)
                .border(
                    if (isCurrent) 1.5.dp else 0.5.dp,
                    if (isCurrent) primaryAccent else c.glassBorder,
                    RoundedCornerShape(8.dp)
                )
        ) {
            AsyncImage(
                model = remember(video.uri, video.duration) {
                    buildVideoThumbnailRequest(context, video.uri, video.duration)
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Duration text at bottom right of thumbnail (clean translucent pill badge, no text border)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 3.dp, end = 4.dp)
                    .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = formatTime(video.duration),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(primaryAccent)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "PLAYING",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title.substringBeforeLast("."),
                color = if (isCurrent) primaryAccent else c.textPrimary,
                fontSize = 14.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatSize(video.size),
                    color = c.textSecondary,
                    fontSize = 11.sp
                )
                Text(
                    text = "•",
                    color = c.textHint,
                    fontSize = 11.sp
                )
                Text(
                    text = formatTime(video.duration),
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
    HorizontalDivider(color = c.glassBorder, thickness = 0.5.dp)
}

// ─── Resume Playback Floating Prompt ─────────────────────────────────────────
@Composable
private fun ResumePlaybackPrompt(
    resumePosition: Long,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit,
    primaryAccent: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    Box(
        modifier = modifier
            .shadow(16.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black.copy(0.7f), spotColor = primaryAccent.copy(0.5f))
            .clip(RoundedCornerShape(16.dp))
            .background(c.dropdownBg)
            .border(1.2.dp, primaryAccent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Rounded.History,
                contentDescription = null,
                tint = primaryAccent,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = "Resumed playback",
                    color = c.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "At ${formatTime(resumePosition)}",
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Button(
                onClick = onStartOver,
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text("Start Over", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = c.textSecondary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

// ─── Resolution Badge Intro Floating Card ────────────────────────────────────
@Composable
private fun ResolutionBadgeIntroCard(
    badge: String,
    width: Int,
    height: Int,
    primaryAccent: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    Box(
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black)
            .clip(RoundedCornerShape(12.dp))
            .background(c.dropdownBg.copy(alpha = 0.92f))
            .border(1.dp, primaryAccent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(primaryAccent.copy(alpha = 0.25f))
                    .border(0.6.dp, primaryAccent, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = badge,
                    color = primaryAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = "${width}×${height}",
                color = c.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}


