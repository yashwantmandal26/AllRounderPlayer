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
    val height: Int = 0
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
                    val mapped = diskFolders.map { f ->
                        VideoFolder(
                            id = f.id,
                            name = f.name,
                            videos = f.videos.map { v ->
                                VideoItem(
                                    id = v.id,
                                    uri = Uri.parse(v.uriString),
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC, ${MediaStore.Video.Media._ID} DESC"

        try {
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndex(MediaStore.Video.Media._ID)
            if (idColumn < 0) return@use
            val nameColumn = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durationColumn = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeColumn = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
            val bucketIdColumn = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameColumn = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val dateAddedColumn = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val widthColumn = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightColumn = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val relativePathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH) else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = (if (nameColumn >= 0) cursor.getString(nameColumn) else null) ?: "Unknown"
                val duration = if (durationColumn >= 0) cursor.getLong(durationColumn) else 0L
                val size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L
                val bucketId = (if (bucketIdColumn >= 0) cursor.getString(bucketIdColumn) else null) ?: "0"
                val bucketName = (if (bucketNameColumn >= 0) cursor.getString(bucketNameColumn) else null) ?: "Unknown Folder"
                val dateAdded = if (dateAddedColumn >= 0) cursor.getLong(dateAddedColumn) else 0L
                val width = if (widthColumn >= 0) cursor.getInt(widthColumn) else 0
                val height = if (heightColumn >= 0) cursor.getInt(heightColumn) else 0
                val relativePath = if (relativePathColumn >= 0)
                    cursor.getString(relativePathColumn) ?: "" else ""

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
                        height = height
                    )
                )
            }
        }
        } catch (_: Exception) {
            return@withContext emptyList()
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
                        if (videos.none { it.uri.path == file.absolutePath || it.uri == fileUri }) {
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
                                    dateAdded = file.lastModified() / 1000L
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

        // Persist to disk cache atomically so next app open is fast without torn reads
        try {
            val diskFolders = folders.map { f ->
                DiskVideoFolder(
                    id = f.id,
                    name = f.name,
                    videos = f.videos.map { v ->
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
