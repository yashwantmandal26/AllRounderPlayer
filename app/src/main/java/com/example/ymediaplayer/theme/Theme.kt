package com.example.ymediaplayer.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue

private val DarkColorScheme = darkColorScheme(primary = Purple80, secondary = PurpleGrey80, tertiary = Pink80)

private val LightColorScheme = lightColorScheme(primary = Purple40, secondary = PurpleGrey40, tertiary = Pink40)

/**
 * Resolves [themeMode] into an effective dark/light state, exposes both a Material3
 * [MaterialTheme] and the app's semantic [LocalAppColors] palette so every screen
 * reacts to the theme switch without visual jitter or sudden color jumps.
 */
@Composable
fun YMediaPlayerTheme(
  themeMode: ThemeMode = ThemeMode.CLEAN_LIGHT,
  colorTheme: com.example.ymediaplayer.ui.PlayerTheme = com.example.ymediaplayer.ui.PlayerTheme.PINK,
  content: @Composable () -> Unit,
) {
  val baseAppColors = when (themeMode) {
    ThemeMode.OLED_BLACK -> OledBlackAppColors
    ThemeMode.SLATE_GREY -> SlateGreyAppColors
    ThemeMode.CLEAN_LIGHT -> CleanLightAppColors
  }
  val isDark = baseAppColors.isDark

  // Smoothly interpolate theme accents with hardware-accelerated easing to eliminate visual pop and jitter
  val animSpec = tween<androidx.compose.ui.graphics.Color>(240, easing = FastOutSlowInEasing)
  val animAccentBlue by animateColorAsState(targetValue = colorTheme.primaryAccent, animationSpec = animSpec, label = "accentBlue")
  val animAccentGreen by animateColorAsState(targetValue = colorTheme.secondaryAccent, animationSpec = animSpec, label = "accentGreen")

  val targetBlob1 = if (isDark) colorTheme.primaryAccent.copy(alpha = 0.22f) else colorTheme.primaryAccent.copy(alpha = 0.36f)
  val targetBlob2 = if (isDark) colorTheme.secondaryAccent.copy(alpha = 0.18f) else colorTheme.secondaryAccent.copy(alpha = 0.28f)
  val animBlob1 by animateColorAsState(targetValue = targetBlob1, animationSpec = animSpec, label = "blob1")
  val animBlob2 by animateColorAsState(targetValue = targetBlob2, animationSpec = animSpec, label = "blob2")

    // Resolve accessible, high-contrast accents in Clean Light mode so pure white surfaces stay legible
  val resolvedAccentBlue = when {
      !isDark && (colorTheme == com.example.ymediaplayer.ui.PlayerTheme.WHITE) -> androidx.compose.ui.graphics.Color(0xFF0F172A) // Sleek monochrome slate/charcoal on pure white (zero blue)
      !isDark && (colorTheme == com.example.ymediaplayer.ui.PlayerTheme.YELLOW) -> androidx.compose.ui.graphics.Color(0xFFD97706) // Rich amber gold on white
      else -> animAccentBlue
  }
  val resolvedAccentGreen = when {
      !isDark && (colorTheme == com.example.ymediaplayer.ui.PlayerTheme.WHITE) -> androidx.compose.ui.graphics.Color(0xFF475569) // Neutral slate grey secondary
      !isDark && (colorTheme == com.example.ymediaplayer.ui.PlayerTheme.YELLOW) -> androidx.compose.ui.graphics.Color(0xFFB45309)
      else -> animAccentGreen
  }

  // Apply selected color theme to app accents & ambient gradient blobs
  val appColors = baseAppColors.copy(
      accentBlue = resolvedAccentBlue,
      accentGreen = resolvedAccentGreen,
      onAccent = if (isDark && colorTheme == com.example.ymediaplayer.ui.PlayerTheme.WHITE) androidx.compose.ui.graphics.Color(0xFF0F172A) else androidx.compose.ui.graphics.Color.White,
      gradientBlob1 = if (!isDark) (if (colorTheme == com.example.ymediaplayer.ui.PlayerTheme.WHITE) androidx.compose.ui.graphics.Color(0xFFCBD5E1).copy(alpha = 0.25f) else resolvedAccentBlue.copy(alpha = 0.22f)) else if (baseAppColors.isMatte) androidx.compose.ui.graphics.Color.Transparent else animBlob1,
      gradientBlob2 = if (!isDark) (if (colorTheme == com.example.ymediaplayer.ui.PlayerTheme.WHITE) androidx.compose.ui.graphics.Color(0xFFE2E8F0).copy(alpha = 0.20f) else resolvedAccentGreen.copy(alpha = 0.16f)) else if (baseAppColors.isMatte) androidx.compose.ui.graphics.Color.Transparent else animBlob2
  )

  val colorScheme = if (isDark) {
    DarkColorScheme.copy(primary = animAccentBlue, secondary = animAccentGreen, background = appColors.baseBackground, surface = appColors.cardBg, surfaceVariant = appColors.cardBgElevated, onSurface = appColors.textPrimary, onSurfaceVariant = appColors.textSecondary, outline = appColors.glassBorder, surfaceTint = if (appColors.isMatte) androidx.compose.ui.graphics.Color.Transparent else animAccentBlue)
  } else {
    LightColorScheme.copy(primary = animAccentBlue, secondary = animAccentGreen)
  }

  val view = androidx.compose.ui.platform.LocalView.current
  if (!view.isInEditMode) {
    androidx.compose.runtime.SideEffect {
      val window = (view.context as? android.app.Activity)?.window
      if (window != null) {
        val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, view)
        insetsController.isAppearanceLightStatusBars = !isDark
        insetsController.isAppearanceLightNavigationBars = !isDark
      }
    }
  }

  val pressIndication = androidx.compose.runtime.remember(isDark, resolvedAccentBlue) {
      val pressColor = if (isDark) resolvedAccentBlue.copy(alpha = 0.85f) else resolvedAccentBlue
      com.example.ymediaplayer.ui.AppButtonPressIndication(rippleColor = pressColor)
  }

  CompositionLocalProvider(LocalAppColors provides appColors) {
    MaterialTheme(colorScheme = colorScheme, typography = Typography) {
      CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides pressIndication) {
        content()
      }
    }
  }
}
