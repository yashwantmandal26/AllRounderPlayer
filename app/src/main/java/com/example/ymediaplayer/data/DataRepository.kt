package com.example.ymediaplayer.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.ymediaplayer.mycinema.data.CinemaWatchHistoryItem
import com.example.ymediaplayer.mycinema.data.TmdbItem

internal data class OnlineTrackRecord(
    val id: Long,
    val uriStr: String,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val path: String,
    val artworkUrl: String
)

internal object OnlineTrackStoreCodec {
    const val MAX_ONLINE_HISTORY = 100
    private const val REC_SEP = '\u001E'
    private const val FLD_SEP = '\u001F'

    fun isOnlineTrackUriString(uri: String): Boolean =
        uri.startsWith("ytmusic://", ignoreCase = true) ||
            uri.startsWith("jiosaavn://", ignoreCase = true)

    fun fromMusicItem(song: MusicItem): OnlineTrackRecord = OnlineTrackRecord(
        id = song.id,
        uriStr = song.uri.toString(),
        title = song.title,
        artist = song.artist,
        album = song.album,
        duration = song.duration,
        path = song.path,
        artworkUrl = song.artworkUri?.toString().orEmpty()
    )

    fun toMusicItem(rec: OnlineTrackRecord): MusicItem = MusicItem(
        id = rec.id,
        uri = Uri.parse(rec.uriStr),
        title = rec.title,
        artist = rec.artist,
        album = rec.album,
        albumId = rec.id,
        duration = rec.duration,
        size = 0L,
        path = rec.path,
        relativePath = "",
        artworkUri = rec.artworkUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
    )

    private fun cleanField(value: String): String =
        value.replace(REC_SEP, ' ').replace(FLD_SEP, ' ').replace('\n', ' ').replace('\r', ' ')

    fun encode(records: List<OnlineTrackRecord>): String =
        records.joinToString(REC_SEP.toString()) { rec ->
            listOf(
                rec.id.toString(),
                cleanField(rec.uriStr),
                cleanField(rec.title),
                cleanField(rec.artist),
                cleanField(rec.album),
                rec.duration.toString(),
                cleanField(rec.path),
                cleanField(rec.artworkUrl)
            ).joinToString(FLD_SEP.toString())
        }

    fun decode(raw: String?): List<OnlineTrackRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(REC_SEP).mapNotNull { entry ->
            if (entry.isBlank()) return@mapNotNull null
            val parts = entry.split(FLD_SEP)
            if (parts.size < 6) return@mapNotNull null
            val uriStr = parts[1].trim()
            if (uriStr.isBlank()) return@mapNotNull null
            OnlineTrackRecord(
                id = parts[0].toLongOrNull() ?: 0L,
                uriStr = uriStr,
                title = parts[2],
                artist = parts[3],
                album = parts[4],
                duration = parts[5].toLongOrNull() ?: 0L,
                path = parts.getOrElse(6) { "" },
                artworkUrl = parts.getOrElse(7) { "" }
            )
        }
    }

    fun recordPlayed(existing: List<OnlineTrackRecord>, track: OnlineTrackRecord): List<OnlineTrackRecord> {
        if (!isOnlineTrackUriString(track.uriStr)) return existing
        return (listOf(track) + existing.filterNot { it.uriStr == track.uriStr })
            .take(MAX_ONLINE_HISTORY)
    }

    fun toggleFavorite(existing: List<OnlineTrackRecord>, track: OnlineTrackRecord): Pair<List<OnlineTrackRecord>, Boolean> {
        val already = existing.any { it.uriStr == track.uriStr }
        return if (already) {
            existing.filterNot { it.uriStr == track.uriStr } to false
        } else {
            (listOf(track) + existing) to true
        }
    }
}

