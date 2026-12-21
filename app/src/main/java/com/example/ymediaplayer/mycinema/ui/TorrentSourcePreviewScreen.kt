package com.example.ymediaplayer.mycinema.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.flow.catch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.delay
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ymediaplayer.mycinema.data.TmdbItem
import com.example.ymediaplayer.mycinema.data.audioLanguageName
import com.example.ymediaplayer.mycinema.data.matchesRequestedAudio
import com.example.ymediaplayer.mycinema.data.matchesTorrentMovie
import com.example.ymediaplayer.mycinema.data.TorrentSource
import com.example.ymediaplayer.mycinema.service.TorrentDownloadState
import com.example.ymediaplayer.mycinema.service.TorrentEngine
import com.example.ymediaplayer.mycinema.service.TorrentPreviewUiState
import com.example.ymediaplayer.mycinema.service.TorrentScreenshotFrame
import com.example.ymediaplayer.mycinema.service.TorrentScreenshotSampler
import com.example.ymediaplayer.mycinema.service.formatTorrentBytes
import com.example.ymediaplayer.theme.LocalAppColors
import com.example.ymediaplayer.ui.HapticType
import com.example.ymediaplayer.ui.performHaptic

private enum class PreviewAction { STREAM, DOWNLOAD }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TorrentSourcePreviewScreen(
    item: TmdbItem,
    requestedAudio: String?,
    source: TorrentSource,
    selectedFileInfo: TorrentEngine.TorrentFileInfo? = null,
    onBack: () -> Unit,
    onAudioChecked: (Int?, List<String>) -> Unit,
    onStreamClick: (Int?) -> Boolean,
    onDownloadClick: (Int?) -> Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val view = LocalView.current

    val infoHash = remember(source.magnet) {
        Regex("xt=urn:btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE)
            .find(source.magnet)?.groupValues?.getOrNull(1)
            ?.let(TorrentEngine::normalizeInfoHash)
    }

    var retryCounter by remember(source.magnet, selectedFileInfo?.index) { mutableIntStateOf(0) }
    var handedOffToAction by remember(source.magnet, selectedFileInfo?.index) { mutableStateOf(false) }
    var previewState by remember(source.magnet, selectedFileInfo?.index, retryCounter) {
        mutableStateOf(TorrentPreviewUiState())
    }
    var zoomedFrameIndex by remember { mutableStateOf<Int?>(null) }

    val allDownloads by TorrentEngine.downloads.collectAsState()
    val activeDownload = infoHash?.let { allDownloads[it] }
    val isDownloading = activeDownload != null &&
        !activeDownload.isStream &&
        (activeDownload.status == TorrentDownloadState.Status.STREAMING ||
            activeDownload.status == TorrentDownloadState.Status.DOWNLOADING ||
            activeDownload.status == TorrentDownloadState.Status.CONNECTING)
    val isFinished = activeDownload != null &&
        !activeDownload.isStream &&
        activeDownload.status == TorrentDownloadState.Status.FINISHED

    val canOpenFile = item.isSeries || previewState.metadata?.let { file ->
        file.fileIndex != null && file.fileName?.let(item::matchesTorrentMovie) == true
    } == true

    val tracks = previewState.metadata?.audioLanguages
    val matchesAudio = matchesRequestedAudio(requestedAudio, tracks)
    val requestedLabel = if (requestedAudio == "dual") "Dual audio" else audioLanguageName(requestedAudio)
    val checkingAudio = tracks == null && previewState.isLoading

    var pending by remember(source.magnet, selectedFileInfo?.index) { mutableStateOf<PreviewAction?>(null) }
    val ready = canOpenFile && matchesAudio
    fun startAction(action: PreviewAction) {
        if (pending != null || !ready) return
        view.performHaptic(HapticType.MEDIUM)
        pending = action
    }

    LaunchedEffect(pending) {
        val action = pending ?: return@LaunchedEffect
        try {
            // Let the pressed state render before entering the native torrent engine.
            delay(100)
            val index = previewState.metadata?.fileIndex
            val started = when (action) {
                PreviewAction.STREAM -> onStreamClick(index)
                PreviewAction.DOWNLOAD -> onDownloadClick(index)
            }
            if (started) {
                handedOffToAction = true
                delay(400)
            }
        } finally {
            pending = null
        }
    }

    fun handleBack() {
        if (!handedOffToAction && infoHash != null && !previewState.usesExistingDownload && TorrentEngine.isStreamTorrent(infoHash)) {
            TorrentEngine.cleanupStream(context, infoHash)
        }
        onBack()
    }

    BackHandler {
        handleBack()
    }

    DisposableEffect(infoHash, selectedFileInfo?.index) {
        onDispose {
            if (!handedOffToAction && infoHash != null && !previewState.usesExistingDownload && TorrentEngine.isStreamTorrent(infoHash)) {
                TorrentEngine.cleanupStream(context, infoHash)
            }
        }
    }

    LaunchedEffect(source.magnet, selectedFileInfo?.index, retryCounter) {
        if (selectedFileInfo == null && infoHash != null) {
            val reqS = item.selectedSeason
            val reqE = item.selectedEpisode
            if (reqS != null && reqE != null) {
                TorrentEngine.setTargetEpisode(infoHash, reqS, reqE)
            }
        }
        TorrentScreenshotSampler.sampleScreenshots(
            context = context,
            source = source,
            displayTitle = item.displayNameWithEpisode,
            requestedFileIndex = selectedFileInfo?.index,
            movie = item.takeUnless { it.isSeries }
        ).catch { err ->
            previewState = TorrentPreviewUiState(
                stageText = "Could not load screenshots",
                detailText = err.message ?: "Preview failed",
                isLoading = false,
                isComplete = true,
                errorMessage = "Could not inspect this torrent source. Try another source or retry."
            )
        }.collect { state ->
            previewState = state
            val metadata = state.metadata
            metadata?.audioLanguages?.let { onAudioChecked(metadata.fileIndex, it) }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = c.baseBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        view.performHaptic(HapticType.LIGHT)
                        handleBack()
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = c.textPrimary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayNameWithEpisode,
                        color = c.textPrimary,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val sizeText = selectedFileInfo?.sizeFormatted ?: source.size
                    Text(
                        text = "${source.normalizedQuality} • $sizeText • ${source.provider.removeSuffix(" Hindi")} • ${source.seeds} seeds",
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Magnet", source.magnet))
                        com.example.ymediaplayer.ui.AppToast.show(context, "Magnet Link Copied!")
                    }
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy Magnet",
                        tint = c.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source.magnet)).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            com.example.ymediaplayer.ui.AppToast.show(context, "No external torrent client found")
                        }
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "External Client",
                        tint = c.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            HorizontalDivider(color = c.glassBorder, thickness = 1.dp)

            // Scrollable Preview Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Section Header + Live Status Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "REAL VIDEO SCREENSHOTS",
                        color = c.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )

                    val badgeColor = when {
                        previewState.frames.size == TorrentScreenshotSampler.TARGET_SCREENSHOT_COUNT -> Color(0xFF00E676)
                        previewState.isLoading -> c.accentBlue
                        previewState.frames.isNotEmpty() -> Color(0xFFFFB300)
                        else -> Color(0xFFFF5252)
                    }
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (previewState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(11.dp),
                                    color = badgeColor,
                                    strokeWidth = 1.8.dp
                                )
                            }
                            Text(
                                text = when {
                                    previewState.isLoading -> "${previewState.frames.size}/${TorrentScreenshotSampler.TARGET_SCREENSHOT_COUNT} Loading"
                                    previewState.frames.isNotEmpty() -> "${previewState.frames.size}/${TorrentScreenshotSampler.TARGET_SCREENSHOT_COUNT} frames"
                                    else -> "Unavailable"
                                },
                                color = badgeColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Loading Progress Banner
                AnimatedVisibility(visible = previewState.isLoading) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.cardBg,
                        border = BorderStroke(1.dp, c.accentBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = c.accentBlue,
                                    strokeWidth = 2.2.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = previewState.stageText,
                                        color = c.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (previewState.detailText.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = previewState.detailText,
                                            color = c.textSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            if (previewState.frames.isNotEmpty()) {
                                LinearProgressIndicator(
                                    progress = {
                                        previewState.frames.size.toFloat() / TorrentScreenshotSampler.TARGET_SCREENSHOT_COUNT.toFloat()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = c.accentBlue,
                                    trackColor = c.accentBlue.copy(alpha = 0.16f)
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = c.accentBlue,
                                    trackColor = c.accentBlue.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }
                }

                // 2x2 Grid of 4 Real Video Screenshots
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (rowIndex in 0 until 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            for (colIndex in 0 until 2) {
                                val slotIdx = rowIndex * 2 + colIndex
                                val frame = previewState.frames.getOrNull(slotIdx)
                                ScreenshotSlotCard(
                                    slotNumber = slotIdx + 1,
                                    frame = frame,
                                    isLoading = previewState.isLoading,
                                    onClick = {
                                        if (frame != null) {
                                            view.performHaptic(HapticType.LIGHT)
                                            zoomedFrameIndex = slotIdx
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (previewState.frames.isNotEmpty()) {
                    Text(
                        text = "Tap any screenshot to zoom in and verify video quality, subtitles, or watermarks.",
                        color = c.textSecondary,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Error / Retry Card if sampling timed out or failed
                if (!previewState.isLoading && previewState.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFF5252).copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = previewState.errorMessage!!,
                                color = c.textPrimary,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                            OutlinedButton(
                                onClick = {
                                    view.performHaptic(HapticType.LIGHT)
                                    if (infoHash != null && !previewState.usesExistingDownload && TorrentEngine.isStreamTorrent(infoHash)) {
                                        TorrentEngine.cleanupStream(context, infoHash)
                                    }
                                    retryCounter++
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, c.accentBlue.copy(alpha = 0.55f))
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = c.accentBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Retry Screenshots", color = c.accentBlue, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Verified File Details Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.cardBg,
                    border = BorderStroke(1.dp, c.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "FILE DETAILS",
                            color = c.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )

                        Text(
                            text = source.title,
                            color = c.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp
                        )

                        val resolvedFileName = previewState.metadata?.fileName ?: selectedFileInfo?.name
                        if (!resolvedFileName.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = c.glassBgNested,
                                border = BorderStroke(0.6.dp, c.glassBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Movie,
                                        contentDescription = null,
                                        tint = c.accentBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = resolvedFileName,
                                        color = c.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            previewState.metadata?.resolutionLabel?.let { res ->
                                PreviewSpecChip(label = "Verified $res", accent = Color(0xFF00E676))
                            }
                            previewState.metadata?.durationFormatted?.let { dur ->
                                PreviewSpecChip(label = "Duration $dur", accent = c.accentBlue)
                            }
                            val fileBytes = previewState.metadata?.fileSizeBytes?.takeIf { it > 0L }
                            PreviewSpecChip(
                                label = if (fileBytes != null) formatTorrentBytes(fileBytes) else source.size,
                                accent = c.textSecondary
                            )
                            source.ripType?.let { rip ->
                                PreviewSpecChip(label = rip, accent = c.textSecondary)
                            }
                            if (source.isHevc) {
                                PreviewSpecChip(label = "HEVC / x265", accent = Color(0xFFCE93D8))
                            }
                            if (source.isHdr) {
                                PreviewSpecChip(label = "HDR", accent = Color(0xFFFFD700))
                            }
                            val audioLanguages = previewState.metadata?.audioLanguages
                            if (audioLanguages == null) {
                                PreviewSpecChip("Audio languages unverified", c.textSecondary)
                            } else if (audioLanguages.isEmpty()) {
                                PreviewSpecChip("No audio tracks detected", c.textSecondary)
                            } else {
                                audioLanguages.forEach { language ->
                                    PreviewSpecChip("Audio · $language", Color(0xFF90CAF9))
                                }
                            }
                        }
                    }
                }
            }

            if (requestedAudio != null && !matchesAudio) {
                val detected = tracks?.takeIf { it.isNotEmpty() }?.joinToString(", ")
                val status = when {
                    checkingAudio -> "Checking audio tracks for $requestedLabel…"
                    detected == null -> "$requestedLabel unverified. Retry or choose another source."
                    else -> "Audio · $detected. $requestedLabel unverified. Choose another source."
                }
                Text(
                    text = status,
                    color = if (checkingAudio) c.textSecondary else Color(0xFFFFB74D),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Bottom Action Bar: Stream Now + Download
            Surface(
                color = c.cardBgElevated,
                border = BorderStroke(1.dp, c.glassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PreviewActionButton(
                        label = "Stream Now",
                        busyLabel = "Opening�",
                        icon = Icons.Rounded.PlayArrow,
                        color = c.accentBlue,
                        busy = pending == PreviewAction.STREAM,
                        enabled = ready && pending == null,
                        modifier = Modifier.weight(1f),
                        onClick = { startAction(PreviewAction.STREAM) }
                    )
                    PreviewActionButton(
                        label = when {
                            isFinished -> "Downloaded"
                            isDownloading -> "Downloading ${activeDownload.progressPercent}%"
                            else -> "Download"
                        },
                        busyLabel = "Starting�",
                        icon = if (isFinished) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        color = if (isFinished) Color(0xFF0288D1) else Color(0xFF00C853),
                        busy = pending == PreviewAction.DOWNLOAD,
                        enabled = ready && pending == null && !isDownloading && !isFinished,
                        showStatus = isDownloading || isFinished,
                        modifier = Modifier.weight(1f),
                        onClick = { startAction(PreviewAction.DOWNLOAD) }
                    )
                }
            }
        }
    }

    // Zoomable Full-Screen Screenshot Lightbox
    zoomedFrameIndex?.let { initialIdx ->
        if (previewState.frames.isNotEmpty()) {
            ScreenshotZoomDialog(
                frames = previewState.frames,
                initialIndex = initialIdx.coerceIn(0, previewState.frames.lastIndex),
                onDismiss = { zoomedFrameIndex = null }
            )
        }
    }
}

@Composable
private fun ScreenshotSlotCard(
    slotNumber: Int,
    frame: TorrentScreenshotFrame?,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "slotShimmer_$slotNumber")
    val shimmerAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "slotShimmerAlpha_$slotNumber"
    )

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(c.cardBg)
            .border(
                1.dp,
                if (frame != null) c.accentBlue.copy(alpha = 0.4f) else c.glassBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(enabled = frame != null, onClick = onClick)
    ) {
        if (frame != null) {
            Image(
                bitmap = frame.bitmap.asImageBitmap(),
                contentDescription = "Screenshot $slotNumber",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Bottom timestamp & percent badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.5.dp)
            ) {
                Text(
                    text = "${TorrentScreenshotSampler.formatTimestamp(frame.timestampMs)} • ${frame.percentOfVideo}%",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Top-right zoom indicator
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.60f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.ZoomIn,
                    contentDescription = "Zoom",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (isLoading) shimmerAlpha else 0.7f }
                    .background(c.glassBgNested),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = c.accentBlue,
                            strokeWidth = 2.dp
                        )
                    }
                    Text(
                        text = if (isLoading) "Screenshot $slotNumber/4" else "Unavailable",
                        color = c.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewSpecChip(
    label: String,
    accent: Color
) {
    val c = LocalAppColors.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            color = if (accent == c.textSecondary) c.textPrimary else accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ScreenshotZoomDialog(
    frames: List<TorrentScreenshotFrame>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, frames.lastIndex)) }
    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val activeFrame = frames[currentIndex]

            Image(
                bitmap = activeFrame.bitmap.asImageBitmap(),
                contentDescription = "Zoomed Screenshot ${currentIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentIndex) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.4f
                                }
                            }
                        )
                    }
                    .pointerInput(currentIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale <= 1.02f) Offset.Zero else offset + pan
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )

            // Top Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "Screenshot ${currentIndex + 1}/${frames.size} • ${TorrentScreenshotSampler.formatTimestamp(activeFrame.timestampMs)} (${activeFrame.percentOfVideo}%)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            // Bottom Next/Prev Controls
            if (frames.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            currentIndex = (currentIndex - 1 + frames.size) % frames.size
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous", tint = Color.White)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        frames.forEachIndexed { idx, _ ->
                            Box(
                                modifier = Modifier
                                    .size(if (idx == currentIndex) 10.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == currentIndex) Color.White else Color.White.copy(alpha = 0.4f))
                                    .clickable { currentIndex = idx }
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            currentIndex = (currentIndex + 1) % frames.size
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewActionButton(
    label: String,
    busyLabel: String,
    icon: ImageVector,
    color: Color,
    busy: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    showStatus: Boolean = false,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (busy) 0.96f else 1f,
        animationSpec = tween(if (busy) 90 else 160),
        label = "Preview action press"
    )
    val highlighted = busy || showStatus
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = Color.White,
            disabledContainerColor = color.copy(alpha = if (highlighted) 0.86f else 0.28f),
            disabledContentColor = Color.White.copy(alpha = if (highlighted) 1f else 0.55f)
        ),
        modifier = modifier.height(48.dp).graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = Color.White)
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (busy) busyLabel else label,
            fontSize = if (showStatus) 12.sp else 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
