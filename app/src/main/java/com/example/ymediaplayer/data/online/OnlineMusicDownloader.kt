package com.example.ymediaplayer.data.online

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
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
import java.io.ByteArrayOutputStream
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
    val artworkPath: String,
    val addedAtEpochSec: Long = 0L
)

internal data class AudioDownloadFormat(
    val extension: String,
    val mimeType: String
)

data class ShareableAudioResult(
    val uri: Uri,
    val mimeType: String,
    val fileName: String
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

    @Volatile
    private var metadataListCache: List<DownloadedSongMeta>? = null
    @Volatile
    private var metadataByCanonicalPathCache: Map<String, DownloadedSongMeta>? = null
    @Volatile
    private var metadataByFileNameCache: Map<String, DownloadedSongMeta>? = null
    @Volatile
    private var metadataBySourceUriCache: Map<String, DownloadedSongMeta>? = null
    @Volatile
    private var metadataByContentUriCache: Map<String, DownloadedSongMeta>? = null

    private fun ensureMetadataLoaded(context: Context): List<DownloadedSongMeta> {
        metadataListCache?.let { return it }
        synchronized(this) {
            metadataListCache?.let { return it }
            val loaded = readAllMetadataFromPrefs(context)
            rebuildMetadataIndexesLocked(loaded)
            return loaded
        }
    }

    private fun rebuildMetadataIndexesLocked(list: List<DownloadedSongMeta>) {
        metadataListCache = list
        val byPath = HashMap<String, DownloadedSongMeta>(list.size * 2)
        val byName = HashMap<String, DownloadedSongMeta>(list.size * 2)
        val byUri = HashMap<String, DownloadedSongMeta>(list.size * 2)
        val byContent = HashMap<String, DownloadedSongMeta>(list.size * 2)
        for (item in list) {
            if (item.sourceUri.isNotBlank()) byUri.putIfAbsent(item.sourceUri, item)
            if (item.fileName.isNotBlank()) byName.putIfAbsent(item.fileName.lowercase(), item)
            if (item.contentUri.isNotBlank()) byContent.putIfAbsent(item.contentUri, item)
            if (item.filePath.isNotBlank()) {
                val savedNorm = runCatching { File(item.filePath).canonicalPath }.getOrDefault(item.filePath).lowercase()
                byPath.putIfAbsent(savedNorm, item)
            }
        }
        metadataByCanonicalPathCache = byPath
        metadataByFileNameCache = byName
        metadataBySourceUriCache = byUri
        metadataByContentUriCache = byContent
    }

    fun getAllDownloadedMetadata(context: Context): List<DownloadedSongMeta> =
        ensureMetadataLoaded(context).toList()

    fun isDownloaded(context: Context, song: MusicItem): Boolean {
        ensureMetadataLoaded(context)
        val key = song.uri.toString()
        val recorded = metadataBySourceUriCache?.get(key)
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

    private fun mimeTypeForFileName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "m4a", "mp4" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg", "opus" -> "audio/ogg"
            "weba", "webm" -> "audio/webm"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            else -> "audio/*"
        }
    }

    private fun shareUriForLocalFile(context: Context, file: File): Uri? {
        if (!file.exists() || file.length() <= 0L) return null
        val authority = "${context.packageName}.provider"
        runCatching { return FileProvider.getUriForFile(context, authority, file) }
        // Fallback: copy to cacheDir/share_audio which is guaranteed inside <cache-path>
        return runCatching {
            val shareDir = File(context.cacheDir, "share_audio").apply { mkdirs() }
            val cachedCopy = File(shareDir, file.name)
            FileInputStream(file).use { input ->
                FileOutputStream(cachedCopy).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            FileProvider.getUriForFile(context, authority, cachedCopy)
        }.getOrNull()
    }

    private fun shareUriForContentStream(context: Context, contentUri: Uri, fileName: String): Uri {
        val authority = "${context.packageName}.provider"
        val copied = runCatching {
            val shareDir = File(context.cacheDir, "share_audio").apply { mkdirs() }
            val cachedCopy = File(shareDir, fileName)
            context.contentResolver.openInputStream(contentUri)?.use { input ->
                FileOutputStream(cachedCopy).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            if (cachedCopy.exists() && cachedCopy.length() > 0L) {
                FileProvider.getUriForFile(context, authority, cachedCopy)
            } else null
        }.getOrNull()
        return copied ?: contentUri
    }

    fun resolveShareableAudio(context: Context, song: MusicItem): ShareableAudioResult? {
        val appContext = context.applicationContext
        val isOnline = com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(song.uri.toString())

        if (!isOnline) {
            if (song.path.isNotBlank()) {
                val localFile = File(song.path)
                if (localFile.exists() && localFile.length() > 0L) {
                    val shareUri = shareUriForLocalFile(appContext, localFile)
                    if (shareUri != null) {
                        return ShareableAudioResult(shareUri, mimeTypeForFileName(localFile.name), localFile.name)
                    }
                }
            }
            if (song.uri.scheme == "content") {
                val readable = runCatching {
                    appContext.contentResolver.openAssetFileDescriptor(song.uri, "r")?.use { true } == true
                }.getOrDefault(false)
                if (readable) {
                    val mime = appContext.contentResolver.getType(song.uri) ?: mimeTypeForFileName(song.path)
                    return ShareableAudioResult(song.uri, mime, "${sanitizeFileBaseName(song.title, song.artist)}.mp3")
                }
            }
            return null
        }

        ensureMetadataLoaded(appContext)
        val recorded = metadataBySourceUriCache?.get(song.uri.toString())
        if (recorded != null) {
            if (recorded.filePath.isNotBlank()) {
                val f = File(recorded.filePath)
                val shareUri = shareUriForLocalFile(appContext, f)
                if (shareUri != null) {
                    return ShareableAudioResult(shareUri, mimeTypeForFileName(f.name), f.name)
                }
            }
            if (recorded.contentUri.isNotBlank()) {
                val parsed = Uri.parse(recorded.contentUri)
                if (parsed.scheme == "content") {
                    val readable = runCatching {
                        appContext.contentResolver.openAssetFileDescriptor(parsed, "r")?.use { true } == true
                    }.getOrDefault(false)
                    if (readable) {
                        val name = recorded.fileName.ifBlank { "${sanitizeFileBaseName(song.title, song.artist)}.m4a" }
                        val safeUri = shareUriForContentStream(appContext, parsed, name)
                        return ShareableAudioResult(safeUri, mimeTypeForFileName(name), name)
                    }
                } else if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                    val f = File(parsed.path!!)
                    val shareUri = shareUriForLocalFile(appContext, f)
                    if (shareUri != null) {
                        return ShareableAudioResult(shareUri, mimeTypeForFileName(f.name), f.name)
                    }
                }
            }
        }

        val base = sanitizeFileBaseName(song.title, song.artist)
        for (dir in getCandidateOfflineMusicDirs(appContext)) {
            if (!dir.exists()) continue
            for (ext in supportedOfflineExtensions) {
                val candidate = File(dir, "$base.$ext")
                val shareUri = shareUriForLocalFile(appContext, candidate)
                if (shareUri != null) {
                    return ShareableAudioResult(shareUri, mimeTypeForFileName(candidate.name), candidate.name)
                }
            }
        }
        return null
    }

    fun downloadAndPrepareShareableAudio(
        context: Context,
        song: MusicItem,
        onResult: (Result<ShareableAudioResult>) -> Unit
    ) {
        val appContext = context.applicationContext
        resolveShareableAudio(appContext, song)?.let { ready ->
            onResult(Result.success(ready))
            return
        }
        if (!com.example.ymediaplayer.data.OnlineTrackStoreCodec.isOnlineTrackUriString(song.uri.toString())) {
            onResult(Result.failure(IOException("Audio file is unavailable on device")))
            return
        }
        val uriKey = song.uri.toString()
        if (_downloads.value[uriKey]?.status == SongDownloadStatus.DOWNLOADING) {
            scope.launch {
                _downloads.collect { map ->
                    val st = map[uriKey]
                    when (st?.status) {
                        SongDownloadStatus.COMPLETED -> {
                            val resolved = resolveShareableAudio(appContext, song)
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                if (resolved != null) onResult(Result.success(resolved))
                                else onResult(Result.failure(IOException("Downloaded file could not be accessed for sharing")))
                            }
                            throw CancellationException("share_ready")
                        }
                        SongDownloadStatus.FAILED -> {
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                onResult(Result.failure(IOException(st.errorMessage ?: "Download failed")))
                            }
                            throw CancellationException("share_failed")
                        }
                        else -> Unit
                    }
                }
            }
            return
        }
        enqueueDownload(appContext, song) { success, message ->
            if (!success) {
                onResult(Result.failure(IOException(message)))
                return@enqueueDownload
            }
            val resolved = resolveShareableAudio(appContext, song)
            if (resolved != null) {
                onResult(Result.success(resolved))
            } else {
                onResult(Result.failure(IOException("Downloaded file could not be accessed for sharing")))
            }
        }
    }

    fun findMetadataForFile(context: Context, file: File, contentUri: String? = null): DownloadedSongMeta? {
        ensureMetadataLoaded(context)
        if (!contentUri.isNullOrBlank()) {
            metadataByContentUriCache?.get(contentUri)?.let { return it }
        }
        val normPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath).lowercase()
        return metadataByCanonicalPathCache?.get(normPath)
            ?: metadataByFileNameCache?.get(file.name.lowercase())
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

                val artSourceUri = song.artworkUri ?: song.albumArtUri
                val (artworkPath, artworkBytes) = downloadAndNormalizeArtwork(appContext, uriKey, artSourceUri)
                val albumLabel = song.album.takeIf {
                    it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true)
                } ?: "AllRounder Offline Music"
                val artistLabel = song.artist.takeIf {
                    it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true)
                } ?: "Unknown Artist"

                val resolvedDurationMs = song.duration.takeIf { it > 0L } ?: run {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(validTemp.absolutePath)
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } catch (_: Exception) {
                        0L
                    } finally {
                        runCatching { mmr.release() }
                    }
                }

                // Embed Title, Artist, Album, and Cover Art directly into the audio container (M4A/MP3)
                runCatching {
                    AudioFileTagWriter.embedMetadata(
                        audioFile = validTemp,
                        title = song.title,
                        artist = artistLabel,
                        album = albumLabel,
                        artworkBytes = artworkBytes
                    )
                }

                val savedLocation = persistAudioToOfflineMusic(appContext, validTemp, fileName, format.mimeType, song.title)
                val nowSec = System.currentTimeMillis() / 1000L

                val meta = DownloadedSongMeta(
                    sourceUri = uriKey,
                    fileName = savedLocation.fileName,
                    filePath = savedLocation.filePath,
                    contentUri = savedLocation.contentUri,
                    title = song.title,
                    artist = artistLabel,
                    album = albumLabel,
                    durationMs = resolvedDurationMs,
                    sizeBytes = validTemp.length(),
                    artworkPath = artworkPath,
                    addedAtEpochSec = nowSec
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
        mimeType: String,
        displayTitle: String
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
                if (displayTitle.isNotBlank()) put(MediaStore.Downloads.TITLE, displayTitle)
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

                    var resolvedFileName = desiredFileName
                    var resolvedPath = File(publicDir, desiredFileName).absolutePath
                    runCatching {
                        cr.query(insertedUri, arrayOf(MediaStore.Downloads.DATA, MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) {
                                val dataIdx = c.getColumnIndex(MediaStore.Downloads.DATA)
                                if (dataIdx >= 0) {
                                    val p = c.getString(dataIdx)
                                    if (!p.isNullOrBlank()) resolvedPath = p
                                }
                                val nameIdx = c.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                                if (nameIdx >= 0) {
                                    val n = c.getString(nameIdx)
                                    if (!n.isNullOrBlank()) resolvedFileName = n
                                }
                            }
                        }
                    }
                    if (resolvedPath.isNotBlank() && File(resolvedPath).exists()) {
                        MediaScannerConnection.scanFile(context, arrayOf(resolvedPath), arrayOf(mimeType), null)
                    }
                    return SavedAudioLocation(resolvedFileName, resolvedPath, insertedUri.toString())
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

    private fun downloadAndNormalizeArtwork(
        context: Context,
        uriKey: String,
        artUri: Uri?
    ): Pair<String, ByteArray?> {
        if (artUri == null) return "" to null
        val dir = File(context.filesDir, "offline_music_art").apply { mkdirs() }
        val target = File(dir, "${sha256(uriKey)}.jpg")
        if (target.isFile && target.length() > 0L) {
            val cachedBytes = runCatching { target.readBytes() }.getOrNull()
            if (cachedBytes != null && cachedBytes.isNotEmpty()) return target.absolutePath to cachedBytes
        }

        val url = artUri.toString()
        val rawBytes: ByteArray? = runCatching {
            when {
                url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true) -> {
                    val req = Request.Builder().url(url).build()
                    OnlineStreamResolver.sharedMediaHttpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) resp.body.bytes() else null
                    }
                }
                artUri.scheme == "file" && !artUri.path.isNullOrBlank() -> {
                    val f = File(artUri.path!!)
                    if (f.isFile && f.length() > 0L) f.readBytes() else null
                }
                artUri.scheme == "content" -> {
                    context.contentResolver.openInputStream(artUri)?.use { it.readBytes() }
                }
                else -> null
            }
        }.getOrNull()

        if (rawBytes == null || rawBytes.isEmpty()) return "" to null

        val jpegBytes = normalizeToBaselineJpeg(rawBytes) ?: rawBytes
        return runCatching {
            FileOutputStream(target).use { it.write(jpegBytes) }
            target.absolutePath to jpegBytes
        }.getOrDefault("" to jpegBytes)
    }

    private fun normalizeToBaselineJpeg(rawBytes: ByteArray): ByteArray? {
        return runCatching {
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
            val maxDim = 720
            val w = decoded.width
            val h = decoded.height
            val scaled = if (w > maxDim || h > maxDim) {
                val scale = minOf(maxDim.toFloat() / w.coerceAtLeast(1), maxDim.toFloat() / h.coerceAtLeast(1))
                Bitmap.createScaledBitmap(decoded, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
            } else {
                decoded
            }
            val out = ByteArrayOutputStream(32 * 1024)
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            out.toByteArray().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun readAllMetadataFromPrefs(context: Context): List<DownloadedSongMeta> {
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
                            artworkPath = obj.optString("artworkPath"),
                            addedAtEpochSec = obj.optLong("addedAtEpochSec", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun saveMetadata(context: Context, meta: DownloadedSongMeta) {
        val existing = ensureMetadataLoaded(context).filterNot { it.sourceUri == meta.sourceUri }
        val updated = listOf(meta) + existing
        rebuildMetadataIndexesLocked(updated)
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
                    put("addedAtEpochSec", item.addedAtEpochSec)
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