class AppPreferences(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("ymedia_prefs", Context.MODE_PRIVATE))

    companion object {
        private val preferencesRevision = androidx.compose.runtime.mutableLongStateOf(0L)
        private val progressCache = java.util.concurrent.ConcurrentHashMap<String, Long>()
        private val completedCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
        @Volatile
        private var playedUrisCache: List<String>? = null
        @Volatile
        private var cinemaWatchHistoryCache: List<CinemaWatchHistoryItem>? = null
        private val cinemaJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

        fun clearCache() {
            progressCache.clear()
            completedCache.clear()
            playedUrisCache = null
            cinemaWatchHistoryCache = null
        }
    }

    // Reactive Compose state: bumps on any progress/completion changes so UI recomposes instantly
    val lastProgressUpdate get() = preferencesRevision

    fun saveVideoTitle(uri: String, title: String) {
        prefs.edit().putString("title_$uri", title).apply()
    }

    fun getSavedVideoTitle(uri: String): String? {
        return prefs.getString("title_$uri", null)
    }

    fun saveCinemaPoster(key: String, posterUrl: String?) {
        if (key.isNotBlank() && !posterUrl.isNullOrBlank()) {
            prefs.edit().putString("cinema_poster_${key.lowercase().trim()}", posterUrl).apply()
        }
    }

    fun getCinemaPoster(key: String): String? {
        if (key.isBlank()) return null
        return prefs.getString("cinema_poster_${key.lowercase().trim()}", null)
    }

    // History: Map of Video URI to Last Played Position (in milliseconds)
    fun saveVideoProgress(uri: String, position: Long, duration: Long = 0L) {
        val isDone = duration > 0L && position >= (duration - 3000L)
        completedCache[uri] = isDone
        val effectivePosition = if (isDone) 0L else position
        progressCache[uri] = effectivePosition

        val editor = prefs.edit()
            .putLong("progress_$uri", effectivePosition)
            .putLong("timestamp_$uri", System.currentTimeMillis())
            .putBoolean("completed_$uri", isDone)
        if (duration > 0L) {
            editor.putLong("duration_$uri", duration)
        }

        val currentPlayed = getPlayedUris()
        if (isDone) {
            if (currentPlayed.contains(uri)) {
                val updated = currentPlayed.filter { it != uri }
                playedUrisCache = updated
                editor.putString("played_uris", updated.joinToString(";;;"))
            }
        } else if (currentPlayed.firstOrNull() != uri) {
            val updated = buildList(minOf(50, currentPlayed.size + 1)) {
                add(uri)
                for (entry in currentPlayed) {
                    if (entry != uri && size < 50) add(entry)
                }
            }
            playedUrisCache = updated
            editor.putString("played_uris", updated.joinToString(";;;"))
        }
        editor.apply()
        lastProgressUpdate.longValue++
    }

    fun isCompleted(uri: String): Boolean {
        return completedCache.getOrPut(uri) {
            prefs.getBoolean("completed_$uri", false)
        }
    }

    fun getVideoStartPosition(uri: String): Long =
        if (getResumeMode() == "START" || isCompleted(uri)) 0L else getVideoProgress(uri).coerceAtLeast(0L)

    fun markCompleted(uri: String, completed: Boolean) {
        completedCache[uri] = completed
        if (completed) progressCache[uri] = 0L
        val editor = prefs.edit()
            .putBoolean("completed_$uri", completed)
            .putLong("progress_$uri", 0L)
        if (completed) {
            val currentPlayed = getPlayedUris()
            if (currentPlayed.contains(uri)) {
                val updated = currentPlayed.filter { it != uri }
                playedUrisCache = updated
                editor.putString("played_uris", updated.joinToString(";;;"))
            }
        }
        editor.apply()
        lastProgressUpdate.longValue++
    }

    fun recordPlayback(uri: String, position: Long, duration: Long) {
        saveVideoProgress(uri, position, duration)
    }

    fun getPlayedUris(): List<String> {
        playedUrisCache?.let { return it }
        val raw = prefs.getString("played_uris", "") ?: ""
        val parsed = if (raw.isEmpty()) emptyList() else raw.split(";;;").filter { it.isNotBlank() }
        playedUrisCache = parsed
        return parsed
    }

    fun getVideoProgress(uri: String): Long {
        if (isCompleted(uri)) return 0L
        return progressCache.getOrPut(uri) {
            prefs.getLong("progress_$uri", 0L)
        }
    }

    fun getVideoDuration(uri: String): Long {
        return prefs.getLong("duration_$uri", 0L)
    }

    fun getVideoLastPlayedTime(uri: String): Long {
        return prefs.getLong("timestamp_$uri", 0L)
    }

    // Favorites: Set of Video URIs
    fun toggleFavorite(uri: String) {
        val favs = getFavorites().toMutableSet()
        if (favs.contains(uri)) {
            favs.remove(uri)
        } else {
            favs.add(uri)
        }
        prefs.edit().putStringSet("favorites", favs).apply()
    }

    fun getFavorites(): Set<String> {
        return prefs.getStringSet("favorites", emptySet()) ?: emptySet()
    }
    
    fun isFavorite(uri: String): Boolean {
        return getFavorites().contains(uri)
    }

    private fun cinemaStorageKey(item: TmdbItem): String =
        "${if (item.isSeries) "tv" else "movie"}_${item.id}"

    private fun findLegacyCinemaMatch(set: Set<String>, item: TmdbItem): String? {
        val legacyId = item.id.toString()
        if (!set.contains(legacyId)) return null
        val str = prefs.getString("cinema_item_$legacyId", null) ?: return legacyId
        return try {
            val decoded = cinemaJson.decodeFromString(TmdbItem.serializer(), str)
            if (decoded.isSeries == item.isSeries) legacyId else null
        } catch (_: Exception) {
            legacyId
        }
    }

    // MYCinema Watchlist & Favorites
    fun isCinemaWatchlisted(item: TmdbItem): Boolean {
        val set = prefs.getStringSet("cinema_watchlist", emptySet()) ?: emptySet()
        return set.contains(cinemaStorageKey(item)) || findLegacyCinemaMatch(set, item) != null
    }

    fun isCinemaWatchlisted(id: String): Boolean {
        val set = prefs.getStringSet("cinema_watchlist", emptySet()) ?: emptySet()
        if (set.contains(id)) return true
        val legacyNumeric = id.substringAfterLast("_")
        if (legacyNumeric != id && set.contains(legacyNumeric)) {
            val wantSeries = id.startsWith("tv_", ignoreCase = true) || id.startsWith("series_", ignoreCase = true)
            val str = prefs.getString("cinema_item_$legacyNumeric", null) ?: return true
            return try {
                cinemaJson.decodeFromString(TmdbItem.serializer(), str).isSeries == wantSeries
            } catch (_: Exception) {
                true
            }
        }
        return false
    }

    fun toggleCinemaWatchlist(item: TmdbItem): Boolean {
        val key = cinemaStorageKey(item)
        val set = (prefs.getStringSet("cinema_watchlist", emptySet()) ?: emptySet()).toMutableSet()
        val legacyMatch = findLegacyCinemaMatch(set, item)
        val isCurrentlySaved = set.contains(key) || legacyMatch != null
        val newState = if (isCurrentlySaved) {
            set.remove(key)
            if (!isCinemaFavorite(key)) {
                prefs.edit().remove("cinema_item_$key").apply()
            }
            if (legacyMatch != null) {
                set.remove(legacyMatch)
                if (!isCinemaFavorite(legacyMatch)) {
                    prefs.edit().remove("cinema_item_$legacyMatch").apply()
                }
            }
            false
        } else {
            set.add(key)
            try {
                val cleanItem = item.copy(selectedSeason = null, selectedEpisode = null)
                val jsonStr = cinemaJson.encodeToString(TmdbItem.serializer(), cleanItem)
                prefs.edit().putString("cinema_item_$key", jsonStr).apply()
            } catch (_: Exception) {}
            true
        }
        prefs.edit().putStringSet("cinema_watchlist", set).apply()
        return newState
    }

    fun toggleCinemaWatchlist(id: String): Boolean {
        val set = (prefs.getStringSet("cinema_watchlist", emptySet()) ?: emptySet()).toMutableSet()
        val newState = if (set.contains(id)) {
            set.remove(id)
            if (!isCinemaFavorite(id)) {
                prefs.edit().remove("cinema_item_$id").apply()
            }
            false
        } else {
            set.add(id)
            true
        }
        prefs.edit().putStringSet("cinema_watchlist", set).apply()
        return newState
    }

    fun getCinemaWatchlist(): List<TmdbItem> {
        val ids = prefs.getStringSet("cinema_watchlist", emptySet()) ?: emptySet()
        return ids.mapNotNull { id ->
            val str = prefs.getString("cinema_item_$id", null) ?: return@mapNotNull null
            try { cinemaJson.decodeFromString(TmdbItem.serializer(), str) } catch (_: Exception) { null }
        }.distinctBy { cinemaStorageKey(it) }
    }

    fun isCinemaFavorite(item: TmdbItem): Boolean {
        val set = prefs.getStringSet("cinema_favorites", emptySet()) ?: emptySet()
        return set.contains(cinemaStorageKey(item)) || findLegacyCinemaMatch(set, item) != null
    }

    fun isCinemaFavorite(id: String): Boolean {
        val set = prefs.getStringSet("cinema_favorites", emptySet()) ?: emptySet()
        if (set.contains(id)) return true
        val legacyNumeric = id.substringAfterLast("_")
        if (legacyNumeric != id && set.contains(legacyNumeric)) {
            val wantSeries = id.startsWith("tv_", ignoreCase = true) || id.startsWith("series_", ignoreCase = true)
            val str = prefs.getString("cinema_item_$legacyNumeric", null) ?: return true
            return try {
                cinemaJson.decodeFromString(TmdbItem.serializer(), str).isSeries == wantSeries
            } catch (_: Exception) {
                true
            }
        }
        return false
    }

    fun toggleCinemaFavorite(item: TmdbItem): Boolean {
        val key = cinemaStorageKey(item)
        val set = (prefs.getStringSet("cinema_favorites", emptySet()) ?: emptySet()).toMutableSet()
        val legacyMatch = findLegacyCinemaMatch(set, item)
        val isCurrentlySaved = set.contains(key) || legacyMatch != null
        val newState = if (isCurrentlySaved) {
            set.remove(key)
            if (!isCinemaWatchlisted(key)) {
                prefs.edit().remove("cinema_item_$key").apply()
            }
            if (legacyMatch != null) {
                set.remove(legacyMatch)
                if (!isCinemaWatchlisted(legacyMatch)) {
                    prefs.edit().remove("cinema_item_$legacyMatch").apply()
                }
            }
            false
        } else {
            set.add(key)
            try {
                val cleanItem = item.copy(selectedSeason = null, selectedEpisode = null)
                val jsonStr = cinemaJson.encodeToString(TmdbItem.serializer(), cleanItem)
                prefs.edit().putString("cinema_item_$key", jsonStr).apply()
            } catch (_: Exception) {}
            true
        }
        prefs.edit().putStringSet("cinema_favorites", set).apply()
        return newState
    }

    fun toggleCinemaFavorite(id: String): Boolean {
        val set = (prefs.getStringSet("cinema_favorites", emptySet()) ?: emptySet()).toMutableSet()
        val newState = if (set.contains(id)) {
            set.remove(id)
            if (!isCinemaWatchlisted(id)) {
                prefs.edit().remove("cinema_item_$id").apply()
            }
            false
        } else {
            set.add(id)
            true
        }
        prefs.edit().putStringSet("cinema_favorites", set).apply()
        return newState
    }

    fun getCinemaFavorites(): List<TmdbItem> {
        val ids = prefs.getStringSet("cinema_favorites", emptySet()) ?: emptySet()
        return ids.mapNotNull { id ->
            val str = prefs.getString("cinema_item_$id", null) ?: return@mapNotNull null
            try { cinemaJson.decodeFromString(TmdbItem.serializer(), str) } catch (_: Exception) { null }
        }.distinctBy { cinemaStorageKey(it) }
    }

    // ─── Completed Cinema Downloads Tracking ───────────────────────────────────
    fun markCinemaDownloadCompleted(filePath: String) {
        val norm = filePath.replace("\\", "/").lowercase().trim()
        val set = (prefs.getStringSet("completed_cinema_downloads", emptySet()) ?: emptySet()).toMutableSet()
        set.add(norm)
        set.add(java.io.File(norm).name)
        prefs.edit().putStringSet("completed_cinema_downloads", set).apply()
    }

    fun isCinemaDownloadCompleted(filePath: String): Boolean {
        val norm = filePath.replace("\\", "/").lowercase().trim()
        val set = prefs.getStringSet("completed_cinema_downloads", emptySet()) ?: emptySet()
        return set.contains(norm) || set.contains(java.io.File(norm).name)
    }

    fun removeCinemaDownloadCompleted(filePath: String) {
        val norm = filePath.replace("\\", "/").lowercase().trim()
        val set = (prefs.getStringSet("completed_cinema_downloads", emptySet()) ?: emptySet()).toMutableSet()
        set.remove(norm)
        set.remove(java.io.File(norm).name)
        prefs.edit().putStringSet("completed_cinema_downloads", set).apply()
    }

    // ─── Episode Watch Progress & Completion Checkmarks ───────────────────────
    fun saveEpisodeProgress(showId: Int, seasonNumber: Int, episodeNumber: Int, positionMs: Long, durationMs: Long) {
        val key = "ep_${showId}_s${seasonNumber}_e${episodeNumber}"
        val isDone = durationMs > 0L && positionMs >= (durationMs * 0.90) // 90% watched = completed
        prefs.edit()
            .putLong("${key}_pos", positionMs)
            .putLong("${key}_dur", durationMs)
            .putBoolean("${key}_done", isDone)
            .putLong("${key}_last_played", System.currentTimeMillis())
            .apply()
        preferencesRevision.longValue++
    }

    fun getEpisodeProgress(showId: Int, seasonNumber: Int, episodeNumber: Int): Pair<Long, Long> {
        val key = "ep_${showId}_s${seasonNumber}_e${episodeNumber}"
        val pos = prefs.getLong("${key}_pos", 0L)
        val dur = prefs.getLong("${key}_dur", 0L)
        return Pair(pos, dur)
    }

    fun isEpisodeCompleted(showId: Int, seasonNumber: Int, episodeNumber: Int): Boolean {
        val key = "ep_${showId}_s${seasonNumber}_e${episodeNumber}"
        return prefs.getBoolean("${key}_done", false)
    }

    fun toggleEpisodeCompleted(showId: Int, seasonNumber: Int, episodeNumber: Int): Boolean {
        val key = "ep_${showId}_s${seasonNumber}_e${episodeNumber}"
        val current = prefs.getBoolean("${key}_done", false)
        val newDone = !current
        prefs.edit()
            .putBoolean("${key}_done", newDone)
            .apply()
        preferencesRevision.longValue++
        return newDone
    }

    // ─── Cinema Watch History ──────────────────────────────────────────────────
    fun saveCinemaWatchHistory(item: TmdbItem, progressMs: Long = 0L, durationMs: Long = 0L) {
        saveCinemaWatchHistory(
            id = item.id,
            title = item.displayName,
            posterUrl = item.fullPosterUrl,
            isSeries = item.isSeries,
            year = item.displayYear,
            progressMs = progressMs,
            durationMs = durationMs
        )
    }

    fun saveCinemaWatchHistory(
        id: Int,
        title: String,
        posterUrl: String?,
        isSeries: Boolean,
        year: String,
        progressMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        val current = getCinemaWatchHistory().toMutableList()
        current.removeAll { it.id == id && it.isSeries == isSeries }
        current.add(
            0,
            CinemaWatchHistoryItem(
                id = id,
                title = title,
                posterUrl = posterUrl,
                isSeries = isSeries,
                year = year,
                timestamp = System.currentTimeMillis(),
                progressMs = progressMs,
                durationMs = durationMs
            )
        )
        val capped = current.take(50)
        cinemaWatchHistoryCache = capped
        try {
            val jsonStr = cinemaJson.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(CinemaWatchHistoryItem.serializer()),
                capped
            )
            prefs.edit().putString("cinema_watch_history", jsonStr).apply()
        } catch (_: Exception) {}
    }

    fun getCinemaWatchHistory(): List<CinemaWatchHistoryItem> {
        cinemaWatchHistoryCache?.let { return it }
        val jsonStr = prefs.getString("cinema_watch_history", null) ?: return emptyList<CinemaWatchHistoryItem>().also {
            cinemaWatchHistoryCache = it
        }
        val parsed = try {
            cinemaJson.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(CinemaWatchHistoryItem.serializer()),
                jsonStr
            )
        } catch (_: Exception) {
            emptyList()
        }
        cinemaWatchHistoryCache = parsed
        return parsed
    }

    fun removeCinemaWatchHistory(id: Int, isSeries: Boolean) {
        val current = getCinemaWatchHistory().toMutableList()
        current.removeAll { it.id == id && it.isSeries == isSeries }
        cinemaWatchHistoryCache = current
        try {
            val jsonStr = cinemaJson.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(CinemaWatchHistoryItem.serializer()),
                current
            )
            prefs.edit().putString("cinema_watch_history", jsonStr).apply()
        } catch (_: Exception) {}
    }

    fun clearCinemaWatchHistory() {
        cinemaWatchHistoryCache = emptyList()
        prefs.edit().remove("cinema_watch_history").apply()
    }

    // Default Home / Starting Tab
    fun getDefaultStartTab(): String {
        return prefs.getString("default_start_tab", "Video") ?: "Video"
    }

    fun setDefaultStartTab(tab: String) {
        prefs.edit().putString("default_start_tab", tab).apply()
    }

    // Sort Order
    fun saveSortOrder(order: String) {
        prefs.edit().putString("sort_order", order).apply()
    }

    fun getSortOrder(): String {
        return prefs.getString("sort_order", "DATE") ?: "DATE"
    }

    // Player Theme & Visual Customizations
    fun getPlayerTheme(): String {
        return prefs.getString("player_theme", "PINK") ?: "PINK"
    }

    fun savePlayerTheme(themeName: String) {
        prefs.edit().putString("player_theme", themeName).apply()
    }

    fun getSubtitleDesign(): Int {
        if (!prefs.getBoolean("subtitle_design_dynamic_v1", false)) {
            val existing = if (prefs.contains("subtitle_design")) prefs.getInt("subtitle_design", 3) else 3
            prefs.edit()
                .putInt("subtitle_design", existing)
                .putBoolean("subtitle_design_dynamic_v1", true)
                .apply()
            return existing
        }
        return prefs.getInt("subtitle_design", 3)
    }

    fun saveSubtitleDesign(design: Int) {
        prefs.edit()
            .putInt("subtitle_design", design)
            .putBoolean("subtitle_design_dynamic_v1", true)
            .apply()
    }

    fun isSignatureViewEnabled(): Boolean {
        return prefs.getBoolean("signature_view_enabled", false)
    }

    fun setSignatureViewEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("signature_view_enabled", enabled).apply()
    }

    fun getSignatureSaturation(): Float {
        return prefs.getFloat("signature_saturation", 1.25f)
    }

    fun setSignatureSaturation(value: Float) {
        prefs.edit().putFloat("signature_saturation", value).apply()
    }

    fun getSignatureSharpness(): Float {
        return prefs.getFloat("signature_sharpness", 0.5f)
    }

    fun setSignatureSharpness(value: Float) {
        prefs.edit().putFloat("signature_sharpness", value).apply()
    }

    fun isAmbientGlowEnabled(): Boolean {
        return prefs.getBoolean("ambient_glow_enabled", true)
    }

    fun setAmbientGlowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("ambient_glow_enabled", enabled).apply()
    }

    fun getVideoAmbientMode(): String {
        val raw = prefs.getString("video_ambient_mode", null)
        return when (raw?.lowercase()) {
            "bright", "dark", "off" -> raw.lowercase()
            else -> "bright"
        }
    }

    fun setVideoAmbientMode(mode: String) {
        val normalized = when (mode.lowercase()) {
            "bright", "dark", "off" -> mode.lowercase()
            else -> "bright"
        }
        prefs.edit()
            .putString("video_ambient_mode", normalized)
            .putBoolean("ambient_glow_enabled", normalized != "off")
            .apply()
    }

    fun isAmbientModeEnabled(): Boolean = getVideoAmbientMode() != "off"

    fun setAmbientModeEnabled(enabled: Boolean) {
        if (enabled) {
            val current = getVideoAmbientMode()
            setVideoAmbientMode(if (current == "off") "bright" else current)
        } else {
            setVideoAmbientMode("off")
        }
    }

    // Music Favorites
    fun toggleMusicFavorite(uri: String) {
        val favs = getMusicFavorites().toMutableSet()
        if (favs.contains(uri)) {
            favs.remove(uri)
        } else {
            favs.add(uri)
        }
        prefs.edit().putStringSet("music_favorites", favs).apply()
    }

    fun getMusicFavorites(): Set<String> {
        return prefs.getStringSet("music_favorites", emptySet()) ?: emptySet()
    }

    fun isMusicFavorite(uri: String): Boolean {
        return getMusicFavorites().contains(uri)
    }

    private fun getRecentSearchesForKey(key: String, maxCount: Int = 3): List<String> {
        val raw = prefs.getString(key, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }.distinct().take(maxCount)
    }

    private fun addRecentSearchForKey(key: String, query: String, maxCount: Int = 3) {
        val clean = query.trim().replace("\n", " ")
        if (clean.length < 2) return
        val updated = (listOf(clean) + getRecentSearchesForKey(key, maxCount).filterNot { it.equals(clean, ignoreCase = true) })
            .take(maxCount)
        prefs.edit().putString(key, updated.joinToString("\n")).apply()
    }

    private fun removeRecentSearchForKey(key: String, query: String, maxCount: Int = 3) {
        val clean = query.trim()
        val updated = getRecentSearchesForKey(key, maxCount).filterNot { it.equals(clean, ignoreCase = true) }
        if (updated.isEmpty()) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, updated.joinToString("\n")).apply()
        }
    }

    // Online Music Recent Searches (ordered newest-first, capped at 3)
    fun getOnlineRecentSearches(): List<String> = getRecentSearchesForKey("online_recent_searches", 3)
    fun addOnlineRecentSearch(query: String) = addRecentSearchForKey("online_recent_searches", query, 3)
    fun removeOnlineRecentSearch(query: String) = removeRecentSearchForKey("online_recent_searches", query, 3)
    fun clearOnlineRecentSearches() { prefs.edit().remove("online_recent_searches").apply() }

    // Offline Music Recent Searches (ordered newest-first, capped at 3)
    fun getOfflineMusicRecentSearches(): List<String> = getRecentSearchesForKey("offline_music_recent_searches", 3)
    fun addOfflineMusicRecentSearch(query: String) = addRecentSearchForKey("offline_music_recent_searches", query, 3)
    fun removeOfflineMusicRecentSearch(query: String) = removeRecentSearchForKey("offline_music_recent_searches", query, 3)

    // Video Home Recent Searches (ordered newest-first, capped at 3)
    fun getVideoRecentSearches(): List<String> = getRecentSearchesForKey("video_recent_searches", 3)
    fun addVideoRecentSearch(query: String) = addRecentSearchForKey("video_recent_searches", query, 3)
    fun removeVideoRecentSearch(query: String) = removeRecentSearchForKey("video_recent_searches", query, 3)

    // MyCinema Recent Searches (ordered newest-first, capped at 3)
    fun getCinemaRecentSearches(): List<String> = getRecentSearchesForKey("cinema_recent_searches", 3)
    fun addCinemaRecentSearch(query: String) = addRecentSearchForKey("cinema_recent_searches", query, 3)
    fun removeCinemaRecentSearch(query: String) = removeRecentSearchForKey("cinema_recent_searches", query, 3)

    // Separate Online Music Played History (up to 100 tracks across JioSaavn + YT Music, newest first)
    fun getOnlinePlayedHistory(): List<MusicItem> =
        OnlineTrackStoreCodec.decode(prefs.getString("online_played_history_v1", null))
            .map { OnlineTrackStoreCodec.toMusicItem(it) }

    fun recordOnlineSongPlayed(song: MusicItem) {
        val rec = OnlineTrackStoreCodec.fromMusicItem(song)
        if (!OnlineTrackStoreCodec.isOnlineTrackUriString(rec.uriStr)) return
        val existing = OnlineTrackStoreCodec.decode(prefs.getString("online_played_history_v1", null))
        val updated = OnlineTrackStoreCodec.recordPlayed(existing, rec)
        prefs.edit().putString("online_played_history_v1", OnlineTrackStoreCodec.encode(updated)).apply()
    }

    fun clearOnlinePlayedHistory() {
        prefs.edit().remove("online_played_history_v1").apply()
    }

    // Separate Online Music Favorites (isolated from offline device library favorites)
    fun getOnlineFavoriteSongs(): List<MusicItem> =
        OnlineTrackStoreCodec.decode(prefs.getString("online_favorite_tracks_v1", null))
            .map { OnlineTrackStoreCodec.toMusicItem(it) }

    fun getOnlineFavoriteUris(): Set<String> =
        OnlineTrackStoreCodec.decode(prefs.getString("online_favorite_tracks_v1", null))
            .mapTo(HashSet()) { it.uriStr }

    fun isOnlineSongFavorite(uri: String): Boolean =
        getOnlineFavoriteUris().contains(uri)

    fun toggleOnlineFavorite(song: MusicItem): Boolean {
        val rec = OnlineTrackStoreCodec.fromMusicItem(song)
        val existing = OnlineTrackStoreCodec.decode(prefs.getString("online_favorite_tracks_v1", null))
        val (updated, added) = OnlineTrackStoreCodec.toggleFavorite(existing, rec)
        prefs.edit().putString("online_favorite_tracks_v1", OnlineTrackStoreCodec.encode(updated)).apply()
        return added
    }

    // Music Library Mode ("ONLINE" default on first visit, remembers last selected section)
    fun getMusicSourceMode(): String {
        val mode = prefs.getString("music_source_mode", "ONLINE")?.uppercase() ?: "ONLINE"
        return if (mode == "OFFLINE") "OFFLINE" else "ONLINE"
    }

    fun setMusicSourceMode(mode: String) {
        val normalized = if (mode.uppercase() == "OFFLINE") "OFFLINE" else "ONLINE"
        prefs.edit().putString("music_source_mode", normalized).apply()
    }

    fun hasSeenOnlineMusicBadge(): Boolean =
        prefs.getBoolean("seen_online_music_badge_v1", false)

    fun markOnlineMusicBadgeSeen() {
        if (!hasSeenOnlineMusicBadge()) {
            prefs.edit().putBoolean("seen_online_music_badge_v1", true).apply()
        }
    }

    // Music Artwork Mode: "CARD" (Square Card, default), "VINYL" (DJ Disc), "SPECTRUM" (Pulse Spectrum)
    fun getMusicArtworkStyle(): String {
        val raw = prefs.getString("music_artwork_style", "CARD") ?: "CARD"
        val resolved = when (raw.uppercase()) {
            "VINYL", "CARD", "SPECTRUM" -> raw.uppercase()
            else -> "CARD"
        }
        if (!prefs.getBoolean("migrated_compact_card_v1", false)) {
            prefs.edit()
                .putString("music_artwork_style", resolved)
                .putBoolean("migrated_compact_card_v1", true)
                .apply()
        }
        return resolved
    }

    fun setMusicArtworkStyle(style: String) {
        val normalized = style.uppercase()
        val validStyle = when (normalized) {
            "VINYL", "CARD", "SPECTRUM" -> normalized
            else -> "CARD"
        }
        prefs.edit()
            .putString("music_artwork_style", validStyle)
            .putBoolean("migrated_compact_card_v1", true)
            .apply()
    }

    // Music Lyrics Display Mode: "STORY_TOP" (default single-line word-synced banner), "FULL_VIEW", or "OFF"
    fun getMusicLyricsMode(): String {
        val raw = prefs.getString("music_lyrics_display_mode", "STORY_TOP") ?: "STORY_TOP"
        return when (raw.uppercase()) {
            "OFF", "STORY_TOP", "FULL_VIEW" -> raw.uppercase()
            else -> "STORY_TOP"
        }
    }

    fun setMusicLyricsMode(mode: String) {
        val valid = when (mode.uppercase()) {
            "OFF", "STORY_TOP", "FULL_VIEW" -> mode.uppercase()
            else -> "STORY_TOP"
        }
        prefs.edit().putString("music_lyrics_display_mode", valid).apply()
    }

    // Feature Introductions & Tour Guides (Disabled)
    fun hasSeenHomeGuide(): Boolean = true
    fun setSeenHomeGuide(seen: Boolean = true) { prefs.edit().putBoolean("has_seen_visual_home_guide_v4", seen).apply() }

    fun hasSeenVideoPlayerGuide(): Boolean = true
    fun setSeenVideoPlayerGuide(seen: Boolean = true) { prefs.edit().putBoolean("has_seen_visual_video_guide_v4", seen).apply() }

    fun hasSeenMusicGuide(): Boolean = true
    fun setSeenMusicGuide(seen: Boolean = true) { prefs.edit().putBoolean("has_seen_visual_music_guide_v4", seen).apply() }

    fun resetAllGuides() {
        prefs.edit()
            .putBoolean("has_seen_visual_home_guide_v4", true)
            .putBoolean("has_seen_visual_video_guide_v4", true)
            .putBoolean("has_seen_visual_music_guide_v4", true)
            .apply()
    }

    // Recently Played Music Tracks (Offline Library History)
    fun recordMusicPlayed(uri: String) {
        if (OnlineTrackStoreCodec.isOnlineTrackUriString(uri)) return
        val currentList = getRecentlyPlayedMusicUris().toMutableList()
        currentList.remove(uri)
        currentList.add(0, uri)
        val trimmed = currentList.take(50)
        prefs.edit().putString("music_played_uris", trimmed.joinToString(";;;")).apply()
        lastProgressUpdate.longValue++
    }

    fun getRecentlyPlayedMusicUris(): List<String> {
        val raw = prefs.getString("music_played_uris", "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split(";;;").filter { it.isNotBlank() }
    }

    // Security & Privacy Shield (FLAG_SECURE)
    fun isPrivacyLockEnabled(): Boolean {
        return prefs.getBoolean("privacy_lock_enabled", false)
    }

    fun setPrivacyLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("privacy_lock_enabled", enabled).apply()
    }

    // ─── Video Progress Management ──────────────────────────────────────────
    fun clearVideoProgress(uri: String) {
        progressCache.remove(uri)
        completedCache.remove(uri)
        // Also remove from played history
        val currentList = getPlayedUris().toMutableList()
        currentList.remove(uri)
        playedUrisCache = currentList.toList()
        prefs.edit()
            .remove("progress_$uri")
            .remove("duration_$uri")
            .remove("timestamp_$uri")
            .remove("completed_$uri")
            .putString("played_uris", currentList.joinToString(";;;"))
            .apply()
        lastProgressUpdate.longValue++
    }

    fun getHiddenHomeVideos(section: VideoHomeSection): Set<String> =
        prefs.getStringSet("hidden_home_videos_${section.folderId}", emptySet()).orEmpty().toSet()

    fun hideHomeVideo(section: VideoHomeSection, uri: String) {
        if (uri.isBlank()) return
        val hidden = getHiddenHomeVideos(section).toMutableSet()
        if (hidden.add(uri)) {
            prefs.edit().putStringSet("hidden_home_videos_${section.folderId}", hidden).apply()
            lastProgressUpdate.longValue++
        }
    }

    fun restoreHomeVideo(section: VideoHomeSection, uri: String) {
        val hidden = getHiddenHomeVideos(section).toMutableSet()
        if (hidden.remove(uri)) {
            prefs.edit().putStringSet("hidden_home_videos_${section.folderId}", hidden).apply()
            lastProgressUpdate.longValue++
        }
    }

    // ─── Pinned Folders ────────────────────────────────────────────────────
    fun getPinnedFolders(): Set<String> {
        return prefs.getStringSet("pinned_folders", emptySet()) ?: emptySet()
    }

    fun pinFolder(folderId: String) {
        val pinned = getPinnedFolders().toMutableSet()
        pinned.add(folderId)
        prefs.edit().putStringSet("pinned_folders", pinned).apply()
    }

    fun unpinFolder(folderId: String) {
        val pinned = getPinnedFolders().toMutableSet()
        pinned.remove(folderId)
        prefs.edit().putStringSet("pinned_folders", pinned).apply()
    }

    fun togglePinFolder(folderId: String) {
        if (isFolderPinned(folderId)) unpinFolder(folderId) else pinFolder(folderId)
    }

    fun isFolderPinned(folderId: String): Boolean {
        return getPinnedFolders().contains(folderId)
    }

    // ─── Media View Type (Detailed List, Compact List, Grid 2, Grid 3, Large Card) ───
    fun getMediaViewType(): MediaViewType {
        val raw = prefs.getString("media_view_type", MediaViewType.DETAILED_LIST.name) ?: MediaViewType.DETAILED_LIST.name
        return runCatching { MediaViewType.valueOf(raw) }.getOrDefault(MediaViewType.DETAILED_LIST)
    }

    fun saveMediaViewType(type: MediaViewType) {
        prefs.edit().putString("media_view_type", type.name).apply()
    }

    // ─── Equalizer & Audio Effects Persistence ────────────────────────────
    fun saveEqSettings(preset: String, bands: List<Float>, bassBoost: Float, virt: Float, enabled: Boolean = true) {
        prefs.edit()
            .putString("eq_preset", preset)
            .putString("eq_bands", bands.joinToString(","))
            .putFloat("eq_bass_boost", bassBoost)
            .putFloat("eq_virtualizer", virt)
            .putBoolean("eq_enabled", enabled)
            .apply()
    }

    fun getEqPreset(): String = prefs.getString("eq_preset", "Flat") ?: "Flat"

    fun getEqBands(): List<Float> {
        val raw = prefs.getString("eq_bands", null) ?: return listOf(0f, 0f, 0f, 0f, 0f)
        return try {
            val parsed = raw.split(",").map { it.trim().toFloat() }
            if (parsed.size >= 5) parsed.take(5) else List(5) { idx -> parsed.getOrElse(idx) { 0f } }
        } catch (_: Exception) {
            listOf(0f, 0f, 0f, 0f, 0f)
        }
    }

    fun getEqBassBoost(): Float = prefs.getFloat("eq_bass_boost", 0.4f)

    fun getEqVirtualizer(): Float = prefs.getFloat("eq_virtualizer", 0.25f)

    fun isEqEnabled(): Boolean = prefs.getBoolean("eq_enabled", true)

    fun getMusicSoundMode(): String = when (val mode = prefs.getString("music_sound_mode", "ORIGINAL")) {
        "BALANCED" -> "ORIGINAL"
        "SPATIAL_3D" -> "LIVE_STAGE"
        else -> mode ?: "ORIGINAL"
    }
    fun setMusicSoundMode(mode: String) { prefs.edit().putString("music_sound_mode", mode).apply() }

    fun getVideoSoundMode(): String = prefs.getString("video_sound_mode", "NORMAL") ?: "NORMAL"
    fun setVideoSoundMode(mode: String) {
        // A selection in Settings applies to every route; in-player choices remain route-specific.
        val editor = prefs.edit().putString("video_sound_mode", mode)
        prefs.all.keys.filter { it.startsWith("video_sound_") && it != "video_sound_mode" && !it.startsWith("video_sound_strength_") }
            .forEach { editor.remove(it) }
        editor.apply()
    }

    fun getVideoModeStrength(kind: String): Float = prefs.getFloat("video_strength_$kind", 1f).coerceIn(0f, 1f)
    fun setVideoModeStrength(kind: String, strength: Float) { prefs.edit().putFloat("video_strength_$kind", strength.coerceIn(0f, 1f)).apply() }
    fun getVideoRouteSoundMode(route: String): String = prefs.getString("video_sound_$route", getVideoSoundMode()) ?: "NORMAL"
    fun setVideoRouteSoundMode(route: String, mode: String) { prefs.edit().putString("video_sound_$route", mode).apply() }
    fun getVideoRouteSoundStrength(route: String): Float = prefs.getFloat("video_sound_strength_$route", 1f).coerceIn(0f, 1f)
    fun setVideoRouteSoundStrength(route: String, strength: Float) { prefs.edit().putFloat("video_sound_strength_$route", strength.coerceIn(0f, 1f)).apply() }
    fun isVideoVolumeLevelingEnabled(route: String): Boolean = prefs.getBoolean("video_leveling_$route", false)
    fun setVideoVolumeLevelingEnabled(route: String, enabled: Boolean) { prefs.edit().putBoolean("video_leveling_$route", enabled).apply() }
    fun getVideoAmbientSpread(): Float = prefs.getFloat("video_ambient_spread", 1.34f).coerceIn(0f, 1.5f)
    fun setVideoAmbientSpread(value: Float) { prefs.edit().putFloat("video_ambient_spread", value.coerceIn(0f, 1.5f)).apply() }
    fun getVideoAmbientSaturation(): Float = prefs.getFloat("video_ambient_saturation", 1.05f).coerceIn(0.4f, 2.5f)
    fun setVideoAmbientSaturation(value: Float) { prefs.edit().putFloat("video_ambient_saturation", value.coerceIn(0.4f, 2.5f)).apply() }
    fun isVideoAmbientBatterySaver(): Boolean = prefs.getBoolean("video_ambient_battery_saver", false)
    fun setVideoAmbientBatterySaver(enabled: Boolean) { prefs.edit().putBoolean("video_ambient_battery_saver", enabled).apply() }
    fun getExternalSubtitleUri(video: String): String? = prefs.getString("subtitle_uri_$video", null)
    fun setExternalSubtitleUri(video: String, uri: String?) { prefs.edit().putString("subtitle_uri_$video", uri).apply() }
    fun getSubtitleDelayMs(video: String): Long = prefs.getLong("subtitle_delay_$video", 0L)
    fun setSubtitleDelayMs(video: String, delay: Long) { prefs.edit().putLong("subtitle_delay_$video", delay.coerceIn(-30_000L, 30_000L)).apply() }
    fun getSubtitleBottomPadding(): Float = prefs.getFloat("subtitle_bottom_padding", 0.08f).coerceIn(0f, 0.4f)
    fun setSubtitleBottomPadding(value: Float) { prefs.edit().putFloat("subtitle_bottom_padding", value.coerceIn(0f, 0.4f)).apply() }

    // ─── Video Picture Profiles & Sharpness Enhancement ────────────────────
    fun getVideoColorProfile(): String = prefs.getString("video_color_profile", "NORMAL") ?: "NORMAL"
    fun setVideoColorProfile(profile: String) { prefs.edit().putString("video_color_profile", profile).apply() }

    fun getVideoSharpnessLevel(): String = prefs.getString("video_sharpness_level", "OFF") ?: "OFF"
    fun setVideoSharpnessLevel(level: String) { prefs.edit().putString("video_sharpness_level", level).apply() }

    fun getVideoCustomContrast(): Float = prefs.getFloat("video_custom_contrast", 1.0f)
    fun setVideoCustomContrast(value: Float) { prefs.edit().putFloat("video_custom_contrast", value).apply() }

    fun getVideoCustomSaturation(): Float = prefs.getFloat("video_custom_saturation", 1.0f)
    fun setVideoCustomSaturation(value: Float) { prefs.edit().putFloat("video_custom_saturation", value).apply() }

    fun getVideoCustomBrightness(): Float = prefs.getFloat("video_custom_brightness", 0.0f)
    fun setVideoCustomBrightness(value: Float) { prefs.edit().putFloat("video_custom_brightness", value).apply() }

    fun getVideoCustomWarmth(): Float = prefs.getFloat("video_custom_warmth", 0.0f)
    fun setVideoCustomWarmth(value: Float) { prefs.edit().putFloat("video_custom_warmth", value).apply() }

    fun getVideoCustomSharpness(): Float = prefs.getFloat("video_custom_sharpness", 0.0f)
    fun setVideoCustomSharpness(value: Float) { prefs.edit().putFloat("video_custom_sharpness", value).apply() }

    fun isSuperAiEnhanceEnabled(): Boolean = prefs.getBoolean("super_ai_enhance_enabled", false)
    fun isVideoHapticsEnabled(): Boolean = prefs.getBoolean("video_haptics_enabled", false)
    fun setVideoHapticsEnabled(enabled: Boolean) { prefs.edit().putBoolean("video_haptics_enabled", enabled).apply() }
    fun isMusicHapticsEnabled(): Boolean = prefs.getBoolean("music_haptics_enabled", false)
    fun setMusicHapticsEnabled(enabled: Boolean) { prefs.edit().putBoolean("music_haptics_enabled", enabled).apply() }
    internal fun getMusicHapticTuning(route: String): com.example.ymediaplayer.player.HapticTuning {
        val defaultSyncMs = if (route == "bluetooth") 95L else -20L
        return com.example.ymediaplayer.player.HapticTuning(
            strength = prefs.getFloat("music_haptic_strength_$route", 1f),
            impactStrength = prefs.getFloat("music_haptic_impact_$route", 1f),
            textureStrength = prefs.getFloat("music_haptic_texture_$route", 1f),
            detail = prefs.getFloat("music_haptic_detail_$route", 1f),
            dynamics = prefs.getFloat("music_haptic_dynamics_$route", 1f / 3f),
            sensitivity = prefs.getFloat("music_haptic_sensitivity_$route", 1f),
            syncMs = prefs.getLong("music_haptic_sync_$route", defaultSyncMs),
            impacts = prefs.getBoolean("music_haptic_impacts_$route", true),
            textures = prefs.getBoolean("music_haptic_textures_$route", true)
        ).bounded()
    }
    internal fun setMusicHapticTuning(route: String, value: com.example.ymediaplayer.player.HapticTuning) {
        val tuning = value.bounded()
        prefs.edit().putFloat("music_haptic_strength_$route", tuning.strength)
            .putFloat("music_haptic_impact_$route", tuning.impactStrength)
            .putFloat("music_haptic_texture_$route", tuning.textureStrength)
            .putFloat("music_haptic_detail_$route", tuning.detail)
            .putFloat("music_haptic_dynamics_$route", tuning.dynamics)
            .putFloat("music_haptic_sensitivity_$route", tuning.sensitivity)
            .putBoolean("music_haptic_impacts_$route", tuning.impacts)
            .putBoolean("music_haptic_textures_$route", tuning.textures)
            .putLong("music_haptic_sync_$route", tuning.syncMs).apply()
    }
    fun getVideoHapticStrength(route: String): Float = prefs.getFloat("video_haptic_strength_$route", 1f)
        .takeIf { it.isFinite() }?.coerceIn(0.25f, 1.5f) ?: 1f
    fun getVideoHapticSyncMs(route: String): Long = prefs.getLong("video_haptic_sync_$route", 0L).coerceIn(-250L, 250L)
    fun setVideoHapticTuning(route: String, strength: Float, offsetMs: Long) {
        prefs.edit().putFloat("video_haptic_strength_$route", (if (strength.isFinite()) strength else 1f).coerceIn(0.25f, 1.5f))
            .putLong("video_haptic_sync_$route", offsetMs.coerceIn(-250L, 250L)).apply()
    }
    internal fun getVideoHapticTuning(route: String) = com.example.ymediaplayer.player.HapticTuning(
        strength = getVideoHapticStrength(route),
        impactStrength = prefs.getFloat("video_haptic_impact_$route", 1f),
        textureStrength = prefs.getFloat("video_haptic_texture_$route", 1f),
        detail = prefs.getFloat("video_haptic_detail_$route", 1f),
        dynamics = prefs.getFloat("video_haptic_dynamics_$route", 1f / 3f),
        sensitivity = prefs.getFloat("video_haptic_sensitivity_$route", 1f),
        syncMs = getVideoHapticSyncMs(route),
        impacts = prefs.getBoolean("video_haptic_impacts_$route", true),
        textures = prefs.getBoolean("video_haptic_textures_$route", true)
    ).bounded()

    internal fun setVideoHapticTuning(route: String, value: com.example.ymediaplayer.player.HapticTuning) {
        val tuning = value.bounded()
        prefs.edit().putFloat("video_haptic_strength_$route", tuning.strength)
            .putFloat("video_haptic_impact_$route", tuning.impactStrength)
            .putFloat("video_haptic_texture_$route", tuning.textureStrength)
            .putFloat("video_haptic_detail_$route", tuning.detail)
            .putFloat("video_haptic_dynamics_$route", tuning.dynamics)
            .putFloat("video_haptic_sensitivity_$route", tuning.sensitivity)
            .putLong("video_haptic_sync_$route", tuning.syncMs)
            .putBoolean("video_haptic_impacts_$route", tuning.impacts)
            .putBoolean("video_haptic_textures_$route", tuning.textures).apply()
    }
    fun getTouchHapticStrength(): Float = prefs.getFloat("touch_haptic_strength", 1f)
        .takeIf { it.isFinite() }?.coerceIn(0.25f, 1.5f) ?: 1f
    fun setTouchHapticStrength(value: Float) {
        prefs.edit().putFloat("touch_haptic_strength", (if (value.isFinite()) value else 1f).coerceIn(0.25f, 1.5f)).apply()
    }
    fun setSuperAiEnhanceEnabled(enabled: Boolean) { prefs.edit().putBoolean("super_ai_enhance_enabled", enabled).apply() }

    // ─── Custom Playlists Persistence ──────────────────────────────────────
    fun getPlaylists(): Map<String, List<String>> {
        val raw = prefs.getString("custom_playlists_json", null) ?: return emptyMap()
        val result = mutableMapOf<String, List<String>>()
        try {
            val json = org.json.JSONObject(raw)
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val array = json.getJSONArray(key)
                val list = mutableListOf<String>()
                for (i in 0 until array.length()) {
                    list.add(array.getString(i))
                }
                result[key] = list
            }
        } catch (_: Exception) {}
        return result
    }

    fun savePlaylists(map: Map<String, List<String>>) {
        try {
            val json = org.json.JSONObject()
            map.forEach { (name, songs) ->
                val array = org.json.JSONArray()
                songs.forEach { array.put(it) }
                json.put(name, array)
            }
            prefs.edit().putString("custom_playlists_json", json.toString()).apply()
        } catch (_: Exception) {}
    }

    fun createPlaylist(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val current = getPlaylists().toMutableMap()
        if (current.containsKey(trimmed)) return false
        current[trimmed] = emptyList()
        savePlaylists(current)
        return true
    }

    fun deletePlaylist(name: String) {
        val current = getPlaylists().toMutableMap()
        current.remove(name)
        savePlaylists(current)
    }

    fun addSongToPlaylist(name: String, songUri: String) {
        val current = getPlaylists().toMutableMap()
        val list = current[name]?.toMutableList() ?: mutableListOf()
        if (!list.contains(songUri)) {
            list.add(songUri)
            current[name] = list
            savePlaylists(current)
        }
    }

    fun removeSongFromPlaylist(name: String, songUri: String) {
        val current = getPlaylists().toMutableMap()
        val list = current[name]?.toMutableList() ?: return
        if (list.remove(songUri)) {
            current[name] = list
            savePlaylists(current)
        }
    }

    // ─── Play Count & Most Played Tracking ────────────────────────────────
    fun incrementPlayCount(songUri: String) {
        val current = prefs.getInt("play_count_$songUri", 0)
        prefs.edit().putInt("play_count_$songUri", current + 1).apply()

        // Track tracked URIs
        val allTracked = prefs.getStringSet("played_songs_uris", emptySet())?.toMutableSet() ?: mutableSetOf()
        allTracked.add(songUri)
        prefs.edit().putStringSet("played_songs_uris", allTracked).apply()
        lastProgressUpdate.longValue++
    }

    fun getPlayCount(songUri: String): Int {
        return prefs.getInt("play_count_$songUri", 0)
    }

    fun getTopPlayedUris(limit: Int = 10): List<String> {
        val allTracked = prefs.getStringSet("played_songs_uris", emptySet()) ?: return emptyList()
        return allTracked.map { uri -> uri to getPlayCount(uri) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    // ─── Video Bookmarks Persistence ──────────────────────────────────────
    fun getBookmarks(videoUri: String): List<Pair<Long, String>> {
        val raw = prefs.getString("bookmarks_$videoUri", null) ?: return emptyList()
        val result = mutableListOf<Pair<Long, String>>()
        try {
            val array = org.json.JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                result.add(obj.getLong("pos") to obj.getString("label"))
            }
        } catch (_: Exception) {}
        return result.sortedBy { it.first }
    }

    fun saveBookmark(videoUri: String, positionMs: Long, label: String) {
        val current = getBookmarks(videoUri).toMutableList()
        current.removeAll { kotlin.math.abs(it.first - positionMs) < 1000L } // Remove duplicate within 1 sec
        current.add(positionMs to label.ifBlank { "Bookmark at ${formatBookmarkTime(positionMs)}" })
        try {
            val array = org.json.JSONArray()
            current.forEach {
                val obj = org.json.JSONObject()
                obj.put("pos", it.first)
                obj.put("label", it.second)
                array.put(obj)
            }
            prefs.edit().putString("bookmarks_$videoUri", array.toString()).apply()
        } catch (_: Exception) {}
    }

    fun deleteBookmark(videoUri: String, positionMs: Long) {
        val current = getBookmarks(videoUri).toMutableList()
        current.removeAll { it.first == positionMs }
        try {
            val array = org.json.JSONArray()
            current.forEach {
                val obj = org.json.JSONObject()
                obj.put("pos", it.first)
                obj.put("label", it.second)
                array.put(obj)
            }
            prefs.edit().putString("bookmarks_$videoUri", array.toString()).apply()
        } catch (_: Exception) {}
    }

    // ─── Playback & Engine Preferences ─────────────────────────────────────────
    fun getResumeMode(): String = prefs.getString("resume_mode", "AUTO") ?: "AUTO"
    fun setResumeMode(mode: String) { prefs.edit().putString("resume_mode", mode).apply() }

    fun isRememberPlaybackSpeed(): Boolean = prefs.getBoolean("remember_playback_speed", true)
    fun setRememberPlaybackSpeed(remember: Boolean) { prefs.edit().putBoolean("remember_playback_speed", remember).apply() }

    fun getLastPlaybackSpeed(): Float = prefs.getFloat("last_playback_speed", 1.0f)
    fun setLastPlaybackSpeed(speed: Float) { prefs.edit().putFloat("last_playback_speed", speed).apply() }

    fun getDoubleTapSeekSeconds(): Int = prefs.getInt("double_tap_seek_seconds", 10)
    fun setDoubleTapSeekSeconds(sec: Int) { prefs.edit().putInt("double_tap_seek_seconds", sec).apply() }

    fun isBackgroundPlayEnabled(): Boolean = prefs.getBoolean("background_play_enabled", true)
    fun setBackgroundPlayEnabled(enabled: Boolean) { prefs.edit().putBoolean("background_play_enabled", enabled).apply() }

    fun isAutoPipEnabled(): Boolean = prefs.getBoolean("auto_pip_enabled", false)
    fun setAutoPipEnabled(enabled: Boolean) { prefs.edit().putBoolean("auto_pip_enabled", enabled).apply() }

    fun isAutoPlayNextEnabled(): Boolean = prefs.getBoolean("auto_play_next_in_playlist", true)
    fun setAutoPlayNextEnabled(enabled: Boolean) { prefs.edit().putBoolean("auto_play_next_in_playlist", enabled).apply() }

    fun isRememberPlaylistQueue(): Boolean = prefs.getBoolean("remember_playlist_queue", true)
    fun setRememberPlaylistQueue(enabled: Boolean) { prefs.edit().putBoolean("remember_playlist_queue", enabled).apply() }

    fun getControlsAutoHideTimeoutMs(): Long = prefs.getLong("controls_auto_hide_timeout_ms", 3500L)
    fun setControlsAutoHideTimeoutMs(ms: Long) { prefs.edit().putLong("controls_auto_hide_timeout_ms", ms).apply() }

    fun getDefaultResizeMode(): Int = prefs.getInt("default_resize_mode", 0) // 0: FIT
    fun setDefaultResizeMode(mode: Int) { prefs.edit().putInt("default_resize_mode", mode).apply() }

    fun getPlayerRepeatMode(): Int = prefs.getInt("player_repeat_mode", 0) // 0: Player.REPEAT_MODE_OFF
    fun setPlayerRepeatMode(mode: Int) { prefs.edit().putInt("player_repeat_mode", mode).apply() }

    fun isNightMode(): Boolean = prefs.getBoolean("player_night_mode", false)
    fun setNightMode(enabled: Boolean) { prefs.edit().putBoolean("player_night_mode", enabled).apply() }

    fun isPlayerMuted(): Boolean = prefs.getBoolean("player_muted", false)
    fun setPlayerMuted(muted: Boolean) { prefs.edit().putBoolean("player_muted", muted).apply() }

    fun getLastPlayerBrightness(): Float = prefs.getFloat("last_player_brightness", -1f)
    fun setLastPlayerBrightness(brightness: Float) { prefs.edit().putFloat("last_player_brightness", brightness).apply() }

    fun isSubtitlesEnabled(): Boolean = prefs.getBoolean("player_subtitles_enabled", true)
    fun setSubtitlesEnabled(enabled: Boolean) { prefs.edit().putBoolean("player_subtitles_enabled", enabled).apply() }

    fun getPreferredSubtitleLanguage(): String = prefs.getString("preferred_subtitle_language", "") ?: ""
    fun setPreferredSubtitleLanguage(lang: String) { prefs.edit().putString("preferred_subtitle_language", lang).apply() }

    fun isHwAccelerationEnabled(): Boolean = prefs.getBoolean("hw_acceleration_enabled", true)
    fun setHwAccelerationEnabled(enabled: Boolean) { prefs.edit().putBoolean("hw_acceleration_enabled", enabled).apply() }

    fun getMemcMode(): String = prefs.getString("memc_mode", "off") ?: "off"
    fun setMemcMode(mode: String) { prefs.edit().putString("memc_mode", mode).apply() }

    fun isKeepScreenAwake(): Boolean = prefs.getBoolean("keep_screen_awake", true)
    fun setKeepScreenAwake(awake: Boolean) { prefs.edit().putBoolean("keep_screen_awake", awake).apply() }

    // ─── Gestures & Controls Preferences ───────────────────────────────────────
    fun isBrightnessGestureEnabled(): Boolean = prefs.getBoolean("gesture_brightness_enabled", true)
    fun setBrightnessGestureEnabled(enabled: Boolean) { prefs.edit().putBoolean("gesture_brightness_enabled", enabled).apply() }

    fun isVolumeGestureEnabled(): Boolean = prefs.getBoolean("gesture_volume_enabled", true)
    fun setVolumeGestureEnabled(enabled: Boolean) { prefs.edit().putBoolean("gesture_volume_enabled", enabled).apply() }

    fun isSeekGestureEnabled(): Boolean = prefs.getBoolean("gesture_seek_enabled", true)
    fun setSeekGestureEnabled(enabled: Boolean) { prefs.edit().putBoolean("gesture_seek_enabled", enabled).apply() }

    fun isAutoBrightnessEnabled(): Boolean = prefs.getBoolean("player_auto_brightness", true)
    fun setAutoBrightnessEnabled(enabled: Boolean) { prefs.edit().putBoolean("player_auto_brightness", enabled).apply() }

    /** Reset per-session manual player brightness so fresh app boots start at Android system brightness. */
    fun resetPlayerBrightnessToSystem() {
        prefs.edit()
            .putBoolean("player_auto_brightness", true)
            .remove("last_player_brightness")
            .apply()
    }

    fun isPlayDuringCallsEnabled(): Boolean = prefs.getBoolean("bypass_audio_focus_interruptions", false)
    fun setPlayDuringCallsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("bypass_audio_focus_interruptions", enabled).apply()
    }

    fun isVideoSwitchGestureEnabled(): Boolean = prefs.getBoolean("gesture_video_switch_enabled", true)
    fun setVideoSwitchGestureEnabled(enabled: Boolean) { prefs.edit().putBoolean("gesture_video_switch_enabled", enabled).apply() }

    fun isDoubleTapCenterPlayPauseEnabled(): Boolean = prefs.getBoolean("double_tap_center_play_pause", true)
    fun setDoubleTapCenterPlayPauseEnabled(enabled: Boolean) { prefs.edit().putBoolean("double_tap_center_play_pause", enabled).apply() }

    fun getPressHoldSpeed(): Float = prefs.getFloat("press_hold_speed", 2.0f)
    fun setPressHoldSpeed(speed: Float) { prefs.edit().putFloat("press_hold_speed", speed).apply() }

    fun isHapticsEnabled(): Boolean = prefs.getBoolean("haptics_enabled", true)
    fun setHapticsEnabled(enabled: Boolean) { prefs.edit().putBoolean("haptics_enabled", enabled).apply() }

    fun isHdrEnabled(): Boolean = prefs.getBoolean("hdr_playback_enabled", true)
    fun setHdrEnabled(enabled: Boolean) { prefs.edit().putBoolean("hdr_playback_enabled", enabled).apply() }

    // ─── Subtitles & Audio Preferences ─────────────────────────────────────────
    fun getSubtitleFontSize(): Int = prefs.getInt("sub_font_size", 18)
    fun setSubtitleFontSize(size: Int) { prefs.edit().putInt("sub_font_size", size).apply() }

    fun getSubtitleColor(): Long = prefs.getLong("sub_color", 0xFFFFFFFFL)
    fun setSubtitleColor(color: Long) { prefs.edit().putLong("sub_color", color).apply() }

    fun isSubtitleBackgroundEnabled(): Boolean = prefs.getBoolean("sub_bg_enabled", false)
    fun setSubtitleBackgroundEnabled(enabled: Boolean) { prefs.edit().putBoolean("sub_bg_enabled", enabled).apply() }

    fun getSubtitleBackgroundStyle(): Int = prefs.getInt("sub_bg_style", 0) // 0: Semi-transparent Black, 1: Solid Black, 2: Frosted Dark Glass, 3: Slate Blue, 4: Warm Amber
    fun setSubtitleBackgroundStyle(style: Int) { prefs.edit().putInt("sub_bg_style", style).apply() }

    fun getSubtitleOutlineStyle(): Int = prefs.getInt("sub_outline_style", 2) // 0: None, 1: Shadow, 2: Bold outline
    fun setSubtitleOutlineStyle(style: Int) { prefs.edit().putInt("sub_outline_style", style).apply() }

    fun isPauseOnHeadsetDisconnect(): Boolean = prefs.getBoolean("pause_on_headset_disconnect", true)
    fun setPauseOnHeadsetDisconnect(enabled: Boolean) { prefs.edit().putBoolean("pause_on_headset_disconnect", enabled).apply() }

    fun getPreferredAudioLanguage(): String = prefs.getString("preferred_audio_language", "DEFAULT") ?: "DEFAULT"
    fun setPreferredAudioLanguage(lang: String) { prefs.edit().putString("preferred_audio_language", lang).apply() }

    fun isWifiOnlyDownloadEnabled(): Boolean = prefs.getBoolean("wifi_only_download", false)
    fun setWifiOnlyDownloadEnabled(enabled: Boolean) { prefs.edit().putBoolean("wifi_only_download", enabled).apply() }

    // ─── Library & Folders Preferences ─────────────────────────────────────────
    fun isShowContinueWatching(): Boolean = prefs.getBoolean("show_continue_watching", true)
    fun setShowContinueWatching(show: Boolean) {
        prefs.edit().putBoolean("show_continue_watching", show).apply()
        lastProgressUpdate.longValue++
    }

    fun getContinueWatchingLimit(): Int = prefs.getInt("continue_watching_limit", 20)
    fun setContinueWatchingLimit(limit: Int) {
        prefs.edit().putInt("continue_watching_limit", limit).apply()
        lastProgressUpdate.longValue++
    }

    fun isShowRecentlyAdded(): Boolean = prefs.getBoolean("show_recently_added", true)
    fun setShowRecentlyAdded(show: Boolean) {
        prefs.edit().putBoolean("show_recently_added", show).apply()
        lastProgressUpdate.longValue++
    }

    fun getExcludeShortClipsSeconds(): Int = prefs.getInt("exclude_short_clips_seconds", 0)
    fun setExcludeShortClipsSeconds(sec: Int) {
        prefs.edit().putInt("exclude_short_clips_seconds", sec).apply()
        lastProgressUpdate.longValue++
    }

    fun isExcludeHiddenFolders(): Boolean = prefs.getBoolean("exclude_hidden_folders", true)
    fun setExcludeHiddenFolders(enabled: Boolean) {
        prefs.edit().putBoolean("exclude_hidden_folders", enabled).apply()
        lastProgressUpdate.longValue++
    }

    fun isConfirmDeleteEnabled(): Boolean = prefs.getBoolean("confirm_delete_enabled", true)
    fun setConfirmDeleteEnabled(enabled: Boolean) { prefs.edit().putBoolean("confirm_delete_enabled", enabled).apply() }

    // ─── Music Preferences ─────────────────────────────────────────────────────
    fun isGaplessPlaybackEnabled(): Boolean = prefs.getBoolean("gapless_playback_enabled", true)
    fun setGaplessPlaybackEnabled(enabled: Boolean) { prefs.edit().putBoolean("gapless_playback_enabled", enabled).apply() }

    fun isResumeOnHeadsetConnect(): Boolean = prefs.getBoolean("resume_on_headset_connect", false)
    fun setResumeOnHeadsetConnect(enabled: Boolean) { prefs.edit().putBoolean("resume_on_headset_connect", enabled).apply() }

    fun getCrossfadeDurationSeconds(): Int = prefs.getInt("crossfade_duration_seconds", 0)
    fun setCrossfadeDurationSeconds(seconds: Int) { prefs.edit().putInt("crossfade_duration_seconds", seconds).apply() }

    fun getDefaultSleepTimerMinutes(): Int = prefs.getInt("default_sleep_timer_minutes", 30)
    fun setDefaultSleepTimerMinutes(minutes: Int) { prefs.edit().putInt("default_sleep_timer_minutes", minutes).apply() }

    fun isSleepTimerFadeOutEnabled(): Boolean = prefs.getBoolean("sleep_timer_fade_out", true)
    fun setSleepTimerFadeOutEnabled(enabled: Boolean) { prefs.edit().putBoolean("sleep_timer_fade_out", enabled).apply() }

    fun isAudioFocusDuckingEnabled(): Boolean = prefs.getBoolean("audio_focus_ducking", true)
    fun setAudioFocusDuckingEnabled(enabled: Boolean) { prefs.edit().putBoolean("audio_focus_ducking", enabled).apply() }

    fun isLockscreenControlsEnabled(): Boolean = prefs.getBoolean("lockscreen_controls_enabled", true)
    fun setLockscreenControlsEnabled(enabled: Boolean) { prefs.edit().putBoolean("lockscreen_controls_enabled", enabled).apply() }

    fun isIncludeAudioRecordingsEnabled(): Boolean = prefs.getBoolean("music_include_audio_recordings", false)
    fun setIncludeAudioRecordingsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("music_include_audio_recordings", enabled).apply()
        lastProgressUpdate.longValue++
    }

    fun isIncludeRingtonesEnabled(): Boolean = prefs.getBoolean("music_include_ringtones", false)
    fun setIncludeRingtonesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("music_include_ringtones", enabled).apply()
        lastProgressUpdate.longValue++
    }

    // ─── UI & Visual Customization Preferences ─────────────────────────────────
    fun getAmbientGlowStrength(): Float = prefs.getFloat("ambient_glow_strength", 1.0f)
    fun setAmbientGlowStrength(strength: Float) {
        prefs.edit().putFloat("ambient_glow_strength", strength).apply()
        lastProgressUpdate.longValue++
    }

    fun getAmbientGlowSpread(): Float = prefs.getFloat("ambient_glow_spread", 0.94f).coerceIn(0.4f, 2.5f)
    fun setAmbientGlowSpread(spread: Float) {
        prefs.edit().putFloat("ambient_glow_spread", spread.coerceIn(0.4f, 2.5f)).apply()
        lastProgressUpdate.longValue++
    }

    fun getAmbientGlowSaturation(): Float = prefs.getFloat("ambient_glow_saturation", 2.32f).coerceIn(0.4f, 2.5f)
    fun setAmbientGlowSaturation(sat: Float) {
        prefs.edit().putFloat("ambient_glow_saturation", sat.coerceIn(0.4f, 2.5f)).apply()
        lastProgressUpdate.longValue++
    }

    fun getUiCornerStyle(): String = prefs.getString("ui_corner_style", "EXTRA") ?: "EXTRA"
    fun setUiCornerStyle(style: String) {
        prefs.edit().putString("ui_corner_style", style).apply()
        lastProgressUpdate.longValue++
    }

    // ─── Maintenance & Clean-up ────────────────────────────────────────────────
    fun clearContinueWatchingHistory() {
        val played = getPlayedUris()
        val editor = prefs.edit()
        for (uri in played) {
            editor.remove("progress_$uri")
            editor.remove("duration_$uri")
            editor.remove("timestamp_$uri")
            editor.remove("completed_$uri")
        }
        editor.remove("played_uris")
        editor.apply()
        clearCache()
        lastProgressUpdate.longValue++
    }

    fun clearAllBookmarks() {
        val allKeys = prefs.all.keys.filter { it.startsWith("bookmarks_") }
        val editor = prefs.edit()
        allKeys.forEach { editor.remove(it) }
        editor.apply()
    }

    fun resetAllSettingsToDefaults() {
        val enhancementKeys = prefs.all.keys.filter {
            it.startsWith("video_strength_") || it.startsWith("video_sound_") ||
            it.startsWith("video_leveling_") || it.startsWith("video_ambient_") ||
            it.startsWith("video_custom_") || it.startsWith("subtitle_delay_") || it.startsWith("video_haptic_") ||
            it.startsWith("music_haptic_")
        }
        val enhancementEditor = prefs.edit()
        enhancementKeys.forEach { enhancementEditor.remove(it) }
        enhancementEditor.remove("video_color_profile").remove("video_sharpness_level")
            .remove("video_haptics_enabled").remove("music_haptics_enabled").remove("touch_haptic_strength")
            .remove("super_ai_enhance_enabled").remove("subtitle_bottom_padding")
            .remove("ambient_glow_strength").remove("ambient_glow_spread").remove("ambient_glow_saturation")
            .remove("video_ambient_spread").remove("video_ambient_saturation").apply()
        prefs.edit()
            .remove("player_theme").remove("subtitle_design")
            .remove("hdr_playback_enabled")
            .remove("sub_bg_enabled")
            .remove("play_during_calls")
            .remove("bypass_audio_focus_interruptions")
            .remove("music_artwork_style")
            .remove("music_sound_mode")
            .remove("music_include_audio_recordings")
            .remove("music_include_ringtones")
            .remove("ui_corner_style")
            .remove("player_auto_brightness")
            .remove("eq_preset").remove("eq_bands").remove("eq_bass_boost")
            .remove("eq_virtualizer").remove("eq_enabled")
            .remove("auto_check_updates").remove("last_update_check_time").remove("skipped_update_tag")
            .remove("resume_mode")
            .remove("remember_playback_speed")
            .remove("last_playback_speed")
            .remove("double_tap_seek_seconds")
            .remove("background_play_enabled")
            .remove("auto_pip_enabled")
            .remove("auto_play_next_in_playlist")
            .remove("remember_playlist_queue")
            .remove("controls_auto_hide_timeout_ms")
            .remove("default_resize_mode")
            .remove("player_repeat_mode")
            .remove("player_night_mode")
            .remove("player_muted")
            .remove("last_player_brightness")
            .remove("player_subtitles_enabled")
            .remove("preferred_subtitle_language")
            .remove("hw_acceleration_enabled")
            .remove("memc_mode")
            .remove("keep_screen_awake")
            .remove("gesture_brightness_enabled")
            .remove("gesture_volume_enabled")
            .remove("gesture_seek_enabled")
            .remove("gesture_video_switch_enabled")
            .remove("double_tap_center_play_pause")
            .remove("press_hold_speed")
            .remove("haptics_enabled")
            .remove("sub_font_size")
            .remove("sub_color")
            .remove("sub_bg_style")
            .remove("sub_outline_style")
            .remove("pause_on_headset_disconnect")
            .remove("preferred_audio_language")
            .remove("show_continue_watching")
            .remove("continue_watching_limit")
            .remove("show_recently_added")
            .remove("exclude_short_clips_seconds")
            .remove("exclude_hidden_folders")
            .remove("confirm_delete_enabled")
            .remove("gapless_playback_enabled")
            .remove("resume_on_headset_connect")
            .remove("crossfade_duration_seconds")
            .remove("default_sleep_timer_minutes")
            .remove("sleep_timer_fade_out")
            .remove("audio_focus_ducking")
            .remove("lockscreen_controls_enabled")
            .remove("signature_view_enabled")
            .remove("signature_saturation")
            .remove("signature_sharpness")
            .remove("ambient_glow_enabled")
            .remove("ambient_glow_strength")
            .remove("ambient_glow_spread")
            .remove("ambient_glow_saturation")
            .remove("video_ambient_spread")
            .remove("video_ambient_saturation")
            .remove("media_view_type")
            .remove("sort_order")
            .remove("app_landscape_orientation_enabled")
            .apply()
        lastProgressUpdate.longValue++
    }

    fun isAppLandscapeOrientationEnabled(): Boolean =
        prefs.getBoolean("app_landscape_orientation_enabled", false)

    fun setAppLandscapeOrientationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("app_landscape_orientation_enabled", enabled).apply()
        lastProgressUpdate.longValue++
    }

    private fun formatBookmarkTime(ms: Long): String {
        val s = ms / 1000
        val m = s / 60
        val sec = s % 60
        return String.format(java.util.Locale.getDefault(), "%02d:%02d", m, sec)
    }

    // ─── In-App Auto-Updater Settings ──────────────────────────────────────────
    fun isAutoCheckUpdatesEnabled(): Boolean = prefs.getBoolean("auto_check_updates", true)
    fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_check_updates", enabled).apply()
    }

    fun getLastUpdateCheckTime(): Long = prefs.getLong("last_update_check_time", 0L)
    fun setLastUpdateCheckTime(time: Long) {
        prefs.edit().putLong("last_update_check_time", time).apply()
    }

    fun getSkippedUpdateTag(): String? = prefs.getString("skipped_update_tag", null)
    fun setSkippedUpdateTag(tag: String?) {
        prefs.edit().putString("skipped_update_tag", tag).apply()
    }

    fun getLastSeenAppVersionCode(): Int = prefs.getInt("last_seen_app_version_code", 0)
    fun setLastSeenAppVersionCode(code: Int) {
        prefs.edit().putInt("last_seen_app_version_code", code).apply()
    }
}

