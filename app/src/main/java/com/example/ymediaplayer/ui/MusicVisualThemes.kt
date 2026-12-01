package com.example.ymediaplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ymediaplayer.data.MusicItem
import com.example.ymediaplayer.theme.LocalAppColors
import kotlin.math.*

/**
 * Renders the Square Card or Circular Pulse Spectrum music player artwork.
 * Reads live audio state inside draw/layer blocks to avoid per-frame recompositions.
 */
@Composable
internal fun MusicVisualTheme(
    style: String, song: MusicItem, progress: Float,
    phase: () -> Float, spin: () -> Float, energy: () -> Float,
    bands: () -> FloatArray, waveform: () -> FloatArray,
    cardSize: Dp = 286.dp,
    bass: () -> Float = energy,
    spectrum: () -> FloatArray = bands
) {
    if (style.equals("SPECTRUM", ignoreCase = true)) {
        CircularSpectrumVisualTheme(
            song = song,
            phase = phase,
            bass = bass,
            spectrum = spectrum,
            cardSize = cardSize
        )
        return
    }

    val c = LocalAppColors.current
    val stageSize = cardSize + 24.dp
    val cardShape = RoundedCornerShape(24.dp)
    val backCardShape = RoundedCornerShape(22.dp)
    val rim3d = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.55f),
            c.accentBlue.copy(alpha = 0.35f),
            c.accentGreen.copy(alpha = 0.35f),
            Color.Black.copy(alpha = 0.35f)
        )
    )
    Box(Modifier.size(stageSize, stageSize), contentAlignment = Alignment.Center) {
        // Ambient radial glow behind the 3D card following app VIBGYOR color theme
        Box(
            Modifier
                .size(stageSize)
                .background(
                    Brush.radialGradient(
                        listOf(
                            c.accentBlue.copy(alpha = 0.38f),
                            c.accentGreen.copy(alpha = 0.24f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )
        // 3D depth back-plate layer
        Box(
            Modifier
                .size(cardSize - 18.dp)
                .offset(y = 11.dp)
                .clip(backCardShape)
                .background(Color(0xFF141826).copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = 0.10f), backCardShape)
        )
        // Main big HD 3D square album card
        Box(
            Modifier
                .size(cardSize)
                .graphicsLayer {
                    cameraDistance = 14f * density
                    shape = cardShape
                    clip = false
                }
                .shadow(
                    elevation = 28.dp,
                    shape = cardShape,
                    ambientColor = c.accentBlue.copy(alpha = 0.52f),
                    spotColor = c.accentGreen.copy(alpha = 0.45f)
                )
                .clip(cardShape)
                .border(1.5.dp, rim3d, cardShape)
        ) {
            Album(song, Modifier.fillMaxSize(), highQuality = true)
            // Subtle top-left 3D glass sheen highlight
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.32f)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

private const val RADIAL_BAR_COUNT = 84

/**
 * High-contrast circular audio spectrum visualizer:
 * 84 tightly packed radial pill bars hugging a bass-reactive circular thumbnail
 * with fluid ~0.1s wave envelope, zero frame-shadow overhead, and crisp baseline settle.
 */
@Composable
private fun CircularSpectrumVisualTheme(
    song: MusicItem,
    phase: () -> Float,
    bass: () -> Float,
    spectrum: () -> FloatArray,
    cardSize: Dp
) {
    val c = LocalAppColors.current
    val stageSize = cardSize + 34.dp
    val centerArtSize = cardSize * 0.54f

    // Preallocated scratch buffers (zero heap allocations during 60/120Hz draw calls)
    val rawRadial = remember { FloatArray(RADIAL_BAR_COUNT) }
    val smoothRadial = remember { FloatArray(RADIAL_BAR_COUNT) }

    val barCoreBase = if (c.isDark) Color.White else Color(0xFF0F172A)
    val barHighlight = if (c.isDark) c.accentBlue else c.accentBlue
    val barPeakGlow = if (c.isDark) c.accentGreen else c.accentGreen
    val rimColor = if (c.isDark) Color.White.copy(alpha = 0.70f) else Color(0xFF0F172A).copy(alpha = 0.72f)

    Box(Modifier.size(stageSize, stageSize), contentAlignment = Alignment.Center) {
        // Bass-reactive ambient halo behind the circular spectrum
        Box(
            Modifier
                .size(stageSize)
                .graphicsLayer {
                    val b = bass().coerceIn(0f, 1f)
                    val s = 0.90f + b * 0.16f
                    scaleX = s
                    scaleY = s
                    alpha = 0.36f + b * 0.64f
                }
                .background(
                    Brush.radialGradient(
                        listOf(
                            c.accentBlue.copy(alpha = if (c.isDark) 0.42f else 0.24f),
                            c.accentGreen.copy(alpha = if (c.isDark) 0.22f else 0.12f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )

        // 96-bar radial audio spectrum canvas
        Canvas(Modifier.fillMaxSize()) {
            val spec = spectrum()
            val bassAmt = bass().coerceIn(0f, 1f)
            // Primary bass crown stays anchored near top-left (~10:30-11:00) with subtle organic sway
            val rotOffset = -2.08f + sin(phase() * 0.65f) * 0.14f

            val minSide = size.minDimension
            val artRadius = (centerArtSize.toPx() * 0.5f) * (1f + bassAmt * 0.085f)
            val baseRadius = artRadius + 3.5.dp.toPx()
            val maxBarLen = ((minSide * 0.5f) - baseRadius - 3.dp.toPx()).coerceAtLeast(24.dp.toPx())
            val minBarLen = 2.0.dp.toPx()
            val strokePx = (minSide / 155f).coerceIn(1.8.dp.toPx(), 3.0.dp.toPx())
            val glowStrokePx = strokePx * 2.15f

            val cx = size.width * 0.5f
            val cy = size.height * 0.5f

            // Crisp outer hairline ring separating thumbnail and radial spectrum bars
            drawCircle(
                color = rimColor.copy(alpha = (0.35f + bassAmt * 0.45f).coerceIn(0f, 0.85f)),
                radius = artRadius + 1.5.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Map 48 log-spectrum bins across 96 bars (symmetrical bass-to-treble flanks with slight right harmonic offset)
            if (spec.isEmpty()) return@Canvas
            val halfBars = RADIAL_BAR_COUNT / 2
            val specLen = spec.size
            for (k in 0 until halfBars) {
                val t = k.toFloat() / (halfBars - 1).coerceAtLeast(1)
                val fPos = t * (specLen - 1)
                val idx0 = fPos.toInt().coerceIn(0, specLen - 1)
                val idx1 = (idx0 + 1).coerceIn(0, specLen - 1)
                val frac = fPos - idx0
                val primaryVal = (spec[idx0] * (1f - frac) + spec[idx1] * frac).coerceIn(0f, 1f)

                val offsetIdx0 = (idx0 + 2).coerceIn(0, specLen - 1)
                val offsetIdx1 = (idx1 + 2).coerceIn(0, specLen - 1)
                val secondaryVal = (spec[offsetIdx0] * (1f - frac) + spec[offsetIdx1] * frac).coerceIn(0f, 1f)
                val organicRight = (primaryVal * 0.72f + secondaryVal * 0.28f).coerceIn(0f, 1f)

                rawRadial[k] = primaryVal
                rawRadial[RADIAL_BAR_COUNT - 1 - k] = organicRight
            }

            // Single-pass light circular wrap smoothing preserves sharp beats while keeping liquid wave silhouette
            for (i in 0 until RADIAL_BAR_COUNT) {
                val p = rawRadial[(i - 1 + RADIAL_BAR_COUNT) % RADIAL_BAR_COUNT]
                val n = rawRadial[(i + 1) % RADIAL_BAR_COUNT]
                smoothRadial[i] = p * 0.16f + rawRadial[i] * 0.68f + n * 0.16f
            }

            val stepRad = (2.0 * PI / RADIAL_BAR_COUNT).toFloat()
            for (i in 0 until RADIAL_BAR_COUNT) {
                val amp = smoothRadial[i].coerceIn(0f, 1f)
                // Keep quiet bars tight at minBarLen while transient peaks shoot dramatically outward
                val shapedAmp = amp * (0.40f + 0.60f * amp)
                val barLen = minBarLen + shapedAmp * maxBarLen
                val angle = rotOffset + i * stepRad
                val cosA = cos(angle)
                val sinA = sin(angle)

                val startPt = Offset(cx + cosA * baseRadius, cy + sinA * baseRadius)
                val endPt = Offset(cx + cosA * (baseRadius + barLen), cy + sinA * (baseRadius + barLen))

                if (shapedAmp > 0.06f) {
                    val glowColor = lerpColor(barHighlight, barPeakGlow, shapedAmp)
                        .copy(alpha = (0.14f + shapedAmp * 0.38f).coerceIn(0f, 0.55f))
                    drawLine(
                        color = glowColor,
                        start = startPt,
                        end = endPt,
                        strokeWidth = glowStrokePx,
                        cap = StrokeCap.Round
                    )
                }

                val coreColor = lerpColor(
                    lerpColor(barHighlight, barCoreBase, 0.35f + shapedAmp * 0.65f),
                    barCoreBase,
                    0.35f
                ).copy(alpha = (0.55f + shapedAmp * 0.45f).coerceIn(0.55f, 1f))
                drawLine(
                    color = coreColor,
                    start = startPt,
                    end = endPt,
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
        }

        // Center Circular Song Thumbnail pulsing crisply to sub-bass kicks (no per-frame shadow re-blur overhead)
        Box(
            Modifier
                .size(centerArtSize)
                .graphicsLayer {
                    val b = bass().coerceIn(0f, 1f)
                    val s = 1f + b * 0.085f
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(Color(0xFF0A0B10))
                .border(1.6.dp, rimColor, CircleShape)
        ) {
            Album(song, Modifier.fillMaxSize(), highQuality = true)
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}

@Composable
private fun Album(song: MusicItem, modifier: Modifier, highQuality: Boolean = false) {
    MusicAlbumArtImage(song.albumArtUri, modifier, seedText = song.title + song.artist, highQuality = highQuality)
}

@Composable
internal fun VinylRecordHighlights(spin: () -> Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        // Realistic micro-grooves spanning the outer vinyl ring around the enlarged center label
        repeat(38) { i ->
            drawCircle(
                Color.White.copy(if (i % 4 == 0) 0.08f else 0.032f),
                r * (0.58f + i * 0.0098f),
                style = Stroke(0.48.dp.toPx())
            )
        }
        // Technics-style DJ strobe calibration dots spinning with the platter rim
        rotate(spin()) {
            val dotRadius = r * 0.972f
            val dotCount = 36
            for (d in 0 until dotCount) {
                val angle = (d * 360f / dotCount) * (Math.PI / 180.0)
                val dx = center.x + (dotRadius * cos(angle)).toFloat()
                val dy = center.y + (dotRadius * sin(angle)).toFloat()
                drawCircle(
                    color = Color.White.copy(if (d % 3 == 0) 0.26f else 0.11f),
                    radius = if (d % 3 == 0) 1.5.dp.toPx() else 0.9.dp.toPx(),
                    center = Offset(dx, dy)
                )
            }
        }
        // Soft overhead studio lighting reflection cone across the lacquer grooves
        drawArc(
            Brush.sweepGradient(
                listOf(
                    Color.Transparent,
                    Color.White.copy(0.08f),
                    Color.Transparent,
                    Color.White.copy(0.05f),
                    Color.Transparent
                )
            ),
            0f,
            360f,
            false,
            style = Stroke(r * 0.34f)
        )
    }
}
