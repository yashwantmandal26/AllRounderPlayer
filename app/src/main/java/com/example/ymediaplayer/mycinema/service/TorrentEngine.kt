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
            while (isActive) {
                try {
                    updateProgressTicks()
                } catch (_: Exception) {}
                delay(400)
            }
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
    fun isSparseUncompletedFile(file: java.io.File): Boolean {
        if (!file.exists() || !file.isFile) return true
        if (file.length() < 1024L) return true

        // Check if any matching .parts file exists in the directory
        val dir = file.parentFile
        if (dir != null && dir.exists()) {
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

    fun setTargetEpisode(hash: String, season: Int, episode: Int) {
        val cleanHash = normalizeInfoHash(hash) ?: return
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
        selectedFileIndices[cleanHash] = fileIndex
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Throwable) { return }
        val handle = sessionManager?.find(sha1) ?: return
        if (handle.isValid && handle.torrentFile() != null) {
            val isStream = _downloads.value[cleanHash]?.isStream ?: false
            applyTorrentFilePriorities(handle, isStream)
        }
    }

    fun getSelectedFileIndex(hash: String): Int? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        return selectedFileIndices[cleanHash]
    }

    fun getTargetVideoFileIndex(handle: TorrentHandle): Int {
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
        return findMainVideoFileIndex(files)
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
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Throwable) { return emptyList() }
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
        return list
    }

    fun getVideoFiles(hash: String): List<TorrentFileInfo> {
        return getTorrentFiles(hash).filter { it.isVideo }
    }

    data class PieceRange(val firstPiece: Int, val lastPiece: Int)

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
                // For live streaming, prioritize initial head pieces with ascending deadlines
                val headLimit = minOf(lastPiece, firstPiece + 12)
                for (i in firstPiece..headLimit) {
                    handle.piecePriority(i, Priority.TOP_PRIORITY)
                    try {
                        handle.setPieceDeadline(i, ((i - firstPiece) * 50).coerceAtLeast(0))
                    } catch (_: Exception) {}
                }
                for (i in (headLimit + 1)..lastPiece) {
                    handle.piecePriority(i, Priority.DEFAULT)
                }

                // High priority for tail pieces of the movie (MP4 moov atom / MKV cues index) so player can seek anywhere
                val tailStart = maxOf(headLimit + 1, lastPiece - 6)
                for (i in tailStart..lastPiece) {
                    handle.piecePriority(i, Priority.TOP_PRIORITY)
                    try {
                        handle.setPieceDeadline(i, 200)
                    } catch (_: Exception) {}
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

    fun getDownloadDir(context: Context): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val dir = if (publicDownloads != null && (publicDownloads.exists() || publicDownloads.mkdirs())) {
            File(publicDownloads, "AllRounderPlayer Downloads")
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "Downloads")
            File(baseDir, "AllRounderPlayer Downloads")
        }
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

    fun cleanupStream(context: Context, hash: String) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: hash.lowercase().trim()
            val state = _downloads.value[cleanHash]
            val filePath = state?.savePath ?: getFilePath(context, cleanHash)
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

    fun startStream(
        context: Context,
        source: TorrentSource,
        title: String
    ): String? {
        return startDownload(context, source, title, isSequential = true, isStream = true)
    }

    @Synchronized
    fun initialize(context: Context) {
        if (isInitialized) return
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
                    when (alert) {
                        is MetadataReceivedAlert -> {
                            try {
                                val handle = alert.handle()
                                val hash = handle.infoHash().toHex().lowercase()
                                val state = _downloads.value[hash]
                                val isStream = state?.isStream == true
                                val isSeq = state?.isSequential == true || isStream
                                if (isSeq) {
                                    handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                                }
                                com.example.ymediaplayer.mycinema.data.TorrentScraperClient.EXTRA_TRACKERS.forEach { tr ->
                                    try { handle.addTracker(AnnounceEntry(tr)) } catch (_: Exception) {}
                                }
                                applyTorrentFilePriorities(handle, isStream)
                                streamRecoveryAttempts.remove(hash)
                                updateState(hash) {
                                    if (it.status == TorrentDownloadState.Status.PAUSED) it
                                    else it.copy(status = TorrentDownloadState.Status.DOWNLOADING)
                                }
                            } catch (_: Exception) {}
                        }
                        is TorrentFinishedAlert -> {
                            val handle = alert.handle()
                            val hash = handle.infoHash().toHex().lowercase()
                            val torrentFile = handle.torrentFile()
                            val targetFile = if (torrentFile != null && torrentFile.numFiles() > 0) {
                                val mainIdx = getTargetVideoFileIndex(handle)
                                val relPath = torrentFile.files().filePath(if (mainIdx >= 0) mainIdx else 0)
                                sanitizePath(context, relPath)
                            } else null
                            if (targetFile != null) {
                                try {
                                    com.example.ymediaplayer.data.AppPreferences(context).markCinemaDownloadCompleted(targetFile)
                                    android.media.MediaScannerConnection.scanFile(
                                        context,
                                        arrayOf(targetFile),
                                        arrayOf("video/*"),
                                        null
                                    )
                                } catch (_: Exception) {}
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
                            val handle = alert.handle()
                            val hash = handle?.infoHash()?.toHex()?.lowercase() ?: return
                            val state = _downloads.value[hash]
                            if (state?.isStream == true) {
                                scheduleStreamRecovery(context.applicationContext, state, alert.message())
                            } else {
                                updateState(hash) {
                                    it.copy(status = TorrentDownloadState.Status.ERROR, error = alert.message())
                                }
                            }
                        }
                        else -> {}
                    }
                }
            })
            sm.start()
            try { sm.startDht() } catch (_: Exception) {}
            sessionManager = sm
            isInitialized = true
            startProgressTicker()
        } catch (e: Exception) {
            android.util.Log.e("TorrentEngine", "Failed to init SessionManager: ${e.message}")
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
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(context, "Connect to Wi-Fi to start this download, or disable Wi-Fi Only in settings", android.widget.Toast.LENGTH_LONG).show()
            }
            return null
        }

        startProgressTicker()
        return try {
            val hashMatch = Regex("xt=urn:btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE).find(source.magnet)
            val rawHash = hashMatch?.groupValues?.getOrNull(1)?.lowercase() ?: return null
            val infoHash = normalizeInfoHash(rawHash) ?: return null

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

            sm.download(enrichedMagnet, saveDir, flags)

            val sha1 = Sha1Hash.parseHex(infoHash)
            val handle = sm.find(sha1)
            if (handle != null && handle.isValid) {
                if (effectiveSequential) {
                    handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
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

    @Synchronized
    fun updateProgressTicks() {
        val sm = sessionManager ?: return
        val currentMap = _downloads.value

        for ((hash, state) in currentMap) {
            if (state.status == TorrentDownloadState.Status.FINISHED ||
                state.status == TorrentDownloadState.Status.ERROR ||
                state.status == TorrentDownloadState.Status.PAUSED
            ) {
                continue
            }
            try {
                val sha1 = Sha1Hash.parseHex(hash)
                val handle = sm.find(sha1) ?: continue
                if (!handle.isValid) continue

                val status = handle.status()
                val progress = status.progress()
                val speed = status.downloadPayloadRate().toLong()
                val downloaded = status.totalDone()
                val total = status.totalWanted()
                val connectedPeers = maxOf(status.numSeeds(), status.numPeers(), status.numConnections())
                val totalSwarm = maxOf(connectedPeers, status.listSeeds(), status.listPeers())
                val seeds = if (connectedPeers > 0) connectedPeers else totalSwarm

                val newStatus = if (progress >= 1f) {
                    TorrentDownloadState.Status.FINISHED
                } else if (state.isSequential) {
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
    }

    @Synchronized
    fun pause(hash: String) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: return
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1)
            handle?.pause()
            updateState(cleanHash) { it.copy(status = TorrentDownloadState.Status.PAUSED) }
        } catch (_: Exception) {}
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
        } catch (_: Exception) {}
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
        } catch (_: Exception) {}
    }

    fun cancel(hash: String) {
        try {
            val cleanHash = normalizeInfoHash(hash) ?: hash.lowercase().trim()
            selectedFileIndices.remove(cleanHash)
            targetEpisodes.remove(cleanHash)
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1)
            if (handle != null) {
                sessionManager?.remove(handle)
            }
            _downloads.update { it - cleanHash }
        } catch (_: Exception) {}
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
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Exception) { return null }
        val handle = sessionManager?.find(sha1) ?: return null
        val torrentFile = handle.torrentFile() ?: return null
        val files = torrentFile.files() ?: return null
        if (files.numFiles() > 0) {
            val targetIdx = resolveTargetFileIndex(cleanHash, files)
            val relPath = files.filePath(if (targetIdx >= 0) targetIdx else 0)
            val isStream = _downloads.value[cleanHash]?.isStream ?: false
            val primaryDir = if (isStream) getStreamCacheDir(context) else getDownloadDir(context)
            val secondaryDir = if (isStream) getDownloadDir(context) else getStreamCacheDir(context)

            val primaryFile = File(primaryDir, relPath)
            if (primaryFile.exists()) {
                return primaryFile.absolutePath
            }
            val secondaryFile = File(secondaryDir, relPath)
            if (secondaryFile.exists()) {
                return secondaryFile.absolutePath
            }

            // Check flat filename directly in primary or secondary directories
            val simpleName = File(relPath).name
            val flatPrimary = File(primaryDir, simpleName)
            if (flatPrimary.exists()) {
                return flatPrimary.absolutePath
            }
            val flatSecondary = File(secondaryDir, simpleName)
            if (flatSecondary.exists()) {
                return flatSecondary.absolutePath
            }

            // Recursive walk to find the file if libtorrent created a nested subfolder structure
            try {
                val foundPrimary = primaryDir.walkTopDown().firstOrNull { it.isFile && it.name == simpleName }
                if (foundPrimary != null && foundPrimary.exists()) {
                    return foundPrimary.absolutePath
                }
                val foundSecondary = secondaryDir.walkTopDown().firstOrNull { it.isFile && it.name == simpleName }
                if (foundSecondary != null && foundSecondary.exists()) {
                    return foundSecondary.absolutePath
                }
            } catch (_: Exception) {}

            // Also check legacy storage locations for backward compatibility (e.g. Movies/MYCinema)
            val legacyDirs = listOfNotNull(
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

            return primaryFile.absolutePath
        }
        return null
    }

    fun getDownloadedBytes(hash: String): Long {
        return try {
            val cleanHash = normalizeInfoHash(hash) ?: return 0L
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1) ?: return 0L
            if (!handle.isValid) return 0L
            handle.status().totalDone()
        } catch (_: Exception) { 0L }
    }

    fun getTotalWantedBytes(hash: String): Long {
        return try {
            val cleanHash = normalizeInfoHash(hash) ?: return 0L
            val sha1 = Sha1Hash.parseHex(cleanHash)
            val handle = sessionManager?.find(sha1) ?: return 0L
            if (!handle.isValid) return 0L
            handle.status().totalWanted()
        } catch (_: Exception) { 0L }
    }

    fun getRequiredBufferBytes(hash: String): Long {
        val wanted = getTotalWantedBytes(hash)
        if (wanted <= 0) return DEFAULT_STREAM_BUFFER_BYTES
        return if (wanted < 50 * 1024 * 1024L) {
            minOf(DEFAULT_STREAM_BUFFER_BYTES, maxOf(2 * 1024 * 1024L, wanted / 5))
        } else {
            DEFAULT_STREAM_BUFFER_BYTES
        }
    }

    fun isStreamTorrent(hash: String): Boolean {
        val cleanHash = normalizeInfoHash(hash) ?: hash.lowercase().trim()
        return _downloads.value[cleanHash]?.isStream == true
    }

    fun getPieceForFileOffset(hash: String, fileOffset: Long): Int? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Exception) { return null }
        val handle = sessionManager?.find(sha1) ?: return null
        if (!handle.isValid) return null
        val tf = handle.torrentFile() ?: return null
        val files = tf.files() ?: return null
        val numFiles = files.numFiles()
        if (numFiles <= 0) return null
        val targetIdx = resolveTargetFileIndex(cleanHash, files)
        val fileIdx = if (targetIdx >= 0) targetIdx else 0
        val baseOffset = try { files.fileOffset(fileIdx) } catch (_: Exception) { 0L }
        val pieceLength = tf.pieceLength()
        if (pieceLength <= 0) return null
        val torrentOffset = baseOffset + fileOffset
        val pieceIndex = (torrentOffset / pieceLength).toInt()
        val numPieces = tf.numPieces()
        return pieceIndex.coerceIn(0, numPieces - 1)
    }

    fun isPieceDownloaded(hash: String, pieceIndex: Int): Boolean {
        val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { return false }
        val handle = sessionManager?.find(sha1) ?: return false
        if (!handle.isValid) return false
        return try { handle.havePiece(pieceIndex) } catch (_: Exception) { false }
    }

    fun prioritizeStreamPiece(hash: String, currentPiece: Int, isSeek: Boolean = false) {
        val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { return }
        val handle = sessionManager?.find(sha1) ?: return
        if (!handle.isValid) return
        val tf = handle.torrentFile() ?: return
        val numPieces = tf.numPieces()
        if (numPieces <= 0) return

        try {
            // When seeking to a new offset, clear stale deadlines from previous positions
            if (isSeek) {
                try {
                    handle.clearPieceDeadlines()
                } catch (_: Exception) {}
            }

            // Immediate priority for current piece
            if (!handle.havePiece(currentPiece)) {
                handle.piecePriority(currentPiece, Priority.TOP_PRIORITY)
                handle.setPieceDeadline(currentPiece, 0)
            }

            // High priority with ascending deadlines for the next 6 pieces
            val immediateLimit = minOf(numPieces - 1, currentPiece + 6)
            for (p in (currentPiece + 1)..immediateLimit) {
                if (!handle.havePiece(p)) {
                    handle.piecePriority(p, Priority.TOP_PRIORITY)
                    handle.setPieceDeadline(p, (p - currentPiece) * 50)
                }
            }

            // Lookahead priority for the next 20 pieces
            val lookaheadLimit = minOf(numPieces - 1, currentPiece + 25)
            for (p in (immediateLimit + 1)..lookaheadLimit) {
                if (!handle.havePiece(p)) {
                    handle.piecePriority(p, Priority.SIX)
                    handle.setPieceDeadline(p, (p - currentPiece) * 100)
                }
            }
        } catch (_: Exception) {}
    }

    fun getAvailableDownloadedBytesFrom(hash: String, fromOffset: Long): Long {
        val cleanHash = normalizeInfoHash(hash) ?: return 0L
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Exception) { return 0L }
        val handle = sessionManager?.find(sha1) ?: return 0L
        if (!handle.isValid) return 0L
        val tf = handle.torrentFile() ?: return 0L
        val files = tf.files() ?: return 0L
        val targetIdx = resolveTargetFileIndex(cleanHash, files)
        val fileIdx = if (targetIdx >= 0) targetIdx else 0
        val baseOffset = try { files.fileOffset(fileIdx) } catch (_: Exception) { 0L }
        val fileSize = files.fileSize(fileIdx)
        val pieceLength = tf.pieceLength()
        if (pieceLength <= 0) return 0L
        val torrentOffset = baseOffset + fromOffset
        val startPiece = (torrentOffset / pieceLength).toInt()
        val numPieces = tf.numPieces()

        var p = startPiece
        while (p < numPieces) {
            val hasPiece = try { handle.havePiece(p) } catch (_: Exception) { false }
            if (!hasPiece) break
            p++
        }

        if (p == startPiece) return 0L // current piece not downloaded

        val endTorrentOffset = p.toLong() * pieceLength
        val endFileOffset = (endTorrentOffset - baseOffset).coerceAtMost(fileSize)
        return (endFileOffset - fromOffset).coerceAtLeast(0L)
    }

    fun isStreamBufferReady(context: Context, hash: String): Boolean {
        val path = getFilePath(context, hash) ?: return false
        val file = File(path)
        if (!file.exists()) {
            android.util.Log.d("TorrentEngine", "isStreamBufferReady: file does not exist yet: $path")
            return false
        }

        val sm = sessionManager ?: return false
        val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { return false }
        val handle = sm.find(sha1) ?: return false
        if (!handle.isValid) return false

        val tf = handle.torrentFile() ?: return false
        val pieceLength = tf.pieceLength()
        if (pieceLength <= 0) return false

        val range = getMainFilePieceRange(handle) ?: return false
        val (firstPiece, lastPiece) = range

        val required = getRequiredBufferBytes(hash)
        // A single large piece can already contain enough data to start playback.
        // Requiring two pieces made torrents with 16 MB+ pieces wait well past the
        // configured 8 MB startup threshold even though the head was playable.
        val piecesNeeded = Math.ceil(required.toDouble() / pieceLength)
            .toInt()
            .coerceIn(1, 4)
        val requiredHeadLimit = minOf(lastPiece + 1, firstPiece + piecesNeeded)

        // ALL initial contiguous head pieces must be verified and downloaded!
        for (p in firstPiece until requiredHeadLimit) {
            val has = try { handle.havePiece(p) } catch (_: Exception) { false }
            if (!has) {
                val done = getDownloadedBytes(hash)
                android.util.Log.d("TorrentEngine", "isStreamBufferReady: waiting for head piece $p, done=$done/$required")
                return false
            }
        }

        val contiguousHeadBytes = getAvailableDownloadedBytesFrom(hash, 0L)
        val requiredHeadBytes = minOf(required, (requiredHeadLimit - firstPiece).toLong() * pieceLength)
        if (contiguousHeadBytes < requiredHeadBytes) {
            android.util.Log.d("TorrentEngine", "isStreamBufferReady: buffer not ready yet ($contiguousHeadBytes / $requiredHeadBytes contiguous)")
            return false
        }

        android.util.Log.i("TorrentEngine", "isStreamBufferReady: READY! path=$path, head=$contiguousHeadBytes bytes, pieces=$firstPiece..<$requiredHeadLimit verified")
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
            val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { continue }
            val handle = sm.find(sha1) ?: continue
            val tf = handle.torrentFile() ?: continue
            val files = tf.files()
            for (i in 0 until files.numFiles()) {
                val fName = File(files.filePath(i)).name.lowercase()
                if (fName == targetName) {
                    return hash
                }
            }
        }
        return null
    }

    fun isPieceAvailable(hash: String, progressFraction: Double): Boolean {
        val sm = sessionManager ?: return false
        val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { return false }
        val handle = sm.find(sha1) ?: return false
        if (!handle.isValid) return false
        val range = getMainFilePieceRange(handle) ?: return false
        val (firstPiece, lastPiece) = range
        val numPieces = lastPiece - firstPiece + 1
        if (numPieces <= 0) return false
        val targetPiece = (firstPiece + progressFraction * (numPieces - 1)).toInt().coerceIn(firstPiece, lastPiece)
        return try { handle.havePiece(targetPiece) } catch (_: Exception) { false }
    }

    /**
     * Maintains a ~3 minute sliding buffer window ahead of current playback position.
     * Pieces within the window are set to TOP_PRIORITY with sequential deadlines.
     */
    fun updateStreamSlidingWindow(hash: String, progressFraction: Double, totalDurationSec: Long = 6600L) {
        val sm = sessionManager ?: return
        val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { return }
        val handle = sm.find(sha1) ?: return
        if (!handle.isValid) return
        val range = getMainFilePieceRange(handle) ?: return
        val (firstPiece, lastPiece) = range
        val numPieces = lastPiece - firstPiece + 1
        if (numPieces <= 0) return

        val targetPiece = (firstPiece + progressFraction * (numPieces - 1)).toInt().coerceIn(firstPiece, lastPiece)
        val tailStart = maxOf(firstPiece, lastPiece - 2)

        // 3 minutes (180s) buffer window ahead of current playback position
        val duration = totalDurationSec.coerceAtLeast(3600L).toDouble()
        val windowRatio = 180.0 / duration
        val windowPieces = maxOf(10, minOf(50, (numPieces * windowRatio).toInt()))
        val windowEnd = minOf(tailStart, targetPiece + windowPieces)

        // Activate next 3 minutes of pieces
        for (p in targetPiece until windowEnd) {
            val isDownloaded = try { handle.havePiece(p) } catch (_: Exception) { false }
            if (!isDownloaded) {
                handle.piecePriority(p, Priority.TOP_PRIORITY)
                try {
                    handle.setPieceDeadline(p, ((p - targetPiece) * 100).coerceAtLeast(0))
                } catch (_: Exception) {}
            }
        }
    }

    fun prioritizeStreamSeek(hash: String, progressFraction: Double, totalDurationSec: Long = 6600L) {
        val sm = sessionManager ?: return
        val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { return }
        val handle = sm.find(sha1) ?: return
        if (!handle.isValid) return
        val range = getMainFilePieceRange(handle) ?: return
        val (firstPiece, lastPiece) = range
        val numPieces = lastPiece - firstPiece + 1
        if (numPieces <= 0) return

        val targetPiece = (firstPiece + progressFraction * (numPieces - 1)).toInt().coerceIn(firstPiece, lastPiece)
        try {
            handle.clearPieceDeadlines()
            handle.unsetFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)

            // Immediate priority on seek target piece
            if (!handle.havePiece(targetPiece)) {
                handle.piecePriority(targetPiece, Priority.TOP_PRIORITY)
                handle.setPieceDeadline(targetPiece, 0)
            }

            // High priority with ascending deadlines on next 8 pieces
            val immediateLimit = minOf(lastPiece, targetPiece + 8)
            for (p in (targetPiece + 1)..immediateLimit) {
                if (!handle.havePiece(p)) {
                    handle.piecePriority(p, Priority.TOP_PRIORITY)
                    handle.setPieceDeadline(p, (p - targetPiece) * 50)
                }
            }

            updateStreamSlidingWindow(hash, progressFraction, totalDurationSec)
        } catch (_: Exception) {}
    }

    fun getMainFileSize(hash: String): Long? {
        val cleanHash = normalizeInfoHash(hash) ?: return null
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Exception) { return null }
        val handle = sessionManager?.find(sha1) ?: return null
        if (!handle.isValid) return null
        val tf = handle.torrentFile() ?: return null
        val files = tf.files() ?: return null
        val numFiles = files.numFiles()
        if (numFiles <= 0) return null
        val targetIdx = resolveTargetFileIndex(cleanHash, files)
        val fileIdx = if (targetIdx >= 0) targetIdx else 0
        return try { files.fileSize(fileIdx) } catch (_: Exception) { null }
    }

    fun getPieceLength(hash: String): Long? {
        val sha1 = try { Sha1Hash.parseHex(hash) } catch (_: Exception) { return null }
        val handle = sessionManager?.find(sha1) ?: return null
        if (!handle.isValid) return null
        val tf = handle.torrentFile() ?: return null
        val pl = tf.pieceLength()
        return if (pl > 0) pl.toLong() else null
    }

    fun isSeekBufferReady(hash: String, progressFraction: Double): Boolean {
        return isPieceAvailable(hash, progressFraction)
    }

    fun getDownloadedRanges(hash: String): List<ClosedFloatingPointRange<Float>> {
        val cleanHash = normalizeInfoHash(hash) ?: return emptyList()
        val state = _downloads.value[cleanHash]
        if (state != null && (state.status == TorrentDownloadState.Status.FINISHED || state.progress >= 0.999f)) {
            return listOf(0f..1f)
        }
        val sm = sessionManager ?: return emptyList()
        val sha1 = try { Sha1Hash.parseHex(cleanHash) } catch (_: Exception) { return emptyList() }
        val handle = sm.find(sha1) ?: return emptyList()
        if (!handle.isValid) return emptyList()
        val range = getMainFilePieceRange(handle) ?: return emptyList()
        val (firstPiece, lastPiece) = range
        val totalMoviePieces = lastPiece - firstPiece + 1
        if (totalMoviePieces <= 0) return emptyList()

        val ranges = mutableListOf<ClosedFloatingPointRange<Float>>()
        var inRange = false
        var startPiece = firstPiece

        for (i in firstPiece..lastPiece) {
            val bit = try { handle.havePiece(i) } catch (_: Exception) { false }
            if (bit && !inRange) {
                inRange = true
                startPiece = i
            } else if (!bit && inRange) {
                inRange = false
                val startFrac = (startPiece - firstPiece).toFloat() / totalMoviePieces.toFloat()
                val endFrac = (i - firstPiece).toFloat() / totalMoviePieces.toFloat()
                ranges.add(startFrac..endFrac)
            }
        }
        if (inRange) {
            val startFrac = (startPiece - firstPiece).toFloat() / totalMoviePieces.toFloat()
            val endFrac = 1.0f
            ranges.add(startFrac..endFrac)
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
