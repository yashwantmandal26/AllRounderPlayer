package com.example.ymediaplayer.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

@Serializable
private data class DiskVideoItem(
    val id: Long,
    val uriString: String,
    val title: String,
    val duration: Long,
    val size: Long,
    val bucketId: String,
    val bucketName: String,
    val relativePath: String = "",
    val dateAdded: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
)

@Serializable
private data class DiskVideoFolder(
    val id: String,
    val name: String,
    val videos: List<DiskVideoItem>
)

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val duration: Long,
    val size: Long,
    val bucketId: String,
    val bucketName: String,
    val relativePath: String = "",   // e.g. "DCIM/Camera/"
    val dateAdded: Long = 0L,        // epoch seconds
    val width: Int = 0,
    val height: Int = 0,
    val isDownloading: Boolean = false,
    val filePath: String = ""
)

data class VideoFolder(
    val id: String,
    val name: String,
    val videos: List<VideoItem>
)

class VideoRepository(private val context: Context) {

    companion object {
        @Volatile
        private var memoryCachedFolders: List<VideoFolder>? = null
        @Volatile
        private var lastCacheTime: Long = 0L
        @Volatile
        private var lastMediaStoreVersion: String? = null
        private val diskCacheLoadLock = Any()

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        private val videoDimensionsCache = android.util.LruCache<String, Pair<Int, Int>>(512)

        fun getCachedVideoDimensions(uriString: String): Pair<Int, Int>? = videoDimensionsCache.get(uriString)

        @androidx.annotation.WorkerThread
        fun getVideoDimensions(uriString: String): Pair<Int, Int>? {
            videoDimensionsCache.get(uriString)?.let { return it }
            try {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    val path = if (uriString.startsWith("file://")) Uri.parse(uriString).path.orEmpty() else uriString
                    if (path.startsWith("/")) {
                        mmr.setDataSource(path)
                    } else {
                        mmr.setDataSource(com.example.ymediaplayer.YMediaApplication.instance, android.net.Uri.parse(uriString))
                    }
                    val w = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    val effW = if (rot == 90 || rot == 270) h else w
                    val effH = if (rot == 90 || rot == 270) w else h
                    if (effW > 0 && effH > 0) {
                        val pair = Pair(effW, effH)
                        videoDimensionsCache.put(uriString, pair)
                        return pair
                    }
                } finally {
                    try { mmr.release() } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
            return null
        }

        fun cacheVideoDimensions(uriString: String, width: Int, height: Int) {
            if (width > 0 && height > 0) {
                videoDimensionsCache.put(uriString, Pair(width, height))
            }
        }

        fun getMemoryCachedFolders(): List<VideoFolder>? = memoryCachedFolders

        private fun readMediaStoreVersion(context: Context): String? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.getVersion(context, MediaStore.VOLUME_EXTERNAL)
            } else {
                @Suppress("DEPRECATION")
                MediaStore.getVersion(context)
            }
        }.getOrNull()

        fun hasMediaStoreChanged(context: Context): Boolean {
            val recorded = lastMediaStoreVersion ?: return true
            val current = readMediaStoreVersion(context) ?: return true
            return recorded != current
        }

        fun invalidateCache() {
            memoryCachedFolders = null
            lastCacheTime = 0L
            lastMediaStoreVersion = null
        }

