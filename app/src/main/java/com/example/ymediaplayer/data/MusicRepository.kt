package com.example.ymediaplayer.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import android.os.Build

enum class AudioCategory(val displayName: String) {
    SONG("Songs"),
    RECORDING("Recordings"),
    RINGTONE("Ringtones")
}

data class MusicItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val duration: Long,
    val size: Long,
    val path: String = "",
    val relativePath: String = "",
    /** Optional remote artwork used by online catalog tracks. */
    val artworkUri: Uri? = null,
    val dateAdded: Long = 0L
) {
    val albumArtUri: Uri
        get() = artworkUri ?: ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"), albumId
        )

    val audioCategory: AudioCategory by lazy(LazyThreadSafetyMode.PUBLICATION) {
        classifyAudioCategory(title, path, relativePath, duration)
    }
}

private val RECORDING_DIRECTORIES = setOf(
    "recordings", "call recordings", "recorded calls", "call", "calls", "sound_recorder",
    "voice recorder", "voice recordings", "voice notes", "voicenotes", "whatsapp voice notes"
)
private val RINGTONE_DIRECTORIES = setOf("ringtones", "notifications", "alarms")
private val WHATSAPP_VOICE_REGEX = Regex("^(aud|ptt)-\\d{8}-wa\\d+.*")
private val CALL_RECORDING_REGEX = Regex("^call[_ @-]*\\+?[0-9][0-9 ()-]{4,}.*")
private val EXPLICIT_TONE_REGEX = Regex(".*\\b(ringtone|notification|alarm|alert)\\b.*")
private val GENERIC_TRACK_REGEX = Regex("^track\\s*\\d*$", RegexOption.IGNORE_CASE)
private val GENERIC_AUDIO_REGEX = Regex("^audio\\s*\\d*$", RegexOption.IGNORE_CASE)

internal fun classifyAudioCategory(title: String, path: String, relativePath: String, duration: Long): AudioCategory {
    val lowerTitle = title.trim().lowercase()
    val directories = (java.io.File(path).parent.orEmpty() + "/" + relativePath)
        .lowercase()
        .split('/', '\\')
        .filter(String::isNotBlank)

    if (directories.contains("offline music")) {
        return AudioCategory.SONG
    }

    val isKnownRecordingDirectory = directories.any { it in RECORDING_DIRECTORIES }
    val isWhatsAppVoiceNote = lowerTitle.matches(WHATSAPP_VOICE_REGEX)
    val isCallRecordingName = lowerTitle.contains("call recording") ||
        lowerTitle.matches(CALL_RECORDING_REGEX)

    if (isKnownRecordingDirectory || isWhatsAppVoiceNote || isCallRecordingName) {
        return AudioCategory.RECORDING
    }

    val isRingtoneDirectory = directories.any { it in RINGTONE_DIRECTORIES }
    val isRingtoneName = lowerTitle.contains("ringtone") || lowerTitle.contains("notification") ||
        lowerTitle.contains("alarm tone") || lowerTitle.contains("alert tone")
    val isExplicitToneName = duration in 1_000L..45_000L &&
        lowerTitle.matches(EXPLICIT_TONE_REGEX)

    return if (isRingtoneDirectory || isRingtoneName || isExplicitToneName) {
        AudioCategory.RINGTONE
    } else {
        AudioCategory.SONG
    }
}

class MusicRepository(private val context: Context) {

    companion object {
        @Volatile
        private var memoryCachedMusic: List<MusicItem>? = null
        @Volatile
        private var lastFetchTime: Long = 0L

        fun invalidateCache() {
            memoryCachedMusic = null
            lastFetchTime = 0L
        }

        fun getCachedMusic(): List<MusicItem>? = memoryCachedMusic
    }

    suspend fun getMusicFiles(forceRefresh: Boolean = false): List<MusicItem> = getAllMusic(forceRefresh)

    suspend fun getAllMusic(forceRefresh: Boolean = false): List<MusicItem> = withContext(Dispatchers.IO) {
        val cached = memoryCachedMusic
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && (now - lastFetchTime < 300_000L)) {
            return@withContext cached
        }