/** Comprehensive sort options for media files (videos, folders, music). */
enum class SortOrder(val displayName: String) {
    DATE("Date Added (Newest)"),
    DATE_ASC("Date Added (Oldest)"),
    NAME("Name (A to Z)"),
    NAME_DESC("Name (Z to A)"),
    SIZE("Size (Largest)"),
    SIZE_ASC("Size (Smallest)"),
    DURATION("Duration (Longest)"),
    DURATION_ASC("Duration (Shortest)");

    companion object {
        fun fromString(name: String?): SortOrder {
            return runCatching { valueOf(name ?: "") }.getOrDefault(DATE)
        }
    }
}

fun List<VideoItem>.sortVideosWithOrder(order: SortOrder): List<VideoItem> {
    return when (order) {
        SortOrder.DATE -> sortedByDescending { it.dateAdded.takeIf { d -> d > 0 } ?: it.id }
        SortOrder.DATE_ASC -> sortedBy { it.dateAdded.takeIf { d -> d > 0 } ?: it.id }
        SortOrder.NAME -> sortedBy { it.title.lowercase() }
        SortOrder.NAME_DESC -> sortedByDescending { it.title.lowercase() }
        SortOrder.SIZE -> sortedByDescending { it.size }
        SortOrder.SIZE_ASC -> sortedBy { it.size }
        SortOrder.DURATION -> sortedByDescending { it.duration }
        SortOrder.DURATION_ASC -> sortedBy { it.duration }
    }
}

