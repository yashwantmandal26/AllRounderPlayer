package com.example.ymediaplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Breakpoint classes covering narrow phones (e.g. Galaxy S24), standard phones, foldables, and tablets. */
enum class AppWidthClass {
    COMPACT_NARROW,
    COMPACT,
    MEDIUM,
    EXPANDED
}

@Immutable
data class AdaptiveLayoutMetrics(
    val widthDp: Int,
    val heightDp: Int,
    val smallestWidthDp: Int,
    val widthClass: AppWidthClass
) {
    val isCompactNarrow: Boolean get() = widthClass == AppWidthClass.COMPACT_NARROW
    val isTablet: Boolean get() = smallestWidthDp >= 600 || widthDp >= 600
    val isExpandedTablet: Boolean get() = widthDp >= 840
    val isLandscape: Boolean get() = widthDp > heightDp
    val isShortHeight: Boolean get() = heightDp < 520

    val horizontalGutter: Dp
        get() = when (widthClass) {
            AppWidthClass.COMPACT_NARROW -> 12.dp
            AppWidthClass.COMPACT -> 16.dp
            AppWidthClass.MEDIUM -> 24.dp
            AppWidthClass.EXPANDED -> 32.dp
        }

    val folderListColumns: Int
        get() = if (widthDp >= 600) 2 else 1

    val folderGridColumns: Int
        get() = when {
            widthDp >= 840 -> 4
            widthDp >= 600 -> 3
            else -> 2
        }

    val videoListColumns: Int
        get() = if (widthDp >= 720) 2 else 1

    val videoGrid2Columns: Int
        get() = when {
            widthDp >= 840 -> 4
            widthDp >= 600 -> 3
            else -> 2
        }

    val videoGrid3Columns: Int
        get() = when {
            widthDp >= 840 -> 5
            widthDp >= 600 -> 4
            else -> 3
        }

    val albumGridColumns: Int
        get() = when {
            widthDp >= 840 -> 4
            widthDp >= 600 -> 3
            else -> 2
        }

    val posterGridMinWidth: Dp
        get() = when (widthClass) {
            AppWidthClass.COMPACT_NARROW -> 104.dp
            AppWidthClass.COMPACT -> 116.dp
            AppWidthClass.MEDIUM -> 132.dp
            AppWidthClass.EXPANDED -> 148.dp
        }

    val contentMaxWidth: Dp
        get() = when (widthClass) {
            AppWidthClass.COMPACT_NARROW, AppWidthClass.COMPACT -> Dp.Unspecified
            AppWidthClass.MEDIUM -> 780.dp
            AppWidthClass.EXPANDED -> 960.dp
        }

    val settingsMaxWidth: Dp
        get() = if (widthDp >= 600) 760.dp else Dp.Unspecified

    val miniPlayerMaxWidth: Dp
        get() = if (widthDp >= 600) 580.dp else Dp.Unspecified

    fun carouselCardWidth(narrow: Dp, standard: Dp, tablet: Dp): Dp = when (widthClass) {
        AppWidthClass.COMPACT_NARROW -> narrow
        AppWidthClass.COMPACT -> standard
        AppWidthClass.MEDIUM, AppWidthClass.EXPANDED -> tablet
    }
}

internal fun computeAdaptiveLayoutMetrics(
    screenWidthDp: Int,
    screenHeightDp: Int,
    smallestScreenWidthDp: Int
): AdaptiveLayoutMetrics {
    val widthClass = when {
        screenWidthDp < 380 -> AppWidthClass.COMPACT_NARROW
        screenWidthDp < 600 -> AppWidthClass.COMPACT
        screenWidthDp < 840 -> AppWidthClass.MEDIUM
        else -> AppWidthClass.EXPANDED
    }
    return AdaptiveLayoutMetrics(
        widthDp = screenWidthDp,
        heightDp = screenHeightDp,
        smallestWidthDp = smallestScreenWidthDp,
        widthClass = widthClass
    )
}

@Composable
internal fun rememberAdaptiveLayout(): AdaptiveLayoutMetrics {
    val config = LocalConfiguration.current
    return remember(config.screenWidthDp, config.screenHeightDp, config.smallestScreenWidthDp) {
        computeAdaptiveLayoutMetrics(
            screenWidthDp = config.screenWidthDp,
            screenHeightDp = config.screenHeightDp,
            smallestScreenWidthDp = config.smallestScreenWidthDp
        )
    }
}
