package com.example.ymediaplayer.player

import com.example.ymediaplayer.ui.SubtitleTimeline

import android.content.Context
import android.util.Log
import com.example.ymediaplayer.mycinema.data.DnsOverHttpsClient
import com.example.ymediaplayer.mycinema.data.TmdbApiClient
import com.example.ymediaplayer.mycinema.data.TorrentEpisodeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

data class OnlineSubtitle(
    val id: String,
    val url: String,
    val languageCode: String,
    val languageName: String,
    val fileName: String,
    val releaseName: String?
)

object OnlineSubtitleManager {
    private const val TAG = "OnlineSubtitleManager"
    private val httpClient by lazy { DnsOverHttpsClient.client }
    private val tmdbClient by lazy { TmdbApiClient() }

    fun cleanMediaTitle(raw: String): String {
        var s = raw
        // Remove file extension
        s = s.replace(Regex("\\.[a-zA-Z0-9]{2,4}$"), "")
        // Replace punctuation / separators
        s = s.replace('.', ' ').replace('_', ' ').replace('-', ' ')
        // Remove episode markers (e.g. S01E02, 1x02, Season 1 Episode 2) and trailing release tags
        s = s.replace(Regex("(?i)\\bS\\d{1,2}\\s*E\\d{1,3}(?:\\s*[-~–to]+\\s*E?\\d{1,3})?\\b.*"), "")
        s = s.replace(Regex("(?i)\\b\\d{1,2}x\\d{1,3}\\b.*"), "")
        s = s.replace(Regex("(?i)\\bSeason\\s*\\d{1,2}(?:\\s*(?:Episode|Ep)\\s*\\d{1,3})?\\b.*"), "")
        // Remove video quality, rip type, audio codecs, group tags
        s = s.replace(Regex("(?i)\\b(1080p|720p|4k|2160p|bluray|blu-ray|web-?dl|webrip|hdr|hdr10|hevc|x264|x265|h264|h265|aac|ddp|ac3|dts|yify|yts|proper|repack|dvdrip|brrip|bdrip|remux)\\b.*"), "")
        // Trim multiple spaces
        return s.replace(Regex("\\s+"), " ").trim()
    }

    suspend fun searchOnlineSubtitles(
        title: String,
        explicitImdbId: String? = null,
        isSeries: Boolean = false,
        season: Int? = null,
        episode: Int? = null,
        tmdbId: Int? = null
    ): List<OnlineSubtitle> = withContext(Dispatchers.IO) {
        val parsedEpisode = if (season == null || episode == null) {
            TorrentEpisodeParser.parse(title)
        } else {
            null
        }
        val effectiveSeason = season?.takeIf { it > 0 } ?: parsedEpisode?.primarySeason
        val effectiveEpisode = episode?.takeIf { it > 0 } ?: parsedEpisode?.primaryEpisode
        val effectiveIsSeries = isSeries || (effectiveSeason != null && effectiveEpisode != null)

        val imdbId = when {
            !explicitImdbId.isNullOrBlank() && explicitImdbId.startsWith("tt", ignoreCase = true) -> explicitImdbId
            tmdbId != null && tmdbId > 0 -> {
                val resolved = tmdbClient.getImdbIdForTmdb(effectiveIsSeries, tmdbId)
                if (resolved.startsWith("tt", ignoreCase = true)) resolved
                else resolveImdbId(title, preferSeries = effectiveIsSeries)
            }
            else -> resolveImdbId(title, preferSeries = effectiveIsSeries)
        }
        if (imdbId.isBlank()) return@withContext emptyList()

        fetchSubtitlesForImdb(
            imdbId = imdbId,
            isSeries = effectiveIsSeries,
            season = effectiveSeason,
            episode = effectiveEpisode
        )
    }