fun List<VideoFolder>.sortFoldersWithOrder(order: SortOrder): List<VideoFolder> {
    return when (order) {
        SortOrder.DATE -> {
            val dateMap = associateWith { folder -> folder.videos.maxOfOrNull { it.dateAdded.takeIf { d -> d > 0 } ?: it.id } ?: 0L }
            sortedByDescending { dateMap[it] ?: 0L }
        }
        SortOrder.DATE_ASC -> {
            val dateMap = associateWith { folder -> folder.videos.minOfOrNull { it.dateAdded.takeIf { d -> d > 0 } ?: it.id } ?: Long.MAX_VALUE }
            sortedBy { dateMap[it] ?: Long.MAX_VALUE }
        }
        SortOrder.NAME -> sortedBy { it.name.lowercase() }
        SortOrder.NAME_DESC -> sortedByDescending { it.name.lowercase() }
        SortOrder.SIZE -> {
            val sizeMap = associateWith { folder -> folder.videos.sumOf { it.size } }
            sortedByDescending { sizeMap[it] ?: 0L }
        }
        SortOrder.SIZE_ASC -> {
            val sizeMap = associateWith { folder -> folder.videos.sumOf { it.size } }
            sortedBy { sizeMap[it] ?: 0L }
        }
        SortOrder.DURATION -> {
            val durMap = associateWith { folder -> folder.videos.sumOf { it.duration } }
            sortedByDescending { durMap[it] ?: 0L }
        }
        SortOrder.DURATION_ASC -> {
            val durMap = associateWith { folder -> folder.videos.sumOf { it.duration } }
            sortedBy { durMap[it] ?: 0L }
        }
    }
}

fun List<MusicItem>.sortMusicWithOrder(order: SortOrder): List<MusicItem> {
    return when (order) {
        SortOrder.DATE -> sortedWith(compareByDescending<MusicItem> { it.dateAdded.takeIf { d -> d > 0 } ?: it.id }.thenByDescending { it.id })
        SortOrder.DATE_ASC -> sortedWith(compareBy<MusicItem> { it.dateAdded.takeIf { d -> d > 0 } ?: it.id }.thenBy { it.id })
        SortOrder.NAME -> sortedBy { it.title.lowercase() }
        SortOrder.NAME_DESC -> sortedByDescending { it.title.lowercase() }
        SortOrder.SIZE -> sortedByDescending { it.size }
        SortOrder.SIZE_ASC -> sortedBy { it.size }
        SortOrder.DURATION -> sortedByDescending { it.duration }
        SortOrder.DURATION_ASC -> sortedBy { it.duration }
    }
}

/** View modes for media files. */
enum class MediaViewType(val displayName: String) {
    DETAILED_LIST("Detailed List"),
    COMPACT_LIST("Compact List"),
    GRID_2("Grid (2 Columns)"),
    GRID_3("Grid (3 Columns)"),
    LARGE_CARD("Large Card / Feed")
}
