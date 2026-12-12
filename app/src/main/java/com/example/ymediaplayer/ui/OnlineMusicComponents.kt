package com.example.ymediaplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.widthIn
import com.example.ymediaplayer.data.online.OnlineSongDetailsFetcher
import com.example.ymediaplayer.data.online.RichSongDetails
import com.example.ymediaplayer.data.online.SongArtistCredit
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.ymediaplayer.data.MusicItem
import com.example.ymediaplayer.data.online.OnlineChartWindow
import com.example.ymediaplayer.data.online.OnlineCollection
import com.example.ymediaplayer.data.online.OnlineLanguage
import com.example.ymediaplayer.data.online.OnlineMusicSource
import com.example.ymediaplayer.data.online.OnlineSearchTab
import com.example.ymediaplayer.data.online.OnlineVibeFilter
import com.example.ymediaplayer.theme.LocalAppColors

private val YtMusicBrandRed = Color(0xFFFF0033)
private val JioSaavnBrandTeal = Color(0xFF2BC5B4)

@Composable
fun YouTubeMusicBrandLogo(size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(color = YtMusicBrandRed, radius = radius, center = center)
        drawCircle(
            color = Color.White,
            radius = radius * 0.62f,
            center = center,
            style = Stroke(width = radius * 0.14f)
        )
        val play = Path().apply {
            val left = center.x - radius * 0.16f
            val right = center.x + radius * 0.28f
            val halfH = radius * 0.27f
            moveTo(left, center.y - halfH)
            lineTo(right, center.y)
            lineTo(left, center.y + halfH)
            close()
        }
        drawPath(path = play, color = Color.White)
    }
}

@Composable
fun JioSaavnBrandLogo(size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val radius = this.size.minDimension / 2f
        val center = Offset(w / 2f, h / 2f)
        drawCircle(color = JioSaavnBrandTeal, radius = radius, center = center)
        val wave = Path().apply {
            moveTo(w * 0.30f, h * 0.62f)
            cubicTo(w * 0.38f, h * 0.32f, w * 0.48f, h * 0.32f, w * 0.50f, h * 0.50f)
            cubicTo(w * 0.52f, h * 0.68f, w * 0.62f, h * 0.68f, w * 0.70f, h * 0.38f)
        }
        drawPath(
            path = wave,
            color = Color.White,
            style = Stroke(width = radius * 0.22f, cap = StrokeCap.Round)
        )
        drawCircle(color = Color.White, radius = radius * 0.13f, center = Offset(w * 0.30f, h * 0.64f))
        drawCircle(color = Color.White, radius = radius * 0.13f, center = Offset(w * 0.70f, h * 0.36f))
    }
}

@Composable
fun OnlineSourceBrandIcon(source: OnlineMusicSource, size: Dp = 18.dp) {
    when (source) {
        OnlineMusicSource.YOUTUBE_MUSIC -> YouTubeMusicBrandLogo(size)
        OnlineMusicSource.JIOSAAVN -> JioSaavnBrandLogo(size)
    }
}

