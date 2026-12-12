package com.example.ymediaplayer.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.video.videoFrameOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Caches video frames extracted at three seconds, independently of system posters. */
class MediaStoreVideoFetcher(
    private val context: Context,
    private val uri: Uri
) : Fetcher {

    companion object {
        private val hasMigratedLegacyCache = java.util.concurrent.atomic.AtomicBoolean(false)
        private val sha256ThreadLocal = object : ThreadLocal<java.security.MessageDigest>() {
            override fun initialValue(): java.security.MessageDigest =
                java.security.MessageDigest.getInstance("SHA-256")
        }

        fun getThumbDirectory(context: Context): java.io.File {
            // Use filesDir so it is permanent and NEVER purged by Android OS background cleaner
            val dir = java.io.File(context.filesDir, "video_thumbs_permanent_v1")
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

        fun getCacheKey(uri: Uri): String {
            val digest = sha256ThreadLocal.get() ?: java.security.MessageDigest.getInstance("SHA-256")
            digest.reset()
            val bytes = digest.digest(uri.toString().toByteArray())
            val hex = "0123456789abcdef"
            return buildString(bytes.size * 2) {
                for (b in bytes) {
                    val v = b.toInt() and 0xff
                    append(hex[v ushr 4])
                    append(hex[v and 0x0f])
                }
            }
        }

        /**
         * Migrate legacy thumbnails from cacheDir to persistent filesDir so existing thumbnails are not lost.
         */
        fun migrateOldCacheIfNeeded(context: Context) {
            if (!hasMigratedLegacyCache.compareAndSet(false, true)) return
            try {
                val oldDir = java.io.File(context.cacheDir, "video_thumbs_frame3_v3")
                val newDir = getThumbDirectory(context)
                if (oldDir.exists() && oldDir.isDirectory) {
                    oldDir.listFiles()?.forEach { file ->
                        if (file.isFile && file.length() > 0) {
                            val dest = java.io.File(newDir, file.name)
                            if (!dest.exists()) {
                                file.copyTo(dest, overwrite = true)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {}
        }

        /**
         * Preloads only the first visible batch of thumbnails into Coil's single MemoryCache.
         */
        fun warmUpThumbnails(context: Context, uris: List<Uri>, limit: Int = 18) {
            if (uris.isEmpty()) return
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                migrateOldCacheIfNeeded(appContext)
                val thumbDir = getThumbDirectory(appContext)
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val imageLoader = coil3.SingletonImageLoader.get(appContext)
                val memCache = imageLoader.memoryCache ?: return@launch
                val targetUris = uris.take(limit)
                for (uri in targetUris) {
                    val memKey = coil3.memory.MemoryCache.Key("video-thumb-v4:$uri")
                    if (memCache[memKey] != null) continue
                    val key = getCacheKey(uri)
                    val file = java.io.File(thumbDir, "$key.webp")
                    if (file.exists() && file.length() > 0) {
                        try {
                            val bmp = android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts)
                            if (bmp != null && !bmp.isRecycled) {
                                memCache[memKey] = coil3.memory.MemoryCache.Value(bmp.asImage())
                            }
                        } catch (_: Throwable) {}
                    }
                }
            }
        }
    }

    override suspend fun fetch(): FetchResult? {
        val scheme = uri.scheme
        if (scheme != ContentResolver.SCHEME_CONTENT && scheme != ContentResolver.SCHEME_FILE) return null

        val cacheKey = getCacheKey(uri)
        val thumbDir = getThumbDirectory(context)
        val cacheFile = java.io.File(thumbDir, "$cacheKey.webp")
        val isTempDownload = com.example.ymediaplayer.data.ActiveDownloadScanner.hasActiveDownloadNaming(uri.lastPathSegment.orEmpty())

        // 1. DISK PATH: Check persistent WebP disk cache, return to Coil MemoryCache
        if (!isTempDownload && cacheFile.exists() && cacheFile.length() > 0) {
            try {
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val cachedBmp = android.graphics.BitmapFactory.decodeFile(cacheFile.absolutePath, opts)
                    ?: android.graphics.BitmapFactory.decodeFile(cacheFile.absolutePath)
                if (cachedBmp != null) {
                    return ImageFetchResult(
                        image = cachedBmp.asImage(),
                        isSampled = false,
                        dataSource = DataSource.DISK
                    )
                }
            } catch (_: Exception) {}
        }

        // 2. EXTRACTION:
        // Try hardware-accelerated MediaStore thumbnail on Android Q+ (1-2ms lookup)
        var bitmap: Bitmap? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                bitmap = context.contentResolver.loadThumbnail(uri, Size(360, 240), null)
            } catch (_: Throwable) {}
        }

        // Fallback to retriever extraction if native hardware thumbnail is unavailable
        if (bitmap == null) {
            try {
                bitmap = VideoThumbnailFrame.extract(context, uri)
            } catch (_: Throwable) {}
        }

        if (bitmap != null) {
            if (!isTempDownload) {
                try {
                    val tempFile = java.io.File(thumbDir, "${cacheKey}_tmp.webp")
                    java.io.FileOutputStream(tempFile).use { out ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 82, out)
                        } else {
                            @Suppress("DEPRECATION")
                            bitmap.compress(Bitmap.CompressFormat.WEBP, 82, out)
                        }
                    }
                    tempFile.renameTo(cacheFile)
                } catch (_: Exception) {}
            }

            return ImageFetchResult(
                image = bitmap.asImage(),
                isSampled = false,
                dataSource = DataSource.DISK
            )
        }

        return null
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (options.videoFrameOption == android.media.MediaMetadataRetriever.OPTION_CLOSEST) {
                return null
            }
            val scheme = data.scheme
            if (scheme == ContentResolver.SCHEME_CONTENT || scheme == ContentResolver.SCHEME_FILE) {
                val path = data.path ?: ""
                val fileName = path.substringAfterLast('/')
                val stripped = com.example.ymediaplayer.data.ActiveDownloadScanner.stripDownloadWrapper(fileName).first
                val strippedExt = stripped.substringAfterLast('.', "").lowercase()
                val isVideo = path.contains("/video/") ||
                    strippedExt in com.example.ymediaplayer.data.VideoRepository.SUPPORTED_VIDEO_EXTENSIONS ||
                    com.example.ymediaplayer.data.ActiveDownloadScanner.hasActiveDownloadNaming(fileName) ||
                    runCatching { options.context.contentResolver.getType(data)?.startsWith("video/") == true }.getOrDefault(false)

                if (isVideo) {
                    return MediaStoreVideoFetcher(options.context, data)
                }
            }
            return null
        }
    }
}
