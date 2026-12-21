@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.mycinema.service

import com.example.ymediaplayer.mycinema.data.audioLanguageName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.media3.common.DataReader
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.Mp4Extractor
import com.example.ymediaplayer.mycinema.data.TorrentSource
import com.example.ymediaplayer.mycinema.data.TmdbItem
import com.example.ymediaplayer.mycinema.data.matchesTorrentMovie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.cancellation.CancellationException

data class TorrentScreenshotFrame(
    val index: Int,
    val bitmap: Bitmap,
    val timestampMs: Long,
    val percentOfVideo: Int
)

data class TorrentPreviewMetadata(
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val audioLanguages: List<String>? = null,
    val fileIndex: Int? = null
) {
    val resolutionLabel: String?
        get() = when {
            height >= 2000 || width >= 3500 -> "4K (${width}×${height})"
            width > 0 && height > 0 -> "${width}×${height}"
            else -> null
        }

    val durationFormatted: String?
        get() {
            if (durationMs <= 0L) return null
            val totalSec = durationMs / 1000L
            val hrs = totalSec / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return when {
                hrs > 0 -> String.format(java.util.Locale.US, "%dh %02dm", hrs, mins)
                mins > 0 -> String.format(java.util.Locale.US, "%dm %02ds", mins, secs)
                else -> "${secs}s"
            }
        }
}

data class TorrentPreviewUiState(
    val stageText: String = "Connecting to torrent swarm...",
    val detailText: String = "Fetching torrent metadata from peers",
    val isLoading: Boolean = true,
    val isComplete: Boolean = false,
    val errorMessage: String? = null,
    val metadata: TorrentPreviewMetadata? = null,
    val frames: List<TorrentScreenshotFrame> = emptyList(),
    val usesExistingDownload: Boolean = false
)

/**
 * Piece-aware [MediaDataSource] for [MediaMetadataRetriever] so Android's media extractor
 * can seek anywhere in a sparse torrent file while [TorrentEngine] downloads only the needed pieces.
 */
class TorrentMediaDataSource(
    private val hash: String,
    private val filePath: String,
    private val fileLength: Long,
    private val pieceTimeoutMs: Long = 15_000L
) : MediaDataSource() {

    private val rafLock = Any()
    private var raf: RandomAccessFile? = RandomAccessFile(File(filePath), "r")

    @Volatile
    private var closed = false
    @Volatile
    var downloadedOnly = false
    private var verifiedStart = 0L
    private var verifiedEnd = 0L

    override fun getSize(): Long = fileLength

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || position < 0L || position >= fileLength) return -1
        if (size == 0) return 0

        val normalizedHash = TorrentEngine.normalizeInfoHash(hash) ?: hash.lowercase().trim()
        var available = if (position in verifiedStart until verifiedEnd) {
            verifiedEnd - position
        } else {
            TorrentEngine.getAvailableDownloadedBytesFrom(hash, position)
        }

        if (available <= 0L) {
            if (downloadedOnly) throw IOException("Preview bytes have not downloaded")
            val piece = TorrentEngine.getPieceForFileOffset(hash, position)
            if (piece != null) {
                TorrentEngine.prioritizePreviewPiece(hash, piece)
                val waitStart = android.os.SystemClock.elapsedRealtime()
                var ticks = 0
                while (!TorrentEngine.isPieceDownloaded(hash, piece)) {
                    if (closed || Thread.currentThread().isInterrupted) return -1
                    if (TorrentEngine.downloads.value[normalizedHash]?.status == TorrentDownloadState.Status.ERROR) {
                        throw IOException("Torrent preview failed while waiting for piece $piece")
                    }
                    if (android.os.SystemClock.elapsedRealtime() - waitStart > pieceTimeoutMs) {
                        throw IOException("Timed out waiting for piece $piece")
                    }
                    if (ticks > 0 && ticks % 40 == 0) {
                        TorrentEngine.prioritizePreviewPiece(hash, piece)
                    }
                    ticks++
                    try {
                        Thread.sleep(40)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return -1
                    }
                }
            }

            val flushStart = android.os.SystemClock.elapsedRealtime()
            available = TorrentEngine.getAvailableDownloadedBytesFrom(hash, position)
            while (available <= 0L && android.os.SystemClock.elapsedRealtime() - flushStart < 3_000L) {
                if (closed || Thread.currentThread().isInterrupted) return -1
                try {
                    Thread.sleep(30)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return -1
                }
                available = TorrentEngine.getAvailableDownloadedBytesFrom(hash, position)
            }
            if (available <= 0L) return -1
        }
        verifiedStart = position
        verifiedEnd = position + available

        val toRead = minOf(size.toLong(), available, fileLength - position).toInt().coerceAtLeast(1)
        synchronized(rafLock) {
            if (closed) return -1
            val activeRaf = raf ?: return -1
            activeRaf.seek(position)
            var bytesRead = activeRaf.read(buffer, offset, toRead)
            if (bytesRead == -1 && !downloadedOnly) {
                for (retry in 0 until 15) {
                    if (closed || Thread.currentThread().isInterrupted) return -1
                    try {
                        Thread.sleep(25)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return -1
                    }
                    activeRaf.seek(position)
                    bytesRead = activeRaf.read(buffer, offset, toRead)
                    if (bytesRead > 0) break
                }
            }
            return bytesRead
        }
    }

    override fun close() {
        closed = true
        synchronized(rafLock) {
            try {
                raf?.close()
            } catch (_: Exception) {}
            raf = null
        }
    }
}