@Composable
fun OnlineSourceToggleRow(
    selectedSource: OnlineMusicSource,
    onSelect: (OnlineMusicSource) -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OnlineMusicSource.entries.forEach { src ->
            val active = selectedSource == src
            val brandColor = if (src == OnlineMusicSource.YOUTUBE_MUSIC) YtMusicBrandRed else JioSaavnBrandTeal
            val pillShape = RoundedCornerShape(11.dp)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(pillShape)
                    .background(if (active) brandColor.copy(alpha = 0.14f) else c.cardBg)
                    .border(
                        width = if (active) 1.2.dp else 1.dp,
                        color = if (active) brandColor.copy(alpha = 0.75f) else c.glassBorder,
                        shape = pillShape
                    )
                    .holdActionHint {
                        if (active) "Streaming from ${src.label} (Active)" else "Switch online source to ${src.label}"
                    }
                    .clickable { onSelect(src) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OnlineSourceBrandIcon(src, size = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = src.label,
                    color = if (active) c.textPrimary else c.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

enum class OnlineLibrarySection {
    DISCOVER,
    HISTORY,
    FAVORITES
}

@Composable
fun OnlineFilterControls(
    selectedSection: OnlineLibrarySection,
    historyCount: Int,
    favoritesCount: Int,
    selectedVibe: OnlineVibeFilter,
    selectedLanguage: OnlineLanguage,
    selectedWindow: OnlineChartWindow,
    onSelectSection: (OnlineLibrarySection) -> Unit,
    onSelectVibe: (OnlineVibeFilter) -> Unit,
    onSelectLanguage: (OnlineLanguage) -> Unit,
    onSelectWindow: (OnlineChartWindow) -> Unit
) {
    val c = LocalAppColors.current
    var showLangMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Row 1: Compact Quick Library Pills (History, Favorites) + Discovery Vibe / Chart chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "quick_history") {
                val selected = selectedSection == OnlineLibrarySection.HISTORY
                val shape = RoundedCornerShape(12.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) c.accentBlue else c.cardBgElevated)
                        .border(1.dp, if (selected) c.accentBlue else c.glassBorder, shape)
                        .holdActionHint { "View recently played online songs ($historyCount)" }
                        .clickable { onSelectSection(OnlineLibrarySection.HISTORY) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = if (selected) c.onAccent else c.accentBlue,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (historyCount > 0) "History ($historyCount)" else "History",
                        color = if (selected) c.onAccent else c.textPrimary,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            item(key = "quick_favorites") {
                val selected = selectedSection == OnlineLibrarySection.FAVORITES
                val shape = RoundedCornerShape(12.dp)
                val favPink = Color(0xFFFF4D6D)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) favPink else c.cardBgElevated)
                        .border(1.dp, if (selected) favPink else c.glassBorder, shape)
                        .holdActionHint { "View saved online favorite songs ($favoritesCount)" }
                        .clickable { onSelectSection(OnlineLibrarySection.FAVORITES) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = if (selected) Color.White else favPink,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (favoritesCount > 0) "Fav ($favoritesCount)" else "Fav",
                        color = if (selected) Color.White else c.textPrimary,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            item(key = "quick_divider") {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(c.glassBorder)
                )
            }

            items(OnlineVibeFilter.entries, key = { it.id }) { vibe ->
                val selected = selectedSection == OnlineLibrarySection.DISCOVER && selectedVibe == vibe
                val shape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) c.accentBlue else c.cardBgElevated)
                        .border(1.dp, if (selected) c.accentBlue else c.glassBorder, shape)
                        .holdActionHint {
                            if (selected) "Showing ${vibe.label} tracks" else "Browse ${vibe.label} tracks"
                        }
                        .clickable {
                            onSelectSection(OnlineLibrarySection.DISCOVER)
                            onSelectVibe(vibe)
                        }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = vibe.label,
                        color = if (selected) c.onAccent else c.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // Row 2: Language Dropdown + Day / Week / Month Chart Window (Discover mode only)
        if (selectedSection == OnlineLibrarySection.DISCOVER) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                val langShape = RoundedCornerShape(11.dp)
                Row(
                    modifier = Modifier
                        .clip(langShape)
                        .background(c.cardBg)
                        .border(1.dp, if (selectedLanguage != OnlineLanguage.ALL) c.accentBlue.copy(0.6f) else c.glassBorder, langShape)
                        .holdActionHint { "Filter music language · Current: ${selectedLanguage.label}" }
                        .clickable { showLangMenu = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Language,
                        contentDescription = null,
                        tint = if (selectedLanguage != OnlineLanguage.ALL) c.accentBlue else c.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = selectedLanguage.shortLabel,
                        color = c.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = c.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }

                DropdownMenu(
                    expanded = showLangMenu,
                    onDismissRequest = { showLangMenu = false }
                ) {
                    OnlineLanguage.entries.forEach { lang ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    lang.label,
                                    fontWeight = if (lang == selectedLanguage) FontWeight.Bold else FontWeight.Normal,
                                    color = if (lang == selectedLanguage) c.accentBlue else c.textPrimary
                                )
                            },
                            trailingIcon = if (lang == selectedLanguage) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = c.accentBlue, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                showLangMenu = false
                                onSelectLanguage(lang)
                            }
                        )
                    }
                }
            }

            if (selectedVibe.supportsWindow) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(c.cardBg)
                        .border(1.dp, c.glassBorder, RoundedCornerShape(11.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    OnlineChartWindow.entries.forEach { win ->
                        val active = selectedWindow == win
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) c.accentBlue else Color.Transparent)
                                .holdActionHint {
                                    if (active) "Showing ${win.subtitleLabel} charts" else "Show ${win.subtitleLabel} charts"
                                }
                                .clickable { onSelectWindow(win) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = win.label,
                                color = if (active) c.onAccent else c.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun RecentSearchHistoryRow(
    recentSearches: List<String>,
    onPickQuery: (String) -> Unit,
    onDeleteQuery: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    if (recentSearches.isEmpty()) return
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(recentSearches.take(3), key = { "recent_hist_$it" }) { term ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.cardBgElevated)
                    .border(1.dp, c.glassBorder, RoundedCornerShape(14.dp))
                    .clickable { onPickQuery(term) }
                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = c.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = term,
                    color = c.textPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp)
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable { onDeleteQuery(term) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Delete $term",
                        tint = c.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OnlineSearchControls(
    selectedTab: OnlineSearchTab,
    suggestions: List<String>,
    recentSearches: List<String>,
    searchQuery: String,
    onSelectTab: (OnlineSearchTab) -> Unit,
    onPickQuery: (String) -> Unit,
    onDeleteRecent: (String) -> Unit = {},
    onClearRecent: () -> Unit
) {
    val c = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (searchQuery.isNotBlank()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(OnlineSearchTab.entries, key = { it.id }) { tab ->
                    val selected = selectedTab == tab
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(if (selected) c.accentBlue else c.cardBg)
                            .border(1.dp, if (selected) c.accentBlue else c.glassBorder, shape)
                            .holdActionHint {
                                if (selected) "Showing matching ${tab.label}" else "Search ${tab.label} for \"$searchQuery\""
                            }
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            tab.label,
                            color = if (selected) c.onAccent else c.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (searchQuery.isBlank() && recentSearches.isNotEmpty()) {
            RecentSearchHistoryRow(
                recentSearches = recentSearches,
                onPickQuery = onPickQuery,
                onDeleteQuery = onDeleteRecent
            )
        } else if (searchQuery.isNotBlank() && suggestions.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(suggestions, key = { "chip_$it" }) { term ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.cardBgElevated)
                            .border(1.dp, c.glassBorder, RoundedCornerShape(12.dp))
                            .clickable { onPickQuery(term) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = c.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            term,
                            color = c.textPrimary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OnlineCollectionRow(
    collection: OnlineCollection,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(14.dp)
    val artShape = if (collection.type == OnlineSearchTab.ARTISTS) CircleShape else RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 3.dp)
            .clip(shape)
            .background(c.cardBg.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(artShape)
                .background(c.cardBgElevated)
                .border(0.8.dp, c.glassBorder, artShape),
            contentAlignment = Alignment.Center
        ) {
            if (!collection.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = collection.artworkUrl,
                    contentDescription = collection.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    when (collection.type) {
                        OnlineSearchTab.ARTISTS -> Icons.Rounded.Person
                        OnlineSearchTab.ALBUMS -> Icons.Rounded.Album
                        else -> Icons.AutoMirrored.Rounded.QueueMusic
                    },
                    contentDescription = null,
                    tint = c.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                collection.title,
                color = c.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                collection.subtitle,
                color = c.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = c.textSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun OnlineCollectionHeaderCard(
    collection: OnlineCollection,
    trackCount: Int,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit
) {
    val c = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(c.accentBlue.copy(alpha = 0.16f), c.cardBgElevated)
                )
            )
            .border(1.dp, c.glassBorder, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(if (collection.type == OnlineSearchTab.ARTISTS) CircleShape else RoundedCornerShape(12.dp))
                    .background(c.cardBg)
            ) {
                if (!collection.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = collection.artworkUrl,
                        contentDescription = collection.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    collection.title,
                    color = c.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${collection.subtitle} · $trackCount songs",
                    color = c.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trackCount > 0) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.accentBlue)
                        .clickable(onClick = onPlayAll)
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play All", color = c.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.cardBg)
                        .border(1.dp, c.glassBorder, RoundedCornerShape(12.dp))
                        .clickable(onClick = onShuffleAll)
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Shuffle", color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineSongOptionsSheet(
    song: MusicItem,
    source: OnlineMusicSource,
    downloadState: com.example.ymediaplayer.data.online.SongDownloadState? = null,
    isDownloaded: Boolean = false,
    onDismiss: () -> Unit,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit = {},
    onShare: () -> Unit = {},
    onStartRadio: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val c = LocalAppColors.current
    ExpandableModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.cardBgElevated,
        contentColor = c.textPrimary
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.cardBg)
                ) {
                    AsyncImage(
                        model = song.albumArtUri,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = c.textSecondary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OnlineSourceBrandIcon(source, size = 20.dp)
            }
            HorizontalDivider(color = c.glassBorder, modifier = Modifier.padding(vertical = 8.dp))
            SheetActionRow(Icons.Rounded.PlayArrow, "Play Now", c.accentBlue) { onDismiss(); onPlayNow() }
            val dlStatus = downloadState?.status
            val dlLabel = when {
                dlStatus == com.example.ymediaplayer.data.online.SongDownloadStatus.DOWNLOADING -> {
                    val pct = (downloadState.progress * 100f).toInt().coerceIn(0, 99)
                    "Downloading to Offline Music... $pct%"
                }
                isDownloaded || dlStatus == com.example.ymediaplayer.data.online.SongDownloadStatus.COMPLETED ->
                    "Downloaded in Offline Music"
                else -> "Download Song (Offline Music)"
            }
            val dlIcon = if (isDownloaded || dlStatus == com.example.ymediaplayer.data.online.SongDownloadStatus.COMPLETED) {
                Icons.Rounded.DownloadDone
            } else {
                Icons.Rounded.Download
            }
            val dlTint = if (isDownloaded || dlStatus == com.example.ymediaplayer.data.online.SongDownloadStatus.COMPLETED) {
                c.accentGreen
            } else {
                c.accentBlue
            }
            SheetActionRow(
                icon = dlIcon,
                label = dlLabel,
                tint = dlTint,
                holdHint = { "Save audio into Downloads/AllRounderPlayer/Offline Music" }
            ) {
                if (dlStatus != com.example.ymediaplayer.data.online.SongDownloadStatus.DOWNLOADING) {
                    onDownload()
                }
                onDismiss()
            }
            SheetActionRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Play Next", c.textPrimary) { onDismiss(); onPlayNext() }
            SheetActionRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to Queue", c.textPrimary) { onDismiss(); onAddToQueue() }
            SheetActionRow(
                icon = Icons.Rounded.Share,
                label = "Share Song",
                tint = c.accentBlue,
                holdHint = { "Share song link or download & share audio file" }
            ) {
                onDismiss()
                onShare()
            }
            SheetActionRow(Icons.Rounded.Radio, "Start Song Radio (Similar Official Songs)", c.accentBlue) { onDismiss(); onStartRadio() }
            SheetActionRow(Icons.AutoMirrored.Rounded.OpenInNew, "Open in ${source.label}", c.textSecondary) { onDismiss(); onOpenExternal() }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    holdHint: (() -> String)? = null,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (holdHint != null) Modifier.holdActionHint(hint = holdHint) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

fun searchQueryInGoogle(context: Context, query: String) {
    val clean = query.trim()
    if (clean.isBlank()) return
    val googleUrl = "https://www.google.com/search?q=${Uri.encode(clean)}"
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(googleUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val webSearchIntent = Intent(android.app.SearchManager.QUERY).apply {
                action = Intent.ACTION_WEB_SEARCH
                putExtra(android.app.SearchManager.QUERY, clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webSearchIntent)
        } catch (_: Exception) {
            AppToast.show(context, "Could not open Google search")
        }
    }
}

@Composable
fun RichSongInfoDialog(
    song: MusicItem,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    var details by remember(song.uri) { mutableStateOf<RichSongDetails?>(null) }
    var isLoading by remember(song.uri) { mutableStateOf(true) }

    LaunchedEffect(song.uri) {
        isLoading = true
        details = OnlineSongDetailsFetcher.fetch(context, song)
        isLoading = false
    }

    val resolved = details
    val displayMovie = resolved?.movieOrAlbum?.takeIf { it.isNotBlank() }
        ?: song.album.removePrefix("YT Music · ").removePrefix("JioSaavn · ").trim()
    val displayDuration = formatTime(resolved?.durationMs?.takeIf { it > 0L } ?: song.duration)
    val badge = resolved?.sourceLabel?.takeIf { it.isNotBlank() }
        ?: when (song.uri.scheme) {
            "ytmusic" -> "YouTube Music"
            "jiosaavn" -> "JioSaavn · 320kbps AAC"
            else -> "Local Audio"
        }
    val onlineSourceIcon = when (song.uri.scheme) {
        "ytmusic" -> OnlineMusicSource.YOUTUBE_MUSIC
        "jiosaavn" -> OnlineMusicSource.JIOSAAVN
        else -> null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 416.dp)
                .heightIn(max = 670.dp)
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(c.dropdownBg)
                .border(1.dp, c.glassBorder, RoundedCornerShape(28.dp))
        ) {
            // Soft top ambient header glow matching current app color theme
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                c.accentBlue.copy(alpha = if (c.isDark) 0.22f else 0.14f),
                                c.accentGreen.copy(alpha = if (c.isDark) 0.08f else 0.05f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                // Hero Header: Crisp Square Cover + Title + Artist + Close button
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .shadow(10.dp, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.cardBgElevated)
                            .border(1.2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                    ) {
                        AsyncImage(
                            model = resolved?.artworkUrl ?: song.albumArtUri,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = c.textPrimary,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 22.sp
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = song.artist,
                            color = c.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(7.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accentBlue.copy(alpha = 0.14f))
                                .border(0.8.dp, c.accentBlue.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            if (onlineSourceIcon != null) {
                                OnlineSourceBrandIcon(onlineSourceIcon, size = 14.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = badge,
                                color = c.accentBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c.cardBg.copy(alpha = 0.7f))
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = c.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isLoading && resolved == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.cardBg.copy(alpha = 0.7f))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = c.accentBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Loading artist profile photo & full credits...",
                                color = c.textSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    // Artists & Singers Section (Large, easily recognizable HD circular DPs)
                    val artistCredits: List<SongArtistCredit> = resolved?.artists?.takeIf { it.isNotEmpty() }
                        ?: song.artist.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            .map { SongArtistCredit(name = it, role = "Singer") }

                    if (artistCredits.isNotEmpty()) {
                        Column {
                            Text(
                                text = "ARTISTS & CREDITS",
                                color = c.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Spacer(Modifier.height(9.dp))

                            if (artistCredits.size == 1) {
                                val single = artistCredits.first()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    c.accentBlue.copy(alpha = if (c.isDark) 0.16f else 0.08f),
                                                    c.cardBg.copy(alpha = 0.85f)
                                                )
                                            )
                                        )
                                        .border(1.dp, c.glassBorder, RoundedCornerShape(20.dp))
                                        .clickable { searchQueryInGoogle(context, single.name) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    ArtistAvatarCircle(
                                        name = single.name,
                                        avatarUrl = single.avatarUrl,
                                        size = 82.dp
                                    )
                                    Spacer(Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = single.name,
                                            color = c.textPrimary,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(c.accentBlue.copy(alpha = 0.14f))
                                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = single.role,
                                                    color = c.accentBlue,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Rounded.Search,
                                                    contentDescription = "Search on Google",
                                                    tint = c.textSecondary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(Modifier.width(3.dp))
                                                Text(
                                                    text = "Google",
                                                    color = c.textSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = c.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp)
                                ) {
                                    itemsIndexed(artistCredits, key = { idx, credit -> "${idx}_${credit.name}_${credit.role}" }) { _, credit ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(114.dp)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(c.cardBg.copy(alpha = 0.78f))
                                                .border(1.dp, c.glassBorder, RoundedCornerShape(20.dp))
                                                .clickable { searchQueryInGoogle(context, credit.name) }
                                                .padding(horizontal = 10.dp, vertical = 12.dp)
                                        ) {
                                            ArtistAvatarCircle(
                                                name = credit.name,
                                                avatarUrl = credit.avatarUrl,
                                                size = 74.dp
                                            )
                                            Spacer(Modifier.height(9.dp))
                                            Text(
                                                text = credit.name,
                                                color = c.textPrimary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                lineHeight = 16.sp,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(c.accentBlue.copy(alpha = 0.12f))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = credit.role,
                                                    color = c.accentBlue,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Highlight Quick Stats (Duration + Plays / Views)
                    val playCountText = resolved?.playCountText.orEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RichStatChip(
                            icon = Icons.Rounded.Schedule,
                            label = "Duration",
                            value = displayDuration,
                            accent = c.accentBlue,
                            modifier = Modifier.weight(1f)
                        )
                        if (playCountText.isNotBlank()) {
                            RichStatChip(
                                icon = Icons.Rounded.TrendingUp,
                                label = "Popularity",
                                value = playCountText,
                                accent = c.accentGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Detailed Song Info Card
                    val infoRows = buildList {
                        if (displayMovie.isNotBlank()) add(Triple(Icons.Rounded.Album, "Movie / Album", displayMovie))
                        resolved?.releaseDate?.takeIf { it.isNotBlank() }?.let {
                            add(Triple(Icons.Rounded.CalendarToday, "Release Date", it))
                        }
                        resolved?.language?.takeIf { it.isNotBlank() }?.let {
                            add(Triple(Icons.Rounded.Language, "Language", it))
                        }
                        resolved?.label?.takeIf { it.isNotBlank() }?.let {
                            add(Triple(Icons.Rounded.Business, "Music Label", it))
                        }
                        if (song.size > 0L) {
                            add(Triple(Icons.Rounded.Storage, "File Size", formatSize(song.size)))
                        }
                    }

                    if (infoRows.isNotEmpty() || song.path.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.cardBg.copy(alpha = 0.72f))
                                .border(0.9.dp, c.glassBorder, RoundedCornerShape(18.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            infoRows.forEachIndexed { idx, (icon, label, value) ->
                                DetailMetaRow(icon = icon, label = label, value = value)
                                if (idx < infoRows.lastIndex || song.path.isNotBlank()) {
                                    HorizontalDivider(
                                        color = c.glassBorder.copy(alpha = 0.55f),
                                        thickness = 0.6.dp
                                    )
                                }
                            }
                            if (song.path.isNotBlank()) {
                                val isRemote = song.path.startsWith("http", ignoreCase = true)
                                if (isRemote) {
                                    val domain = runCatching { Uri.parse(song.path).host.orEmpty() }
                                        .getOrDefault("").removePrefix("www.")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            tint = c.accentBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = domain.ifBlank { "Track Link" },
                                            color = c.textSecondary,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(c.accentBlue.copy(alpha = 0.12f))
                                                    .clickable {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("Song Link", song.path))
                                                        AppToast.show(context, "Link copied")
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.ContentCopy,
                                                    contentDescription = null,
                                                    tint = c.accentBlue,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text("Copy", color = c.accentBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(c.accentBlue.copy(alpha = 0.12f))
                                                    .clickable {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(song.path)))
                                                        }
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Text("Open", color = c.accentBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                } else {
                                    DetailMetaRow(icon = Icons.Rounded.Storage, label = "File Path", value = song.path)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(46.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accentBlue, contentColor = c.onAccent),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAvatarCircle(
    name: String,
    avatarUrl: String?,
    size: Dp
) {
    val c = LocalAppColors.current
    Box(
        modifier = Modifier
            .size(size)
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        c.accentBlue.copy(alpha = 0.24f),
                        c.accentGreen.copy(alpha = 0.18f)
                    )
                )
            )
            .border(
                width = 2.2.dp,
                brush = Brush.linearGradient(listOf(c.accentBlue, c.accentGreen)),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initials = name.trim().split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
            if (initials.isNotEmpty()) {
                Text(
                    text = initials,
                    color = c.accentBlue,
                    fontSize = (size.value * 0.30f).sp,
                    fontWeight = FontWeight.ExtraBold
                )
            } else {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = c.accentBlue,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
    }
}

@Composable
private fun RichStatChip(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(c.cardBg.copy(alpha = 0.72f))
            .border(0.9.dp, c.glassBorder, RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = c.textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
            Text(
                text = value,
                color = c.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DetailMetaRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = c.textSecondary.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = c.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            color = c.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
