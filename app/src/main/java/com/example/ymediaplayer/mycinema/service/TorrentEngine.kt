package com.example.ymediaplayer.mycinema.service

import android.content.Context
import android.os.Environment
import com.example.ymediaplayer.mycinema.data.TorrentEpisodeParser
import com.example.ymediaplayer.mycinema.data.TorrentSource
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.libtorrent4j.*
import org.libtorrent4j.alerts.*
import java.io.File

internal fun TorrentDownloadState.conflictsWithFile(requested: Int?, selected: Int?): Boolean =
    !isStream && requested != null && requested != selected

data class TorrentDownloadState(
    val id: String,
    val title: String,
    val magnet: String,
    val progress: Float = 0f,
    val downloadSpeed: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val seeds: Int = 0,
    val isSequential: Boolean = false,
    val isStream: Boolean = false,
    val status: Status = Status.CONNECTING,
    val savePath: String? = null,
    val error: String? = null
) {
    enum class Status {
        CONNECTING,
        DOWNLOADING,
        STREAMING,
        PAUSED,
        FINISHED,
        ERROR
    }

    val progressPercent: Int
        get() = (progress * 100).toInt().coerceIn(0, 100)

    val speedFormatted: String
        get() {
            if (downloadSpeed <= 0) return "0 KB/s"
            val kb = downloadSpeed / 1024.0
            return if (kb > 1024) String.format(java.util.Locale.US, "%.1f MB/s", kb / 1024.0)
            else String.format(java.util.Locale.US, "%.0f KB/s", kb)
        }

    val downloadedSizeFormatted: String
        get() = formatTorrentBytes(downloadedBytes)

    val totalSizeFormatted: String
        get() = formatTorrentBytes(totalBytes)

    val sizeFormatted: String
        get() {
            if (totalBytes <= 0L) return downloadedSizeFormatted
            return "$downloadedSizeFormatted / $totalSizeFormatted"
        }

    val etaFormatted: String
        get() {
            if (downloadSpeed <= 30 * 1024L || totalBytes <= 0L) return "Calculating ETA..."
            val remainingBytes = (totalBytes - downloadedBytes).coerceAtLeast(0L)
            if (remainingBytes <= 0L) return "Finishing..."
            val remainingSeconds = remainingBytes / downloadSpeed
            return when {
                remainingSeconds < 60 -> "~${remainingSeconds}s left"
                remainingSeconds < 3600 -> "~${remainingSeconds / 60}m ${remainingSeconds % 60}s left"
                else -> {
                    val hrs = remainingSeconds / 3600
                    val mins = (remainingSeconds % 3600) / 60
                    "~${hrs}h ${mins}m left"
                }
            }
        }
}

fun formatTorrentBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
        else -> String.format(java.util.Locale.US, "%.0f KB", kb)
    }
}

object TorrentEngine {