        val musicList = mutableListOf<MusicItem>()

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC, ${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
        // High-performance indexed selection: also include partially corrupted / un-indexed audio files (duration=0) with valid file size
        val selection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%') AND (${MediaStore.Audio.Media.DURATION} >= 1000 OR (${MediaStore.Audio.Media.DURATION} = 0 AND ${MediaStore.Audio.Media.SIZE} >= 16384))"

        try {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            if (idColumn < 0) return@use
            val titleColumn = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val displayNameColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val artistColumn = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val albumIdColumn = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
            val durationColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeColumn = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val pathColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val dateAddedColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val dateModColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            val relPathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH) else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val rawTitle = if (titleColumn >= 0) cursor.getString(titleColumn) else null
                val rawDisplayName = if (displayNameColumn >= 0) cursor.getString(displayNameColumn) else null
                // Sanitize: if title is mostly garbage characters (?, *, #, etc.), use filename instead
                val cleanTitle = rawTitle?.let { t ->
                    val printableCount = t.count { it.isLetterOrDigit() || it == ' ' || it in "'-_.," }
                    if (t.isBlank() || (t.length > 2 && printableCount.toFloat() / t.length < 0.4f)) null else t
                }
                val title = when {
                    !cleanTitle.isNullOrBlank() -> cleanTitle
                    !rawDisplayName.isNullOrBlank() -> rawDisplayName.substringBeforeLast(".")
                    else -> "Unknown Track"
                }
                val artist = (if (artistColumn >= 0) cursor.getString(artistColumn) else null)?.takeIf { it != "<unknown>" && it.isNotBlank() } ?: "Unknown Artist"
                val album = (if (albumColumn >= 0) cursor.getString(albumColumn) else null)?.takeIf { it.isNotBlank() } ?: "Unknown Album"
                val albumId = if (albumIdColumn >= 0) cursor.getLong(albumIdColumn) else 0L
                val duration = if (durationColumn >= 0) cursor.getLong(durationColumn) else 0L
                val size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L
                val path = if (pathColumn >= 0) cursor.getString(pathColumn).orEmpty() else ""
                val dateAddedRaw = if (dateAddedColumn >= 0) cursor.getLong(dateAddedColumn) else 0L
                val dateModRaw = if (dateModColumn >= 0) cursor.getLong(dateModColumn) else 0L
                val dateAddedSec = maxOf(dateAddedRaw, dateModRaw)
                val relPath = if (relPathColumn >= 0) cursor.getString(relPathColumn).orEmpty() else ""

                // Ignore corrupt or 0-byte audio entries
                if (duration <= 0L && size <= 0L) continue

                // Filter out ghost entries where the file no longer exists on disk
                if (path.isNotBlank()) {
                    val file = java.io.File(path)
                    if (!file.exists() || (size <= 0L && file.length() <= 0L)) {
                        continue
                    }
                }

                val contentUri: Uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )

                val savedMeta = if (path.isNotBlank()) {
                    com.example.ymediaplayer.data.online.OnlineMusicDownloader.findMetadataForFile(context, java.io.File(path), contentUri.toString())
                } else null
                val finalTitle = savedMeta?.title?.takeIf { it.isNotBlank() } ?: title
                val finalArtist = if ((artist == "Unknown Artist" || artist.isBlank()) && !savedMeta?.artist.isNullOrBlank()) {
                    savedMeta.artist
                } else artist
                val finalAlbum = if ((album == "Unknown Album" || album.isBlank()) && !savedMeta?.album.isNullOrBlank()) {
                    savedMeta.album
                } else album
                val finalDuration = if (duration > 0L) duration else (savedMeta?.durationMs ?: 0L)
                val finalArtUri = savedMeta?.artworkPath
                    ?.takeIf { it.isNotBlank() && java.io.File(it).let { f -> f.isFile && f.length() > 0L } }
                    ?.let { Uri.fromFile(java.io.File(it)) }
                val finalDateAdded = maxOf(dateAddedSec, savedMeta?.addedAtEpochSec ?: 0L)

