package com.example.ymediaplayer.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.io.File
import java.io.FileInputStream

/**
 * Discovers active and newly-written video downloads (from browsers like Quetta/Chrome/Firefox,
 * download managers, or MediaStore pending writes) immediately on disk without waiting for
 * MediaStore indexing to complete.
 */
object ActiveDownloadScanner {

    val ACTIVE_DOWNLOAD_EXTENSIONS = setOf(
        "crdownload",
        "part",
        "download",
        "downloading",
        "tmp",
        "!ut",
        "!qb",
        "opdownload"
    )

    private val PENDING_PREFIX_REGEX = Regex("^\\.pending-\\d+-(.+)$")
    private const val ACTIVE_MODIFIED_WINDOW_MS = 20_000L
    private const val MIN_TEMP_PROBE_BYTES = 16L * 1024L

    private data class ProbedMeta(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val probedAtMs: Long,
        val fileLengthAtProbe: Long
    )

    private val metaCache = LruCache<String, ProbedMeta>(256)

    @Volatile
    private var lastDirFingerprint: String = ""

    fun hasActiveDownloadNaming(fileName: String): Boolean {
        if (fileName.isBlank()) return false
        if (PENDING_PREFIX_REGEX.matches(fileName)) return true
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in ACTIVE_DOWNLOAD_EXTENSIONS
    }

    /**
     * Strips browser temporary suffixes (e.g. `.crdownload`, `.part`) and Android MediaStore
     * `.pending-<ts>-` prefixes. Returns (cleanFileName, hadDownloadWrapper).
     */
    fun stripDownloadWrapper(fileName: String): Pair<String, Boolean> {
        var current = fileName.trim()
        var hadWrapper = false

        val pendingMatch = PENDING_PREFIX_REGEX.matchEntire(current)
        if (pendingMatch != null) {
            current = pendingMatch.groupValues[1]
            hadWrapper = true
        }

        // Strip up to 2 nested temp suffixes (e.g., movie.mkv.crdownload or movie.mkv.part)
        repeat(2) {
            val dotIdx = current.lastIndexOf('.')
            if (dotIdx > 0) {
                val ext = current.substring(dotIdx + 1).lowercase()
                if (ext in ACTIVE_DOWNLOAD_EXTENSIONS) {
                    current = current.substring(0, dotIdx)
                    hadWrapper = true
                }
            }
        }
        return current to hadWrapper
    }

    /**
     * Resolves a clean display title and inferred video extension if this file represents
     * a video or an actively downloading video (either via filename or magic header bytes).
     */
    fun classifyCandidateFile(file: File): Pair<String, String>? {
        if (!file.isFile) return null
        val size = file.length()
        if (size <= 0L) return null

        val name = file.name
        val (cleanName, hadWrapper) = stripDownloadWrapper(name)
        val cleanExt = cleanName.substringAfterLast('.', "").lowercase()

        if (cleanExt in VideoRepository.SUPPORTED_VIDEO_EXTENSIONS) {
            val displayTitle = cleanName.substringBeforeLast('.').ifBlank { cleanName }
            return displayTitle to cleanExt
        }

        // Handle unnamed browser temp files like "Unconfirmed 12345.crdownload" via magic bytes
        if (hadWrapper && size >= MIN_TEMP_PROBE_BYTES) {
            val detectedExt = detectVideoContainerByMagicBytes(file)
            if (detectedExt != null) {
                val displayTitle = cleanName.substringBeforeLast('.').ifBlank { cleanName }
                return displayTitle to detectedExt
            }
        }
        return null
    }

    fun detectVideoContainerByMagicBytes(file: File): String? {
        return runCatching {
            val buf = ByteArray(256)
            val read = FileInputStream(file).use { it.read(buf) }
            if (read < 12) return@runCatching null
            detectVideoContainerFromHeader(buf, read)
        }.getOrNull()
    }

