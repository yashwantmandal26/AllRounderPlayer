package com.example.ymediaplayer.data.online

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.ymediaplayer.data.MusicItem
import com.example.ymediaplayer.data.MusicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

enum class SongDownloadStatus {
    DOWNLOADING,
    COMPLETED,
    FAILED
}

data class SongDownloadState(
    val songUri: String,
    val title: String,
    val status: SongDownloadStatus,
    val progress: Float = 0f,
    val savedPath: String? = null,
    val errorMessage: String? = null
)

data class DownloadedSongMeta(
    val sourceUri: String,
    val fileName: String,
    val filePath: String,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val artworkPath: String
)

internal data class AudioDownloadFormat(
    val extension: String,
    val mimeType: String
)

/**
 * Downloads online tracks (JioSaavn / YouTube Music) into public
 * `Downloads/AllRounderPlayer/Offline Music` with scoped-storage fallback,
 * persists local artwork & track metadata, and updates offline library state.
 */
object OnlineMusicDownloader {
    private const val PREFS_NAME = "offline_music_downloads_v1"
    private const val KEY_RECORDS = "downloaded_records_json"
    private const val APP_FOLDER_NAME = "AllRounderPlayer"
    private const val OFFLINE_MUSIC_SUBFOLDER = "Offline Music"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _downloads = MutableStateFlow<Map<String, SongDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, SongDownloadState>> = _downloads.asStateFlow()

    private val _completedRevision = MutableStateFlow(0L)
    val completedRevision: StateFlow<Long> = _completedRevision.asStateFlow()

    internal val supportedOfflineExtensions = setOf("m4a", "mp3", "aac", "ogg", "opus", "weba", "webm", "flac", "wav")

    internal fun sanitizeFileBaseName(title: String, artist: String): String {
        val cleanTitle = title.trim().ifBlank { "Track" }
        val cleanArtist = artist.trim()
            .takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
        val combined = if (cleanArtist != null) "$cleanTitle - $cleanArtist" else cleanTitle
        return combined
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(88)
            .ifBlank { "Offline_Track" }
    }

    internal fun inferAudioFormat(streamUrl: String, contentType: String?): AudioDownloadFormat {
        val mime = contentType.orEmpty().lowercase().substringBefore(';').trim()
        val urlLower = streamUrl.lowercase()
        return when {
            mime == "audio/mpeg" || mime == "audio/mp3" || urlLower.contains(".mp3") ->
                AudioDownloadFormat("mp3", "audio/mpeg")
            mime == "audio/aac" || mime == "audio/adts" || urlLower.contains(".aac") ->
                AudioDownloadFormat("aac", "audio/aac")
            mime == "audio/ogg" || mime == "audio/opus" || urlLower.contains(".ogg") || urlLower.contains(".opus") ->
                AudioDownloadFormat("ogg", "audio/ogg")
            mime == "audio/webm" || urlLower.contains("mime=audio%2fwebm") || urlLower.contains("mime=audio/webm") || urlLower.contains(".webm") ->
                AudioDownloadFormat("weba", "audio/webm")
            else ->
                // JioSaavn AAC (.mp4 CDN paths) & YT audio/mp4 save as .m4a so Music scanners classify as audio.
                AudioDownloadFormat("m4a", "audio/mp4")
        }
    }