    fun isConnectedToWifi(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } catch (_: Exception) {
            false
        }
    }

    private var sessionManager: SessionManager? = null
    private var isInitialized = false

    private val _downloads = MutableStateFlow<Map<String, TorrentDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, TorrentDownloadState>> = _downloads.asStateFlow()

    private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var progressTickerJob: Job? = null
    private val recoveringStreams = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val streamRecoveryAttempts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    fun startProgressTicker() {
        if (progressTickerJob?.isActive == true) return
        progressTickerJob = engineScope.launch {
            var idleTicks = 0
            while (isActive) {
                val hasActive = try {
                    updateProgressTicksInternal()
                } catch (_: Exception) {
                    false
                }
                if (!hasActive) {
                    idleTicks++
                    if (idleTicks >= 3) break
                } else {
                    idleTicks = 0
                }
                delay(if (hasActive) 550 else 1000)
            }
            progressTickerJob = null
        }
    }

    fun normalizeToHexInfoHash(raw: String): String {
        val clean = raw.trim()
        if (clean.length == 40) return clean.lowercase()
        if (clean.length == 32) {
            try {
                val base32Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
                val upper = clean.uppercase()
                var buffer = 0L
                var bitsLeft = 0
                val bytes = mutableListOf<Byte>()
                for (c in upper) {
                    val val5 = base32Chars.indexOf(c)
                    if (val5 < 0) return clean.lowercase()
                    buffer = (buffer shl 5) or val5.toLong()
                    bitsLeft += 5
                    if (bitsLeft >= 8) {
                        bitsLeft -= 8
                        bytes.add(((buffer shr bitsLeft) and 0xFF).toByte())
                    }
                }
                if (bytes.size >= 20) {
                    return bytes.take(20).joinToString("") { "%02x".format(it) }
                }
            } catch (_: Exception) {}
        }
        return clean.lowercase()
    }

    fun normalizeInfoHash(raw: String): String? {
        val clean = raw.trim()
        return when {
            clean.length == 40 && clean.all { it.digitToIntOrNull(16) != null } -> clean.lowercase()
            clean.length == 32 && clean.all { it.uppercaseChar() in "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567" } ->
                normalizeToHexInfoHash(clean).takeIf { it.length == 40 }
            else -> null
        }
    }

    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi", "webm", "mov", "ts", "m4v")

    /**
     * Checks if a file on disk is an uncompleted sparse torrent pre-allocation (all zeroes / parts file present).
     */
    fun isSparseUncompletedFile(file: java.io.File, checkPartsFile: Boolean = true): Boolean {
        if (!file.exists() || !file.isFile) return true
        if (file.length() < 1024L) return true

        // Check if any matching .parts file exists in the directory
        val dir = file.parentFile
        if (checkPartsFile && dir != null && dir.exists()) {
            val partsFiles = dir.listFiles { _, name -> name.endsWith(".parts", ignoreCase = true) }
            if (!partsFiles.isNullOrEmpty()) {
                return true
            }
        }

        // Sample file at 25% and 50% to check for unallocated sparse zero blocks
        if (file.length() > 5 * 1024 * 1024L) {
            try {
                java.io.RandomAccessFile(file, "r").use { raf ->
                    val len = file.length()
                    val buf = ByteArray(2048)

                    val pos1 = len / 4
                    raf.seek(pos1)
                    val r1 = raf.read(buf)
                    if (r1 > 0 && buf.all { it == 0.toByte() }) return true

                    val pos2 = len / 2
                    raf.seek(pos2)
                    val r2 = raf.read(buf)
                    if (r2 > 0 && buf.all { it == 0.toByte() }) return true
                }
            } catch (_: Exception) {
                return false
            }
        }
        return false
    }

    fun findMainVideoFileIndex(files: FileStorage): Int {
        val numFiles = files.numFiles()
        if (numFiles <= 0) return -1
        if (numFiles == 1) return 0

        var largestVideoIndex = -1
        var maxVideoSize = -1L

        var largestAnyIndex = 0
        var maxAnySize = -1L

        for (i in 0 until numFiles) {
            val size = files.fileSize(i)
            val path = files.filePath(i)
            val ext = path.substringAfterLast(".", "").lowercase()

            if (size > maxAnySize) {
                maxAnySize = size
                largestAnyIndex = i
            }

            if (ext in VIDEO_EXTENSIONS && size > maxVideoSize) {
                maxVideoSize = size
                largestVideoIndex = i
            }
        }

        return if (largestVideoIndex >= 0) largestVideoIndex else largestAnyIndex
    }

    const val DEFAULT_STREAM_BUFFER_BYTES = 8 * 1024 * 1024L // 8 MB startup buffer for smoother torrent playback
    const val PREVIEW_BUFFER_BYTES = 2 * 1024 * 1024L // 2 MB header buffer for fastest pre-download screenshot sampling

    data class TorrentFileInfo(
        val index: Int,
        val name: String,
        val path: String,
        val sizeBytes: Long,
        val isVideo: Boolean
    ) {
        val sizeFormatted: String
            get() = formatTorrentBytes(sizeBytes)
    }

    private val selectedFileIndices = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val targetEpisodes = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()
    private val previewModeHashes = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val previewPieceCompletions =
        java.util.concurrent.ConcurrentHashMap<String, MutableSet<Int>>()

    internal fun watchPreviewPieces(hash: String): MutableSet<Int> =
        java.util.Collections.synchronizedSet(linkedSetOf<Int>()).also { previewPieceCompletions[hash] = it }

    internal fun stopWatchingPreviewPieces(hash: String, pieces: MutableSet<Int>) {
        previewPieceCompletions.computeIfPresent(hash) { _, active -> active.takeUnless { it === pieces } }
    }

    internal fun completedPreviewPieceOffsets(hash: String, pieces: Set<Int>): List<LongRange> {
        val ctrl = resolveStreamController(null, hash) ?: return emptyList()
        if (ctrl.fileSize <= 0 || ctrl.pieceLength <= 0) return emptyList()
        val completed = synchronized(pieces) { pieces.toList() }
        return completed.mapNotNull { piece ->
            if (piece !in ctrl.firstPiece..ctrl.lastPiece || !ctrl.havePiece(piece)) return@mapNotNull null
            val start = (piece * ctrl.pieceLength - ctrl.baseOffset).coerceAtLeast(0L)
            val end = ((piece + 1L) * ctrl.pieceLength - ctrl.baseOffset).coerceAtMost(ctrl.fileSize)
            start until end
        }
    }

    fun setTargetEpisode(hash: String, season: Int, episode: Int) {
        val cleanHash = normalizeInfoHash(hash) ?: return
        if (_downloads.value[cleanHash]?.isStream == false) return
        targetEpisodes[cleanHash] = Pair(season, episode)
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Throwable) { return }
        val handle = sessionManager?.find(sha1) ?: return
        if (handle.isValid && handle.torrentFile() != null) {
            val isStream = _downloads.value[cleanHash]?.isStream ?: false
            applyTorrentFilePriorities(handle, isStream)
        }
    }

    fun findEpisodeFileIndex(files: FileStorage, season: Int, episode: Int): Int {
        val numFiles = files.numFiles()
        if (numFiles <= 0) return -1
        var exactSeasonEpIndex = -1
        var exactSeasonEpSize = -1L
        var fallbackEpIndex = -1
        var fallbackEpSize = -1L

        for (i in 0 until numFiles) {
            val path = files.filePath(i)
            val ext = path.substringAfterLast(".", "").lowercase()
            if (ext !in VIDEO_EXTENSIONS) continue
            val size = files.fileSize(i)
            val (parsedS, parsedE) = TorrentEpisodeParser.parseFileEpisode(path)
            if (parsedE == episode) {
                if (parsedS == season && size > exactSeasonEpSize) {
                    exactSeasonEpSize = size
                    exactSeasonEpIndex = i
                } else if (parsedS == null && size > fallbackEpSize) {
                    fallbackEpSize = size
                    fallbackEpIndex = i
                }
            }
        }
        return if (exactSeasonEpIndex >= 0) exactSeasonEpIndex else fallbackEpIndex
    }

    fun setSelectedFileIndex(hash: String, fileIndex: Int) {
        val cleanHash = normalizeInfoHash(hash) ?: return
        if (_downloads.value[cleanHash]?.isStream == false) return
        selectedFileIndices[cleanHash] = fileIndex
        try {
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1) ?: return
            if (handle.isValid && handle.torrentFile() != null) {
                val isStream = _downloads.value[cleanHash]?.isStream ?: false
                applyTorrentFilePriorities(handle, isStream)
            }
        } catch (_: Throwable) {}
    }

    fun getSelectedFileIndex(hash: String): Int? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        return selectedFileIndices[cleanHash]
    }

    fun getTargetVideoFileIndex(handle: TorrentHandle): Int {
        return try {
            if (!handle.isValid) return -1
            val hash = handle.infoHash().toHex().lowercase()
            val customIdx = getSelectedFileIndex(hash)
            val files = handle.torrentFile()?.files() ?: return -1
            if (customIdx != null && customIdx in 0 until files.numFiles()) {
                return customIdx
            }
            val targetEp = targetEpisodes[hash]
            if (targetEp != null) {
                val epIdx = findEpisodeFileIndex(files, targetEp.first, targetEp.second)
                if (epIdx >= 0) return epIdx
            }
            findMainVideoFileIndex(files)
        } catch (_: Throwable) {
            -1
        }
    }

    private fun resolveTargetFileIndex(hash: String, files: FileStorage): Int {
        val cleanHash = normalizeInfoHash(hash) ?: hash.lowercase().trim()
        val customIdx = selectedFileIndices[cleanHash]
        if (customIdx != null && customIdx in 0 until files.numFiles()) {
            return customIdx
        }
        val targetEp = targetEpisodes[cleanHash]
        if (targetEp != null) {
            val epIdx = findEpisodeFileIndex(files, targetEp.first, targetEp.second)
            if (epIdx >= 0) return epIdx
        }
        return findMainVideoFileIndex(files)
    }

    fun getTorrentFiles(hash: String): List<TorrentFileInfo> {
        val cleanHash = normalizeInfoHash(hash) ?: return emptyList()
        return try {
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1) ?: return emptyList()
            if (!handle.isValid) return emptyList()
            val tf = handle.torrentFile() ?: return emptyList()
            val files = tf.files() ?: return emptyList()
            val numFiles = files.numFiles()
            if (numFiles <= 0) return emptyList()

            val list = mutableListOf<TorrentFileInfo>()
            for (i in 0 until numFiles) {
                val path = files.filePath(i)
                val name = java.io.File(path).name
                val size = files.fileSize(i)
                val ext = path.substringAfterLast(".", "").lowercase()
                val isVideo = VIDEO_EXTENSIONS.contains(ext) && size > 30 * 1024 * 1024L // >30MB video episode
                list.add(TorrentFileInfo(index = i, name = name, path = path, sizeBytes = size, isVideo = isVideo))
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun getVideoFiles(hash: String): List<TorrentFileInfo> {
        return getTorrentFiles(hash).filter { it.isVideo }
    }

    fun getTargetFileDetails(hash: String): TorrentFileInfo? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        return try {
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1) ?: return null
            if (!handle.isValid) return null
            val tf = handle.torrentFile() ?: return null
            val files = tf.files() ?: return null
            if (files.numFiles() <= 0) return null
            val targetIdx = resolveTargetFileIndex(cleanHash, files).takeIf { it in 0 until files.numFiles() } ?: 0
            val path = files.filePath(targetIdx)
            val name = java.io.File(path).name
            val size = files.fileSize(targetIdx)
            val ext = path.substringAfterLast(".", "").lowercase()
            val isVideo = VIDEO_EXTENSIONS.contains(ext) && size > 30 * 1024 * 1024L
            TorrentFileInfo(index = targetIdx, name = name, path = path, sizeBytes = size, isVideo = isVideo)
        } catch (_: Throwable) {
            null
        }
    }

    data class PieceRange(val firstPiece: Int, val lastPiece: Int)

    internal interface StreamPieceController {
        val firstPiece: Int
        val lastPiece: Int
        val baseOffset: Long
        val fileSize: Long
        val pieceLength: Long
        val numPieces: Int
        val filePath: String?
        val downloadedBytes: Long
        val totalWantedBytes: Long
        fun havePiece(pieceIndex: Int): Boolean
        fun piecePriorityValue(pieceIndex: Int): Int
        fun setPiecePriorityValue(pieceIndex: Int, priorityValue: Int)
        fun setPieceDeadline(pieceIndex: Int, deadlineMs: Int)
        fun clearPieceDeadlines()
        fun setSequential(enabled: Boolean)
    }

    internal interface StreamSessionGateway {
        fun getController(context: Context?, cleanHash: String): StreamPieceController?
    }

    @Volatile
    internal var testStreamGateway: StreamSessionGateway? = null

    internal const val PRIORITY_VALUE_IGNORE = 0
    internal const val PRIORITY_VALUE_DEFAULT = 4
    internal const val PRIORITY_VALUE_SIX = 6
    internal const val PRIORITY_VALUE_TOP = 7

    private fun toLibtorrentPriority(value: Int): Priority = when (value) {
        PRIORITY_VALUE_IGNORE -> Priority.IGNORE
        PRIORITY_VALUE_TOP -> Priority.TOP_PRIORITY
        PRIORITY_VALUE_SIX -> Priority.SIX
        else -> Priority.DEFAULT
    }

    private fun resolveStreamController(context: Context?, cleanHash: String): StreamPieceController? {
        testStreamGateway?.getController(context, cleanHash)?.let { return it }
        val sm = sessionManager ?: return null
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Exception) { return null }
        val handle = sm.find(sha1) ?: return null
        if (!handle.isValid) return null
        val tf = handle.torrentFile() ?: return null
        val files = tf.files() ?: return null
        val numFiles = files.numFiles()
        if (numFiles <= 0) return null
        val pieceLength = tf.pieceLength().toLong()
        val numPieces = tf.numPieces()
        if (pieceLength <= 0L || numPieces <= 0) return null
        val targetIdx = resolveTargetFileIndex(cleanHash, files)
        val fileIdx = if (targetIdx >= 0) targetIdx else 0
        val firstPiece = files.pieceIndexAtFile(fileIdx).coerceIn(0, numPieces - 1)
        val lastPiece = files.lastPieceIndexAtFile(fileIdx).coerceIn(firstPiece, numPieces - 1)
        val baseOffset = try { files.fileOffset(fileIdx) } catch (_: Exception) { 0L }
        val fileSize = try { files.fileSize(fileIdx) } catch (_: Exception) { 0L }
        val cachedPath = if (context != null) getFilePath(context, cleanHash) else null

        return object : StreamPieceController {
            override val firstPiece: Int = firstPiece
            override val lastPiece: Int = lastPiece
            override val baseOffset: Long = baseOffset
            override val fileSize: Long = fileSize
            override val pieceLength: Long = pieceLength
            override val numPieces: Int = numPieces
            override val filePath: String? = cachedPath
            override val downloadedBytes: Long
                get() = try { handle.status().totalDone() } catch (_: Exception) { 0L }
            override val totalWantedBytes: Long
                get() = try { handle.status().totalWanted() } catch (_: Exception) { 0L }

            override fun havePiece(pieceIndex: Int): Boolean =
                try { handle.havePiece(pieceIndex) } catch (_: Exception) { false }

            override fun piecePriorityValue(pieceIndex: Int): Int =
                try { handle.piecePriority(pieceIndex).swig().toInt() } catch (_: Exception) { PRIORITY_VALUE_DEFAULT }

            override fun setPiecePriorityValue(pieceIndex: Int, priorityValue: Int) {
                try { handle.piecePriority(pieceIndex, toLibtorrentPriority(priorityValue)) } catch (_: Exception) {}
            }

            override fun setPieceDeadline(pieceIndex: Int, deadlineMs: Int) {
                try { handle.setPieceDeadline(pieceIndex, deadlineMs) } catch (_: Exception) {}
            }

            override fun clearPieceDeadlines() {
                try { handle.clearPieceDeadlines() } catch (_: Exception) {}
            }

            override fun setSequential(enabled: Boolean) {
                try {
                    if (enabled) handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                    else handle.unsetFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                } catch (_: Exception) {}
            }
        }
    }

    internal data class StartupHeadPlan(
        val firstPiece: Int,
        val lastPiece: Int,
        val startupEndPiece: Int,
        val lookaheadEndPiece: Int,
        val tailStartPiece: Int,
        val requiredHeadBytes: Long
    )

    internal data class SlidingWindowPlan(
        val targetPiece: Int,
        val immediateEndPiece: Int,
        val windowEndPiece: Int,
        val tailKeepStartPiece: Int
    )

    internal sealed interface Mp4ContainerLayout {
        data object NotMp4OrUnknown : Mp4ContainerLayout
        data class MoovAtStart(val moovEndOffset: Long) : Mp4ContainerLayout
        data class MoovAfterMdat(val moovStartOffset: Long, val estimatedTailEnd: Long) : Mp4ContainerLayout
    }

    private const val STREAM_MAX_STARTUP_PIECES = 64
    private const val STREAM_LOOKAHEAD_BYTES = 24L * 1024 * 1024
    private const val STREAM_TAIL_RESERVE_BYTES = 3L * 1024 * 1024
    private const val STREAM_MAX_TAIL_PIECES = 6
    private const val STREAM_SLIDING_WINDOW_MIN_BYTES = 24L * 1024 * 1024
    private const val STREAM_SLIDING_WINDOW_SEC = 240.0

    internal fun computeStartupHeadPlan(
        firstPiece: Int,
        lastPiece: Int,
        baseOffset: Long,
        fileSize: Long,
        pieceLength: Long,
        requiredBytes: Long,
        includeLookahead: Boolean = true
    ): StartupHeadPlan {
        val safePieceLen = pieceLength.coerceAtLeast(1L)
        val safeFirst = firstPiece.coerceAtLeast(0)
        val safeLast = lastPiece.coerceAtLeast(safeFirst)
        val effectiveFileSize = if (fileSize > 0L) fileSize else ((safeLast - safeFirst + 1L) * safePieceLen)
        val effectiveRequired = minOf(requiredBytes.coerceAtLeast(1L), effectiveFileSize)
        val cappedRequired = minOf(effectiveRequired, safePieceLen * STREAM_MAX_STARTUP_PIECES.toLong())

        // Compute the exact piece covering byte (cappedRequired - 1) of this file so multi-file
        // baseOffset % pieceLength misalignment can never starve contiguous startup verification.
        val startupEndOffset = (baseOffset + cappedRequired - 1L).coerceAtLeast(baseOffset)
        val startupEndPiece = (startupEndOffset / safePieceLen).toInt().coerceIn(safeFirst, safeLast)

        val lookaheadEndPiece = if (includeLookahead) {
            val lookaheadTargetBytes = minOf(effectiveFileSize, cappedRequired + STREAM_LOOKAHEAD_BYTES)
            val lookaheadEndOffset = (baseOffset + lookaheadTargetBytes - 1L).coerceAtLeast(startupEndOffset)
            val rawLookaheadEnd = (lookaheadEndOffset / safePieceLen).toInt()
            maxOf(startupEndPiece, minOf(safeLast, maxOf(rawLookaheadEnd, startupEndPiece + 6)))
                .coerceIn(safeFirst, safeLast)
        } else {
            startupEndPiece
        }

        val tailBytes = minOf(effectiveFileSize, STREAM_TAIL_RESERVE_BYTES)
        val rawTailStart = ((baseOffset + (effectiveFileSize - tailBytes).coerceAtLeast(0L)) / safePieceLen)
            .toInt()
            .coerceIn(safeFirst, safeLast)
        val boundedTailStart = maxOf(rawTailStart, safeLast - (STREAM_MAX_TAIL_PIECES - 1)).coerceIn(safeFirst, safeLast)
        val tailStartPiece = maxOf(lookaheadEndPiece + 1, boundedTailStart)

        return StartupHeadPlan(
            firstPiece = safeFirst,
            lastPiece = safeLast,
            startupEndPiece = startupEndPiece,
            lookaheadEndPiece = lookaheadEndPiece,
            tailStartPiece = tailStartPiece,
            requiredHeadBytes = minOf(cappedRequired, effectiveFileSize)
        )
    }

    internal fun computeSlidingWindowPlan(
        firstPiece: Int,
        lastPiece: Int,
        progressFraction: Double,
        totalDurationSec: Long,
        pieceLength: Long
    ): SlidingWindowPlan {
        val safeFirst = firstPiece.coerceAtLeast(0)
        val safeLast = lastPiece.coerceAtLeast(safeFirst)
        val numPieces = safeLast - safeFirst + 1
        val clampedFraction = progressFraction.coerceIn(0.0, 1.0)
        val targetPiece = (safeFirst + clampedFraction * (numPieces - 1)).toInt().coerceIn(safeFirst, safeLast)

        val safeDuration = totalDurationSec.coerceAtLeast(3600L).toDouble()
        val windowByDuration = ((STREAM_SLIDING_WINDOW_SEC / safeDuration) * numPieces).toInt()
        val safePieceLen = pieceLength.coerceAtLeast(1L)
        val windowByBytes = Math.ceil(STREAM_SLIDING_WINDOW_MIN_BYTES.toDouble() / safePieceLen).toInt()
        val windowPieces = maxOf(8, minOf(80, maxOf(windowByDuration, windowByBytes)))

        val windowEndPiece = minOf(safeLast, targetPiece + windowPieces - 1)
        val immediateEndPiece = minOf(windowEndPiece, targetPiece + 7)
        val tailKeepStartPiece = maxOf(windowEndPiece + 1, safeLast - 1)

        return SlidingWindowPlan(
            targetPiece = targetPiece,
            immediateEndPiece = immediateEndPiece,
            windowEndPiece = windowEndPiece,
            tailKeepStartPiece = tailKeepStartPiece
        )
    }

    internal fun inspectMp4ContainerLayout(headerBytes: ByteArray, bytesRead: Int, fileSize: Long): Mp4ContainerLayout {
        val validLen = minOf(headerBytes.size, bytesRead)
        if (validLen < 12 || fileSize <= 16L) return Mp4ContainerLayout.NotMp4OrUnknown

        var pos = 0L
        var sawBrandBox = false
        while (pos + 8L <= validLen.toLong()) {
            val idx = pos.toInt()
            val size32 = ((headerBytes[idx].toLong() and 0xFFL) shl 24) or
                ((headerBytes[idx + 1].toLong() and 0xFFL) shl 16) or
                ((headerBytes[idx + 2].toLong() and 0xFFL) shl 8) or
                (headerBytes[idx + 3].toLong() and 0xFFL)
            val type = buildString(4) {
                for (k in 4..7) append((headerBytes[idx + k].toInt() and 0xFF).toChar())
            }
            if (pos == 0L) {
                if (type != "ftyp" && type != "styp") return Mp4ContainerLayout.NotMp4OrUnknown
                sawBrandBox = true
            }
            val boxSize = when {
                size32 == 1L -> {
                    if (pos + 16L > validLen.toLong()) return Mp4ContainerLayout.NotMp4OrUnknown
                    var s = 0L
                    for (k in 8..15) {
                        s = (s shl 8) or (headerBytes[idx + k].toLong() and 0xFFL)
                    }
                    s
                }
                size32 == 0L -> fileSize - pos
                else -> size32
            }
            if (boxSize < 8L || pos + boxSize > fileSize) break
            if (type == "moov") {
                return Mp4ContainerLayout.MoovAtStart((pos + boxSize).coerceAtMost(fileSize))
            }
            if (type == "mdat" && sawBrandBox) {
                val nextBoxOffset = pos + boxSize
                if (nextBoxOffset in (pos + 8L)..(fileSize - 8L)) {
                    return Mp4ContainerLayout.MoovAfterMdat(nextBoxOffset, fileSize)
                }
                return Mp4ContainerLayout.NotMp4OrUnknown
            }
            pos += boxSize
        }
        return Mp4ContainerLayout.NotMp4OrUnknown
    }

    private fun detectMp4ContainerLayoutFromFile(file: File, fileSize: Long): Mp4ContainerLayout {
        if (!file.exists() || !file.isFile || fileSize <= 16L) return Mp4ContainerLayout.NotMp4OrUnknown
        return try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                val len = minOf(256 * 1024L, raf.length()).toInt()
                if (len < 12) return Mp4ContainerLayout.NotMp4OrUnknown
                val buf = ByteArray(len)
                val read = raf.read(buf)
                inspectMp4ContainerLayout(buf, read, fileSize)
            }
        } catch (_: Exception) {
            Mp4ContainerLayout.NotMp4OrUnknown
        }
    }

    private fun isRangeComplete(handle: TorrentHandle, range: PieceRange): Boolean {
        for (p in range.firstPiece..range.lastPiece) {
            val has = try { handle.havePiece(p) } catch (_: Exception) { false }
            if (!has) return false
        }
        return true
    }

    fun getMainFilePieceRange(handle: TorrentHandle): PieceRange? {
        val tf = handle.torrentFile() ?: return null
        val files = tf.files() ?: return null
        val numFiles = files.numFiles()
        if (numFiles <= 0) return null
        val targetIdx = getTargetVideoFileIndex(handle)
        val fileIdx = if (targetIdx >= 0) targetIdx else 0
        val firstPiece = files.pieceIndexAtFile(fileIdx)
        val lastPiece = files.lastPieceIndexAtFile(fileIdx)
        val numPieces = tf.numPieces()
        if (numPieces <= 0) return null
        return PieceRange(firstPiece.coerceIn(0, numPieces - 1), lastPiece.coerceIn(firstPiece, numPieces - 1))
    }

    internal fun applyStreamStartupPriorities(
        ctrl: StreamPieceController,
        requiredBytes: Long,
        includeLookahead: Boolean = true
    ) {
        val plan = computeStartupHeadPlan(
            firstPiece = ctrl.firstPiece,
            lastPiece = ctrl.lastPiece,
            baseOffset = ctrl.baseOffset,
            fileSize = ctrl.fileSize,
            pieceLength = ctrl.pieceLength,
            requiredBytes = requiredBytes,
            includeLookahead = includeLookahead
        )
        ctrl.setSequential(includeLookahead)
        ctrl.clearPieceDeadlines()

        for (i in plan.firstPiece..plan.startupEndPiece) {
            if (!ctrl.havePiece(i)) {
                ctrl.setPiecePriorityValue(i, PRIORITY_VALUE_TOP)
                ctrl.setPieceDeadline(i, 500 + ((i - plan.firstPiece) * 200))
            }
        }
        for (i in (plan.startupEndPiece + 1)..plan.lookaheadEndPiece) {
            if (!ctrl.havePiece(i)) {
                ctrl.setPiecePriorityValue(i, PRIORITY_VALUE_SIX)
                ctrl.setPieceDeadline(i, 2000 + ((i - plan.startupEndPiece) * 250))
            }
        }
        val bodyEnd = minOf(plan.lastPiece, plan.tailStartPiece - 1)
        for (i in (plan.lookaheadEndPiece + 1)..bodyEnd) {
            if (!ctrl.havePiece(i)) {
                ctrl.setPiecePriorityValue(i, PRIORITY_VALUE_IGNORE)
            }
        }
        if (plan.tailStartPiece <= plan.lastPiece) {
            for (i in plan.tailStartPiece..plan.lastPiece) {
                if (!ctrl.havePiece(i)) {
                    ctrl.setPiecePriorityValue(i, PRIORITY_VALUE_SIX)
                    ctrl.setPieceDeadline(i, 1500 + ((i - plan.tailStartPiece) * 200))
                }
            }
        }
    }

    fun applyTorrentFilePriorities(handle: TorrentHandle, isStream: Boolean) {
        val tf = handle.torrentFile() ?: return
        val files = tf.files() ?: return
        val numFiles = files.numFiles()
        val mainFileIndex = getTargetVideoFileIndex(handle)

        // Ignore all non-selected files (samples, extras, other episodes in pack) except subtitles
        if (numFiles > 1 && mainFileIndex >= 0) {
            for (i in 0 until numFiles) {
                if (i != mainFileIndex) {
                    val ext = files.filePath(i).substringAfterLast(".", "").lowercase()
                    if (ext != "srt") {
                        handle.filePriority(i, Priority.IGNORE)
                    }
                }
            }
            handle.filePriority(mainFileIndex, Priority.TOP_PRIORITY)
        }

        // Both sequential downloads and active streams must download pieces sequentially from the start
        handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)

        val range = getMainFilePieceRange(handle)
        if (range != null) {
            val (firstPiece, lastPiece) = range
            if (isStream) {
                val hash = handle.infoHash().toHex().lowercase()
                val isPreview = previewModeHashes.contains(hash)
                resolveStreamController(null, hash)?.let { ctrl ->
                    applyStreamStartupPriorities(
                        ctrl = ctrl,
                        requiredBytes = getRequiredBufferBytes(hash),
                        includeLookahead = !isPreview
                    )
                }
            } else {
                val totalPieces = lastPiece - firstPiece + 1
                // Prioritize the head pieces of the main video file (initial 15 pieces or 5%)
                val headLimit = minOf(lastPiece, firstPiece + minOf(15, maxOf(6, (totalPieces * 0.05).toInt())))
                for (i in firstPiece..headLimit) {
                    handle.piecePriority(i, Priority.TOP_PRIORITY)
                    try {
                        handle.setPieceDeadline(i, ((i - firstPiece) * 100).coerceAtLeast(0))
                    } catch (_: Exception) {}
                }

                // High priority for the tail pieces of the movie (MP4 moov atom / MKV cues if located at end)
                val tailStart = maxOf(headLimit + 1, lastPiece - 2)
                for (i in tailStart..lastPiece) {
                    handle.piecePriority(i, Priority.SIX)
                    try {
                        handle.setPieceDeadline(i, 500)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun getAppRootDownloadDir(context: Context): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val root = if (publicDownloads != null && (publicDownloads.exists() || publicDownloads.mkdirs())) {
            val candidate = File(publicDownloads, "AllRounderPlayer")
            if ((candidate.exists() || candidate.mkdirs()) && candidate.canWrite()) {
                candidate
            } else {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(context.filesDir, "Downloads")
                File(baseDir, "AllRounderPlayer")
            }
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "Downloads")
            File(baseDir, "AllRounderPlayer")
        }
        if (!root.exists()) {
            root.mkdirs()
        }
        return root
    }

    fun getLegacyDownloadDir(context: Context): File? {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return publicDownloads?.let { File(it, "AllRounderPlayer Downloads") }?.takeIf { it.exists() && it.isDirectory }
    }

    fun getDownloadDir(context: Context): File {
        val dir = File(getAppRootDownloadDir(context), "MyCinema")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getStreamCacheDir(context: Context): File {
        val dir = File(context.cacheDir, "stream_cache")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun purgeStreamCache(context: Context) {
        try {
            val dir = File(context.cacheDir, "stream_cache")
            if (dir.exists()) {
                dir.deleteRecursively()
                dir.mkdirs()
            }
        } catch (_: Exception) {}
    }

    @Synchronized
    fun cleanupStream(context: Context, hash: String) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: hash.lowercase().trim()
            val state = _downloads.value[cleanHash]
            if (state?.isStream != true) return
            val filePath = state.savePath ?: getFilePath(context, cleanHash)
            cancel(cleanHash)
            if (filePath != null) {
                val file = File(filePath)
                if (file.exists() && file.absolutePath.contains("stream_cache")) {
                    file.delete()
                    val parent = file.parentFile
                    if (parent != null && parent.name != "stream_cache" && parent.isDirectory && parent.listFiles()?.isEmpty() == true) {
                        parent.delete()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    @Synchronized
    fun startStream(
        context: Context,
        source: TorrentSource,
        title: String
    ): String? {
        extractNormalizedHash(source.magnet)?.let { previewModeHashes.remove(it) }
        return startDownload(context, source, title, isSequential = true, isStream = true)
    }

    /**
     * Starts a lightweight temporary stream-cache session optimized for extracting
     * container metadata and 4 preview screenshots without downloading the full movie.
     * If a permanent download for the same hash is already active or finished, reuses it.
     */
    private val audioProbes = mutableMapOf<String, Any>()

    @Synchronized
    internal fun finishAudioProbe(context: Context, hash: String, owner: Any) {
        if (audioProbes[hash] !== owner) return
        audioProbes.remove(hash)
        if (isPreviewMode(hash)) cleanupStream(context, hash)
    }

    @Synchronized
    fun startPreview(
        context: Context,
        source: TorrentSource,
        title: String, probe: Any? = null
    ): String? {
        val infoHash = extractNormalizedHash(source.magnet) ?: return null
        if (probe != null) {
            if (_downloads.value.containsKey(infoHash)) return null
            audioProbes[infoHash] = probe
        } else audioProbes.remove(infoHash)
        val existingState = _downloads.value[infoHash]
        if (existingState != null && !existingState.isStream) {
            previewModeHashes.remove(infoHash)
            return infoHash
        }
        previewModeHashes.add(infoHash)
        return startDownload(context, source, title, isSequential = false, isStream = true)
    }

    fun isPreviewMode(hash: String): Boolean {
        val cleanHash = normalizeInfoHash(hash) ?: return false
        return previewModeHashes.contains(cleanHash)
    }

    internal fun extractNormalizedHash(magnet: String): String? {
        val hashMatch = Regex("xt=urn:btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE).find(magnet)
        val rawHash = hashMatch?.groupValues?.getOrNull(1)?.lowercase() ?: return null
        return normalizeInfoHash(rawHash)
    }

    @Synchronized
    fun initialize(context: Context) {
        if (isInitialized) return
        val appContext = context.applicationContext
        try {
            val sm = SessionManager()
            try {
                val sp = SettingsPack()
                sp.setEnableDht(true)
                sp.setEnableLsd(true)
                sp.activeDhtLimit(200)
                sp.activeTrackerLimit(200)
                sp.activeDownloads(10)
                sp.activeLimit(50)
                sp.connectionsLimit(250)
                sp.maxQueuedDiskBytes(4 * 1024 * 1024)
                sp.sendBufferWatermark(256 * 1024)
                sp.setDhtBootstrapNodes(
                    "router.bittorrent.com:6881,dht.transmissionbt.com:6881,router.utorrent.com:6881,dht.aelitis.com:6881"
                )
                sp.alertQueueSize(5000)
                sm.applySettings(sp)
            } catch (e: Exception) {
                android.util.Log.w("TorrentEngine", "Failed to apply SettingsPack: ${e.message}")
            }

            sm.addListener(object : AlertListener {
                override fun types(): IntArray? = null

                override fun alert(alert: Alert<*>) {
                    try {
                        when (alert) {
                            is MetadataReceivedAlert -> {
                                val handle = alert.handle() ?: return
                                if (!handle.isValid) return
                                val hash = handle.infoHash().toHex().lowercase()
                                val state = _downloads.value[hash]
                                val isStream = state?.isStream == true
                                val isSeq = state?.isSequential == true || isStream
                                if (isSeq) {
                                    handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                                }
                                com.example.ymediaplayer.mycinema.data.TorrentScraperClient.EXTRA_TRACKERS.forEach { tr ->
                                    try { handle.addTracker(AnnounceEntry(tr)) } catch (_: Throwable) {}
                                }
                                applyTorrentFilePriorities(handle, isStream)
                                streamRecoveryAttempts.remove(hash)
                                updateState(hash) {
                                    if (it.status == TorrentDownloadState.Status.PAUSED) it
                                    else it.copy(
                                        status = if (isStream) TorrentDownloadState.Status.STREAMING else TorrentDownloadState.Status.DOWNLOADING
                                    )
                                }
                            }
                            is PieceFinishedAlert -> {
                                if (previewPieceCompletions.isEmpty()) return
                                val handle = alert.handle() ?: return
                                val hash = handle.infoHash().toHex().lowercase()
                                val pieces = previewPieceCompletions[hash] ?: return
                                synchronized(pieces) {
                                    if (pieces.size < 24) pieces.add(alert.pieceIndex())
                                }
                            }
                            is TorrentFinishedAlert -> {
                                val handle = alert.handle() ?: return
                                if (!handle.isValid) return
                                val hash = handle.infoHash().toHex().lowercase()
                                val state = _downloads.value[hash]
                                if (state?.isStream == true) {
                                    val range = getMainFilePieceRange(handle)
                                    if (range != null && !isRangeComplete(handle, range)) {
                                        // Windowed pieces finished while remainder is held at Priority.IGNORE.
                                        // Keep state STREAMING so TorrentStreamDataSource stays active and the sliding window advances.
                                        updateState(hash) {
                                            if (it.status == TorrentDownloadState.Status.PAUSED) it
                                            else it.copy(status = TorrentDownloadState.Status.STREAMING)
                                        }
                                        return
                                    }
                                }
                                val torrentFile = handle.torrentFile()
                                val targetFile = if (torrentFile != null && torrentFile.numFiles() > 0) {
                                    val mainIdx = getTargetVideoFileIndex(handle)
                                    val relPath = torrentFile.files()?.filePath(if (mainIdx >= 0) mainIdx else 0)
                                    relPath?.let { sanitizePath(appContext, it) }
                                } else null
                                if (targetFile != null) {
                                    try {
                                        com.example.ymediaplayer.data.AppPreferences(appContext).markCinemaDownloadCompleted(targetFile)
                                        android.media.MediaScannerConnection.scanFile(
                                            appContext,
                                            arrayOf(targetFile),
                                            arrayOf("video/*"),
                                            null
                                        )
                                    } catch (_: Throwable) {}
                                }
                                updateState(hash) {
                                    it.copy(
                                        progress = 1f,
                                        status = TorrentDownloadState.Status.FINISHED,
                                        savePath = targetFile
                                    )
                                }
                                streamRecoveryAttempts.remove(hash)
                            }
                            is TorrentErrorAlert -> {
                                val handle = alert.handle() ?: return
                                val hash = handle.infoHash()?.toHex()?.lowercase() ?: return
                                val state = _downloads.value[hash]
                                if (state?.isStream == true) {
                                    scheduleStreamRecovery(appContext, state, alert.message())
                                } else {
                                    updateState(hash) {
                                        it.copy(status = TorrentDownloadState.Status.ERROR, error = alert.message())
                                    }
                                }
                            }
                            else -> {}
                        }
                    } catch (t: Throwable) {
                        android.util.Log.w("TorrentEngine", "Alert listener error: ${t.message}")
                    }
                }
            })
            sm.start()
            try { sm.startDht() } catch (_: Throwable) {}
            sessionManager = sm
            isInitialized = true
            startProgressTicker()
        } catch (t: Throwable) {
            android.util.Log.e("TorrentEngine", "Failed to init SessionManager: ${t.message}")
        }
    }

    private fun scheduleStreamRecovery(context: Context, state: TorrentDownloadState, message: String) {
        val attempt = streamRecoveryAttempts.merge(state.id, 1, Int::plus) ?: 1
        if (attempt > 3 || !recoveringStreams.add(state.id)) {
            if (attempt > 3) {
                updateState(state.id) {
                    it.copy(status = TorrentDownloadState.Status.ERROR, error = message)
                }
            }
            return
        }

        engineScope.launch {
            try {
                delay((attempt * 1_500L).coerceAtMost(6_000L))
                val current = _downloads.value[state.id]
                if (current == null || !current.isStream || current.status == TorrentDownloadState.Status.FINISHED) return@launch

                val sha1 = runCatching { Sha1Hash.parseHex(state.id) }.getOrNull()
                if (sha1 != null) {
                    sessionManager?.find(sha1)?.let { oldHandle ->
                        runCatching { sessionManager?.remove(oldHandle) }
                    }
                }

                updateState(state.id) { it.copy(status = TorrentDownloadState.Status.CONNECTING, error = null) }
                val source = TorrentSource(
                    title = current.title,
                    quality = "",
                    size = "",
                    magnet = current.magnet,
                    seeds = 0
                )
                val restarted = startDownload(
                    context = context,
                    source = source,
                    title = current.title,
                    isSequential = true,
                    isStream = true
                )
                if (restarted == null) {
                    updateState(state.id) {
                        it.copy(status = TorrentDownloadState.Status.ERROR, error = "Stream recovery failed")
                    }
                }
            } catch (error: Exception) {
                updateState(state.id) {
                    it.copy(status = TorrentDownloadState.Status.ERROR, error = error.message ?: "Stream recovery failed")
                }
            } finally {
                recoveringStreams.remove(state.id)
            }
        }
    }

    @Synchronized
    fun startDownload(
        context: Context,
        source: TorrentSource,
        title: String,
        isSequential: Boolean = false,
        isStream: Boolean = false
    ): String? {
        initialize(context)
        val sm = sessionManager ?: return null
        val saveDir = if (isStream) getStreamCacheDir(context) else getDownloadDir(context)
        val appPrefs = com.example.ymediaplayer.data.AppPreferences(context)
        if (!isStream && appPrefs.isWifiOnlyDownloadEnabled() && !isConnectedToWifi(context)) {
            com.example.ymediaplayer.ui.AppToast.showLong(
                context,
                "Connect to Wi-Fi to start this download, or disable Wi-Fi Only in settings"
            )
            return null
        }

        startProgressTicker()
        return try {
            val hashMatch = Regex("xt=urn:btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE).find(source.magnet)
            val rawHash = hashMatch?.groupValues?.getOrNull(1)?.lowercase() ?: return null
            val infoHash = normalizeInfoHash(rawHash) ?: return null

            val existing = _downloads.value[infoHash]
            if (isStream && existing != null && !existing.isStream) {
                val selected = getTargetFileDetails(infoHash)?.index ?: getSelectedFileIndex(infoHash)
                if (existing.conflictsWithFile(source.fileIndex, selected)) return null
                if (existing.status == TorrentDownloadState.Status.ERROR) return null
                if (existing.status == TorrentDownloadState.Status.PAUSED) resume(infoHash)
                return infoHash
            }
            source.fileIndex?.let { selectedFileIndices[infoHash] = it }
            if (!isStream) {
                previewModeHashes.remove(infoHash)
                if (_downloads.value[infoHash]?.isStream == true) {
                    val savedFileIdx = selectedFileIndices[infoHash]
                    val savedTargetEp = targetEpisodes[infoHash]
                    cleanupStream(context, infoHash)
                    if (savedFileIdx != null) selectedFileIndices[infoHash] = savedFileIdx
                    if (savedTargetEp != null) targetEpisodes[infoHash] = savedTargetEp
                }
            }

            val effectiveSequential = isSequential || isStream
            val initialState = TorrentDownloadState(
                id = infoHash,
                title = title,
                magnet = source.magnet,
                isSequential = effectiveSequential,
                isStream = isStream,
                status = if (isStream) TorrentDownloadState.Status.STREAMING else TorrentDownloadState.Status.CONNECTING
            )
            _downloads.update { it + (infoHash to initialState) }

            val flags = if (effectiveSequential) TorrentFlags.SEQUENTIAL_DOWNLOAD else TorrentFlags.AUTO_MANAGED

            // Enrich magnet with extra trackers if not present
            var enrichedMagnet = source.magnet
            val trackers = com.example.ymediaplayer.mycinema.data.TorrentScraperClient.EXTRA_TRACKERS
            trackers.forEach { tr ->
                val encoded = java.net.URLEncoder.encode(tr, "UTF-8")
                if (!enrichedMagnet.contains(encoded) && !enrichedMagnet.contains(tr)) {
                    enrichedMagnet += "&tr=$encoded"
                }
            }

            val sha1 = Sha1Hash.parseHex(infoHash)
            val existingHandle = sm.find(sha1)
            if (existingHandle == null || !existingHandle.isValid) {
                sm.download(enrichedMagnet, saveDir, flags)
            } else {
                try { existingHandle.resume() } catch (_: Exception) {}
            }

            val handle = sm.find(sha1)
            if (handle != null && handle.isValid) {
                try { handle.resume() } catch (_: Exception) {}
                if (effectiveSequential) {
                    handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                } else {
                    handle.unsetFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                }
                trackers.forEach { tr ->
                    try { handle.addTracker(AnnounceEntry(tr)) } catch (_: Exception) {}
                }
                if (handle.torrentFile() != null) {
                    applyTorrentFilePriorities(handle, isStream)
                }
            }

            infoHash
        } catch (e: Exception) {
            android.util.Log.e("TorrentEngine", "Error starting download: ${e.message}")
            null
        }
    }

    fun updateProgressTicks() {
        updateProgressTicksInternal()
    }

    @Synchronized
    private fun updateProgressTicksInternal(): Boolean {
        val sm = sessionManager ?: return false
        val currentMap = _downloads.value
        var hasActive = false

        for ((hash, state) in currentMap) {
            if (state.status == TorrentDownloadState.Status.FINISHED ||
                state.status == TorrentDownloadState.Status.ERROR ||
                state.status == TorrentDownloadState.Status.PAUSED
            ) {
                continue
            }
            hasActive = true
            try {
                val sha1 = Sha1Hash.parseHex(hash)
                val handle = sm.find(sha1) ?: continue
                if (!handle.isValid) continue

                val status = handle.status()
                val speed = status.downloadPayloadRate().toLong()
                val downloaded = status.totalDone()
                val total = if (state.isStream) {
                    getMainFileSize(hash)?.takeIf { it > 0L } ?: status.totalWanted()
                } else {
                    status.totalWanted()
                }
                val isComplete = if (state.isStream) {
                    status.progress() >= 0.999f && (getMainFilePieceRange(handle)?.let { isRangeComplete(handle, it) } ?: true)
                } else {
                    status.progress() >= 1f
                }
                val progress = if (isComplete) {
                    1f
                } else if (state.isStream && total > 0L) {
                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 0.99f)
                } else {
                    status.progress()
                }
                val connectedPeers = maxOf(status.numSeeds(), status.numPeers(), status.numConnections())
                val totalSwarm = maxOf(connectedPeers, status.listSeeds(), status.listPeers())
                val seeds = if (connectedPeers > 0) connectedPeers else totalSwarm

                val newStatus = if (isComplete) {
                    TorrentDownloadState.Status.FINISHED
                } else if (state.isSequential || state.isStream) {
                    TorrentDownloadState.Status.STREAMING
                } else {
                    TorrentDownloadState.Status.DOWNLOADING
                }

                updateState(hash) { latest ->
                    // A native alert or UI action may have paused, finished or
                    // cancelled this transfer while its native status was read.
                    if (latest != state) latest else state.copy(
                        progress = progress,
                        downloadSpeed = speed,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        seeds = seeds,
                        status = newStatus
                    )
                }
            } catch (_: Exception) {}
        }
        return hasActive
    }

    @Synchronized
    fun pause(hash: String) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: return
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1)
            handle?.pause()
            updateState(cleanHash) { it.copy(status = TorrentDownloadState.Status.PAUSED) }
        } catch (_: Throwable) {}
    }

    @Synchronized
    fun resume(hash: String) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: return
            val state = _downloads.value[cleanHash] ?: return
            val context = com.example.ymediaplayer.YMediaApplication.instance
            if (!state.isStream && com.example.ymediaplayer.data.AppPreferences(context).isWifiOnlyDownloadEnabled() &&
                !isConnectedToWifi(context)) return
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1)
            handle?.resume()
            updateState(cleanHash) {
                it.copy(status = if (it.isStream || it.isSequential) TorrentDownloadState.Status.STREAMING
                else TorrentDownloadState.Status.DOWNLOADING)
            }
        } catch (_: Throwable) {}
    }

    @Synchronized
    fun retryDownload(context: Context, hash: String) {
        val id = normalizeInfoHash(hash) ?: return
        val state = _downloads.value[id] ?: return
        if (state.isStream || state.status != TorrentDownloadState.Status.ERROR) return
        val prefs = com.example.ymediaplayer.data.AppPreferences(context)
        if (prefs.isWifiOnlyDownloadEnabled() && !isConnectedToWifi(context)) {
            updateState(id) { it.copy(error = "Connect to Wi-Fi to retry this download") }
            return
        }

        try {
            val handle = sessionManager?.find(Sha1Hash.parseHex(id))
            if (handle != null && handle.isValid) {
                updateState(id) { it.copy(status = TorrentDownloadState.Status.CONNECTING, error = null) }
                handle.swig().clear_error()
                handle.resume()
                startProgressTicker()
            } else {
                val source = TorrentSource(title = state.title, quality = "", size = "", magnet = state.magnet, seeds = 0)
                if (startDownload(context, source, state.title, isSequential = state.isSequential) == null) {
                    _downloads.update { it + (id to state.copy(error = "Could not restart this download")) }
                }
            }
        } catch (_: Exception) {
            updateState(id) { it.copy(status = TorrentDownloadState.Status.ERROR, error = "Could not restart this download") }
        }
    }

    fun setSequential(hash: String, sequential: Boolean) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: return
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1)
            if (handle != null && handle.isValid) {
                if (sequential) {
                    handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                } else {
                    handle.unsetFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                }
                updateState(cleanHash) { it.copy(isSequential = sequential) }
            }
        } catch (_: Throwable) {}
    }

    fun cancel(hash: String) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: hash.lowercase().trim()
            previewModeHashes.remove(cleanHash)
            selectedFileIndices.remove(cleanHash)
            targetEpisodes.remove(cleanHash)
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1)
            if (handle != null) {
                sessionManager?.remove(handle)
            }
            _downloads.update { it - cleanHash }
        } catch (_: Throwable) {}
    }

    private fun sanitizePath(context: Context, relPath: String): String? {
        return try {
            val streamDir = getStreamCacheDir(context).canonicalFile
            val streamTarget = File(streamDir, relPath).canonicalFile
            if (isWithinDirectory(streamDir, streamTarget) && streamTarget.exists()) {
                return streamTarget.absolutePath
            }

            val baseDir = getDownloadDir(context).canonicalFile
            val target = File(baseDir, relPath).canonicalFile
            if (isWithinDirectory(baseDir, target) && target.exists()) {
                target.absolutePath
            } else if (isWithinDirectory(streamDir, streamTarget)) {
                streamTarget.absolutePath
            } else if (isWithinDirectory(baseDir, target)) {
                target.absolutePath
            } else {
                android.util.Log.e("TorrentEngine", "Path traversal blocked: $relPath")
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getFilePath(context: Context, hash: String): String? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        testStreamGateway?.getController(context, cleanHash)?.filePath?.let { return it }
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Throwable) { return null }
        val handle = try { sessionManager?.find(sha1) } catch (_: Throwable) { null } ?: return null
        if (!handle.isValid) return null
        val torrentFile = try { handle.torrentFile() } catch (_: Throwable) { null } ?: return null
        val files = try { torrentFile.files() } catch (_: Throwable) { null } ?: return null
        if (files.numFiles() > 0) {
            val targetIdx = resolveTargetFileIndex(cleanHash, files)
            val relPath = try { files.filePath(if (targetIdx >= 0) targetIdx else 0) } catch (_: Throwable) { null } ?: return null
            val isStream = _downloads.value[cleanHash]?.isStream ?: false
            val nativeSaveDir = try { handle.savePath().takeIf { it.isNotBlank() }?.let { File(it) } } catch (_: Throwable) { null }
            val primaryDir = if (isStream) getStreamCacheDir(context) else getDownloadDir(context)
            val secondaryDir = if (isStream) getDownloadDir(context) else getStreamCacheDir(context)

            if (nativeSaveDir != null) {
                val nativeFile = File(nativeSaveDir, relPath)
                if (nativeFile.exists()) {
                    return nativeFile.absolutePath
                }
            }

            val primaryFile = File(primaryDir, relPath)
            if (primaryFile.exists()) {
                return primaryFile.absolutePath
            }
            if (!isStream) {
                val secondaryFile = File(secondaryDir, relPath)
                if (secondaryFile.exists()) {
                    return secondaryFile.absolutePath
                }
            }

            // Recursive walk to find the file if libtorrent created a nested subfolder structure
            val simpleName = File(relPath).name
            try {
                val searchRoots = buildList {
                    if (nativeSaveDir != null) add(nativeSaveDir)
                    add(primaryDir)
                    if (!isStream) add(secondaryDir)
                }.distinctBy { it.canonicalPath }
                for (root in searchRoots) {
                    val found = root.walkTopDown().firstOrNull { it.isFile && it.name == simpleName }
                    if (found != null && found.exists()) {
                        return found.absolutePath
                    }
                }
            } catch (_: Exception) {}

            // Check legacy storage locations only for non-streaming offline downloads
            if (!isStream) {
                val legacyDirs = listOfNotNull(
                    getLegacyDownloadDir(context),
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.let { File(it, "MYCinema") },
                    File(context.filesDir, "MYCinema"),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)?.let { File(it, "AllRounderPlayer") }
                )
                for (legacyDir in legacyDirs) {
                    if (legacyDir.exists()) {
                        val legRel = File(legacyDir, relPath)
                        if (legRel.exists()) return legRel.absolutePath
                        val legFlat = File(legacyDir, simpleName)
                        if (legFlat.exists()) return legFlat.absolutePath
                        try {
                            val legFound = legacyDir.walkTopDown().firstOrNull { it.isFile && it.name == simpleName }
                            if (legFound != null && legFound.exists()) return legFound.absolutePath
                        } catch (_: Exception) {}
                    }
                }
            }

            return (nativeSaveDir?.let { File(it, relPath) } ?: primaryFile).absolutePath
        }
        return null
    }

    fun getDownloadedBytes(hash: String): Long {
        return try {
            val cleanHash = normalizeInfoHash(hash) ?: return 0L
            resolveStreamController(null, cleanHash)?.downloadedBytes ?: 0L
        } catch (_: Exception) { 0L }
    }

    fun getTotalWantedBytes(hash: String): Long {
        return try {
            val cleanHash = normalizeInfoHash(hash) ?: return 0L
            resolveStreamController(null, cleanHash)?.totalWantedBytes ?: 0L
        } catch (_: Exception) { 0L }
    }

    fun getRequiredBufferBytes(hash: String): Long {
        val cleanHash = normalizeInfoHash(hash) ?: return DEFAULT_STREAM_BUFFER_BYTES
        val targetCap = if (previewModeHashes.contains(cleanHash)) PREVIEW_BUFFER_BYTES else DEFAULT_STREAM_BUFFER_BYTES
        val fileSize = getMainFileSize(cleanHash)?.takeIf { it > 0L }
        val totalReference = fileSize ?: getTotalWantedBytes(cleanHash)
        if (totalReference <= 0L) return targetCap
        return if (totalReference < 50 * 1024 * 1024L) {
            minOf(targetCap, maxOf(2 * 1024 * 1024L, totalReference / 5))
        } else {
            targetCap
        }
    }

    fun isStreamTorrent(hash: String): Boolean {
        val cleanHash = normalizeInfoHash(hash) ?: hash.lowercase().trim()
        return _downloads.value[cleanHash]?.isStream == true
    }

    fun getPieceForFileOffset(hash: String, fileOffset: Long): Int? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        val ctrl = resolveStreamController(null, cleanHash) ?: return null
        if (ctrl.pieceLength <= 0L || ctrl.numPieces <= 0) return null
        val safeFileOffset = if (ctrl.fileSize > 0L) {
            fileOffset.coerceIn(0L, ctrl.fileSize - 1L)
        } else {
            fileOffset.coerceAtLeast(0L)
        }
        val torrentOffset = ctrl.baseOffset + safeFileOffset
        val pieceIndex = (torrentOffset / ctrl.pieceLength).toInt()
        return pieceIndex.coerceIn(ctrl.firstPiece, ctrl.lastPiece)
    }

    fun isPieceDownloaded(hash: String, pieceIndex: Int): Boolean {
        val cleanHash = normalizeInfoHash(hash) ?: return false
        val ctrl = resolveStreamController(null, cleanHash) ?: return false
        return ctrl.havePiece(pieceIndex)
    }

    fun prioritizeStreamPiece(hash: String, currentPiece: Int, isSeek: Boolean = false) {
        val cleanHash = normalizeInfoHash(hash) ?: return
        val ctrl = resolveStreamController(null, cleanHash) ?: return
        val clampedPiece = currentPiece.coerceIn(ctrl.firstPiece, ctrl.lastPiece)

        try {
            // Clear stale deadlines when seeking inside the playback body (without wiping head during EOF moov probe)
            if (isSeek && clampedPiece < ctrl.lastPiece - 8) {
                ctrl.clearPieceDeadlines()
            }

            // Immediate priority for current piece
            if (!ctrl.havePiece(clampedPiece)) {
                ctrl.setPiecePriorityValue(clampedPiece, PRIORITY_VALUE_TOP)
                ctrl.setPieceDeadline(clampedPiece, 200)
            }

            // High priority with ascending deadlines for the next 6 pieces strictly within target file bounds
            val immediateLimit = minOf(ctrl.lastPiece, clampedPiece + 6)
            for (p in (clampedPiece + 1)..immediateLimit) {
                if (!ctrl.havePiece(p)) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                    ctrl.setPieceDeadline(p, 350 + (p - clampedPiece) * 150)
                }
            }

            // Lookahead priority for the next 20 pieces strictly within target file bounds
            val lookaheadLimit = minOf(ctrl.lastPiece, clampedPiece + 25)
            for (p in (immediateLimit + 1)..lookaheadLimit) {
                if (!ctrl.havePiece(p)) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_SIX)
                    ctrl.setPieceDeadline(p, 1500 + (p - immediateLimit) * 200)
                }
            }
        } catch (_: Exception) {}
    }

    /**
     * Minimal piece prioritization used by screenshot preview sampling.
     * Fetches only the requested piece + up to 2 adjacent pieces so total preview
     * bandwidth remains small while allowing random seeks across the video file.
     */
    fun prioritizePreviewPiece(hash: String, currentPiece: Int) {
        val cleanHash = normalizeInfoHash(hash) ?: return
        val ctrl = resolveStreamController(null, cleanHash) ?: return
        val clampedPiece = currentPiece.coerceIn(ctrl.firstPiece, ctrl.lastPiece)
        try {
            val endPiece = minOf(ctrl.lastPiece, clampedPiece + 2)
            for (p in clampedPiece..endPiece) {
                if (!ctrl.havePiece(p)) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                    ctrl.setPieceDeadline(p, 150 + (p - clampedPiece) * 120)
                }
            }
        } catch (_: Exception) {}
    }

    fun getAvailableDownloadedBytesFrom(hash: String, fromOffset: Long): Long {
        val cleanHash = normalizeInfoHash(hash) ?: return 0L
        val ctrl = resolveStreamController(null, cleanHash) ?: return 0L
        if (ctrl.pieceLength <= 0L || ctrl.fileSize <= 0L) return 0L
        val safeFrom = fromOffset.coerceIn(0L, ctrl.fileSize)
        val torrentOffset = ctrl.baseOffset + safeFrom
        val startPiece = (torrentOffset / ctrl.pieceLength).toInt()
        if (startPiece > ctrl.lastPiece) return 0L

        var p = startPiece
        while (p <= ctrl.lastPiece) {
            if (!ctrl.havePiece(p)) break
            p++
        }

        if (p == startPiece) return 0L // current piece not downloaded

        val endTorrentOffset = p.toLong() * ctrl.pieceLength
        val endFileOffset = (endTorrentOffset - ctrl.baseOffset).coerceAtMost(ctrl.fileSize)
        return (endFileOffset - safeFrom).coerceAtLeast(0L)
    }

    fun prioritizeStreamHeadIfNeeded(hash: String, context: Context? = null) {
        val cleanHash = normalizeInfoHash(hash) ?: return
        val ctrl = resolveStreamController(context, cleanHash) ?: return
        if (ctrl.pieceLength <= 0L) return
        val required = getRequiredBufferBytes(cleanHash)
        val plan = computeStartupHeadPlan(
            firstPiece = ctrl.firstPiece,
            lastPiece = ctrl.lastPiece,
            baseOffset = ctrl.baseOffset,
            fileSize = ctrl.fileSize,
            pieceLength = ctrl.pieceLength,
            requiredBytes = required
        )
        try {
            ctrl.setSequential(true)
            for (p in plan.firstPiece..plan.startupEndPiece) {
                if (!ctrl.havePiece(p) && ctrl.piecePriorityValue(p) != PRIORITY_VALUE_TOP) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                    ctrl.setPieceDeadline(p, 500 + (p - plan.firstPiece) * 200)
                }
            }
            for (p in (plan.startupEndPiece + 1)..plan.lookaheadEndPiece) {
                if (!ctrl.havePiece(p) && ctrl.piecePriorityValue(p) == PRIORITY_VALUE_IGNORE) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_SIX)
                    ctrl.setPieceDeadline(p, 2000 + (p - plan.startupEndPiece) * 250)
                }
            }
            // Enforce MP4 tail moov priority if piece 0 already reached disk
            val path = ctrl.filePath ?: if (context != null) getFilePath(context, cleanHash) else null
            if (path != null && ctrl.fileSize > 0L) {
                val file = File(path)
                if (file.exists() && file.length() > 0L && ctrl.havePiece(plan.firstPiece)) {
                    when (val layout = detectMp4ContainerLayoutFromFile(file, ctrl.fileSize)) {
                        is Mp4ContainerLayout.MoovAfterMdat -> {
                            val moovStart = ((ctrl.baseOffset + layout.moovStartOffset) / ctrl.pieceLength)
                                .toInt()
                                .coerceIn(plan.firstPiece, plan.lastPiece)
                            val span = plan.lastPiece - moovStart + 1
                            val targets = if (span <= 24) {
                                (moovStart..plan.lastPiece).toList()
                            } else {
                                ((moovStart..minOf(plan.lastPiece, moovStart + 1)) +
                                    (maxOf(plan.firstPiece, plan.lastPiece - 4)..plan.lastPiece)).distinct()
                            }
                            targets.forEachIndexed { idx, p ->
                                if (!ctrl.havePiece(p) && ctrl.piecePriorityValue(p) != PRIORITY_VALUE_TOP) {
                                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                                    ctrl.setPieceDeadline(p, 800 + idx * 200)
                                }
                            }
                        }
                        else -> {}
                    }
                }
            }
        } catch (_: Exception) {}
    }

    fun isStreamBufferReady(context: Context, hash: String): Boolean {
        val cleanHash = normalizeInfoHash(hash) ?: return false
        val path = getFilePath(context, cleanHash) ?: return false
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) {
            android.util.Log.d("TorrentEngine", "isStreamBufferReady: file not ready on disk yet: $path")
            return false
        }

        val ctrl = resolveStreamController(context, cleanHash) ?: return false
        if (ctrl.pieceLength <= 0L) return false

        val required = getRequiredBufferBytes(cleanHash)
        val plan = computeStartupHeadPlan(
            firstPiece = ctrl.firstPiece,
            lastPiece = ctrl.lastPiece,
            baseOffset = ctrl.baseOffset,
            fileSize = ctrl.fileSize,
            pieceLength = ctrl.pieceLength,
            requiredBytes = required
        )

        // Check startup head pieces (only upgrade priority once; never spam sub-RTT deadlines on 250ms polls)
        for (p in plan.firstPiece..plan.startupEndPiece) {
            if (!ctrl.havePiece(p)) {
                if (ctrl.piecePriorityValue(p) != PRIORITY_VALUE_TOP) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                    ctrl.setPieceDeadline(p, 500 + (p - plan.firstPiece) * 200)
                }
                val done = ctrl.downloadedBytes
                android.util.Log.d("TorrentEngine", "isStreamBufferReady: waiting for head piece $p, done=$done/$required")
                return false
            }
        }

        val contiguousHeadBytes = getAvailableDownloadedBytesFrom(cleanHash, 0L)
        if (contiguousHeadBytes < plan.requiredHeadBytes) {
            android.util.Log.d("TorrentEngine", "isStreamBufferReady: buffer not ready yet ($contiguousHeadBytes / ${plan.requiredHeadBytes} contiguous)")
            return false
        }

        // For non-faststart MP4 files (ftyp + mdat + moov at EOF), wait for and top-prioritize the trailing moov atom
        // so ExoPlayer Mp4Extractor never times out seeking to EOF during prepare().
        if (ctrl.fileSize > 0L) {
            when (val layout = detectMp4ContainerLayoutFromFile(file, ctrl.fileSize)) {
                is Mp4ContainerLayout.MoovAtStart -> {
                    val moovCheckEnd = minOf(layout.moovEndOffset, 16L * 1024 * 1024)
                    if (moovCheckEnd > contiguousHeadBytes) {
                        val moovEndPiece = ((ctrl.baseOffset + moovCheckEnd - 1L) / ctrl.pieceLength)
                            .toInt()
                            .coerceIn(plan.firstPiece, plan.lastPiece)
                        for (p in (plan.startupEndPiece + 1)..moovEndPiece) {
                            if (!ctrl.havePiece(p)) {
                                if (ctrl.piecePriorityValue(p) != PRIORITY_VALUE_TOP) {
                                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                                    ctrl.setPieceDeadline(p, 600 + (p - plan.firstPiece) * 200)
                                }
                                return false
                            }
                        }
                    }
                }
                is Mp4ContainerLayout.MoovAfterMdat -> {
                    val moovStartPiece = ((ctrl.baseOffset + layout.moovStartOffset) / ctrl.pieceLength)
                        .toInt()
                        .coerceIn(plan.firstPiece, plan.lastPiece)
                    val span = plan.lastPiece - moovStartPiece + 1
                    val moovPieces = if (span <= 24) {
                        (moovStartPiece..plan.lastPiece).toList()
                    } else {
                        ((moovStartPiece..minOf(plan.lastPiece, moovStartPiece + 1)) +
                            (maxOf(plan.firstPiece, plan.lastPiece - 4)..plan.lastPiece)).distinct()
                    }
                    var missingMoov = false
                    moovPieces.forEachIndexed { idx, p ->
                        if (!ctrl.havePiece(p)) {
                            missingMoov = true
                            if (ctrl.piecePriorityValue(p) != PRIORITY_VALUE_TOP) {
                                ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                                ctrl.setPieceDeadline(p, 800 + idx * 200)
                            }
                        }
                    }
                    if (missingMoov) {
                        android.util.Log.d("TorrentEngine", "isStreamBufferReady: waiting for MP4 moov tail pieces $moovPieces")
                        return false
                    }
                }
                Mp4ContainerLayout.NotMp4OrUnknown -> {}
            }
        }

        android.util.Log.i("TorrentEngine", "isStreamBufferReady: READY! path=$path, head=$contiguousHeadBytes bytes, pieces=${plan.firstPiece}..${plan.startupEndPiece} verified")
        return true
    }

    fun getActiveTorrent(filePath: String): String? {
        if (filePath.isBlank()) return null
        val cleanPath = if (filePath.startsWith("file://")) {
            try { android.net.Uri.parse(filePath).path ?: filePath.removePrefix("file://") } catch (_: Exception) { filePath.removePrefix("file://") }
        } else filePath
        val targetFile = File(cleanPath)
        val targetName = targetFile.name.lowercase()
        val targetNorm = targetFile.absolutePath.replace("\\", "/").lowercase()

        for ((hash, state) in _downloads.value) {
            if (state.status == TorrentDownloadState.Status.FINISHED ||
                state.status == TorrentDownloadState.Status.ERROR
            ) continue
            val savePathNorm = state.savePath?.replace("\\", "/")?.lowercase()
            if (savePathNorm != null && (savePathNorm == targetNorm || targetNorm.endsWith(savePathNorm) || savePathNorm.endsWith(targetNorm))) {
                return hash
            }
            val sm = sessionManager ?: continue
            val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Throwable) { continue }
            val handle = try { sm.find(sha1) } catch (_: Throwable) { null } ?: continue
            if (!handle.isValid) continue
            val tf = try { handle.torrentFile() } catch (_: Throwable) { null } ?: continue
            val files = try { tf.files() } catch (_: Throwable) { null } ?: continue
            val count = try { files.numFiles() } catch (_: Throwable) { 0 }
            for (i in 0 until count) {
                val fName = try { File(files.filePath(i)).name.lowercase() } catch (_: Throwable) { "" }
                if (fName == targetName) {
                    return hash
                }
            }
        }
        return null
    }

    fun isPieceAvailable(hash: String, progressFraction: Double): Boolean {
        val cleanHash = normalizeInfoHash(hash) ?: return false
        val ctrl = resolveStreamController(null, cleanHash) ?: return false
        val numPieces = ctrl.lastPiece - ctrl.firstPiece + 1
        if (numPieces <= 0) return false
        val targetPiece = (ctrl.firstPiece + progressFraction.coerceIn(0.0, 1.0) * (numPieces - 1))
            .toInt()
            .coerceIn(ctrl.firstPiece, ctrl.lastPiece)
        return ctrl.havePiece(targetPiece)
    }

    /**
     * Maintains a ~4 minute / 24 MB sliding buffer window ahead of current playback position.
     * Immediate pieces use TOP_PRIORITY + tight deadlines while unreached far-ahead pieces stay IGNORE.
     */
    fun updateStreamSlidingWindow(hash: String, progressFraction: Double, totalDurationSec: Long = 6600L) {
        val cleanHash = normalizeInfoHash(hash) ?: return
        val state = _downloads.value[cleanHash]
        if (state?.status == TorrentDownloadState.Status.PAUSED) return
        val ctrl = resolveStreamController(null, cleanHash) ?: return
        val plan = computeSlidingWindowPlan(
            firstPiece = ctrl.firstPiece,
            lastPiece = ctrl.lastPiece,
            progressFraction = progressFraction,
            totalDurationSec = totalDurationSec,
            pieceLength = ctrl.pieceLength.coerceAtLeast(1L)
        )

        try {
            ctrl.setSequential(true)
            for (p in plan.targetPiece..plan.immediateEndPiece) {
                if (!ctrl.havePiece(p) && ctrl.piecePriorityValue(p) != PRIORITY_VALUE_TOP) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                    ctrl.setPieceDeadline(p, 400 + ((p - plan.targetPiece) * 150))
                }
            }
            for (p in (plan.immediateEndPiece + 1)..plan.windowEndPiece) {
                if (!ctrl.havePiece(p) && ctrl.piecePriorityValue(p) == PRIORITY_VALUE_IGNORE) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_SIX)
                    ctrl.setPieceDeadline(p, 1800 + ((p - plan.immediateEndPiece) * 200))
                }
            }
            if (state?.isStream != false) {
                val ignoreEnd = minOf(ctrl.lastPiece, plan.tailKeepStartPiece - 1)
                for (p in (plan.windowEndPiece + 1)..ignoreEnd) {
                    if (!ctrl.havePiece(p) && ctrl.piecePriorityValue(p) != PRIORITY_VALUE_IGNORE) {
                        ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_IGNORE)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    fun prioritizeStreamSeek(hash: String, progressFraction: Double, totalDurationSec: Long = 6600L) {
        val cleanHash = normalizeInfoHash(hash) ?: return
        val ctrl = resolveStreamController(null, cleanHash) ?: return
        val numPieces = ctrl.lastPiece - ctrl.firstPiece + 1
        if (numPieces <= 0) return

        val targetPiece = (ctrl.firstPiece + progressFraction.coerceIn(0.0, 1.0) * (numPieces - 1))
            .toInt()
            .coerceIn(ctrl.firstPiece, ctrl.lastPiece)
        try {
            ctrl.clearPieceDeadlines()
            ctrl.setSequential(true)

            // Immediate priority on seek target piece
            if (!ctrl.havePiece(targetPiece)) {
                ctrl.setPiecePriorityValue(targetPiece, PRIORITY_VALUE_TOP)
                ctrl.setPieceDeadline(targetPiece, 200)
            }

            // High priority with ascending deadlines on next 8 pieces
            val immediateLimit = minOf(ctrl.lastPiece, targetPiece + 8)
            for (p in (targetPiece + 1)..immediateLimit) {
                if (!ctrl.havePiece(p)) {
                    ctrl.setPiecePriorityValue(p, PRIORITY_VALUE_TOP)
                    ctrl.setPieceDeadline(p, 350 + (p - targetPiece) * 150)
                }
            }

            updateStreamSlidingWindow(cleanHash, progressFraction, totalDurationSec)
        } catch (_: Exception) {}
    }

    fun getMainFileSize(hash: String): Long? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        return resolveStreamController(null, cleanHash)?.fileSize
    }

    fun getPieceLength(hash: String): Long? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        val pl = resolveStreamController(null, cleanHash)?.pieceLength ?: return null
        return if (pl > 0L) pl else null
    }

    fun isSeekBufferReady(hash: String, progressFraction: Double): Boolean {
        return isPieceAvailable(hash, progressFraction)
    }

    fun getDownloadedRanges(
        hash: String,
        timeFraction: ((Long) -> Float)? = null
    ): List<ClosedFloatingPointRange<Float>> {
        val cleanHash = normalizeInfoHash(hash) ?: return emptyList()
        if (_downloads.value[cleanHash]?.status == TorrentDownloadState.Status.FINISHED) {
            return listOf(0f..1f)
        }
        val ctrl = resolveStreamController(null, cleanHash) ?: return emptyList()
        if (ctrl.fileSize <= 0L || ctrl.pieceLength <= 0L) return emptyList()
        fun fraction(piece: Int): Float {
            val offset = (piece * ctrl.pieceLength - ctrl.baseOffset).coerceIn(0L, ctrl.fileSize)
            return timeFraction?.invoke(offset) ?: (offset.toDouble() / ctrl.fileSize).toFloat()
        }
        val ranges = mutableListOf<ClosedFloatingPointRange<Float>>()
        var startPiece: Int? = null
        for (piece in ctrl.firstPiece..ctrl.lastPiece) {
            if (ctrl.havePiece(piece)) {
                if (startPiece == null) startPiece = piece
            } else if (startPiece != null) {
                val start = fraction(startPiece)
                val end = fraction(piece)
                if (start < end) ranges.add(start..end)
                startPiece = null
            }
        }
        if (startPiece != null) {
            val start = fraction(startPiece)
            if (start < 1f) ranges.add(start..1f)
        }
        return ranges
    }

    fun getDownloadSpeedFormatted(hash: String): String {
        return _downloads.value[hash]?.speedFormatted ?: "0 KB/s"
    }

    private fun updateState(hash: String, transform: (TorrentDownloadState) -> TorrentDownloadState) {
        _downloads.update { states ->
            val current = states[hash] ?: return@update states
            states + (hash to transform(current))
        }
    }

    internal fun isWithinDirectory(directory: File, target: File): Boolean =
        target.path.startsWith(directory.path + File.separator)
}