    internal fun detectVideoContainerFromHeader(buf: ByteArray, length: Int): String? {
        if (length < 12) return null
        // Matroska / WebM EBML header: 1A 45 DF A3
        if (buf[0] == 0x1A.toByte() && buf[1] == 0x45.toByte() &&
            buf[2] == 0xDF.toByte() && buf[3] == 0xA3.toByte()
        ) {
            val ascii = String(buf, 0, minOf(length, 96), Charsets.ISO_8859_1).lowercase()
            return if (ascii.contains("webm")) "webm" else "mkv"
        }
        // MP4 / MOV / M4V / 3GP: "ftyp" at offset 4..7
        if (buf[4] == 'f'.code.toByte() && buf[5] == 't'.code.toByte() &&
            buf[6] == 'y'.code.toByte() && buf[7] == 'p'.code.toByte()
        ) {
            return "mp4"
        }
        // AVI: RIFF....AVI
        if (buf[0] == 'R'.code.toByte() && buf[1] == 'I'.code.toByte() &&
            buf[2] == 'F'.code.toByte() && buf[3] == 'F'.code.toByte() &&
            buf[8] == 'A'.code.toByte() && buf[9] == 'V'.code.toByte() &&
            buf[10] == 'I'.code.toByte() && buf[11] == ' '.code.toByte()
        ) {
            return "avi"
        }
        // FLV: FLV\x01
        if (buf[0] == 'F'.code.toByte() && buf[1] == 'L'.code.toByte() && buf[2] == 'V'.code.toByte()) {
            return "flv"
        }
        // MPEG-PS: 00 00 01 BA
        if (buf[0] == 0x00.toByte() && buf[1] == 0x00.toByte() &&
            buf[2] == 0x01.toByte() && buf[3] == 0xBA.toByte()
        ) {
            return "mpg"
        }
        // ASF / WMV: 30 26 B2 75 8E 66 CF 11
        if (buf[0] == 0x30.toByte() && buf[1] == 0x26.toByte() &&
            buf[2] == 0xB2.toByte() && buf[3] == 0x75.toByte() &&
            buf[4] == 0x8E.toByte() && buf[5] == 0x66.toByte() &&
            buf[6] == 0xCF.toByte() && buf[7] == 0x11.toByte()
        ) {
            return "wmv"
        }
        // MPEG-TS: sync byte 0x47 at 0 and 188
        if (length >= 189 && buf[0] == 0x47.toByte() && buf[188] == 0x47.toByte()) {
            return "ts"
        }
        return null
    }

    /**
     * Resolves either the original file (if present) or its finalized destination file if the
     * browser just completed the download and renamed `.crdownload` / `.part` / `.pending-*`.
     */
    fun resolveCurrentOrFinalizedFile(filePath: String): File {
        val original = File(filePath)
        if (original.exists()) return original
        val parent = original.parentFile ?: return original
        val (cleanName, hadWrapper) = stripDownloadWrapper(original.name)
        if (hadWrapper && cleanName.isNotBlank()) {
            val finalized = File(parent, cleanName)
            if (finalized.exists()) return finalized
        }
        return original
    }

    fun isRecentlyModified(file: File, nowMs: Long = System.currentTimeMillis()): Boolean {
        val mod = file.lastModified()
        return mod > 0L && (nowMs - mod) in 0L..ACTIVE_MODIFIED_WINDOW_MS
    }

    fun isActiveDownloadFile(file: File, nowMs: Long = System.currentTimeMillis()): Boolean {
        return hasActiveDownloadNaming(file.name) || isRecentlyModified(file, nowMs)
    }