                musicList.add(
                    MusicItem(
                        id = id,
                        uri = contentUri,
                        title = finalTitle,
                        artist = finalArtist,
                        album = finalAlbum,
                        albumId = albumId,
                        duration = finalDuration,
                        size = size,
                        path = path,
                        relativePath = relPath,
                        artworkUri = finalArtUri,
                        dateAdded = finalDateAdded
                    )
                )
            }
        }
        } catch (_: SecurityException) {
            // Continue so direct AllRounderPlayer/Offline Music folder files still load.
        }

        // Also scan Downloads/AllRounderPlayer/Offline Music directly so newly downloaded songs appear immediately.
        val existingCanonicalPaths = HashSet<String>(musicList.size * 2)
        val existingAbsPaths = HashSet<String>(musicList.size * 2)
        val existingContentUris = HashSet<String>(musicList.size * 2)
        for (existing in musicList) {
            existingContentUris.add(existing.uri.toString())
            if (existing.path.isNotBlank()) {
                existingAbsPaths.add(existing.path.lowercase())
                runCatching { java.io.File(existing.path).canonicalPath.lowercase() }
                    .getOrNull()?.let { existingCanonicalPaths.add(it) }
            }
        }
        try {
            val candidateDirs = com.example.ymediaplayer.data.online.OnlineMusicDownloader.getCandidateOfflineMusicDirs(context)
            for (dir in candidateDirs) {
                if (!dir.exists() || !dir.isDirectory) continue
                dir.walkTopDown().filter { file ->
                    val ext = file.extension.lowercase()
                    file.isFile && file.length() > 0L &&
                        ext in com.example.ymediaplayer.data.online.OnlineMusicDownloader.supportedOfflineExtensions
                }.forEach { file ->
                    val absLower = file.absolutePath.lowercase()
                    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    val canonicalLower = canonical.lowercase()
                    val alreadyListed = absLower in existingAbsPaths || canonicalLower in existingCanonicalPaths
                    if (!alreadyListed) {
                        existingAbsPaths.add(absLower)
                        existingCanonicalPaths.add(canonicalLower)
                        val savedMeta = com.example.ymediaplayer.data.online.OnlineMusicDownloader.findMetadataForFile(context, file)
                        val durationMs = savedMeta?.durationMs?.takeIf { it > 0L } ?: run {
                            val retriever = android.media.MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(file.absolutePath)
                                retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            } catch (_: Exception) {
                                0L
                            } finally {
                                try { retriever.release() } catch (_: Exception) {}
                            }
                        }
                        val title = savedMeta?.title?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension
                        val artist = savedMeta?.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                        val album = savedMeta?.album?.takeIf { it.isNotBlank() } ?: "AllRounder Offline Music"
                        val artUri = savedMeta?.artworkPath
                            ?.takeIf { it.isNotBlank() && java.io.File(it).let { f -> f.isFile && f.length() > 0L } }
                            ?.let { Uri.fromFile(java.io.File(it)) }
                        val itemDateSec = maxOf(savedMeta?.addedAtEpochSec ?: 0L, (file.lastModified() / 1000L).coerceAtLeast(0L))
                        musicList.add(
                            MusicItem(
                                id = canonical.hashCode().toLong(),
                                uri = Uri.fromFile(file),
                                title = title,
                                artist = artist,
                                album = album,
                                albumId = canonical.hashCode().toLong(),
                                duration = durationMs,
                                size = file.length(),
                                path = file.absolutePath,
                                relativePath = "Download/AllRounderPlayer/Offline Music/",
                                artworkUri = artUri,
                                dateAdded = itemDateSec
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {}

        // Also include downloaded records stored via MediaStore.Downloads before MediaStore.Audio indexes them
        try {
            val savedRecords = com.example.ymediaplayer.data.online.OnlineMusicDownloader.getAllDownloadedMetadata(context)
            for (meta in savedRecords) {
                val pathLower = meta.filePath.lowercase()
                val canonicalLower = meta.filePath.takeIf { it.isNotBlank() }
                    ?.let { runCatching { java.io.File(it).canonicalPath.lowercase() }.getOrNull() }
                val alreadyExists = (meta.contentUri.isNotBlank() && meta.contentUri in existingContentUris) ||
                    (pathLower.isNotBlank() && pathLower in existingAbsPaths) ||
                    (canonicalLower != null && canonicalLower in existingCanonicalPaths)
                if (alreadyExists) continue

                val readableFile = meta.filePath.takeIf { it.isNotBlank() }?.let { java.io.File(it) }?.takeIf { it.isFile && it.length() > 0L }
                val playableUri: Uri = when {
                    meta.contentUri.isNotBlank() && runCatching {
                        context.contentResolver.openAssetFileDescriptor(Uri.parse(meta.contentUri), "r")?.use { true } == true
                    }.getOrDefault(false) -> Uri.parse(meta.contentUri)
                    readableFile != null -> Uri.fromFile(readableFile)
                    else -> continue
                }

                if (pathLower.isNotBlank()) existingAbsPaths.add(pathLower)
                if (canonicalLower != null) existingCanonicalPaths.add(canonicalLower)
                existingContentUris.add(playableUri.toString())

                val artUri = meta.artworkPath
                    .takeIf { it.isNotBlank() && java.io.File(it).let { f -> f.isFile && f.length() > 0L } }
                    ?.let { Uri.fromFile(java.io.File(it)) }
                val fallbackDateSec = maxOf(
                    meta.addedAtEpochSec,
                    readableFile?.let { (it.lastModified() / 1000L).coerceAtLeast(0L) } ?: 0L
                )
                musicList.add(
                    MusicItem(
                        id = (meta.contentUri.ifBlank { meta.filePath.ifBlank { meta.sourceUri } }).hashCode().toLong(),
                        uri = playableUri,
                        title = meta.title.ifBlank { meta.fileName.substringBeforeLast('.') },
                        artist = meta.artist.ifBlank { "Unknown Artist" },
                        album = meta.album.ifBlank { "AllRounder Offline Music" },
                        albumId = meta.sourceUri.hashCode().toLong(),
                        duration = meta.durationMs,
                        size = readableFile?.length() ?: meta.sizeBytes,
                        path = meta.filePath,
                        relativePath = "Download/AllRounderPlayer/Offline Music/",
                        artworkUri = artUri,
                        dateAdded = fallbackDateSec
                    )
                )
            }
        } catch (_: Exception) {}

        val deduplicated = deduplicateMusicItems(musicList)
        memoryCachedMusic = deduplicated
        lastFetchTime = now
        deduplicated
    }
}

/**
 * Deduplicates music items across MediaStore duplicate IDs, identical file paths/symlinks,
 * and identical audio tracks copied across multiple storage locations.
 * When duplicates exist, retains the highest quality/best tagged version.
 */
fun deduplicateMusicItems(items: List<MusicItem>): List<MusicItem> {
    if (items.size <= 1) return items

    val result = ArrayList<MusicItem>(items.size)
    val seenIds = HashSet<Long>(items.size * 2)
    val seenPaths = HashSet<String>(items.size * 2)
    val byKnownTitle = HashMap<String, MutableList<Int>>(items.size)
    val byGenericFilename = HashMap<String, MutableList<Int>>()

    for (item in items) {
        if (!seenIds.add(item.id)) continue

        val normPath = if (item.path.isNotBlank()) {
            try {
                java.io.File(item.path).canonicalPath.lowercase()
            } catch (_: Exception) {
                item.path.trim().lowercase()
            }
        } else item.uri.toString()

        if (!seenPaths.add(normPath)) continue

        val normTitle = item.title.trim().lowercase()
        val normArtist = item.artist.trim().lowercase()
        val durationSec = item.duration / 1000L

        val isGenericTitle = normTitle.isBlank() ||
            normTitle == "unknown track" ||
            normTitle == "unknown" ||
            normTitle.matches(GENERIC_TRACK_REGEX) ||
            normTitle.matches(GENERIC_AUDIO_REGEX)

        var existingIndex = -1
        if (!isGenericTitle) {
            val candidates = byKnownTitle[normTitle]
            if (candidates != null) {
                for (cIdx in candidates) {
                    val existing = result[cIdx]
                    val exArtist = existing.artist.trim().lowercase()
                    val exDurationSec = existing.duration / 1000L
                    val matches = if (normArtist != "unknown artist" && exArtist != "unknown artist") {
                        exArtist == normArtist && kotlin.math.abs(exDurationSec - durationSec) <= 2
                    } else {
                        (item.size > 0 && item.size == existing.size) ||
                            (durationSec > 0 && kotlin.math.abs(exDurationSec - durationSec) <= 1)
                    }
                    if (matches) {
                        existingIndex = cIdx
                        break
                    }
                }
            }
        } else {
            val itemFile = item.path.substringAfterLast('/', "").lowercase()
            if (itemFile.isNotBlank() && item.size > 0) {
                val candidates = byGenericFilename[itemFile]
                if (candidates != null) {
                    for (cIdx in candidates) {
                        val existing = result[cIdx]
                        val exDurationSec = existing.duration / 1000L
                        if (item.size == existing.size && kotlin.math.abs(exDurationSec - durationSec) <= 1) {
                            existingIndex = cIdx
                            break
                        }
                    }
                }
            }
        }

        if (existingIndex >= 0) {
            val existing = result[existingIndex]
            if (rateSongQuality(item) > rateSongQuality(existing)) {
                result[existingIndex] = item
            }
        } else {
            val newIdx = result.size
            result.add(item)
            if (!isGenericTitle) {
                byKnownTitle.getOrPut(normTitle) { ArrayList(2) }.add(newIdx)
            } else {
                val itemFile = item.path.substringAfterLast('/', "").lowercase()
                if (itemFile.isNotBlank() && item.size > 0) {
                    byGenericFilename.getOrPut(itemFile) { ArrayList(2) }.add(newIdx)
                }
            }
        }
    }
    return result
}

private fun rateSongQuality(item: MusicItem): Int {
    var score = 0
    if (item.artist != "Unknown Artist" && item.artist.isNotBlank()) score += 10
    if (item.album != "Unknown Album" && item.album.isNotBlank()) score += 5
    if (item.albumId > 0) score += 5
    val lowerPath = item.path.lowercase()
    if (lowerPath.contains("/music/") || lowerPath.contains("/audio/")) score += 20
    if (lowerPath.contains("/download/")) score += 5
    if (lowerPath.contains("whatsapp") || lowerPath.contains("telegram")) score -= 10
    if (item.size > 1_000_000L) score += (item.size / 1_000_000L).coerceAtMost(20).toInt()
    return score
}