    private suspend fun resolveImdbId(query: String, preferSeries: Boolean = false): String {
        val clean = cleanMediaTitle(query)
        if (clean.isBlank()) return ""

        val searchTypes = if (preferSeries) listOf("series", "movie") else listOf("movie", "series")
        for (catalogType in searchTypes) {
            try {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = "https://v3-cinemeta.strem.io/catalog/$catalogType/top/search=$encoded.json"
                val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string() ?: ""
                        val json = JSONObject(body)
                        val metas = json.optJSONArray("metas")
                        if (metas != null && metas.length() > 0) {
                            val id = metas.getJSONObject(0).optString("id", "")
                            if (id.startsWith("tt")) return id
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Cinemeta $catalogType search failed: ${e.message}")
            }
        }

        // Try TMDB search as fallback
        try {
            val results = tmdbClient.searchMulti(clean)
            val preferred = if (preferSeries) {
                results.firstOrNull { it.mediaType == "tv" } ?: results.firstOrNull()
            } else {
                results.firstOrNull { it.mediaType == "movie" } ?: results.firstOrNull()
            }
            if (preferred != null) {
                val imdb = tmdbClient.getImdbIdForTmdb(preferred.mediaType == "tv", preferred.id)
                if (imdb.startsWith("tt")) return imdb
            }
        } catch (e: Exception) {
            Log.d(TAG, "TMDB resolution failed: ${e.message}")
        }

        return ""
    }

    suspend fun fetchSubtitlesForImdb(
        imdbId: String,
        isSeries: Boolean = false,
        season: Int? = null,
        episode: Int? = null
    ): List<OnlineSubtitle> = withContext(Dispatchers.IO) {
        coroutineScope {
            val stremioDeferred = async {
                withTimeoutOrNull(8_000L) {
                    fetchStremioOpenSubtitles(imdbId, isSeries, season, episode)
                } ?: emptyList()
            }
            val indonesianDeferred = async {
                withTimeoutOrNull(8_000L) {
                    fetchDedicatedIndonesianSubtitles(imdbId, isSeries, season, episode)
                } ?: emptyList()
            }

            val indonesianList = indonesianDeferred.await()
            val stremioList = stremioDeferred.await()

            mergeSubtitles(stremioList, indonesianList)
        }
    }

    internal fun buildStremioSubtitleUrl(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?
    ): String {
        val baseId = imdbId.trim().substringBefore(":")
        return if (isSeries && season != null && episode != null && season > 0 && episode > 0) {
            "https://opensubtitles-v3.strem.io/subtitles/series/$baseId:$season:$episode.json"
        } else if (imdbId.contains(":")) {
            "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId.json"
        } else {
            "https://opensubtitles-v3.strem.io/subtitles/movie/$baseId.json"
        }
    }

    internal fun buildRestOpenSubtitlesIndonesianUrl(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?
    ): String? {
        val numericId = imdbId.trim().removePrefix("tt").substringBefore(":").filter { it.isDigit() }
        if (numericId.isBlank()) return null
        return if (isSeries && season != null && episode != null && season > 0 && episode > 0) {
            "https://rest.opensubtitles.org/search/imdbid-$numericId/season-$season/episode-$episode/sublanguageid-ind"
        } else {
            "https://rest.opensubtitles.org/search/imdbid-$numericId/sublanguageid-ind"
        }
    }

    private fun fetchStremioOpenSubtitles(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?
    ): List<OnlineSubtitle> {
        val url = buildStremioSubtitleUrl(imdbId, isSeries, season, episode)
        return try {
            val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val json = JSONObject(body)
                val subsArray = json.optJSONArray("subtitles") ?: return emptyList()

                val list = mutableListOf<OnlineSubtitle>()
                for (i in 0 until subsArray.length()) {
                    val item = subsArray.getJSONObject(i)
                    val subUrl = item.optString("url")
                    if (subUrl.isBlank()) continue

                    val langCode = item.optString("lang", "eng").lowercase()
                    val langName = languageCodeToName(langCode)
                    val fileName = item.optString("subtitleFileName", "subtitle_${i + 1}.srt")
                    val releaseName = item.optString("movieReleaseName", "")

                    list.add(
                        OnlineSubtitle(
                            id = item.optString("id", i.toString()),
                            url = subUrl,
                            languageCode = langCode,
                            languageName = langName,
                            fileName = fileName,
                            releaseName = releaseName.ifBlank { null }
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            Log.e(TAG, "OpenSubtitles Stremio fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchDedicatedIndonesianSubtitles(
        imdbId: String,
        isSeries: Boolean,
        season: Int?,
        episode: Int?
    ): List<OnlineSubtitle> {
        val url = buildRestOpenSubtitlesIndonesianUrl(imdbId, isSeries, season, episode) ?: return emptyList()
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TemporaryUserAgent")
                .header("X-User-Agent", "TemporaryUserAgent")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string()?.trim() ?: return emptyList()
                if (!body.startsWith("[")) return emptyList()
                parseRestOpenSubtitlesJson(body)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Dedicated Indonesian subtitle fetch failed: ${e.message}")
            emptyList()
        }
    }

    internal fun parseRestOpenSubtitlesJson(rawJson: String): List<OnlineSubtitle> {
        val array = runCatching { Json.parseToJsonElement(rawJson).jsonArray }.getOrNull() ?: return emptyList()
        val list = mutableListOf<OnlineSubtitle>()
        for (i in array.indices) {
            val item = runCatching { array[i].jsonObject }.getOrNull() ?: continue
            val subUrl = item["SubDownloadLink"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (subUrl.isBlank()) continue

            val rawLang = item["SubLanguageID"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: item["ISO639"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "ind"
            val langCode = rawLang.lowercase()
            val langName = languageCodeToName(langCode)
            val fileName = item["SubFileName"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: "indonesian_${i + 1}.srt"
            val releaseName = item["MovieReleaseName"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
            val subId = item["IDSubtitleFile"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: "os_ind_$i"

            list.add(
                OnlineSubtitle(
                    id = subId,
                    url = subUrl,
                    languageCode = langCode,
                    languageName = langName,
                    fileName = fileName,
                    releaseName = releaseName
                )
            )
        }
        return list
    }

    internal fun subtitleLanguagePriority(languageName: String): Int = when (languageName.trim().lowercase()) {
        "english" -> 0
        "hindi" -> 1
        "tamil" -> 2
        "telugu" -> 3
        "malayalam" -> 4
        "bengali" -> 5
        "kannada" -> 6
        "indonesian" -> 7
        else -> 8
    }

    internal fun mergeSubtitles(
        primary: List<OnlineSubtitle>,
        secondary: List<OnlineSubtitle>
    ): List<OnlineSubtitle> {
        val seenKeys = HashSet<String>()
        val merged = mutableListOf<OnlineSubtitle>()
        for (sub in primary + secondary) {
            val key = "${sub.languageCode}:${sub.id}:${sub.fileName.lowercase()}"
            if (seenKeys.add(key)) {
                merged.add(sub)
            }
        }
        return merged.sortedWith(
            compareBy<OnlineSubtitle> { subtitleLanguagePriority(it.languageName) }
                .thenBy { if (subtitleLanguagePriority(it.languageName) == 8) it.languageName else "" }
        )
    }

    internal fun maybeGunzipBytes(bytes: ByteArray): ByteArray {
        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            return runCatching {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
            }.getOrDefault(bytes)
        }
        return bytes
    }

    suspend fun downloadSubtitle(context: Context, subtitle: OnlineSubtitle, season: Int = 0, episode: Int = 0): File? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(subtitle.url).header("User-Agent", "Mozilla/5.0").build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val text = SubtitleTimeline.readText(resp.body.byteStream(), subtitle.languageName, season, episode) ?: return@withContext null

                val subDir = File(context.filesDir, "subtitles")
                if (!subDir.exists()) subDir.mkdirs()

                val cleanName = subtitle.fileName.replace(Regex("[^a-zA-Z0-9.-]"), "_")
                val id = "${subtitle.languageCode}_${subtitle.id}".replace(Regex("[^a-zA-Z0-9.-]"), "_")
                val finalFile = File(subDir, "${id.take(80)}_${cleanName.take(100)}.txt")
                android.util.AtomicFile(finalFile).let { target ->
                    val output = target.startWrite()
                    try {
                        output.write(text.toByteArray(Charsets.UTF_8))
                        target.finishWrite(output)
                    } catch (e: Exception) {
                        target.failWrite(output)
                        throw e
                    }
                }
                finalFile
            }
        } catch (e: Exception) {
            Log.e(TAG, "Subtitle download failed: ${e.message}")
            null
        }
    }

    fun languageCodeToName(code: String): String = when (code.lowercase().trim()) {
        "eng", "en" -> "English"
        "hin", "hi" -> "Hindi"
        "spa", "es" -> "Spanish"
        "fra", "fre", "fr" -> "French"
        "ger", "deu", "de" -> "German"
        "ita", "it" -> "Italian"
        "rus", "ru" -> "Russian"
        "ara", "ar" -> "Arabic"
        "tam", "ta" -> "Tamil"
        "tel", "te" -> "Telugu"
        "mal", "ml" -> "Malayalam"
        "ben", "bn" -> "Bengali"
        "kan", "kn" -> "Kannada"
        "mar", "mr" -> "Marathi"
        "pan", "pa" -> "Punjabi"
        "kor", "ko" -> "Korean"
        "jpn", "ja" -> "Japanese"
        "zho", "zh", "chi" -> "Chinese"
        "por", "pt", "pob" -> "Portuguese"
        "ind", "id", "in", "id-id", "indonesian" -> "Indonesian"
        "may", "msa", "ms" -> "Malay"
        "tur", "tr" -> "Turkish"
        "vie", "vi" -> "Vietnamese"
        "tha", "th" -> "Thai"
        "pol", "pl" -> "Polish"
        "nld", "dut", "nl" -> "Dutch"
        "swe", "sv" -> "Swedish"
        "ell", "gre", "el" -> "Greek"
        "heb", "he" -> "Hebrew"
        else -> code.uppercase()
    }
}