    fun getPublicDownloadWatchDirs(): List<File> {
        val roots = buildList {
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull()?.let(::add)
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES) }.getOrNull()?.let(::add)
        }.filter { it.exists() && it.isDirectory }.distinctBy { it.absolutePath }

        val result = mutableListOf<File>()
        for (root in roots) {
            result += root
            runCatching {
                root.listFiles()?.forEach { child ->
                    if (child.isDirectory && !child.name.startsWith(".") &&
                        !child.name.equals("AllRounderPlayer", ignoreCase = true)
                    ) {
                        result += child
                    }
                }
            }
        }
        return result.distinctBy { it.absolutePath }
    }

    fun computeDownloadDirsFingerprint(): String {
        val sb = StringBuilder()
        val dirs = getPublicDownloadWatchDirs()
        for (dir in dirs) {
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            sb.append(dir.absolutePath).append(':').append(dir.lastModified()).append(';')
            for (f in children) {
                if (f.isFile) {
                    val name = f.name
                    if (hasActiveDownloadNaming(name) ||
                        name.substringAfterLast('.', "").lowercase() in VideoRepository.SUPPORTED_VIDEO_EXTENSIONS
                    ) {
                        sb.append(name).append('=').append(f.length()).append('@').append(f.lastModified()).append('|')
                    }
                }
            }
        }
        return sb.toString()
    }

    fun hasDownloadDirsChanged(): Boolean {
        val fp = computeDownloadDirsFingerprint()
        if (fp != lastDirFingerprint) {
            lastDirFingerprint = fp
            return true
        }
        return false
    }

    fun updateFingerprintSnapshot() {
        lastDirFingerprint = computeDownloadDirsFingerprint()
    }

    private fun extractMetaCached(file: File): ProbedMeta {
        val path = file.absolutePath
        val len = file.length()
        val now = System.currentTimeMillis()
        val cached = metaCache.get(path)
        if (cached != null) {
            val sameAndFresh = cached.durationMs > 0L && cached.width > 0
            val recentlyProbed = (now - cached.probedAtMs) < 8_000L && len - cached.fileLengthAtProbe < 512 * 1024L
            if (sameAndFresh || recentlyProbed) return cached
        }

        var durationMs = 0L
        var width = 0
        var height = 0

        // Probe via FileDescriptor so Android does not reject `.crdownload` / `.part` extensions
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                FileInputStream(file).use { fis ->
                    retriever.setDataSource(fis.fd)
                }
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                width = if (rot == 90 || rot == 270) rawH else rawW
                height = if (rot == 90 || rot == 270) rawW else rawH
            } finally {
                runCatching { retriever.release() }
            }
        }

        if (durationMs <= 0L || width <= 0) {
            runCatching {
                val extractor = MediaExtractor()
                try {
                    FileInputStream(file).use { fis ->
                        extractor.setDataSource(fis.fd)
                    }
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("video/")) {
                            if (width <= 0 && fmt.containsKey(MediaFormat.KEY_WIDTH)) {
                                width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                            }
                            if (height <= 0 && fmt.containsKey(MediaFormat.KEY_HEIGHT)) {
                                height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                            }
                            if (durationMs <= 0L && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                                durationMs = (fmt.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
                            }
                            break
                        }
                    }
                } finally {
                    runCatching { extractor.release() }
                }
            }
        }

        val result = ProbedMeta(durationMs, width, height, now, len)
        metaCache.put(path, result)
        return result
    }

    /**
     * Scans Download/ and Movies/ (up to depth 3) for actively downloading videos or newly written
     * videos not yet exposed by MediaStore.
     */
    fun scanDownloadDirectories(
        existingCanonicalPaths: Set<String>,
        bucketIdByRelativePath: Map<String, Pair<String, String>>
    ): List<VideoItem> {
        val now = System.currentTimeMillis()
        val rootDirs = buildList {
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull()?.let(::add)
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES) }.getOrNull()?.let(::add)
        }.filter { it.exists() && it.isDirectory }.distinctBy { it.absolutePath }

        if (rootDirs.isEmpty()) return emptyList()

        val extStorageRoot = runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrNull() ?: "/storage/emulated/0"
        val discovered = mutableListOf<VideoItem>()
        val seenPaths = HashSet<String>(existingCanonicalPaths)

        for (root in rootDirs) {
            val isMoviesRoot = root.name.equals(Environment.DIRECTORY_MOVIES, ignoreCase = true)
            val rootRelPrefix = if (isMoviesRoot) "${Environment.DIRECTORY_MOVIES}/" else "${Environment.DIRECTORY_DOWNLOADS}/"

            val queue = ArrayDeque<Pair<File, Int>>()
            queue.add(root to 0)
            while (queue.isNotEmpty()) {
                val (dir, depth) = queue.removeFirst()
                val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
                for (entry in children) {
                    val name = entry.name
                    if (entry.isDirectory) {
                        if (depth < 3 && !name.startsWith(".") &&
                            !name.equals("AllRounderPlayer", ignoreCase = true) &&
                            !name.equals("Android", ignoreCase = true)
                        ) {
                            queue.add(entry to (depth + 1))
                        }
                        continue
                    }

                    // Allow `.pending-<ts>-*` files even though they start with '.'
                    if (name.startsWith(".") && !PENDING_PREFIX_REGEX.matches(name)) continue
                    if (name.equals(".nomedia", ignoreCase = true)) continue

                    val canonical = runCatching { entry.canonicalPath }.getOrDefault(entry.absolutePath)
                    if (!seenPaths.add(canonical)) continue

                    val classified = classifyCandidateFile(entry) ?: continue
                    val (cleanTitle, _) = classified
                    val isDownloading = isActiveDownloadFile(entry, now)
                    val meta = extractMetaCached(entry)

                    val parentDir = entry.parentFile ?: root
                    val parentCanonical = runCatching { parentDir.canonicalPath }.getOrDefault(parentDir.absolutePath)
                    val relPath = if (parentCanonical.startsWith(extStorageRoot)) {
                        parentCanonical.removePrefix(extStorageRoot).trimStart('/') + "/"
                    } else {
                        rootRelPrefix
                    }

                    val existingBucket = bucketIdByRelativePath[relPath.lowercase()]
                    val bucketId = existingBucket?.first ?: parentCanonical.hashCode().toString()
                    val bucketName = existingBucket?.second ?: parentDir.name.ifBlank { "Download" }

                    // Stable ID based on stripped clean path so card key stays stable when `.crdownload` -> `.mkv`
                    val (cleanFileName, _) = stripDownloadWrapper(name)
                    val stablePathKey = File(parentDir, cleanFileName).absolutePath
                    val stableId = stablePathKey.hashCode().toLong()

                    val fileUri = Uri.fromFile(entry)
                    if (meta.width > 0 && meta.height > 0) {
                        VideoRepository.cacheVideoDimensions(fileUri.toString(), meta.width, meta.height)
                    }

                    val dateAddedSec = (entry.lastModified() / 1000L).takeIf { it > 0L } ?: (now / 1000L)

                    discovered.add(
                        VideoItem(
                            id = stableId,
                            uri = fileUri,
                            title = cleanTitle,
                            duration = meta.durationMs,
                            size = entry.length(),
                            bucketId = bucketId,
                            bucketName = bucketName,
                            relativePath = relPath,
                            dateAdded = dateAddedSec,
                            width = meta.width,
                            height = meta.height,
                            isDownloading = isDownloading,
                            filePath = entry.absolutePath
                        )
                    )
                }
            }
        }
        return discovered
    }
}

