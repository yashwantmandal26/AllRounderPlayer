package com.example.ymediaplayer.player

import android.content.Context
import android.util.Log
import com.example.ymediaplayer.data.online.YouTubeInnertubeClient
import com.example.ymediaplayer.mycinema.data.DnsOverHttpsClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val endTimeMs: Long = 0L,
    val words: List<LyricWord> = emptyList()
)

data class SongLyrics(
    val title: String,
    val artist: String,
    val lines: List<LyricLine>,
    val plainLyrics: String? = null,
    val isSynced: Boolean = lines.isNotEmpty(),
    val sourceName: String = "Synced",
    val hasWordSync: Boolean = lines.any { it.words.isNotEmpty() }
)

object LrclibLyricsManager {
    private const val TAG = "LrclibLyricsManager"
    private const val LRCLIB_UA = "AllRounderMediaPlayer/3.0 (https://github.com/yashwantmandal26/AllRounderPlayer)"
    private const val YT_MUSIC_ANDROID_VERSION = "8.39.42"
    private const val YT_MUSIC_ANDROID_UA =
        "com.google.android.apps.youtube.music/8.39.42 (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip"

    private val LYRICSPLUS_MIRRORS = listOf(
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.prjktla.workers.dev"
    )

    private val httpClient by lazy { DnsOverHttpsClient.client }

    suspend fun getLyrics(
        context: Context,
        title: String,
        artist: String,
        durationSeconds: Int = 0,
        ytVideoId: String? = null
    ): SongLyrics? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanMusicTitle(title)
        val coreTitle = extractCoreTitle(cleanTitle)
        val cleanArtist = cleanMusicArtist(artist)
        val primaryArtist = extractPrimaryArtist(cleanArtist)
        if (cleanTitle.isBlank()) return@withContext null

        val cacheKeyTitle = coreTitle.ifBlank { cleanTitle }
        val cacheKeyArtist = primaryArtist.ifBlank { cleanArtist }
        val cached = getCachedLyrics(context, cacheKeyTitle, cacheKeyArtist, ytVideoId)
        if (cached != null && cached.isSynced && cached.hasWordSync) return@withContext cached

        var bestSyncedFallback: SongLyrics? = cached?.takeIf { it.isSynced }
        var bestPlain: SongLyrics? = cached

        // Run real word-by-word LyricsPlus, LRCLIB, and YT Music in parallel for fast accurate resolution
        val (wordSynced, ytResult, lrcResult) = coroutineScope {
            val wordDeferred = async {
                fetchFromLyricsPlus(
                    title = coreTitle.ifBlank { cleanTitle },
                    fallbackTitle = cleanTitle,
                    artist = primaryArtist.ifBlank { cleanArtist },
                    durationSeconds = durationSeconds
                )
            }
            val ytDeferred = async {
                if (!ytVideoId.isNullOrBlank()) {
                    fetchYouTubeMusicLyrics(ytVideoId, cleanTitle, cleanArtist)
                } else {
                    null
                }
            }
            val lrcDeferred = async {
                fetchFromLrclibCascade(cleanTitle, coreTitle, cleanArtist, primaryArtist, durationSeconds)
            }
            Triple(wordDeferred.await(), ytDeferred.await(), lrcDeferred.await())
        }

        // Priority 1: Real studio word/syllable-synced lyrics (Apple Music / Musixmatch via LyricsPlus or enhanced LRC)
        val exactWordWinner = listOfNotNull(wordSynced, lrcResult, ytResult)
            .firstOrNull { it.isSynced && it.hasWordSync }
        if (exactWordWinner != null) {
            saveCachedLyrics(context, cacheKeyTitle, cacheKeyArtist, ytVideoId, exactWordWinner)
            return@withContext exactWordWinner
        }

        // Priority 2: Official YT Music synced (when exact videoId matches) or duration-matched LRCLIB synced
        val syncedWinner = when {
            ytResult?.isSynced == true -> ytResult
            lrcResult?.isSynced == true -> lrcResult
            wordSynced?.isSynced == true -> wordSynced
            bestSyncedFallback != null -> bestSyncedFallback
            else -> null
        }
        if (syncedWinner != null) {
            saveCachedLyrics(context, cacheKeyTitle, cacheKeyArtist, ytVideoId, syncedWinner)
            return@withContext syncedWinner
        }

        // Priority 3: YT search or plain lyrics fallback
        bestPlain = wordSynced ?: ytResult ?: lrcResult ?: bestPlain
        if (bestPlain == null && ytVideoId.isNullOrBlank()) {
            val ytMatched = fetchYouTubeLyricsBySearch(coreTitle.ifBlank { cleanTitle }, primaryArtist, durationSeconds)
            if (ytMatched?.isSynced == true) {
                saveCachedLyrics(context, cacheKeyTitle, cacheKeyArtist, null, ytMatched)
                return@withContext ytMatched
            }
            bestPlain = ytMatched
        }
        if (bestPlain == null && primaryArtist.isNotBlank()) {
            bestPlain = fetchFromLyricsOvh(coreTitle.ifBlank { cleanTitle }, primaryArtist)
        }