    fun getPublicOfflineMusicDir(): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(File(publicDownloads, APP_FOLDER_NAME), OFFLINE_MUSIC_SUBFOLDER)
    }

    fun getCandidateOfflineMusicDirs(context: Context): List<File> {
        val fallbackBase = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "Downloads")
        val fallbackDir = File(File(fallbackBase, APP_FOLDER_NAME), OFFLINE_MUSIC_SUBFOLDER)
        return listOf(getPublicOfflineMusicDir(), fallbackDir)
            .distinctBy { it.absolutePath }
    }

    fun isDownloaded(context: Context, song: MusicItem): Boolean {
        val key = song.uri.toString()
        val recorded = readAllMetadata(context).firstOrNull { it.sourceUri == key }
        if (recorded != null) {
            if (recorded.filePath.isNotBlank() && File(recorded.filePath).let { it.exists() && it.length() > 0L }) {
                return true
            }
            if (recorded.contentUri.isNotBlank()) {
                val exists = runCatching {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(recorded.contentUri), "r")?.use { true } == true
                }.getOrDefault(false)
                if (exists) return true
            }
        }
        val base = sanitizeFileBaseName(song.title, song.artist)
        return getCandidateOfflineMusicDirs(context).any { dir ->
            dir.exists() && supportedOfflineExtensions.any { ext ->
                File(dir, "$base.$ext").let { it.exists() && it.length() > 0L }
            }
        }
    }

    fun findMetadataForFile(context: Context, file: File): DownloadedSongMeta? {
        val normPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val all = readAllMetadata(context)
        return all.firstOrNull {
            val savedNorm = runCatching { File(it.filePath).canonicalPath }.getOrDefault(it.filePath)
            savedNorm.equals(normPath, ignoreCase = true) ||
                it.fileName.equals(file.name, ignoreCase = true)
        }
    }

    fun enqueueDownload(
        context: Context,
        song: MusicItem,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val uriKey = song.uri.toString()
        val existing = _downloads.value[uriKey]
        if (existing?.status == SongDownloadStatus.DOWNLOADING) return

        if (isDownloaded(appContext, song)) {
            _downloads.update {
                it + (uriKey to SongDownloadState(uriKey, song.title, SongDownloadStatus.COMPLETED, 1f))
            }
            onComplete?.invoke(true, "Already saved in Downloads/AllRounderPlayer/Offline Music")
            return
        }

        _downloads.update {
            it + (uriKey to SongDownloadState(uriKey, song.title, SongDownloadStatus.DOWNLOADING, 0f))
        }

        scope.launch {
            var tempFile: File? = null
            try {
                val resolved = OnlineStreamResolver.resolveForDownload(song.uri)
                val reqBuilder = Request.Builder().url(resolved.url)
                resolved.headers.forEach { (k, v) -> reqBuilder.header(k, v) }

                val call = OnlineStreamResolver.sharedMediaHttpClient.newCall(reqBuilder.build())
                val response = call.execute()
                if (!response.isSuccessful) {
                    val code = response.code
                    response.close()
                    throw IOException("Server returned HTTP $code")
                }

                val format = inferAudioFormat(resolved.url, response.header("Content-Type"))
                val fileName = "${sanitizeFileBaseName(song.title, song.artist)}.${format.extension}"

                val tmpDir = File(appContext.cacheDir, "music_dl_tmp").apply { mkdirs() }
                tempFile = File(tmpDir, "${sha256(uriKey)}.tmp")

                response.body.use { body ->
                    val total = body.contentLength().coerceAtLeast(0L)
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var copied = 0L
                            var lastUiProgress = -1f
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                copied += read
                                if (total > 0L) {
                                    val p = (copied.toFloat() / total.toFloat()).coerceIn(0f, 0.96f)
                                    if (p - lastUiProgress >= 0.03f) {
                                        lastUiProgress = p
                                        _downloads.update { map ->
                                            map + (uriKey to SongDownloadState(uriKey, song.title, SongDownloadStatus.DOWNLOADING, p))
                                        }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                }

                val validTemp = tempFile
                if (!validTemp.exists() || validTemp.length() <= 0L) {
                    throw IOException("Downloaded audio file is empty")
                }

                val artworkPath = downloadArtworkToAppFiles(appContext, uriKey, song.albumArtUri)
                val savedLocation = persistAudioToOfflineMusic(appContext, validTemp, fileName, format.mimeType)

                val meta = DownloadedSongMeta(
                    sourceUri = uriKey,
                    fileName = savedLocation.fileName,
                    filePath = savedLocation.filePath,
                    contentUri = savedLocation.contentUri,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationMs = song.duration,
                    sizeBytes = validTemp.length(),
                    artworkPath = artworkPath
                )
                saveMetadata(appContext, meta)
                MusicRepository.invalidateCache()
                _completedRevision.value = System.currentTimeMillis()
                _downloads.update {
                    it + (uriKey to SongDownloadState(uriKey, song.title, SongDownloadStatus.COMPLETED, 1f, savedPath = savedLocation.filePath))
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onComplete?.invoke(true, "Saved to Downloads/AllRounderPlayer/Offline Music")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "Download failed"
                _downloads.update {
                    it + (uriKey to SongDownloadState(uriKey, song.title, SongDownloadStatus.FAILED, 0f, errorMessage = msg))
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onComplete?.invoke(false, "Download failed: $msg")
                }
            } finally {
                runCatching { tempFile?.delete() }
            }
        }
    }

    private data class SavedAudioLocation(
        val fileName: String,
        val filePath: String,
        val contentUri: String
    )

    private fun persistAudioToOfflineMusic(
        context: Context,
        sourceTempFile: File,
        desiredFileName: String,
        mimeType: String
    ): SavedAudioLocation {
        // 1. Direct write into Downloads/AllRounderPlayer/Offline Music when OS permissions allow it.
        val publicDir = getPublicOfflineMusicDir()
        if (runCatching { (publicDir.exists() || publicDir.mkdirs()) && publicDir.canWrite() }.getOrDefault(false)) {
            val dest = File(publicDir, desiredFileName)
            val tryDirect = runCatching {
                FileInputStream(sourceTempFile).use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                if (dest.exists() && dest.length() > 0L) {
                    MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mimeType), null)
                    SavedAudioLocation(dest.name, dest.absolutePath, Uri.fromFile(dest).toString())
                } else null
            }.getOrNull()
            if (tryDirect != null) return tryDirect
        }

        // 2. Scoped storage on Android 10+ via MediaStore.Downloads in Download/AllRounderPlayer/Offline Music.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cr = context.contentResolver
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$APP_FOLDER_NAME/$OFFLINE_MUSIC_SUBFOLDER"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, desiredFileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val insertedUri = runCatching {
                cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            }.getOrNull()
            if (insertedUri != null) {
                try {
                    cr.openOutputStream(insertedUri)?.use { out ->
                        FileInputStream(sourceTempFile).use { input ->
                            input.copyTo(out)
                            out.flush()
                        }
                    } ?: throw IOException("Failed to open output stream")

                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    cr.update(insertedUri, values, null, null)

                    var resolvedPath = File(publicDir, desiredFileName).absolutePath
                    runCatching {
                        cr.query(insertedUri, arrayOf(MediaStore.Downloads.DATA, MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) {
                                val dataIdx = c.getColumnIndex(MediaStore.Downloads.DATA)
                                if (dataIdx >= 0) {
                                    val p = c.getString(dataIdx)
                                    if (!p.isNullOrBlank()) resolvedPath = p
                                }
                            }
                        }
                    }
                    if (resolvedPath.isNotBlank() && File(resolvedPath).exists()) {
                        MediaScannerConnection.scanFile(context, arrayOf(resolvedPath), arrayOf(mimeType), null)
                    }
                    return SavedAudioLocation(desiredFileName, resolvedPath, insertedUri.toString())
                } catch (_: Exception) {
                    runCatching { cr.delete(insertedUri, null, null) }
                }
            }
        }

        // 3. Last-resort app-scoped Downloads/AllRounderPlayer/Offline Music folder.
        val fallbackBase = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "Downloads")
        val fallbackDir = File(File(fallbackBase, APP_FOLDER_NAME), OFFLINE_MUSIC_SUBFOLDER).apply { mkdirs() }
        val fallbackDest = File(fallbackDir, desiredFileName)
        FileInputStream(sourceTempFile).use { input ->
            FileOutputStream(fallbackDest).use { output ->
                input.copyTo(output)
                output.flush()
            }
        }
        return SavedAudioLocation(fallbackDest.name, fallbackDest.absolutePath, Uri.fromFile(fallbackDest).toString())
    }

    private fun downloadArtworkToAppFiles(context: Context, uriKey: String, artUri: Uri?): String {
        if (artUri == null) return ""
        val url = artUri.toString()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return if (artUri.scheme == "file" && !artUri.path.isNullOrBlank()) artUri.path.orEmpty() else ""
        }
        return runCatching {
            val dir = File(context.filesDir, "offline_music_art").apply { mkdirs() }
            val target = File(dir, "${sha256(uriKey)}.jpg")
            if (target.isFile && target.length() > 0L) return target.absolutePath
            val req = Request.Builder().url(url).build()
            OnlineStreamResolver.sharedMediaHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return ""
                val bytes = resp.body.bytes()
                if (bytes.isEmpty()) return ""
                FileOutputStream(target).use { it.write(bytes) }
                target.absolutePath
            }
        }.getOrDefault("")
    }

    private fun readAllMetadata(context: Context): List<DownloadedSongMeta> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val sourceUri = obj.optString("sourceUri")
                    if (sourceUri.isBlank()) continue
                    add(
                        DownloadedSongMeta(
                            sourceUri = sourceUri,
                            fileName = obj.optString("fileName"),
                            filePath = obj.optString("filePath"),
                            contentUri = obj.optString("contentUri"),
                            title = obj.optString("title"),
                            artist = obj.optString("artist"),
                            album = obj.optString("album"),
                            durationMs = obj.optLong("durationMs", 0L),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            artworkPath = obj.optString("artworkPath")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun saveMetadata(context: Context, meta: DownloadedSongMeta) {
        val existing = readAllMetadata(context).filterNot { it.sourceUri == meta.sourceUri }
        val updated = listOf(meta) + existing
        val arr = JSONArray()
        updated.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("sourceUri", item.sourceUri)
                    put("fileName", item.fileName)
                    put("filePath", item.filePath)
                    put("contentUri", item.contentUri)
                    put("title", item.title)
                    put("artist", item.artist)
                    put("album", item.album)
                    put("durationMs", item.durationMs)
                    put("sizeBytes", item.sizeBytes)
                    put("artworkPath", item.artworkPath)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, arr.toString())
            .apply()
    }

    private fun sha256(value: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