/**
 * Watches public Download and Movies directories for immediate file creation, modification,
 * and rename events (such as `.crdownload` / `.part` / direct writes) and notifies on main thread
 * with smart debouncing so home shelves update immediately without UI thrashing.
 */
class DownloadDirectoryWatcher(
    private val onDownloadFilesChanged: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val observers = mutableListOf<FileObserver>()
    @Volatile
    private var started = false
    @Volatile
    private var lastNotifyMs = 0L

    private val pendingNotifyRunnable = Runnable {
        lastNotifyMs = android.os.SystemClock.elapsedRealtime()
        onDownloadFilesChanged()
    }

    private fun scheduleNotify(immediate: Boolean) {
        mainHandler.removeCallbacks(pendingNotifyRunnable)
        val elapsedSinceLast = android.os.SystemClock.elapsedRealtime() - lastNotifyMs
        val delayMs = when {
            immediate && elapsedSinceLast >= 350L -> 80L
            immediate -> 250L
            else -> 950L
        }
        mainHandler.postDelayed(pendingNotifyRunnable, delayMs)
    }

    fun start() {
        if (started) return
        started = true
        val mask = FileObserver.CREATE or
            FileObserver.MOVED_TO or
            FileObserver.MOVED_FROM or
            FileObserver.CLOSE_WRITE or
            FileObserver.DELETE or
            FileObserver.MODIFY

        for (dir in ActiveDownloadScanner.getPublicDownloadWatchDirs()) {
            runCatching {
                val obs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    object : FileObserver(dir, mask) {
                        override fun onEvent(event: Int, path: String?) {
                            handleFsEvent(event, path)
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    object : FileObserver(dir.absolutePath, mask) {
                        override fun onEvent(event: Int, path: String?) {
                            handleFsEvent(event, path)
                        }
                    }
                }
                obs.startWatching()
                observers += obs
            }
        }
    }

    private fun handleFsEvent(event: Int, path: String?) {
        if (path == null) return
        if (path.startsWith(".") && !path.startsWith(".pending-")) return
        val stripped = ActiveDownloadScanner.stripDownloadWrapper(path).first
        val ext = stripped.substringAfterLast('.', "").lowercase()
        val isCandidate = ActiveDownloadScanner.hasActiveDownloadNaming(path) ||
            ext in VideoRepository.SUPPORTED_VIDEO_EXTENSIONS
        if (!isCandidate) return

        val immediate = (event and (FileObserver.CREATE or FileObserver.MOVED_TO or FileObserver.CLOSE_WRITE or FileObserver.DELETE)) != 0
        scheduleNotify(immediate)
    }

    fun stop() {
        started = false
        mainHandler.removeCallbacks(pendingNotifyRunnable)
        for (obs in observers) {
            runCatching { obs.stopWatching() }
        }
        observers.clear()
    }
}
