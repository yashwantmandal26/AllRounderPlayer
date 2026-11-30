package com.example.ymediaplayer.ui

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.example.ymediaplayer.theme.LocalAppColors

internal class PremiumBackdrop(val layer: GraphicsLayer) {
    var position by mutableStateOf(Offset.Zero)
}
internal val LocalPremiumBackdrop = staticCompositionLocalOf<PremiumBackdrop?> { null }

/** Sculpted 3D opaque card material keeping underlying layers and seams out of folder labels. */
internal fun Modifier.liquidFolderGlass(radius: Dp): Modifier = composed {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(radius)
    clip(shape).drawWithCache {
        val base = if (c.isMatte) c.cardBg else c.cardBg
        val topHighlight = if (c.isDark) {
            Color.White.copy(alpha = 0.09f).compositeOver(c.cardBgElevated)
        } else {
            Color.White
        }
        val midSurface = if (c.isDark) {
            c.accentBlue.copy(alpha = 0.03f).compositeOver(c.cardBgElevated)
        } else {
            Color(0xFFFAFBFD)
        }
        val bottomDepth = if (c.isDark) {
            Color.Black.copy(alpha = 0.24f).compositeOver(base)
        } else {
            Color(0xFFF1F5FA)
        }
        val material = Brush.verticalGradient(
            0f to topHighlight,
            0.38f to midSurface,
            1f to bottomDepth
        )
        onDrawBehind {
            if (c.isMatte) drawRect(base) else drawRect(material)
        }
    }.border(
        width = if (c.isMatte) 1.dp else 1.4.dp,
        brush = Brush.verticalGradient(
            listOf(
                if (c.isMatte) c.cardBorderHighlight.copy(alpha = 0.25f)
                else if (c.isDark) Color.White.copy(alpha = 0.28f) else Color.White,
                c.glassBorder.copy(alpha = if (c.isDark) 0.72f else 0.90f),
                c.cardBorderShadow.copy(alpha = if (c.isDark) 0.85f else 0.55f)
            )
        ),
        shape = shape
    )
}

/** Identical search surface across all three home tabs, outside the backdrop feedback path. */
internal fun Modifier.homeSearchSurface(active: Boolean): Modifier = composed {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(24.dp)
    fillMaxWidth().height(48.dp)
        .shadow(8.dp, shape,
            ambientColor = if (c.isDark) Color.Black.copy(alpha = 0.55f) else c.cardShadowColor,
            spotColor = if (c.isDark) Color.Black.copy(alpha = 0.45f) else c.cardShadowColor)
        .clip(shape)
        .premiumGlass(useBackdrop = false)
        .border(1.3.dp, Brush.verticalGradient(
            if (active) listOf(c.accentBlue, c.cardBorderHighlight, c.accentBlue.copy(alpha = 0.4f))
            else listOf(c.cardBorderHighlight, c.glassBorder, c.cardBorderShadow)
        ), shape)
        .padding(horizontal = 14.dp)
}

/** Translucent frosted surface; skips offscreen GraphicsLayer/RenderEffect when no backdrop source is active. */
internal fun Modifier.premiumGlass(useBackdrop: Boolean = true): Modifier = composed {
    val colors = LocalAppColors.current
    val source = LocalPremiumBackdrop.current.takeIf { useBackdrop && !colors.isMatte }
    val tint = if (colors.isDark) Color(0xFF151A26) else Color(0xFFF5F9FF)
    if (source == null || Build.VERSION.SDK_INT < 31) {
        return@composed drawWithCache {
            val sheen = Brush.verticalGradient(listOf(colors.accentBlue.copy(alpha = 0.06f), Color.Transparent))
            val bgColor = tint.copy(alpha = if (colors.isMatte) 1f else 0.88f)
            onDrawBehind {
                drawRect(bgColor)
                drawRect(sheen)
            }
        }
    }
    val background = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val blur = remember(density) {
        val radius = with(density) { 22.dp.toPx() }
        android.graphics.RenderEffect.createBlurEffect(
            radius, radius, android.graphics.Shader.TileMode.CLAMP
        ).asComposeRenderEffect()
    }
    LaunchedEffect(background, blur) {
        background.renderEffect = blur
    }
    onGloballyPositioned { position = it.positionOnScreen() }.drawWithCache {
        val sheen = Brush.verticalGradient(listOf(colors.accentBlue.copy(alpha = 0.06f), Color.Transparent))
        val glassTint = tint.copy(alpha = 0.78f)
        onDrawWithContent {
            background.record {
                val offset = source.position - position
                translate(offset.x, offset.y) { drawLayer(source.layer) }
            }
            drawLayer(background)
            drawRect(glassTint)
            drawRect(sheen)
            drawContent()
        }
    }
}