object TorrentScreenshotSampler {

    const val TARGET_SCREENSHOT_COUNT = 4
    const val FIRST_TEN_MINUTES_MS = 10L * 60_000L
    private const val MAX_PREVIEW_WIDTH = 960
    private const val MAX_PREVIEW_HEIGHT = 540
    private const val METADATA_TIMEOUT_MS = 25_000L
    private const val HEADER_BUFFER_TIMEOUT_MS = 25_000L

    /**
     * Computes 4 representative `(timestampMs, percentOfVideo)` points within the first
     * 10 minutes of the movie (starting past opening studio logos & title cards) so
     * screenshots appear as fast as possible while showing real footage.
     */
    internal fun computeScreenshotTimestamps(durationMs: Long): List<Pair<Long, Int>> {
        if (durationMs <= 0L) {
            return listOf(
                150_000L to 2,
                270_000L to 4,
                390_000L to 6,
                510_000L to 9
            )
        }
        if (durationMs > FIRST_TEN_MINUTES_MS) {
            val baseOffsetsMs = listOf(150_000L, 270_000L, 390_000L, 510_000L) // 2:30, 4:30, 6:30, 8:30
            return baseOffsetsMs.map { ts ->
                val clampedTs = ts.coerceIn(0L, (durationMs - 1_000L).coerceAtLeast(0L))
                val pct = ((clampedTs * 100L) / durationMs).toInt().coerceIn(1, 99)
                clampedTs to pct
            }
        }
        val fractions = listOf(0.22 to 22, 0.42 to 42, 0.62 to 62, 0.82 to 82)
        return fractions.map { (fraction, pct) ->
            val ts = (durationMs * fraction).toLong().coerceIn(0L, (durationMs - 1_000L).coerceAtLeast(0L))
            ts to pct
        }
    }