        val SUPPORTED_VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "ts",
            "m4v", "flv", "wmv", "3gp", "3g2", "mpg",
            "mpeg", "vob", "m2ts", "mts", "ogv", "asf",
            "rm", "rmvb", "divx", "f4v"
        )
    }

    /**
     * Fast synchronous disk-cache lookup (1-2ms) so UI displays folders instantly on app open without loading spinners.
     */
    fun getCachedFoldersSync(): List<VideoFolder>? {
        memoryCachedFolders?.let { return it }
        synchronized(diskCacheLoadLock) {
            memoryCachedFolders?.let { return it }
            try {
                val file = java.io.File(context.filesDir, "video_folders_cache.json")
                if (file.exists() && file.length() > 0) {
                    val raw = file.readText()
                    val diskFolders = json.decodeFromString<List<DiskVideoFolder>>(raw)
                    val mapped = diskFolders.mapNotNull { f ->
                        val validVideos = f.videos.mapNotNull { v ->
                            val parsedUri = Uri.parse(v.uriString)
                            if (parsedUri.scheme == "file") {
                                val p = parsedUri.path
                                if (p.isNullOrBlank() || !java.io.File(p).exists()) return@mapNotNull null
                            }
                            VideoItem(
                                id = v.id,
                                uri = parsedUri,
                                title = v.title,
                                duration = v.duration,
                                size = v.size,
                                bucketId = v.bucketId,
                                bucketName = v.bucketName,
                                relativePath = v.relativePath,
                                dateAdded = v.dateAdded,
                                width = v.width,
                                height = v.height
                            )
                        }
                        if (validVideos.isEmpty()) null
                        else VideoFolder(
                            id = f.id,
                            name = f.name,
                            videos = validVideos
                        )
                    }
                    if (mapped.isNotEmpty()) {
                        memoryCachedFolders = mapped
                        lastCacheTime = 0L
                        return mapped
                    }
                }
            } catch (_: Exception) {}
            return null
        }
    }

    suspend fun getCachedFolders(): List<VideoFolder>? =
        memoryCachedFolders ?: withContext(Dispatchers.IO) { getCachedFoldersSync() }

    fun getCachedFolderByIdSync(folderId: String): VideoFolder? {
        return getCachedFoldersSync()?.find { it.id == folderId }
    }

    suspend fun getFoldersWithVideos(forceRefresh: Boolean = false): List<VideoFolder> = withContext(Dispatchers.IO) {
        // Disk snapshots are only for the initial UI. Rehydrating one here would
        // reset its age after invalidateCache() and hide deletes/renames for 15s.
        val cached = memoryCachedFolders
        val now = System.currentTimeMillis()
        // Serve from memory if fresh within 15 seconds, unless explicitly invalidated
        if (!forceRefresh && cached != null && (now - lastCacheTime < 15_000L)) {
            return@withContext cached
        }
        val scanVersion = readMediaStoreVersion(context)

        val videos = mutableListOf<VideoItem>()
        val existingCanonicalPaths = HashSet<String>()
        val bucketIdByRelativePath = HashMap<String, Pair<String, String>>()

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
                add(MediaStore.MediaColumns.IS_PENDING)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC, ${MediaStore.Video.Media._ID} DESC"

        try {
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val queryArgs = android.os.Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                }
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    queryArgs,
                    null
                )
            }.getOrNull() ?: context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )
        } else {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )
        }
        cursor?.use { c ->
            val idColumn = c.getColumnIndex(MediaStore.Video.Media._ID)
            if (idColumn < 0) return@use
            val nameColumn = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durationColumn = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeColumn = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val bucketIdColumn = c.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameColumn = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val dateAddedColumn = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val widthColumn = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightColumn = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val dataColumn = c.getColumnIndex(MediaStore.Video.Media.DATA)
            val relativePathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH) else -1
            val pendingColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING) else -1

            while (c.moveToNext()) {
                val id = c.getLong(idColumn)
                val name = (if (nameColumn >= 0) c.getString(nameColumn) else null) ?: "Unknown"
                val duration = if (durationColumn >= 0) c.getLong(durationColumn) else 0L
                val size = if (sizeColumn >= 0) c.getLong(sizeColumn) else 0L
                val bucketId = (if (bucketIdColumn >= 0) c.getString(bucketIdColumn) else null) ?: "0"
                val bucketName = (if (bucketNameColumn >= 0) c.getString(bucketNameColumn) else null) ?: "Unknown Folder"
                val dateAdded = if (dateAddedColumn >= 0) c.getLong(dateAddedColumn) else 0L
                val width = if (widthColumn >= 0) c.getInt(widthColumn) else 0
                val height = if (heightColumn >= 0) c.getInt(heightColumn) else 0
                val dataPath = if (dataColumn >= 0) c.getString(dataColumn) ?: "" else ""
                val relativePath = if (relativePathColumn >= 0)
                    c.getString(relativePathColumn) ?: "" else ""
                val isPending = pendingColumn >= 0 && c.getInt(pendingColumn) == 1

                val isActivelyDownloading = isPending || (
                    dataPath.isNotBlank() && runCatching {
                        val f = java.io.File(dataPath)
                        f.exists() && ActiveDownloadScanner.isActiveDownloadFile(f)
                    }.getOrDefault(false)
                )
                if (!isActivelyDownloading && size <= 0L) continue

                if (dataPath.isNotBlank()) {
                    val canon = runCatching { java.io.File(dataPath).canonicalPath }.getOrDefault(dataPath)
                    existingCanonicalPaths.add(canon)
                }
                if (relativePath.isNotBlank()) {
                    bucketIdByRelativePath[relativePath.lowercase()] = bucketId to bucketName
                }

                val contentUri: Uri = ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    id
                )

                if (width > 0 && height > 0) {
                    videoDimensionsCache.put(contentUri.toString(), Pair(width, height))
                }

                videos.add(
                    VideoItem(
                        id = id,
                        uri = contentUri,
                        title = name,
                        duration = duration,
                        size = size,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        relativePath = relativePath,
                        dateAdded = dateAdded,
                        width = width,
                        height = height,
                        isDownloading = isActivelyDownloading,
                        filePath = dataPath
                    )
                )
            }
        }
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        // Also query MediaStore.Downloads (API 29+) including pending downloads in case MANAGE_EXTERNAL_STORAGE is absent
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val dlProj = arrayOf(
                    MediaStore.Downloads._ID,
                    MediaStore.Downloads.DISPLAY_NAME,
                    MediaStore.Downloads.SIZE,
                    MediaStore.Downloads.DATE_ADDED,
                    MediaStore.Downloads.DATA,
                    MediaStore.Downloads.RELATIVE_PATH,
                    MediaStore.MediaColumns.IS_PENDING
                )
                val dlCursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val args = android.os.Bundle().apply {
                        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
                        putString(
                            android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                            "${MediaStore.Downloads.DATE_ADDED} DESC"
                        )
                    }
                    context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlProj, args, null)
                } else {
                    context.contentResolver.query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        dlProj,
                        null,
                        null,
                        "${MediaStore.Downloads.DATE_ADDED} DESC"
                    )
                }
                dlCursor?.use { c ->
                    val idCol = c.getColumnIndex(MediaStore.Downloads._ID)
                    val nameCol = c.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                    val sizeCol = c.getColumnIndex(MediaStore.Downloads.SIZE)
                    val dateCol = c.getColumnIndex(MediaStore.Downloads.DATE_ADDED)
                    val dataCol = c.getColumnIndex(MediaStore.Downloads.DATA)
                    val relCol = c.getColumnIndex(MediaStore.Downloads.RELATIVE_PATH)
                    val pendCol = c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                    while (idCol >= 0 && c.moveToNext()) {
                        val id = c.getLong(idCol)
                        val name = (if (nameCol >= 0) c.getString(nameCol) else null) ?: continue
                        val size = if (sizeCol >= 0) c.getLong(sizeCol) else 0L
                        if (size <= 0L) continue
                        val (stripped, hadWrapper) = ActiveDownloadScanner.stripDownloadWrapper(name)
                        val ext = stripped.substringAfterLast('.', "").lowercase()
                        if (ext !in SUPPORTED_VIDEO_EXTENSIONS) continue

                        val dataPath = if (dataCol >= 0) c.getString(dataCol) ?: "" else ""
                        if (dataPath.isNotBlank()) {
                            val canon = runCatching { java.io.File(dataPath).canonicalPath }.getOrDefault(dataPath)
                            if (!existingCanonicalPaths.add(canon)) continue
                        }
                        val relPath = if (relCol >= 0) c.getString(relCol) ?: "Download/" else "Download/"
                        val isPending = pendCol >= 0 && c.getInt(pendCol) == 1
                        val dateAdded = (if (dateCol >= 0) c.getLong(dateCol) else 0L).takeIf { it > 0L }
                            ?: (System.currentTimeMillis() / 1000L)
                        val dlUri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                        val bucket = bucketIdByRelativePath[relPath.lowercase()]
                        val bucketId = bucket?.first ?: "downloads_live"
                        val bucketName = bucket?.second ?: "Download"
                        videos.add(
                            VideoItem(
                                id = id,
                                uri = dlUri,
                                title = stripped.substringBeforeLast('.').ifBlank { stripped },
                                duration = 0L,
                                size = size,
                                bucketId = bucketId,
                                bucketName = bucketName,
                                relativePath = relPath,
                                dateAdded = dateAdded,
                                isDownloading = isPending || hadWrapper,
                                filePath = dataPath
                            )
                        )
                    }
                }
            }
        }

        // Scan Download/ and Movies/ directly for in-progress browser downloads (`.crdownload`, `.part`, etc.)
        // and newly written videos before MediaStore indexes them.
        runCatching {
            val directDownloads = ActiveDownloadScanner.scanDownloadDirectories(
                existingCanonicalPaths = existingCanonicalPaths,
                bucketIdByRelativePath = bucketIdByRelativePath
            )
            for (item in directDownloads) {
                val p = item.filePath
                if (p.isNotBlank()) {
                    val canon = runCatching { java.io.File(p).canonicalPath }.getOrDefault(p)
                    existingCanonicalPaths.add(canon)
                }
                videos.add(item)
            }
        }

        // Also scan local MYCinema downloads folders
        try {
            val candidateDirs = listOfNotNull(
                context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES)?.let { java.io.File(it, "MYCinema") },
                com.example.ymediaplayer.mycinema.service.TorrentEngine.getDownloadDir(context),
                com.example.ymediaplayer.mycinema.service.TorrentEngine.getLegacyDownloadDir(context)
            ).distinctBy { it.absolutePath }
            for (cinemaDir in candidateDirs) {
                if (cinemaDir.exists() && cinemaDir.isDirectory) {
                    cinemaDir.walkTopDown().filter { file ->
                        val ext = file.extension.lowercase()
                        file.isFile && file.length() > 0 && ext in SUPPORTED_VIDEO_EXTENSIONS &&
                            !file.name.endsWith(".part", ignoreCase = true)
                    }.forEach { file ->
                        val fileUri = android.net.Uri.fromFile(file)
                        val canon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                        if (canon !in existingCanonicalPaths && videos.none { it.uri.path == file.absolutePath || it.uri == fileUri || it.filePath == file.absolutePath }) {
                            val duration = try {
                                val retriever = android.media.MediaMetadataRetriever()
                                try {
                                    retriever.setDataSource(file.absolutePath)
                                    val dStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                                    dStr?.toLongOrNull() ?: 0L
                                } finally {
                                    try { retriever.release() } catch (_: Exception) {}
                                }
                            } catch (_: Exception) { 0L }

                            val isActiveCinemaDl = com.example.ymediaplayer.mycinema.service.TorrentEngine.getActiveTorrent(file.absolutePath) != null ||
                                ActiveDownloadScanner.isActiveDownloadFile(file)
                            existingCanonicalPaths.add(canon)
                            videos.add(
                                VideoItem(
                                    id = file.absolutePath.hashCode().toLong(),
                                    uri = fileUri,
                                    title = file.nameWithoutExtension,
                                    duration = duration,
                                    size = file.length(),
                                    bucketId = "mycinema",
                                    bucketName = "MYCinema",
                                    relativePath = "Download/AllRounderPlayer/MyCinema/",
                                    dateAdded = file.lastModified() / 1000L,
                                    isDownloading = isActiveCinemaDl,
                                    filePath = file.absolutePath
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // Group by folder bucket ID
        val folders = videos.groupBy { it.bucketId }
            .map { (bucketId, videoList) ->
                VideoFolder(
                    id = bucketId,
                    name = videoList.first().bucketName,
                    videos = videoList
                )
            }
            .sortedBy { it.name }

        memoryCachedFolders = folders
        lastCacheTime = now
        lastMediaStoreVersion = scanVersion
        ActiveDownloadScanner.updateFingerprintSnapshot()

        // Persist to disk cache atomically so next app open is fast without torn reads
        try {
            val diskFolders = folders.mapNotNull { f ->
                val persistableVideos = f.videos.filterNot { it.isDownloading }
                if (persistableVideos.isEmpty()) return@mapNotNull null
                DiskVideoFolder(
                    id = f.id,
                    name = f.name,
                    videos = persistableVideos.map { v ->
                        DiskVideoItem(
                            id = v.id,
                            uriString = v.uri.toString(),
                            title = v.title,
                            duration = v.duration,
                            size = v.size,
                            bucketId = v.bucketId,
                            bucketName = v.bucketName,
                            relativePath = v.relativePath,
                            dateAdded = v.dateAdded,
                            width = v.width,
                            height = v.height
                        )
                    }
                )
            }
            val raw = json.encodeToString(diskFolders)
            val cacheFile = java.io.File(context.filesDir, "video_folders_cache.json")
            val tmpFile = java.io.File(context.filesDir, "video_folders_cache.json.tmp")
            tmpFile.writeText(raw)
            if (!tmpFile.renameTo(cacheFile)) {
                cacheFile.writeText(raw)
                tmpFile.delete()
            }
        } catch (_: Exception) {}

        folders
    }

    suspend fun getFolderById(folderId: String): VideoFolder? {
        val folders = getFoldersWithVideos(forceRefresh = false)
        return folders.find { it.id == folderId }
    }

    suspend fun getAllVideos(): List<VideoItem> {
        val folders = getFoldersWithVideos(forceRefresh = false)
        return folders.flatMap { it.videos }
    }
}
