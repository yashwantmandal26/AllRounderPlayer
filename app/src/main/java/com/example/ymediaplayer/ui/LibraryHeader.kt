package com.example.ymediaplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ymediaplayer.theme.LocalAppColors

/** Keeps optional notices from consuming the width needed by the library title. */
@Composable
internal fun LibraryHeader(
    title: String,
    summary: String?,
    actionCount: Int,
    updateVersion: String?,
    onUpdateClick: () -> Unit,
    modifier: Modifier = Modifier,
    onUpdateLongClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit
) {
    val c = LocalAppColors.current
    val fontScale = LocalDensity.current.fontScale
    val adaptive = rememberAdaptiveLayout()
    val actionSpacing = if (adaptive.isCompactNarrow) 2.dp else 4.dp
    val hasUpdate = updateVersion != null

    val renderActions: @Composable RowScope.() -> Unit = {
        if (hasUpdate) {
            LibraryUpdateActionChip(
                onClick = onUpdateClick,
                onLongClick = onUpdateLongClick ?: onUpdateClick
            )
        }
        actions()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 240.dp ||
                (fontScale > 1.5f && maxWidth < 280.dp) ||
                (hasUpdate && ((fontScale > 1.3f && maxWidth < 340.dp) || (actionCount >= 5 && maxWidth < 360.dp)))
            if (stacked) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LibraryTitle(title, summary, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier.testTag("library_header_actions")
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(actionSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                            content = renderActions
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LibraryTitle(title, summary, Modifier.weight(1f))
                    Spacer(Modifier.width(if (adaptive.isCompactNarrow) 6.dp else 8.dp))
                    Row(
                        modifier = Modifier.testTag("library_header_actions"),
                        horizontalArrangement = Arrangement.spacedBy(actionSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                        content = renderActions
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryUpdateActionChip(
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val c = LocalAppColors.current
    val chipShape = RoundedCornerShape(14.dp)
    Surface(
        modifier = Modifier
            .testTag("library_update_notice")
            .clip(chipShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = chipShape,
        color = c.accentBlue.copy(alpha = if (c.isDark) 0.16f else 0.11f),
        border = BorderStroke(1.dp, c.accentBlue.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = "Update now",
                    tint = c.accentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30))
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                text = "Update now",
                color = c.accentBlue,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun LibraryTitle(title: String, summary: String?, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val adaptive = rememberAdaptiveLayout()
    Column(modifier = modifier) {
        Text(
            title,
            modifier = Modifier.fillMaxWidth().testTag("library_header_title").semantics { heading() },
            fontSize = when {
                adaptive.isCompactNarrow -> 24.sp
                adaptive.isTablet -> 30.sp
                else -> 28.sp
            },
            fontWeight = FontWeight.Bold,
            color = c.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        if (!summary.isNullOrBlank()) {
            Text(
                summary,
                modifier = Modifier.fillMaxWidth().testTag("library_header_summary"),
                fontSize = 12.sp,
                color = c.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