    internal fun formatTimestamp(timestampMs: Long): String {
        val totalSecs = (timestampMs / 1000L).coerceAtLeast(0L)
        val hrs = totalSecs / 3600L
        val mins = (totalSecs % 3600L) / 60L
        val secs = totalSecs % 60L
        return if (hrs > 0) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        }
    }

    /**
     * Detects black screens, fade-ins, studio logo cards, and opening title/credits slates
     * (uniform dark or solid background with isolated text) so we show real movie footage.
     */
    internal fun isIntroOrTextCardFrame(bitmap: Bitmap): Boolean {
        return try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 8 || h <= 8) return false

            val cols = 16
            val rows = 9
            val stepX = (w / (cols + 1)).coerceAtLeast(1)
            val stepY = (h / (rows + 1)).coerceAtLeast(1)

            var total = 0
            var darkCount = 0
            var brightCount = 0
            var borderCount = 0
            var borderFlatCount = 0
            var sumLuma = 0.0
            var sumSqLuma = 0.0
            val bucketCounts = HashMap<Int, Int>(32)

            // Reference corner pixel for border uniformity check
            val refPx = bitmap.getPixel(stepX, stepY)
            val refR = Color.red(refPx)
            val refG = Color.green(refPx)
            val refB = Color.blue(refPx)

            for (row in 1..rows) {
                val y = row * stepY
                for (col in 1..cols) {
                    val x = col * stepX
                    val px = bitmap.getPixel(x, y)
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    val luma = (r * 299 + g * 587 + b * 114) / 1000

                    total++
                    if (luma < 28) darkCount++
                    if (luma > 235) brightCount++
                    sumLuma += luma
                    sumSqLuma += luma.toDouble() * luma.toDouble()

                    // Quantize to 4-bit per channel (12-bit color bucket)
                    val bucket = ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
                    bucketCounts[bucket] = (bucketCounts[bucket] ?: 0) + 1

                    if (row == 1 || row == rows || col == 1 || col == cols) {
                        borderCount++
                        val diff = kotlin.math.abs(r - refR) + kotlin.math.abs(g - refG) + kotlin.math.abs(b - refB)
                        if (diff <= 36) borderFlatCount++
                    }
                }
            }

            if (total == 0) return false
            val darkRatio = darkCount.toFloat() / total.toFloat()
            val brightRatio = brightCount.toFloat() / total.toFloat()
            if (darkRatio >= 0.80f || brightRatio >= 0.85f) return true

            val meanLuma = sumLuma / total
            val variance = (sumSqLuma / total) - (meanLuma * meanLuma)
            val lumaStdDev = kotlin.math.sqrt(variance.coerceAtLeast(0.0))

            val maxBucketCount = bucketCounts.values.maxOrNull() ?: 0
            val dominantBgRatio = maxBucketCount.toFloat() / total.toFloat()
            val borderFlatRatio = if (borderCount > 0) borderFlatCount.toFloat() / borderCount.toFloat() else 0f

            // Flat/solid title card or studio slate: dominant flat background or flat margins + low tonal variance
            dominantBgRatio >= 0.72f || lumaStdDev < 16.0 || (borderFlatRatio >= 0.88f && dominantBgRatio >= 0.55f)
        } catch (_: Exception) {
            false
        }
    }

    private fun visualRichnessScore(bitmap: Bitmap): Double {
        return try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 4 || h <= 4) return 0.0
            val stepX = (w / 10).coerceAtLeast(1)
            val stepY = (h / 8).coerceAtLeast(1)
            var count = 0
            var nonBlack = 0
            var sum = 0.0
            var sumSq = 0.0
            var y = stepY
            while (y < h - stepY) {
                var x = stepX
                while (x < w - stepX) {
                    val px = bitmap.getPixel(x, y)
                    val luma = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
                    if (luma > 28) nonBlack++
                    sum += luma
                    sumSq += luma.toDouble() * luma.toDouble()
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count == 0) return 0.0
            val mean = sum / count
            val stdDev = kotlin.math.sqrt(((sumSq / count) - (mean * mean)).coerceAtLeast(0.0))
            val nonBlackRatio = nonBlack.toDouble() / count.toDouble()
            stdDev * (0.2 + nonBlackRatio)
        } catch (_: Exception) {
            0.0
        }
    }

    private fun extractScaledFrame(mmr: MediaMetadataRetriever, timeUs: Long): Bitmap? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                mmr.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    MAX_PREVIEW_WIDTH,
                    MAX_PREVIEW_HEIGHT
                )
            }.getOrNull() ?: runCatching {
                mmr.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST,
                    MAX_PREVIEW_WIDTH,
                    MAX_PREVIEW_HEIGHT
                )
            }.getOrNull()
        } else {
            runCatching {
                mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull() ?: runCatching {
                mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            }.getOrNull()
        } ?: return null

        if (raw.width <= MAX_PREVIEW_WIDTH && raw.height <= MAX_PREVIEW_HEIGHT) {
            return raw
        }
        val scale = minOf(
            MAX_PREVIEW_WIDTH.toFloat() / raw.width.toFloat(),
            MAX_PREVIEW_HEIGHT.toFloat() / raw.height.toFloat()
        )
        val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
        val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    fun sampleScreenshots(
        context: Context,
        source: TorrentSource,
        displayTitle: String,
        requestedFileIndex: Int? = null,
        movie: TmdbItem? = null,
        probe: Any? = null
    ): Flow<TorrentPreviewUiState> = flow {
        val appContext = context.applicationContext
        val hashMatch = Regex("xt=urn:btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE).find(source.magnet)
        val rawHash = hashMatch?.groupValues?.getOrNull(1)?.lowercase()
        val cleanHash = rawHash?.let(TorrentEngine::normalizeInfoHash)
        if (cleanHash == null) {
            emit(
                TorrentPreviewUiState(
                    stageText = "Invalid torrent source",
                    detailText = "Missing valid torrent info hash",
                    isLoading = false,
                    isComplete = true,
                    errorMessage = "Could not inspect this torrent link."
                )
            )
            return@flow
        }

        if (probe != null && TorrentEngine.downloads.value.containsKey(cleanHash)) return@flow
        val completedPieces = TorrentEngine.watchPreviewPieces(cleanHash)
        try {
            emitAll(sampleSelectedFile(appContext, source, displayTitle, requestedFileIndex, cleanHash, completedPieces, movie, probe))
        } finally {
            TorrentEngine.stopWatchingPreviewPieces(cleanHash, completedPieces)
            if (probe != null) TorrentEngine.finishAudioProbe(appContext, cleanHash, probe)
        }
    }.flowOn(Dispatchers.IO)

    private fun sampleSelectedFile(
        appContext: Context,
        source: TorrentSource,
        displayTitle: String,
        requestedFileIndex: Int?,
        cleanHash: String,
        completedPieces: Set<Int>,
        movie: TmdbItem?,
        probe: Any?
    ): Flow<TorrentPreviewUiState> = flow {
        val existingState = TorrentEngine.downloads.value[cleanHash]
        val existingNonStream = existingState != null && !existingState.isStream
        val preferredFileIndex = requestedFileIndex ?: source.fileIndex
        if (existingNonStream && preferredFileIndex != null) {
            val selected = TorrentEngine.getTargetFileDetails(cleanHash)?.index ?: TorrentEngine.getSelectedFileIndex(cleanHash)
            if (existingState?.conflictsWithFile(preferredFileIndex, selected) == true) {
                emit(TorrentPreviewUiState(
                    isLoading = false, isComplete = true, usesExistingDownload = true,
                    stageText = "File selection unavailable",
                    errorMessage = "This torrent already has a download. Open it from Downloads or choose another source."
                ))
                return@flow
            }
        }
        if (probe == null && preferredFileIndex != null && !existingNonStream) {
            TorrentEngine.setSelectedFileIndex(cleanHash, preferredFileIndex)
        }
        val existingFinishedPath = existingState?.takeIf {
            it.status == TorrentDownloadState.Status.FINISHED
        }?.savePath?.takeIf { path ->
            if (requestedFileIndex != null &&
                TorrentEngine.getFilePath(appContext, cleanHash) != path) return@takeIf false
            val f = File(path)
            f.exists() && !TorrentEngine.isSparseUncompletedFile(f)
        }

        var metadata: TorrentPreviewMetadata? = null
        val capturedFrames = mutableListOf<TorrentScreenshotFrame>()

        if (existingFinishedPath != null) {
            val finishedFile = File(existingFinishedPath)
            if (movie != null && !movie.matchesTorrentMovie(finishedFile.name)) {
                emit(movieMismatch(movie, finishedFile.name, existingNonStream))
                return@flow
            }
            metadata = TorrentPreviewMetadata(
                fileName = finishedFile.name,
                fileSizeBytes = finishedFile.length(),
                fileIndex = TorrentEngine.getTorrentFiles(cleanHash).singleOrNull {
                    it.name == finishedFile.name && it.sizeBytes == finishedFile.length()
                }?.index
            )
            emit(
                TorrentPreviewUiState(
                    stageText = "Reading downloaded video...",
                    detailText = finishedFile.name,
                    isLoading = true,
                    metadata = metadata,
                    usesExistingDownload = true
                )
            )
        } else {
            val startedHash = TorrentEngine.startPreview(
                appContext, source.copy(fileIndex = preferredFileIndex), displayTitle, probe
            )
            if (startedHash == null) {
                emit(
                    TorrentPreviewUiState(
                        stageText = "Connection failed",
                        detailText = "Could not initialize torrent engine",
                        isLoading = false,
                        isComplete = true,
                        errorMessage = "Could not start torrent preview. Check network or try another source.",
                        usesExistingDownload = existingNonStream
                    )
                )
                return@flow
            }

            // 1. Wait for torrent metadata
            val metaStart = android.os.SystemClock.elapsedRealtime()
            var targetDetails = TorrentEngine.getTargetFileDetails(cleanHash)
            var filePath = TorrentEngine.getFilePath(appContext, cleanHash)
            while (currentCoroutineContext().isActive && (targetDetails == null || filePath == null)) {
                val elapsed = android.os.SystemClock.elapsedRealtime() - metaStart
                val dlState = TorrentEngine.downloads.value[cleanHash]
                if (dlState?.status == TorrentDownloadState.Status.ERROR) {
                    emit(
                        TorrentPreviewUiState(
                            stageText = "Torrent error",
                            detailText = dlState.error ?: "Swarm error",
                            isLoading = false,
                            isComplete = true,
                            errorMessage = dlState.error ?: "Could not connect to torrent swarm.",
                            usesExistingDownload = existingNonStream
                        )
                    )
                    return@flow
                }
                if (elapsed > METADATA_TIMEOUT_MS) {
                    emit(
                        TorrentPreviewUiState(
                            stageText = "Slow or unreachable swarm",
                            detailText = "Timed out waiting for torrent metadata",
                            isLoading = false,
                            isComplete = true,
                            errorMessage = "Timed out waiting for torrent metadata (${source.seeds} seeds listed). Try another source or stream directly.",
                            usesExistingDownload = existingNonStream
                        )
                    )
                    return@flow
                }
                val peerInfo = if ((dlState?.seeds ?: 0) > 0) {
                    "${dlState?.seeds} peers • ${dlState?.speedFormatted}"
                } else {
                    "Searching DHT & trackers (${elapsed / 1000}s)"
                }
                emit(
                    TorrentPreviewUiState(
                        stageText = "Connecting to torrent swarm...",
                        detailText = peerInfo,
                        isLoading = true,
                        usesExistingDownload = existingNonStream
                    )
                )
                delay(450)
                targetDetails = TorrentEngine.getTargetFileDetails(cleanHash)
                filePath = TorrentEngine.getFilePath(appContext, cleanHash)
            }

            if (!currentCoroutineContext().isActive) return@flow

            if (movie != null && targetDetails?.let {
                    !it.isVideo || !movie.matchesTorrentMovie(it.name)
                } != false
            ) {
                val matched = if (existingNonStream) null else TorrentEngine.getVideoFiles(cleanHash)
                    .filter { movie.matchesTorrentMovie(it.name) }
                    .maxByOrNull { it.sizeBytes }
                if (matched == null) {
                    emit(movieMismatch(movie, targetDetails?.name, existingNonStream))
                    return@flow
                }
                TorrentEngine.setSelectedFileIndex(cleanHash, matched.index)
                targetDetails = matched
                filePath = TorrentEngine.getFilePath(appContext, cleanHash)
            }
            metadata = TorrentPreviewMetadata(
                fileName = targetDetails?.name,
                fileSizeBytes = targetDetails?.sizeBytes ?: 0L,
                fileIndex = targetDetails?.index
            )
            emit(
                TorrentPreviewUiState(
                    stageText = "Buffering video header...",
                    detailText = targetDetails?.name ?: "Preparing container index",
                    isLoading = true,
                    metadata = metadata,
                    usesExistingDownload = existingNonStream
                )
            )

            // Start as soon as the file header arrives. The data source requests further
            // container bytes (such as an MP4 index at the end) as the extractor reads them.
            val headerStart = android.os.SystemClock.elapsedRealtime()
            while (currentCoroutineContext().isActive &&
                (filePath?.let { File(it).exists() } != true ||
                    TorrentEngine.getAvailableDownloadedBytesFrom(cleanHash, 0L) == 0L)
            ) {
                val elapsed = android.os.SystemClock.elapsedRealtime() - headerStart
                val dlState = TorrentEngine.downloads.value[cleanHash]
                if (dlState?.status == TorrentDownloadState.Status.ERROR) {
                    emit(
                        TorrentPreviewUiState(
                            stageText = "Buffering error",
                            detailText = dlState.error ?: "Could not buffer video header",
                            isLoading = false,
                            isComplete = true,
                            metadata = metadata,
                            errorMessage = dlState.error ?: "Failed while buffering video header.",
                            usesExistingDownload = existingNonStream
                        )
                    )
                    return@flow
                }
                if (elapsed > HEADER_BUFFER_TIMEOUT_MS) {
                    emit(
                        TorrentPreviewUiState(
                            stageText = "Header buffer timed out",
                            detailText = "Swarm is too slow for preview sampling",
                            isLoading = false,
                            isComplete = true,
                            metadata = metadata,
                            errorMessage = "Timed out buffering video header. You can retry or Stream/Download directly.",
                            usesExistingDownload = existingNonStream
                        )
                    )
                    return@flow
                }
                TorrentEngine.getPieceForFileOffset(cleanHash, 0L)?.let {
                    TorrentEngine.prioritizePreviewPiece(cleanHash, it)
                }
                val speed = dlState?.speedFormatted ?: "0 KB/s"
                emit(
                    TorrentPreviewUiState(
                        stageText = "Buffering video header...",
                        detailText = "${dlState?.seeds ?: 0} peers • $speed",
                        isLoading = true,
                        metadata = metadata,
                        usesExistingDownload = existingNonStream
                    )
                )
                delay(200)
            }
        }

        if (!currentCoroutineContext().isActive) return@flow

        val resolvedPath = existingFinishedPath ?: TorrentEngine.getFilePath(appContext, cleanHash)
        val fileSize = existingFinishedPath?.let { File(it).length() }
            ?: TorrentEngine.getMainFileSize(cleanHash)?.takeIf { it > 0L }
            ?: metadata.fileSizeBytes

        if (resolvedPath.isNullOrBlank() || fileSize <= 0L) {
            emit(
                TorrentPreviewUiState(
                    stageText = "File unavailable",
                    detailText = "Could not locate video file for preview",
                    isLoading = false,
                    isComplete = true,
                    metadata = metadata,
                    errorMessage = "Video file path is not ready yet.",
                    usesExistingDownload = existingNonStream
                )
            )
            return@flow
        }

        val mmr = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        var audioDataSource: TorrentMediaDataSource? = null
        var torrentDataSource: TorrentMediaDataSource? = null
        try {
            emit(
                TorrentPreviewUiState(
                    stageText = "Reading video metadata...",
                    detailText = metadata.fileName ?: "Inspecting codecs & duration",
                    isLoading = true,
                    metadata = metadata,
                    usesExistingDownload = existingNonStream
                )
            )

            if (existingFinishedPath != null) {
                mmr.setDataSource(resolvedPath)
            } else {
                val ds = TorrentMediaDataSource(cleanHash, resolvedPath, fileSize)
                torrentDataSource = ds
                mmr.setDataSource(ds)
            }

            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            metadata = metadata.copy(
                width = width,
                height = height,
                durationMs = durationMs
            )

            var videoTrack = -1
            val audioLanguages = runCatching {
                if (existingFinishedPath != null) {
                    extractor.setDataSource(resolvedPath)
                } else {
                    val ds = TorrentMediaDataSource(cleanHash, resolvedPath, fileSize).apply {
                        downloadedOnly = true
                    }
                    audioDataSource = ds
                    extractor.setDataSource(ds)
                }
                buildList {
                    for (index in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(index)
                        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("video/") && videoTrack < 0) videoTrack = index
                        if (mime.startsWith("audio/")) {
                            add(audioLanguageName(format.getString(MediaFormat.KEY_LANGUAGE)))
                        }
                    }
                }.distinct()
            }.getOrNull()
            metadata = metadata.copy(audioLanguages = audioLanguages)
            emit(TorrentPreviewUiState(
                stageText = "Reading available frames...",
                metadata = metadata,
                usesExistingDownload = existingNonStream
            ))
            if (probe != null) return@flow
            if (videoTrack >= 0) runCatching { extractor.selectTrack(videoTrack) }

            // Try the head and all already verified regions before requesting any screenshot
            // pieces. Use the extractor's sync timestamp when the container can provide it.
            val completedOffsets = TorrentEngine.completedPreviewPieceOffsets(cleanHash, completedPieces)
            val indexedTargetsUs = audioDataSource?.let { ds ->
                if (completedOffsets.isEmpty()) null else readSeekMap(ds, resolvedPath, fileSize)
            }?.let { seekMap ->
                completedOffsets.mapNotNull { keyframeIn(seekMap, it) }
            }.orEmpty()
            val downloadedTargetsUs = (indexedTargetsUs + downloadedScreenshotTargets(
                durationMs,
                if (torrentDataSource == null) emptyList() else TorrentEngine.getDownloadedRanges(cleanHash),
                completedOffsets.map { (it.first + (it.last - it.first) / 2.0) / fileSize }
            ).map { it * 1000L }).distinct()
            try {
                torrentDataSource?.downloadedOnly = true
                for (targetUs in downloadedTargetsUs) {
                    if (!currentCoroutineContext().isActive) return@flow
                    val syncUs = if (targetUs in indexedTargetsUs) targetUs else if (videoTrack >= 0) {
                        runCatching {
                            extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            extractor.sampleTime
                        }.getOrDefault(-1L)
                    } else -1L
                    val frameTimeUs = syncUs.takeIf { it >= 0 } ?: targetUs
                    val frame = extractScaledFrame(mmr, frameTimeUs) ?: continue
                    val actualMs = frameTimeUs / 1000L
                    capturedFrames.add(TorrentScreenshotFrame(0, frame, actualMs, percentAt(actualMs, durationMs)))
                    break
                }
            } finally {
                torrentDataSource?.downloadedOnly = false
            }
            emit(
                TorrentPreviewUiState(
                    stageText = if (capturedFrames.isEmpty()) "Capturing first screenshot..." else "First screenshot ready",
                    detailText = metadata.resolutionLabel ?: metadata.fileName.orEmpty(),
                    metadata = metadata,
                    frames = capturedFrames.toList(),
                    usesExistingDownload = existingNonStream
                )
            )

            val targets = computeScreenshotTimestamps(durationMs)
            val fallbackTargets = if (capturedFrames.isEmpty() && torrentDataSource != null) {
                listOf(0L to 0) + targets
            } else targets
            for ((targetIdx, pair) in fallbackTargets.withIndex()) {
                if (!currentCoroutineContext().isActive) break
                val slotIdx = capturedFrames.size
                if (slotIdx == TARGET_SCREENSHOT_COUNT) break
                val (targetMs, pct) = pair
                if (capturedFrames.any { kotlin.math.abs(it.timestampMs - targetMs) < 1_000 }) continue
                emit(
                    TorrentPreviewUiState(
                        stageText = "Capturing real screenshot ${slotIdx + 1} of $TARGET_SCREENSHOT_COUNT...",
                        detailText = "Sampling frame at ${formatTimestamp(targetMs)} ($pct%)",
                        isLoading = true,
                        metadata = metadata,
                        frames = capturedFrames.toList(),
                        usesExistingDownload = existingNonStream
                    )
                )

                var actualMs = targetMs
                var frame = runCatching { extractScaledFrame(mmr, targetMs * 1000L) }.getOrNull()
                val initialFrame = frame
                if (slotIdx > 0 && initialFrame != null && isIntroOrTextCardFrame(initialFrame)) {
                    var bestFrame: Bitmap = initialFrame
                    var bestMs = actualMs
                    var bestScore = visualRichnessScore(initialFrame)
                    val maxSearchTs = when {
                        durationMs > FIRST_TEN_MINUTES_MS -> minOf(durationMs - 5_000L, FIRST_TEN_MINUTES_MS)
                        durationMs > 15_000L -> durationMs - 3_000L
                        else -> targetMs + 60_000L
                    }
                    val stepOffsets = listOf(25_000L, 55_000L, 90_000L)
                    for (offsetMs in stepOffsets) {
                        val altMs = targetMs + offsetMs
                        if (altMs > maxSearchTs) break
                        val altFrame = runCatching { extractScaledFrame(mmr, altMs * 1000L) }.getOrNull()
                            ?: continue
                        if (!isIntroOrTextCardFrame(altFrame)) {
                            bestFrame.recycle()
                            bestFrame = altFrame
                            bestMs = altMs
                            break
                        }
                        val altScore = visualRichnessScore(altFrame)
                        if (altScore > bestScore) {
                            bestFrame.recycle()
                            bestFrame = altFrame
                            bestMs = altMs
                            bestScore = altScore
                        } else {
                            altFrame.recycle()
                        }
                    }
                    frame = bestFrame
                    actualMs = bestMs
                }
                if (frame == null) {
                    // Fast fallback inside buffered head / first 10 minutes
                    val fallbackMs = 15_000L + slotIdx * 20_000L
                    frame = runCatching { extractScaledFrame(mmr, fallbackMs * 1000L) }.getOrNull()
                    if (frame != null) actualMs = fallbackMs
                }

                if (frame != null) {
                    val actualPct = if (durationMs > 0L) {
                        percentAt(actualMs, durationMs)
                    } else {
                        pct
                    }
                    capturedFrames.add(
                        TorrentScreenshotFrame(
                            index = slotIdx,
                            bitmap = frame,
                            timestampMs = actualMs,
                            percentOfVideo = actualPct
                        )
                    )
                    emit(
                        TorrentPreviewUiState(
                            stageText = if (capturedFrames.size < TARGET_SCREENSHOT_COUNT) {
                                "Captured ${capturedFrames.size} of $TARGET_SCREENSHOT_COUNT screenshots..."
                            } else {
                                "4 Real Screenshots Ready"
                            },
                            detailText = metadata.resolutionLabel ?: (metadata.fileName ?: ""),
                            isLoading = capturedFrames.size < TARGET_SCREENSHOT_COUNT && targetIdx < fallbackTargets.lastIndex,
                            isComplete = capturedFrames.size == TARGET_SCREENSHOT_COUNT || targetIdx == fallbackTargets.lastIndex,
                            metadata = metadata,
                            frames = capturedFrames.toList(),
                            usesExistingDownload = existingNonStream
                        )
                    )
                }
            }

            if (capturedFrames.isEmpty()) {
                emit(
                    TorrentPreviewUiState(
                        stageText = "Preview unavailable for this codec",
                        detailText = metadata.fileName ?: "Unsupported container for frame preview",
                        isLoading = false,
                        isComplete = true,
                        metadata = metadata,
                        frames = emptyList(),
                        errorMessage = "Could not extract preview frames from this video format. You can still Stream or Download directly.",
                        usesExistingDownload = existingNonStream
                    )
                )
            } else {
                emit(
                    TorrentPreviewUiState(
                        stageText = "${capturedFrames.size} Real Screenshots Ready",
                        detailText = listOfNotNull(
                            metadata.resolutionLabel,
                            metadata.durationFormatted
                        ).joinToString(" • "),
                        isLoading = false,
                        isComplete = true,
                        metadata = metadata,
                        frames = capturedFrames.toList(),
                        usesExistingDownload = existingNonStream
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(
                TorrentPreviewUiState(
                    stageText = "Could not load screenshots",
                    detailText = e.message ?: "Frame extraction failed",
                    isLoading = false,
                    isComplete = true,
                    metadata = metadata,
                    frames = capturedFrames.toList(),
                    errorMessage = if (capturedFrames.isEmpty()) {
                        "Preview failed: ${e.message ?: "could not decode frames"}. You can retry or Stream/Download directly."
                    } else null,
                    usesExistingDownload = existingNonStream
                )
            )
        } finally {
            runCatching { extractor.release() }
            runCatching { audioDataSource?.close() }
            runCatching { torrentDataSource?.close() }
            runCatching { mmr.release() }
        }
    }

    private fun movieMismatch(movie: TmdbItem, fileName: String?, existing: Boolean) =
        TorrentPreviewUiState(
            stageText = "Movie file could not be verified",
            detailText = fileName.orEmpty(),
            isLoading = false,
            isComplete = true,
            errorMessage = "This source has no verified file for ${movie.baseDisplayName}. Choose another source.",
            usesExistingDownload = existing
        )

    internal fun downloadedSeekMap(context: Context, hash: String, fetchMissing: Boolean = false): SeekMap? {
        val path = TorrentEngine.getFilePath(context, hash) ?: return null
        val size = TorrentEngine.getMainFileSize(hash)?.takeIf { it > 0L } ?: return null
        return runCatching {
            TorrentMediaDataSource(hash, path, size).use { source ->
                source.downloadedOnly = !fetchMissing
                readSeekMap(source, path, size)
            }
        }.getOrNull()?.takeIf { it.durationUs > 0L }
    }

    private fun readSeekMap(source: TorrentMediaDataSource, path: String, fileSize: Long): SeekMap? {
        val extractor = when (File(path).extension.lowercase()) {
            "mp4", "m4v", "mov" -> Mp4Extractor()
            "mkv", "webm" -> MatroskaExtractor()
            else -> return null
        }
        var seekMap: SeekMap? = null
        val trackOutput = DiscardingTrackOutput()
        extractor.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = trackOutput
            override fun endTracks() = Unit
            override fun seekMap(map: SeekMap) { seekMap = map }
        })
        fun inputAt(offset: Long): DefaultExtractorInput {
            var position = offset
            return DefaultExtractorInput(DataReader { buffer, start, length ->
                source.readAt(position, buffer, start, length).also { if (it > 0) position += it }
            }, offset, fileSize)
        }
        val nextPosition = PositionHolder()
        var input = inputAt(0L)
        try {
            repeat(16) {
                val result = extractor.read(input, nextPosition)
                seekMap?.let { return it.takeIf(SeekMap::isSeekable) }
                if (result == Extractor.RESULT_END_OF_INPUT) return null
                if (result == Extractor.RESULT_SEEK) input = inputAt(nextPosition.position)
            }
        } catch (_: IOException) {
            return seekMap?.takeIf(SeekMap::isSeekable)
        } catch (_: RuntimeException) {
            return null
        } finally {
            extractor.release()
        }
        return null
    }

    internal fun firstTimeAtOffset(seekMap: SeekMap, offset: Long): Long {
        var low = 0L
        var high = seekMap.durationUs
        while (low < high) {
            val timeUs = low + (high - low) / 2
            if (seekMap.getSeekPoints(timeUs).first.position < offset) low = timeUs + 1
            else high = timeUs
        }
        return low
    }

    private fun keyframeIn(seekMap: SeekMap, bytes: LongRange): Long? {
        if (seekMap.durationUs <= 0L || bytes.isEmpty()) return null
        val points = seekMap.getSeekPoints(firstTimeAtOffset(seekMap, bytes.first))
        return listOf(points.first, points.second).firstOrNull { it.position in bytes }?.timeUs
    }

    internal fun downloadedScreenshotTargets(
        durationMs: Long,
        ranges: List<ClosedFloatingPointRange<Float>>,
        completionFractions: List<Double> = emptyList()
    ): List<Long> = buildList {
        if (durationMs > 0) {
            completionFractions.forEach { add((it * durationMs).toLong()) }
        }
        add(0L)
        if (durationMs > 0) {
            for (range in ranges.take(12)) {
                val width = range.endInclusive - range.start
                if (width <= 0f || (range.start == 0f && range.endInclusive == 1f)) continue
                // Byte positions approximate time for variable-bitrate video. Confirm every
                // decode against the verified-only source before displaying the screenshot.
                for (fraction in listOf(0.5, 0.25, 0.75)) {
                    add(((range.start + width * fraction) * durationMs).toLong())
                }
            }
        }
    }.distinct()

    private fun percentAt(timestampMs: Long, durationMs: Long): Int =
        if (durationMs > 0L) ((timestampMs * 100L) / durationMs).toInt().coerceIn(0, 99) else 0

}