        if (bestPlain != null) {
            saveCachedLyrics(context, cacheKeyTitle, cacheKeyArtist, ytVideoId, bestPlain)
        }
        bestPlain
    }

    /**
     * Fetches studio-timed word-by-word / syllable-level lyrics from LyricsPlus mirrors.
     */
    private fun fetchFromLyricsPlus(
        title: String,
        fallbackTitle: String,
        artist: String,
        durationSeconds: Int
    ): SongLyrics? {
        val titleCandidates = listOf(title, fallbackTitle).filter { it.isNotBlank() }.distinct()
        for (mirror in LYRICSPLUS_MIRRORS) {
            for (t in titleCandidates) {
                val parsed = queryLyricsPlusEndpoint(mirror, t, artist, durationSeconds)
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun queryLyricsPlusEndpoint(
        baseUrl: String,
        title: String,
        artist: String,
        durationSeconds: Int
    ): SongLyrics? {
        return try {
            val sb = StringBuilder("$baseUrl/v2/lyrics/get?title=${URLEncoder.encode(title, "UTF-8")}")
            if (artist.isNotBlank()) {
                sb.append("&artist=${URLEncoder.encode(artist, "UTF-8")}")
            }
            if (durationSeconds > 0) {
                sb.append("&duration=$durationSeconds")
            }
            sb.append("&source=apple,musixmatch-word,spotify")

            val req = Request.Builder()
                .url(sb.toString())
                .header("User-Agent", LRCLIB_UA)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body.string()
                if (body.isBlank()) return null
                parseLyricsPlusJson(JSONObject(body), title, artist, durationSeconds)
            }
        } catch (e: Exception) {
            Log.d(TAG, "queryLyricsPlusEndpoint failed ($baseUrl): ${e.message}")
            null
        }
    }

    internal fun parseLyricsPlusJson(
        root: JSONObject,
        defaultTitle: String,
        defaultArtist: String,
        expectedDurationSeconds: Int = 0
    ): SongLyrics? {
        val meta = root.optJSONObject("metadata")
        val type = root.optString("type").trim()
        val respTitle = meta?.optString("title").orEmpty().ifBlank { defaultTitle }
        val respArtist = meta?.optString("artist").orEmpty().ifBlank { defaultArtist }

        // Guard against remix/extended mismatch if response has wrong title variant
        if (isMismatchVariant(defaultTitle, respTitle)) return null

        val arr = root.optJSONArray("lyrics") ?: return null
        if (arr.length() == 0) return null

        val lines = ArrayList<LyricLine>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val lineStart = item.optLong("time", -1L)
            val lineDur = item.optLong("duration", 0L).coerceAtLeast(0L)
            val lineText = item.optString("text").trim()
            if (lineStart < 0L || lineText.isEmpty()) continue
            val lineEnd = (lineStart + lineDur).coerceAtLeast(lineStart)

            val sylArr = item.optJSONArray("syllabus")
            val words = if (sylArr != null && sylArr.length() > 0) {
                mergeSyllablesToWords(sylArr, lineStart)
            } else {
                emptyList()
            }

            lines.add(
                LyricLine(
                    timeMs = lineStart,
                    text = lineText,
                    endTimeMs = lineEnd,
                    words = words
                )
            )
        }

        if (lines.isEmpty()) return null
        val sorted = lines.sortedBy { it.timeMs }

        // Reject degraded Apple TTML feeds where lines/words are artificially packed ~10-65ms apart
        if (isDegenerateTimingFeed(sorted)) {
            return null
        }

        // Guard against timing mismatch: if last lyric timestamp runs way beyond the playing audio duration
        if (expectedDurationSeconds > 0) {
            val expectedEndMs = expectedDurationSeconds * 1000L
            val lastStartMs = sorted.last().timeMs
            if (lastStartMs > expectedEndMs + 28_000L) {
                return null
            }
        }

        val isWordType = type.equals("Word", ignoreCase = true) ||
            type.equals("Syllable", ignoreCase = true) ||
            sorted.any { it.words.isNotEmpty() }
        val provider = meta?.optString("source").orEmpty().ifBlank { "Word Sync" }
        return SongLyrics(
            title = respTitle,
            artist = respArtist,
            lines = sorted,
            plainLyrics = null,
            isSynced = true,
            sourceName = "$provider Word-Sync",
            hasWordSync = isWordType
        )
    }

    /**
     * Detects malformed feeds (e.g. partial TTML conversions) where multi-word lines are packed
     * unrealistically close (< 220ms gaps) or carry placeholder 10-160ms line durations.
     */
    internal fun isDegenerateTimingFeed(sortedLines: List<LyricLine>): Boolean {
        if (sortedLines.size < 4) return false
        var tightGapCount = 0
        val gapTotal = sortedLines.size - 1
        for (i in 0 until gapTotal) {
            if ((sortedLines[i + 1].timeMs - sortedLines[i].timeMs) < 220L) {
                tightGapCount++
            }
        }
        val tinyDurCount = sortedLines.count { line ->
            line.text.length >= 8 && line.endTimeMs > line.timeMs && (line.endTimeMs - line.timeMs) < 160L
        }
        return (tightGapCount * 5 >= gapTotal * 2) || (tinyDurCount * 2 >= sortedLines.size)
    }

    /**
     * Merges sub-word syllables (e.g., "is" + "n't ") into whole display words while
     * preserving exact millisecond start/end boundaries across the merged syllables.
     */
    internal fun mergeSyllablesToWords(sylArr: JSONArray, fallbackStartMs: Long): List<LyricWord> {
        val merged = ArrayList<LyricWord>(sylArr.length())
        var curText = StringBuilder()
        var curStart = -1L
        var curEnd = -1L

        fun flush() {
            val clean = curText.toString().trim()
            if (clean.isNotEmpty() && curStart >= 0L) {
                merged.add(
                    LyricWord(
                        startMs = curStart,
                        endMs = curEnd.coerceAtLeast(curStart + 60L),
                        text = clean
                    )
                )
            }
            curText.clear()
            curStart = -1L
            curEnd = -1L
        }

        for (i in 0 until sylArr.length()) {
            val s = sylArr.optJSONObject(i) ?: continue
            val rawSyl = s.optString("text")
            if (rawSyl.isEmpty()) continue
            if (rawSyl.isBlank()) {
                if (curText.isNotEmpty()) flush()
                continue
            }
            if (rawSyl.first().isWhitespace() && curText.isNotEmpty()) {
                flush()
            }
            val st = s.optLong("time", fallbackStartMs).coerceAtLeast(0L)
            val dur = s.optLong("duration", 120L).coerceAtLeast(40L)
            val en = st + dur

            if (curStart < 0L) curStart = st
            curEnd = maxOf(curEnd, en)
            curText.append(rawSyl)

            if (rawSyl.last().isWhitespace()) {
                flush()
            }
        }
        flush()
        for (i in 0 until merged.size - 1) {
            val cur = merged[i]
            val next = merged[i + 1]
            if (cur.endMs > next.startMs && next.startMs > cur.startMs + 40L) {
                merged[i] = cur.copy(endMs = next.startMs)
            }
        }
        return merged
    }

    private fun isMismatchVariant(expectedTitle: String, candidateTitle: String): Boolean {
        val exp = expectedTitle.lowercase(Locale.ROOT)
        val cand = candidateTitle.lowercase(Locale.ROOT)
        val markers = listOf("remix", "slowed", "reverb", "sped up", "nightcore", "lofi", "lo-fi", "instrumental", "karaoke", "live", "acoustic")
        return markers.any { marker -> cand.contains(marker) && !exp.contains(marker) }
    }

    private fun fetchFromLrclibCascade(
        cleanTitle: String,
        coreTitle: String,
        cleanArtist: String,
        primaryArtist: String,
        durationSeconds: Int
    ): SongLyrics? {
        var plainFallback: SongLyrics? = null

        val artistVariants = listOf(primaryArtist, cleanArtist)
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("") }
        val titleVariants = listOf(cleanTitle, coreTitle)
            .filter { it.isNotBlank() }
            .distinct()

        // Step 1: Exact /api/get
        for (t in titleVariants) {
            for (a in artistVariants) {
                val exact = fetchExactLyrics(t, a, durationSeconds)
                if (exact?.isSynced == true) return exact
                if (plainFallback == null && exact != null) plainFallback = exact
            }
        }

        // Step 2: Structured /api/search?track_name=...&artist_name=...
        for (t in titleVariants) {
            for (a in artistVariants) {
                if (a.isBlank()) continue
                val res = searchLrclibStructured(t, a, durationSeconds)
                if (res?.isSynced == true) return res
                if (plainFallback == null && res != null) plainFallback = res
            }
        }

        // Step 3: Free-text /api/search?q=...
        val queries = buildList {
            for (t in titleVariants) {
                for (a in artistVariants) {
                    if (a.isNotBlank()) add("$t $a")
                }
            }
            titleVariants.forEach { add(it) }
            // Handle "Artist - Title" filenames when artist metadata was missing
            if (primaryArtist.isBlank() && cleanTitle.contains(" - ")) {
                val right = cleanTitle.substringAfter(" - ").trim()
                val left = cleanTitle.substringBefore(" - ").trim()
                if (right.isNotBlank() && left.isNotBlank()) add("$right $left")
            }
        }.distinct()

        for (q in queries) {
            val res = searchLrclibQuery(q, coreTitle.ifBlank { cleanTitle }, primaryArtist, durationSeconds)
            if (res?.isSynced == true) return res
            if (plainFallback == null && res != null) plainFallback = res
        }

        return plainFallback
    }

    private fun cleanMusicTitle(title: String): String {
        var out = title
            .replace(Regex("\\.[a-zA-Z0-9]{2,4}$"), "")
            .replace(Regex("\\([^)]*(?:from|feat\\.?|ft\\.?|official|lyric|audio|video|remaster|slowed|reverb|lofi|lo-fi|version|visualizer|4k|hd|hq)[^)]*\\)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\[[^\\]]*(?:from|feat\\.?|ft\\.?|official|lyric|audio|video|remaster|slowed|reverb|lofi|lo-fi|version|visualizer|4k|hd|hq)[^\\]]*\\]", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?i)\\b(official\\s*video|official\\s*audio|lyric\\s*video|full\\s*video|full\\s*song|remastered|remaster|hd|hq|4k)\\b"), " ")
            .replace(Regex("\\[.*?\\]|\\(.*?\\)"), " ")
            .replace(Regex("\""), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        out = out.trimEnd('-', '|', ':', '•', ' ')
        return out
    }

    private fun extractCoreTitle(cleanTitle: String): String {
        return cleanTitle
            .split(Regex("\\s+[|:]\\s+|\\s+-\\s+"), limit = 2)
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.length >= 2 }
            ?: cleanTitle
    }

    private fun cleanMusicArtist(artist: String): String {
        val trimmed = artist.trim()
        if (trimmed.isBlank() ||
            trimmed.equals("<unknown>", ignoreCase = true) ||
            trimmed.contains("unknown", ignoreCase = true) ||
            trimmed.equals("YouTube Music", ignoreCase = true) ||
            trimmed.equals("YT Music", ignoreCase = true) ||
            trimmed.equals("JioSaavn Artist", ignoreCase = true)
        ) {
            return ""
        }
        return trimmed
    }

    private fun extractPrimaryArtist(artist: String): String {
        if (artist.isBlank()) return ""
        return artist
            .split(Regex(",|&|/|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bx\\b", RegexOption.IGNORE_CASE))
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
    }

    private fun fetchExactLyrics(title: String, artist: String, duration: Int): SongLyrics? {
        return try {
            val encTitle = URLEncoder.encode(title, "UTF-8")
            var url = "https://lrclib.net/api/get?track_name=$encTitle"
            if (artist.isNotBlank()) {
                url += "&artist_name=${URLEncoder.encode(artist, "UTF-8")}"
            }
            if (duration > 0) {
                url += "&duration=$duration"
            }

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", LRCLIB_UA)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body.string()
                parseLrclibItemJson(JSONObject(body), title, artist)
            }
        } catch (e: Exception) {
            Log.d(TAG, "fetchExactLyrics failed: ${e.message}")
            null
        }
    }

    private fun searchLrclibStructured(title: String, artist: String, durationSeconds: Int): SongLyrics? {
        val url = "https://lrclib.net/api/search?track_name=${URLEncoder.encode(title, "UTF-8")}" +
            "&artist_name=${URLEncoder.encode(artist, "UTF-8")}"
        return executeLrclibSearch(url, title, artist, durationSeconds)
    }

    private fun searchLrclibQuery(
        query: String,
        expectedTitle: String,
        expectedArtist: String,
        durationSeconds: Int
    ): SongLyrics? {
        val url = "https://lrclib.net/api/search?q=${URLEncoder.encode(query, "UTF-8")}"
        return executeLrclibSearch(url, expectedTitle, expectedArtist, durationSeconds)
    }

    private fun executeLrclibSearch(
        url: String,
        expectedTitle: String,
        expectedArtist: String,
        durationSeconds: Int
    ): SongLyrics? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", LRCLIB_UA)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body.string()
                val arr = JSONArray(body)
                if (arr.length() == 0) return null

                val normExpectedTitle = normalizeToken(expectedTitle)
                val normExpectedArtist = normalizeToken(expectedArtist)

                var bestSynced: Pair<Int, SongLyrics>? = null
                var bestPlain: Pair<Int, SongLyrics>? = null

                for (i in 0 until arr.length().coerceAtMost(15)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val parsed = parseLrclibItemJson(item, expectedTitle, expectedArtist) ?: continue
                    val itemDuration = item.optDouble("duration", 0.0).toInt()
                    val normItemTitle = normalizeToken(parsed.title)
                    val normItemArtist = normalizeToken(parsed.artist)

                    // Guard against remix/slowed/live/instrumental mismatch when searching
                    if (isMismatchVariant(expectedTitle, parsed.title)) continue

                    // Guard against wildly unrelated tracks when searching title-only
                    val titleMatches = normExpectedTitle.isBlank() ||
                        normItemTitle.contains(normExpectedTitle) ||
                        normExpectedTitle.contains(normItemTitle)
                    if (!titleMatches) continue

                    var score = 0
                    if (normItemTitle == normExpectedTitle) score += 45
                    if (normExpectedArtist.isNotBlank() &&
                        (normItemArtist.contains(normExpectedArtist) || normExpectedArtist.contains(normItemArtist))
                    ) {
                        score += 35
                    }
                    if (durationSeconds > 0 && itemDuration > 0) {
                        val diff = abs(itemDuration - durationSeconds)
                        if (diff > 28) continue
                        score += (30 - diff * 2).coerceAtLeast(-30)
                    }

                    if (parsed.isSynced) {
                        if (bestSynced == null || score > bestSynced.first) {
                            bestSynced = score to parsed
                        }
                    } else if (bestPlain == null || score > bestPlain.first) {
                        bestPlain = score to parsed
                    }
                }

                bestSynced?.second ?: bestPlain?.second
            }
        } catch (e: Exception) {
            Log.d(TAG, "executeLrclibSearch failed: ${e.message}")
            null
        }
    }

    private fun parseLrclibItemJson(json: JSONObject, defaultTitle: String, defaultArtist: String): SongLyrics? {
        if (json.optBoolean("instrumental", false)) return null
        val track = json.optString("trackName", defaultTitle).ifBlank { defaultTitle }
        val artist = json.optString("artistName", defaultArtist).ifBlank { defaultArtist }
        val synced = json.optString("syncedLyrics")
        val plain = json.optString("plainLyrics")

        if (synced.isBlank() && plain.isBlank()) return null

        val lines = if (synced.isNotBlank()) parseLrc(synced) else emptyList()
        return SongLyrics(
            title = track,
            artist = artist,
            lines = lines,
            plainLyrics = plain.ifBlank { null },
            isSynced = lines.isNotEmpty(),
            sourceName = if (lines.isNotEmpty()) "LRCLIB Synced" else "LRCLIB"
        )
    }

    private suspend fun fetchYouTubeLyricsBySearch(
        title: String,
        artist: String,
        durationSeconds: Int
    ): SongLyrics? {
        return runCatching {
            val query = if (artist.isNotBlank()) "$title $artist" else title
            val candidates = YouTubeInnertubeClient.searchSongs(query, limit = 4)
            if (candidates.isEmpty()) return null
            val normTitle = normalizeToken(title)
            val best = candidates.firstOrNull { cand ->
                val titleOk = normalizeToken(cand.title).let {
                    it.contains(normTitle) || normTitle.contains(it)
                }
                val durSec = (cand.duration / 1000L).toInt()
                val durOk = durationSeconds <= 0 || durSec <= 0 || abs(durSec - durationSeconds) <= 15
                titleOk && durOk
            } ?: candidates.firstOrNull() ?: return null
            val videoId = YouTubeInnertubeClient.extractVideoId(best.uri) ?: return null
            fetchYouTubeMusicLyrics(videoId, title, artist)
        }.getOrNull()
    }

    private fun fetchYouTubeMusicLyrics(
        videoId: String,
        fallbackTitle: String,
        fallbackArtist: String
    ): SongLyrics? {
        return try {
            val nextPayload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "ANDROID_MUSIC")
                        put("clientVersion", YT_MUSIC_ANDROID_VERSION)
                        put("hl", "en")
                        put("gl", "IN")
                    })
                })
                put("videoId", videoId)
            }.toString()

            val nextReq = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/next?prettyPrint=false")
                .post(nextPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Content-Type", "application/json")
                .header("User-Agent", YT_MUSIC_ANDROID_UA)
                .build()

            val nextBody = httpClient.newCall(nextReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body.string()
            }
            val browseMatch = Regex("""MPLYt[A-Za-z0-9_-]+""").find(nextBody) ?: return null
            val lyricsBrowseId = browseMatch.value

            val browsePayload = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "ANDROID_MUSIC")
                        put("clientVersion", YT_MUSIC_ANDROID_VERSION)
                        put("hl", "en")
                        put("gl", "IN")
                    })
                })
                put("browseId", lyricsBrowseId)
            }.toString()

            val browseReq = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false")
                .post(browsePayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Content-Type", "application/json")
                .header("User-Agent", YT_MUSIC_ANDROID_UA)
                .build()

            val browseBody = httpClient.newCall(browseReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body.string()
            }
            val root = JSONObject(browseBody)

            // 1. Official timed synced lyrics (ANDROID_MUSIC timedLyricsModel)
            val timedArr = findJsonArray(root, "timedLyricsData")
            if (timedArr != null && timedArr.length() > 0) {
                val parsedLines = ArrayList<LyricLine>(timedArr.length())
                for (i in 0 until timedArr.length()) {
                    val entry = timedArr.optJSONObject(i) ?: continue
                    val rawLine = entry.optString("lyricLine").trim()
                    if (rawLine.isEmpty()) continue
                    val cue = entry.optJSONObject("cueRange") ?: continue
                    val startMs = cue.optString("startTimeMilliseconds").toLongOrNull() ?: continue
                    val endMs = cue.optString("endTimeMilliseconds").toLongOrNull() ?: startMs
                    val text = if (rawLine == "♪") {
                        if ((endMs - startMs) >= 3500L) "♪  •  ♪" else continue
                    } else {
                        rawLine
                    }
                    parsedLines.add(LyricLine(timeMs = startMs, text = text, endTimeMs = endMs.coerceAtLeast(startMs)))
                }
                if (parsedLines.isNotEmpty()) {
                    return SongLyrics(
                        title = fallbackTitle,
                        artist = fallbackArtist,
                        lines = parsedLines.sortedBy { it.timeMs },
                        isSynced = true,
                        sourceName = "YouTube Music Synced"
                    )
                }
            }

            // 2. Fallback to plain YT Music description shelf lyrics if track only has unsynced lyrics
            val shelf = findJsonObject(root, "musicDescriptionShelfRenderer")
            val runs = shelf?.optJSONObject("description")?.optJSONArray("runs")
            if (runs != null && runs.length() > 0) {
                val plain = buildString {
                    for (i in 0 until runs.length()) {
                        append(runs.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }.trim()
                if (plain.isNotBlank()) {
                    return SongLyrics(
                        title = fallbackTitle,
                        artist = fallbackArtist,
                        lines = emptyList(),
                        plainLyrics = plain,
                        isSynced = false,
                        sourceName = "YouTube Music"
                    )
                }
            }
            null
        } catch (e: Exception) {
            Log.d(TAG, "fetchYouTubeMusicLyrics failed: ${e.message}")
            null
        }
    }

    private fun fetchFromLyricsOvh(title: String, artist: String): SongLyrics? {
        return try {
            val encArtist = URLEncoder.encode(artist, "UTF-8").replace("+", "%20")
            val encTitle = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
            val req = Request.Builder()
                .url("https://api.lyrics.ovh/v1/$encArtist/$encTitle")
                .header("User-Agent", LRCLIB_UA)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = JSONObject(resp.body.string()).optString("lyrics").trim()
                if (raw.isBlank()) return null
                SongLyrics(
                    title = title,
                    artist = artist,
                    lines = emptyList(),
                    plainLyrics = raw,
                    isSynced = false,
                    sourceName = "Lyrics.ovh"
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "fetchFromLyricsOvh failed: ${e.message}")
            null
        }
    }

    private fun findJsonArray(node: Any?, targetKey: String): JSONArray? {
        when (node) {
            is JSONObject -> {
                node.optJSONArray(targetKey)?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    findJsonArray(node.opt(k), targetKey)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findJsonArray(node.opt(i), targetKey)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findJsonObject(node: Any?, targetKey: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(targetKey)?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    findJsonObject(node.opt(k), targetKey)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findJsonObject(node.opt(i), targetKey)?.let { return it }
                }
            }
        }
        return null
    }

    private fun normalizeToken(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun parseEnhancedWords(rawBody: String, lineStartMs: Long): List<LyricWord> {
        val wordTagRegex = Regex("<(\\d{1,2}):(\\d{2}(?:\\.\\d+)?)>")
        val matches = wordTagRegex.findAll(rawBody).toList()
        if (matches.isEmpty()) return emptyList()

        val rawEntries = ArrayList<Pair<Long, String>>(matches.size)
        for (i in matches.indices) {
            val m = matches[i]
            val min = m.groupValues[1].toLongOrNull() ?: 0L
            val sec = m.groupValues[2].toFloatOrNull() ?: 0f
            val tsMs = ((min * 60_000L) + (sec * 1000f).toLong()).coerceAtLeast(lineStartMs)
            val segStart = m.range.last + 1
            val segEnd = if (i + 1 < matches.size) matches[i + 1].range.first else rawBody.length
            val chunk = rawBody.substring(segStart, segEnd).trim()
            if (chunk.isNotEmpty()) {
                rawEntries.add(tsMs to chunk)
            }
        }
        if (rawEntries.isEmpty()) return emptyList()

        // Split multi-word chunks evenly if a timestamp spans multiple words, and set accurate endMs
        val expanded = ArrayList<Pair<Long, String>>(rawEntries.size * 2)
        for (i in rawEntries.indices) {
            val (startTs, chunkText) = rawEntries[i]
            val nextTs = if (i + 1 < rawEntries.size) rawEntries[i + 1].first else (startTs + 450L)
            val subTokens = chunkText.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (subTokens.size <= 1) {
                expanded.add(startTs to chunkText)
            } else {
                val span = (nextTs - startTs).coerceAtLeast(subTokens.size * 120L)
                val step = span / subTokens.size
                for (wIdx in subTokens.indices) {
                    expanded.add((startTs + step * wIdx) to subTokens[wIdx])
                }
            }
        }
        return expanded.mapIndexed { idx, (startTs, wordText) ->
            val endTs = if (idx + 1 < expanded.size) {
                expanded[idx + 1].first.coerceAtLeast(startTs + 90L)
            } else {
                startTs + (wordText.length.coerceAtLeast(2) * 85L).coerceIn(220L, 650L)
            }
            LyricWord(startMs = startTs, endMs = endTs, text = wordText)
        }
    }

    /**
     * Resolves word-by-word timestamps for any synced line: uses native enhanced LRC
     * word cues if present, or distributes natural speech-weighted timings across the line window.
     */
    fun resolveLineWords(
        lines: List<LyricLine>,
        lineIndex: Int,
        trackDurationMs: Long = 0L
    ): List<LyricWord> {
        val line = lines.getOrNull(lineIndex) ?: return emptyList()
        if (line.words.isNotEmpty()) {
            val wordSpan = (line.words.last().endMs - line.words.first().startMs).coerceAtLeast(0L)
            val isSyntheticTinyWords = line.words.size >= 2 && wordSpan < (line.words.size * 70L)
            if (!isSyntheticTinyWords) return line.words
        }

        val tokens = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val nextStart = lines.getOrNull(lineIndex + 1)?.timeMs ?: 0L
        val hasExplicitEnd = line.endTimeMs > line.timeMs + 200L
        val rawEnd = when {
            hasExplicitEnd && nextStart > line.timeMs -> minOf(line.endTimeMs, nextStart)
            hasExplicitEnd -> line.endTimeMs
            nextStart > line.timeMs -> nextStart
            trackDurationMs > line.timeMs -> minOf(trackDurationMs, line.timeMs + 4800L)
            else -> line.timeMs + 3200L
        }
        val rawGapMs = (rawEnd - line.timeMs).coerceAtLeast(450L)
        val syllablesPerToken = IntArray(tokens.size) { idx ->
            countVocalSyllables(tokens[idx])
        }
        val totalSyllables = syllablesPerToken.sum().coerceAtLeast(1)
        val estimatedMaxVocalMs = maxOf(1300L, totalSyllables * 380L + tokens.size * 180L)
        val activeSpanMs = if (hasExplicitEnd) {
            (rawGapMs * 0.94f).toLong().coerceAtLeast(450L)
        } else {
            minOf((rawGapMs * 0.88f).toLong().coerceAtLeast(500L), estimatedMaxVocalMs)
        }

        val weights = FloatArray(tokens.size) { idx ->
            val tok = tokens[idx]
            val syl = syllablesPerToken[idx].toFloat()
            val letterFactor = tok.count { it.isLetterOrDigit() }.coerceAtLeast(1) * 0.25f
            val pauseBonus = if (tok.lastOrNull()?.let { ch -> ch in ",.;!?" } == true) 1.2f else 0f
            (syl * 2.1f) + letterFactor + 0.8f + pauseBonus
        }
        val totalWeight = weights.sum().coerceAtLeast(1f)

        var accWeight = 0f
        return List(tokens.size) { idx ->
            val wStart = line.timeMs + (activeSpanMs * (accWeight / totalWeight)).toLong()
            accWeight += weights[idx]
            val wEnd = (line.timeMs + (activeSpanMs * (accWeight / totalWeight)).toLong())
                .coerceAtLeast(wStart + 80L)
            LyricWord(startMs = wStart, endMs = wEnd, text = tokens[idx])
        }
    }

    fun parseLrc(lrcText: String): List<LyricLine> {
        val list = mutableListOf<LyricLine>()
        val lineTagRegex = Regex("\\[(\\d{1,2}):(\\d{2}(?:\\.\\d+)?)\\]")
        val wordTagRegex = Regex("<\\d{1,2}:\\d{2}(?:\\.\\d+)?>")
        for (rawLine in lrcText.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val matches = lineTagRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) continue
            val rawBody = trimmed.replace(lineTagRegex, "").trim()
            val cleanText = rawBody.replace(wordTagRegex, " ").replace(Regex("\\s+"), " ").trim()
            if (cleanText.isBlank()) continue
            for (match in matches) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toFloatOrNull() ?: 0f
                val timeMs = (min * 60_000L) + (sec * 1000f).toLong()
                val words = parseEnhancedWords(rawBody, timeMs)
                list.add(LyricLine(timeMs = timeMs, text = cleanText, words = words))
            }
        }
        return list.sortedBy { it.timeMs }
    }

    private fun countVocalSyllables(token: String): Int {
        val latinVowels = Regex("[aeiouyAEIOUY]+").findAll(token).count()
        val indicVocalMarks = token.count { ch ->
            ch in '\u0904'..'\u0914' || ch in '\u093E'..'\u094C' || ch in '\u0962'..'\u0963' ||
                ch in '\u0A05'..'\u0A14' || ch in '\u0A3E'..'\u0A4C'
        }
        val totalVowels = latinVowels + indicVocalMarks
        val alphaCount = token.count { it.isLetter() }
        return if (totalVowels > 0) totalVowels else ((alphaCount + 1) / 2).coerceAtLeast(1)
    }

    private fun getCacheFile(context: Context, title: String, artist: String, ytVideoId: String?): File {
        val dir = File(context.cacheDir, "lyrics_v5")
        if (!dir.exists()) dir.mkdirs()
        val rawKey = if (!ytVideoId.isNullOrBlank()) "yt_$ytVideoId" else "${artist}_$title"
        val safe = rawKey.replace(Regex("[^a-zA-Z0-9.-]"), "_").take(84)
        return File(dir, "$safe.json")
    }

    private fun getCachedLyrics(
        context: Context,
        title: String,
        artist: String,
        ytVideoId: String?
    ): SongLyrics? {
        val file = getCacheFile(context, title, artist, ytVideoId)
        if (!file.exists()) return null
        return try {
            val content = file.readText()
            if (content.isBlank()) return null
            val obj = JSONObject(content)
            val source = obj.optString("sourceName", "Cached")
            val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() }
            val hasWordSync = obj.optBoolean("hasWordSync", false)
            val arr = obj.optJSONArray("lines")
            val lines = if (arr != null && arr.length() > 0) {
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val t = item.optLong("timeMs", -1L)
                        val endT = item.optLong("endTimeMs", 0L)
                        val txt = item.optString("text")
                        if (t < 0L || txt.isBlank()) continue
                        val wArr = item.optJSONArray("words")
                        val words = if (wArr != null && wArr.length() > 0) {
                            buildList(wArr.length()) {
                                for (wi in 0 until wArr.length()) {
                                    val wObj = wArr.optJSONObject(wi) ?: continue
                                    val ws = wObj.optLong("s", -1L)
                                    val we = wObj.optLong("e", ws)
                                    val wt = wObj.optString("t")
                                    if (ws >= 0L && wt.isNotEmpty()) {
                                        add(LyricWord(ws, we.coerceAtLeast(ws + 40L), wt))
                                    }
                                }
                            }
                        } else emptyList()
                        add(LyricLine(timeMs = t, text = txt, endTimeMs = endT, words = words))
                    }
                }
            } else emptyList()
            if (lines.isEmpty() && plain == null) return null
            SongLyrics(
                title = obj.optString("title", title).ifBlank { title },
                artist = obj.optString("artist", artist).ifBlank { artist },
                lines = lines,
                plainLyrics = plain,
                isSynced = lines.isNotEmpty(),
                sourceName = source,
                hasWordSync = hasWordSync || lines.any { it.words.isNotEmpty() }
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun saveCachedLyrics(
        context: Context,
        title: String,
        artist: String,
        ytVideoId: String?,
        lyrics: SongLyrics
    ) {
        try {
            val file = getCacheFile(context, title, artist, ytVideoId)
            val root = JSONObject().apply {
                put("title", lyrics.title)
                put("artist", lyrics.artist)
                put("sourceName", lyrics.sourceName)
                put("hasWordSync", lyrics.hasWordSync)
                if (!lyrics.plainLyrics.isNullOrBlank()) {
                    put("plainLyrics", lyrics.plainLyrics)
                }
                val linesArr = JSONArray()
                for (line in lyrics.lines) {
                    linesArr.put(
                        JSONObject().apply {
                            put("timeMs", line.timeMs)
                            if (line.endTimeMs > 0L) put("endTimeMs", line.endTimeMs)
                            put("text", line.text)
                            if (line.words.isNotEmpty()) {
                                val wArr = JSONArray()
                                for (w in line.words) {
                                    wArr.put(
                                        JSONObject().apply {
                                            put("s", w.startMs)
                                            put("e", w.endMs)
                                            put("t", w.text)
                                        }
                                    )
                                }
                                put("words", wArr)
                            }
                        }
                    )
                }
                put("lines", linesArr)
            }
            file.writeText(root.toString())
        } catch (_: Exception) {}
    }
}
