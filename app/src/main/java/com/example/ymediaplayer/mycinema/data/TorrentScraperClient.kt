package com.example.ymediaplayer.mycinema.data

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

class TorrentScraperClient {

    private val httpClient = DnsOverHttpsClient.client
    private val sourcesCache = ConcurrentHashMap<String, Pair<Long, List<TorrentSource>>>()
    private val CACHE_TTL_MS = 30 * 60 * 1000L // 30 minutes cache

    companion object {
        val EXTRA_TRACKERS = listOf(
            "udp://tracker.opentrackr.org:1337/announce",
            "udp://open.demonii.com:1337/announce",
            "udp://open.stealth.si:80/announce",
            "udp://tracker.torrent.eu.org:451/announce",
            "udp://exodus.desync.com:6969/announce",
            "udp://tracker.moeking.me:6969/announce",
            "udp://tracker.bitsearch.to:1337/announce",
            "udp://tracker.dler.org:6969/announce",
            "udp://9.rarbg.com:2810/announce",
            "udp://open.tracker.cl:1337/announce",
            "udp://tracker.tryhackx.org:6969/announce"
        )

        private val HINDI_REGEX = Pattern.compile(
            // A generic "dual audio" or "dubbed" tag does not identify the
            // language. Only mark a source as Hindi when its metadata says so.
            "(?i)(^|[^a-z])(hindi|hin[._ -]?eng|eng[._ -]?hin|hin[._ -]?dub|हिंदी)(?=$|[^a-z])"
        )
        private val TAMIL_REGEX = Pattern.compile(
            "(?i)(\\b|[\\[(])(tamil|tam[._ -]?(dub|audio|5\\.1|ddp|ac3)?|தமிழ்)(\\b|[])])"
        )
        private val TELUGU_REGEX = Pattern.compile(
            "(?i)(\\b|[\\[(])(telugu|tel[._ -]?(dub|audio|5\\.1|ddp|ac3)?|తెలుగు)(\\b|[])])"
        )
        private val KANNADA_REGEX = Pattern.compile(
            "(?i)(\\b|[\\[(])(kannada|kan[._ -]?(dub|audio|5\\.1|ddp|ac3)?|ಕನ್ನಡ)(\\b|[])])"
        )
        private val BENGALI_REGEX = Pattern.compile(
            "(?i)(\\b|[\\[(])(bangla|bengali|ben[._ -]?(dub|audio|5\\.1|ddp|ac3)?|বাংলা)(\\b|[])])"
        )
        private val MALAYALAM_REGEX = Pattern.compile(
            "(?i)(\\b|[\\[(])(malayalam|mal[._ -]?(dub|audio|5\\.1|ddp|ac3)?|மலையாளம்|മലയാളം)(\\b|[])])"
        )
        private val ENGLISH_REGEX = Pattern.compile(
            "(?i)(\\b|[\\[(])(english|eng[._ -]?(sub|dub|audio|5\\.1|ddp|ac3)|eng)(\\b|[])])"
        )
        private val KOREAN_REGEX = Pattern.compile(
            "(?i)(\\b|[\\[(])(korean|kor[._ -]?(dub|sub|audio|5\\.1)?|한국어|한국|조선말)(\\b|[])])|🇰🇷"
        )
        internal val INDONESIAN_REGEX = Pattern.compile(
            "(?i)(?:\\b|[\\[(])(indonesian|bahasa(?:[._ -]+indonesia)?|sub[._ -]?indo|indo(?:[._ -]?(?:dub|sub|audio|5\\.1|ddp|ac3))?|ind[._ -]+(?:sub|dub|audio))(?:\\b|[])])|\\[id]|🇮🇩"
        )
        private val MARATHI_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(marathi|mar[._ -]?(dub|audio)?|मराठी)(\\b|[])])")
        private val PUNJABI_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(punjabi|pan[._ -]?(dub|audio)?|ਪੰਜਾਬੀ)(\\b|[])])")
        private val GUJARATI_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(gujarati|guj[._ -]?(dub|audio)?|ગુજરાતી)(\\b|[])])")
        private val JAPANESE_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(japanese|jpn[._ -]?(dub|sub|audio)?|日本語)(\\b|[])])|🇯🇵")
        private val SPANISH_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(spanish|español|latino|castellano|spa[._ -]?(dub|sub|audio)?)(\\b|[])])|🇪🇸")
        private val FRENCH_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(french|français|truefrench|vff|vfq|fre[._ -]?(dub|sub|audio)?|fra[._ -]?(dub|sub|audio)?)(\\b|[])])|🇫🇷")
        private val GERMAN_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(german|deutsch|ger[._ -]?(dub|sub|audio)?|deu[._ -]?(dub|sub|audio)?)(\\b|[])])|🇩🇪")
        private val ITALIAN_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(italian|italiano|ita[._ -]?(dub|sub|audio)?)(\\b|[])])|🇮🇹")
        private val RUSSIAN_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(russian|rus[._ -]?(dub|sub|audio)?|русский)(\\b|[])])|🇷🇺")
        private val ARABIC_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(arabic|ara[._ -]?(dub|sub|audio)?|العربية)(\\b|[])])|🇸🇦")
        private val PORTUGUESE_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(portuguese|português|dublado|por[._ -]?(dub|sub|audio)?)(\\b|[])])|🇧🇷|🇵🇹")
        private val CHINESE_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(chinese|mandarin|cantonese|zho[._ -]?(dub|sub|audio)?|chi[._ -]?(dub|sub|audio)?|中文)(\\b|[])])|🇨🇳")
        private val TURKISH_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(turkish|türkçe|tur[._ -]?(dub|sub|audio)?)(\\b|[])])|🇹🇷")
        private val THAI_REGEX = Pattern.compile("(?i)(\\b|[\\[(])(thai|tha[._ -]?(dub|sub|audio)?|ไทย)(\\b|[])])|🇹🇭")
        private val HEVC_REGEX = Pattern.compile("(?i)\\b(hevc|x265|h\\.?265|10bit)\\b")
        private val QUALITY_REGEX = Pattern.compile("(?i)\\b(2160p|4k|1080p|720p|480p)\\b")
        private val SEEDS_REGEX = Pattern.compile("(?:👤|Seeders:|Seeds:)\\s*([0-9]+)", Pattern.CASE_INSENSITIVE)
        private val EMOJI_SIZE_REGEX = Pattern.compile(
            "💾\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(TB|GB|MB|TiB|GiB|MiB)\\b",
            Pattern.CASE_INSENSITIVE
        )
        private val SIZE_REGEX = Pattern.compile(
            "(?<![0-9.])([0-9]+(?:\\.[0-9]+)?)\\s*(TB|GB|MB|TiB|GiB|MiB)\\b",
            Pattern.CASE_INSENSITIVE
        )

        internal fun parseFileSizeLabel(fullText: String): String {
            val emojiMatcher = EMOJI_SIZE_REGEX.matcher(fullText)
            val match = if (emojiMatcher.find()) emojiMatcher else SIZE_REGEX.matcher(fullText).takeIf { it.find() }
            match ?: return "—"
            val number = match.group(1) ?: return "—"
            val rawUnit = (match.group(2) ?: return "—").uppercase()
            val normalizedUnit = when (rawUnit) {
                "TIB" -> "TB"
                "GIB" -> "GB"
                "MIB" -> "MB"
                else -> rawUnit
            }
            return "$number $normalizedUnit"
        }
    }

    fun clearCache() {
        sourcesCache.clear()
    }

    fun searchSourcesFlow(
        imdbId: String,
        fallbackTitle: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null
    ): Flow<List<TorrentSource>> = flow {
        if (imdbId.isBlank() || !imdbId.startsWith("tt", ignoreCase = true)) {
            emit(emptyList())
            return@flow
        }

        val cacheKey = if (isSeries) "$imdbId:series:${season ?: 0}:${episode ?: 0}" else "$imdbId:movie"
        sourcesCache[cacheKey]?.let { (timestamp, cached) ->
            if (System.currentTimeMillis() - timestamp < CACHE_TTL_MS && cached.isNotEmpty()) {
                emit(cached)
                return@flow
            }
        }

        val accumulatedSources = mutableMapOf<String, TorrentSource>()

        coroutineScope {
            val scrapers = listOf<suspend () -> List<TorrentSource>>(
                { fetchTorrentioSources(imdbId, fallbackTitle, isSeries, isHindiSpecific = false, season = season, episode = episode) },
                { fetchTorrentioSources(imdbId, fallbackTitle, isSeries, isHindiSpecific = true, season = season, episode = episode) },
                { if (!isSeries) fetchYtsSources(imdbId, fallbackTitle) else emptyList() },
                { withTimeoutOrNull(3500L) { fetchMediaFusionSources(imdbId, fallbackTitle, isSeries, season = season, episode = episode) } ?: emptyList() },
                { if (isSeries) withTimeoutOrNull(3500L) { fetchEztvSources(imdbId, season = season, episode = episode) } ?: emptyList() else emptyList() }
            )

            val channel = Channel<List<TorrentSource>>(Channel.UNLIMITED)
            val jobs = scrapers.map { scraper ->
                launch(Dispatchers.IO) {
                    val results = try { scraper() } catch (_: Exception) { emptyList() }
                    channel.send(results)
                }
            }

            launch {
                jobs.joinAll()
                channel.close()
            }

            for (newSources in channel) {
                if (newSources.isNotEmpty()) {
                    var addedNew = false
                    for (source in newSources) {
                        val hash = extractInfoHash(source.magnet)
                        if (hash != null) {
                            val merged = mergeDuplicateSource(accumulatedSources[hash], source)
                            if (merged != accumulatedSources[hash]) {
                                accumulatedSources[hash] = merged
                                addedNew = true
                            }
                        }
                    }
                    if (addedNew) {
                        val currentList = accumulatedSources.values.sortedWith(
                            compareBy<TorrentSource> { it.languagePriorityRank }
                                .thenBy { it.fastQualityTier }
                                .thenByDescending { it.fastDownloadScore }
                                .thenByDescending { it.seeds }
                        )
                        emit(currentList)
                    }
                }
            }
        }

        val finalList = accumulatedSources.values.sortedWith(
            compareBy<TorrentSource> { it.languagePriorityRank }
                .thenBy { it.fastQualityTier }
                .thenByDescending { it.fastDownloadScore }
                .thenByDescending { it.seeds }
        )
        if (finalList.isNotEmpty()) {
            sourcesCache[cacheKey] = Pair(System.currentTimeMillis(), finalList)
            emit(finalList)
        }
    }

    suspend fun fetchAllSources(
        imdbId: String,
        fallbackTitle: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null
    ): List<TorrentSource> = withContext(Dispatchers.IO) {
        if (imdbId.isBlank() || !imdbId.startsWith("tt", ignoreCase = true)) {
            return@withContext emptyList()
        }

        val cacheKey = if (isSeries) "$imdbId:series:${season ?: 0}:${episode ?: 0}" else "$imdbId:movie"
        sourcesCache[cacheKey]?.let { (timestamp, cached) ->
            if (System.currentTimeMillis() - timestamp < CACHE_TTL_MS && cached.isNotEmpty()) {
                return@withContext cached
            }
        }

        // Fast scrapers run concurrently, slow scrapers capped at 3500ms
        val deferredResults = listOf(
            async { fetchTorrentioSources(imdbId, fallbackTitle, isSeries, isHindiSpecific = false, season = season, episode = episode) },
            async { fetchTorrentioSources(imdbId, fallbackTitle, isSeries, isHindiSpecific = true, season = season, episode = episode) },
            async {
                withTimeoutOrNull(3500L) {
                    fetchMediaFusionSources(imdbId, fallbackTitle, isSeries, season = season, episode = episode)
                } ?: emptyList()
            },
            async { if (!isSeries) fetchYtsSources(imdbId, fallbackTitle) else emptyList() },
            async {
                if (isSeries) {
                    withTimeoutOrNull(3500L) {
                        fetchEztvSources(imdbId, season = season, episode = episode)
                    } ?: emptyList()
                } else emptyList()
            }
        )

        val allResults = deferredResults.awaitAll().flatten()

        // Deduplicate by infoHash and sort by language priority + health score
        val uniqueSources = mutableMapOf<String, TorrentSource>()
        for (source in allResults) {
            val hash = extractInfoHash(source.magnet)
            if (hash != null) {
                uniqueSources[hash] = mergeDuplicateSource(uniqueSources[hash], source)
            }
        }

        val sorted = uniqueSources.values.sortedWith(
            compareBy<TorrentSource> { it.languagePriorityRank }
                .thenBy { it.fastQualityTier }
                .thenByDescending { it.fastDownloadScore }
                .thenByDescending { it.seeds }
        )
        if (sorted.isNotEmpty()) {
            sourcesCache[cacheKey] = Pair(System.currentTimeMillis(), sorted)
        }
        sorted
    }

    private fun providerPriorityRank(provider: String): Int = when (provider) {
        "Torrentio Hindi" -> 0
        "Torrentio" -> 1
        "YTS", "EZTV" -> 2
        "MediaFusion" -> 3
        else -> 4
    }

    private fun mergeDuplicateSource(existing: TorrentSource?, candidate: TorrentSource): TorrentSource {
        if (existing == null) return candidate
        val primary = when {
            candidate.seeds > existing.seeds -> candidate
            candidate.seeds < existing.seeds -> existing
            providerPriorityRank(candidate.provider) < providerPriorityRank(existing.provider) -> candidate
            else -> existing
        }
        val secondary = if (primary === candidate) existing else candidate
        return primary.copy(
            size = primary.size.takeIf { it != "—" } ?: secondary.size,
            sizeBytes = maxOf(primary.sizeBytes, secondary.sizeBytes),
            isHindi = primary.isHindi || secondary.isHindi,
            isEnglish = primary.isEnglish || secondary.isEnglish,
            isTamil = primary.isTamil || secondary.isTamil,
            isTelugu = primary.isTelugu || secondary.isTelugu,
            isKannada = primary.isKannada || secondary.isKannada,
            isBengali = primary.isBengali || secondary.isBengali,
            isMalayalam = primary.isMalayalam || secondary.isMalayalam,
            isKorean = primary.isKorean || secondary.isKorean,
            isIndonesian = primary.isIndonesian || secondary.isIndonesian
        )
    }

    private fun extractInfoHash(magnet: String): String? {
        val match = Regex("xt=urn:btih:([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE).find(magnet)
        val raw = match?.groupValues?.getOrNull(1) ?: return null
        return com.example.ymediaplayer.mycinema.service.TorrentEngine.normalizeInfoHash(raw) ?: raw.lowercase()
    }

    private fun buildMagnet(infoHash: String, title: String): String {
        val encodedTitle = try {
            URLEncoder.encode(title, "UTF-8")
        } catch (_: Exception) {
            "Video"
        }
        val trackerString = EXTRA_TRACKERS.joinToString("") { "&tr=" + URLEncoder.encode(it, "UTF-8") }
        return "magnet:?xt=urn:btih:$infoHash&dn=$encodedTitle$trackerString"
    }

    private suspend fun fetchTorrentioSources(
        imdbId: String,
        fallbackTitle: String,
        isSeries: Boolean,
        isHindiSpecific: Boolean,
        season: Int? = null,
        episode: Int? = null
    ): List<TorrentSource> = withContext(Dispatchers.IO) {
        try {
            val endpoint = if (isSeries) "series" else "movie"
            val targetS = season ?: 1
            val targetE = episode ?: 1
            val idParam = if (isSeries && !imdbId.contains(":")) "$imdbId:$targetS:$targetE" else imdbId
            val baseUrl = if (isHindiSpecific) {
                "https://torrentio.strem.fun/sort=seeders|language=hindi/stream/$endpoint/$idParam.json"
            } else {
                "https://torrentio.strem.fun/sort=seeders|qualityfilter=cam,screener/stream/$endpoint/$idParam.json"
            }

            val request = Request.Builder().url(baseUrl).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string() ?: return@withContext emptyList()
                val root = JSONObject(body)
                val streams = root.optJSONArray("streams") ?: return@withContext emptyList()
                parseStreams(
                    streams = streams,
                    fallbackTitle = fallbackTitle,
                    provider = if (isHindiSpecific) "Torrentio Hindi" else "Torrentio",
                    forceHindi = isHindiSpecific,
                    requestedSeason = if (isSeries) season else null,
                    requestedEpisode = if (isSeries) episode else null
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val tag = if (isHindiSpecific) "Hindi" else "Main"
            android.util.Log.w("TorrentScraper", "Torrentio ($tag) failed: ${e.message}")
            emptyList()
        }
    }

    private suspend fun fetchMediaFusionSources(
        imdbId: String,
        fallbackTitle: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null
    ): List<TorrentSource> = withContext(Dispatchers.IO) {
        try {
            val endpoint = if (isSeries) "series" else "movie"
            val targetS = season ?: 1
            val targetE = episode ?: 1
            val idParam = if (isSeries && !imdbId.contains(":")) "$imdbId:$targetS:$targetE" else imdbId
            val url = "https://mediafusion.elfhosted.com/stream/$endpoint/$idParam.json"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string() ?: return@withContext emptyList()
                val root = JSONObject(body)
                val streams = root.optJSONArray("streams") ?: return@withContext emptyList()
                parseStreams(
                    streams = streams,
                    fallbackTitle = fallbackTitle,
                    provider = "MediaFusion",
                    forceHindi = false,
                    requestedSeason = if (isSeries) season else null,
                    requestedEpisode = if (isSeries) episode else null
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            android.util.Log.w("TorrentScraper", "MediaFusion failed: ${e.message}")
            emptyList()
        }
    }

    private fun parseStreams(
        streams: JSONArray,
        fallbackTitle: String,
        provider: String,
        forceHindi: Boolean,
        requestedSeason: Int? = null,
        requestedEpisode: Int? = null
    ): List<TorrentSource> {
        val list = mutableListOf<TorrentSource>()

        for (i in 0 until streams.length()) {
            val item = streams.optJSONObject(i) ?: continue
            val infoHash = item.optString("infoHash")
            if (infoHash.isBlank()) continue

            val rawTitle = item.optString("title", "")
            val rawName = item.optString("name", "")
            val fullText = "$rawName\n$rawTitle"

            // Parse quality
            val qualityMatch = QUALITY_REGEX.matcher(fullText)
            val quality = if (qualityMatch.find()) qualityMatch.group(1)!!.uppercase() else "1080P"

            // Parse seeders
            val seedMatch = SEEDS_REGEX.matcher(fullText)
            val seeds = if (seedMatch.find()) seedMatch.group(1)!!.toIntOrNull() ?: 0 else 0
            if (seeds == 0) continue

            // Parse size (preferring explicit 💾 size and ignoring audio bitrates like 384Kbps)
            val sizeStr = parseFileSizeLabel(fullText)

            // Clean title
            val titleLines = rawTitle.split("\n")
                .map { it.replace(Regex("💾.*|👤.*|⚙️.*"), "").trim() }
                .filter { it.isNotBlank() }
            var cleanTitle = titleLines.firstOrNull() ?: fallbackTitle
            if (cleanTitle.isBlank()) cleanTitle = fallbackTitle

            val primaryParsed = TorrentEpisodeParser.parse(cleanTitle)
            val parsedInfo = if (primaryParsed.seasons.isEmpty() && primaryParsed.primaryEpisode == null && titleLines.size > 1) {
                val combined = titleLines.joinToString(" ")
                val secondary = TorrentEpisodeParser.parse(combined)
                if (primaryParsed.isPack && !secondary.isPack) {
                    secondary.copy(isPack = true)
                } else {
                    secondary
                }
            } else {
                primaryParsed
            }

            val isHindi = forceHindi || HINDI_REGEX.matcher(fullText).find()
            val isTamil = TAMIL_REGEX.matcher(fullText).find()
            val isTelugu = TELUGU_REGEX.matcher(fullText).find()
            val isKannada = KANNADA_REGEX.matcher(fullText).find()
            val isBengali = BENGALI_REGEX.matcher(fullText).find()
            val isMalayalam = MALAYALAM_REGEX.matcher(fullText).find()
            val isEnglish = ENGLISH_REGEX.matcher(fullText).find() || provider == "YTS" || provider == "EZTV"
            val isKorean = KOREAN_REGEX.matcher(fullText).find()
            val isIndonesian = INDONESIAN_REGEX.matcher(fullText).find()
            val isMarathi = MARATHI_REGEX.matcher(fullText).find()
            val isPunjabi = PUNJABI_REGEX.matcher(fullText).find()
            val isGujarati = GUJARATI_REGEX.matcher(fullText).find()
            val isJapanese = JAPANESE_REGEX.matcher(fullText).find()
            val isSpanish = SPANISH_REGEX.matcher(fullText).find()
            val isFrench = FRENCH_REGEX.matcher(fullText).find()
            val isGerman = GERMAN_REGEX.matcher(fullText).find()
            val isItalian = ITALIAN_REGEX.matcher(fullText).find()
            val isRussian = RUSSIAN_REGEX.matcher(fullText).find()
            val isArabic = ARABIC_REGEX.matcher(fullText).find()
            val isPortuguese = PORTUGUESE_REGEX.matcher(fullText).find()
            val isChinese = CHINESE_REGEX.matcher(fullText).find()
            val isTurkish = TURKISH_REGEX.matcher(fullText).find()
            val isThai = THAI_REGEX.matcher(fullText).find()
            val isHevc = HEVC_REGEX.matcher(fullText).find()
            val magnet = buildMagnet(infoHash, cleanTitle)

            val source = TorrentSource(
                title = cleanTitle,
                quality = quality,
                size = sizeStr,
                magnet = magnet,
                seeds = seeds,
                peers = (seeds * 0.2).toInt(),
                type = "web",
                provider = provider,
                isHindi = isHindi,
                isTamil = isTamil,
                isTelugu = isTelugu,
                isKannada = isKannada,
                isBengali = isBengali,
                isMalayalam = isMalayalam,
                isEnglish = isEnglish,
                isKorean = isKorean,
                isIndonesian = isIndonesian,
                isMarathi = isMarathi,
                isPunjabi = isPunjabi,
                isGujarati = isGujarati,
                isJapanese = isJapanese,
                isSpanish = isSpanish,
                isFrench = isFrench,
                isGerman = isGerman,
                isItalian = isItalian,
                isRussian = isRussian,
                isArabic = isArabic,
                isPortuguese = isPortuguese,
                isChinese = isChinese,
                isTurkish = isTurkish,
                isThai = isThai,
                isHevc = isHevc,
                parsedSeason = parsedInfo.primarySeason,
                parsedEpisode = parsedInfo.primaryEpisode,
                parsedEpisodeEnd = parsedInfo.episodeEnd,
                parsedSeasons = parsedInfo.seasons,
                isSeasonPack = parsedInfo.isPack,
                isCompleteSeries = parsedInfo.isCompleteSeries
            )

            if (requestedSeason != null && requestedEpisode != null) {
                if (!TorrentEpisodeParser.matchesRequestedEpisode(source, requestedSeason, requestedEpisode, allowUntagged = true)) {
                    continue
                }
            }

            list.add(source)
        }
        return list
    }

    private suspend fun fetchYtsSources(imdbId: String, fallbackTitle: String): List<TorrentSource> = withContext(Dispatchers.IO) {
        val mirrors = listOf("yts.mx", "yts.rs", "yts.do")
        for (domain in mirrors) {
            try {
                val url = "https://$domain/api/v2/list_movies.json?query_term=$imdbId&sort_by=seeds"
                val request = Request.Builder().url(url).build()
                val sources = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string() ?: return@use null
                    val root = JSONObject(body)
                    if (root.optString("status") != "ok") return@use null

                    val data = root.optJSONObject("data") ?: return@use null
                    val movies = data.optJSONArray("movies") ?: return@use null
                    if (movies.length() == 0) return@use null

                    val movie = (0 until movies.length()).firstNotNullOfOrNull { index ->
                        movies.optJSONObject(index)?.takeIf {
                            it.optString("imdb_code").equals(imdbId, ignoreCase = true)
                        }
                    } ?: return@use null
                    val movieTitle = movie.optString("title_long", fallbackTitle)
                    val torrents = movie.optJSONArray("torrents") ?: return@use null

                    val list = mutableListOf<TorrentSource>()
                    for (j in 0 until torrents.length()) {
                        val t = torrents.getJSONObject(j)
                        val hash = t.optString("hash")
                        val seeds = t.optInt("seeds", 0)
                        if (hash.isBlank() || seeds == 0) continue

                        val quality = t.optString("quality", "1080p")
                        val size = t.optString("size", "—")
                        val isHevc = HEVC_REGEX.matcher(movieTitle).find()
                        val isHindi = HINDI_REGEX.matcher(movieTitle).find()
                        val isTamil = TAMIL_REGEX.matcher(movieTitle).find()
                        val isTelugu = TELUGU_REGEX.matcher(movieTitle).find()
                        val isKannada = KANNADA_REGEX.matcher(movieTitle).find()
                        val isBengali = BENGALI_REGEX.matcher(movieTitle).find()
                        val isMalayalam = MALAYALAM_REGEX.matcher(movieTitle).find()
                        val isKorean = KOREAN_REGEX.matcher(movieTitle).find()
                        val isIndonesian = INDONESIAN_REGEX.matcher(movieTitle).find()
                        val magnet = buildMagnet(hash, movieTitle)

                        list.add(
                            TorrentSource(
                                title = "$movieTitle [$quality] (YTS)",
                                quality = quality.uppercase(),
                                size = size,
                                magnet = magnet,
                                seeds = seeds,
                                peers = t.optInt("peers", 0),
                                type = "web",
                                provider = "YTS",
                                isHindi = isHindi,
                                isTamil = isTamil,
                                isTelugu = isTelugu,
                                isKannada = isKannada,
                                isBengali = isBengali,
                                isMalayalam = isMalayalam,
                                isEnglish = true,
                                isKorean = isKorean,
                                isIndonesian = isIndonesian,
                                isHevc = isHevc
                            )
                        )
                    }
                    list
                }
                if (!sources.isNullOrEmpty()) return@withContext sources
            } catch (_: Exception) { }
        }
        emptyList()
    }

    private suspend fun fetchEztvSources(
        imdbId: String,
        season: Int? = null,
        episode: Int? = null
    ): List<TorrentSource> = withContext(Dispatchers.IO) {
        val numericId = imdbId.removePrefix("tt").substringBefore(":")
        val mirrors = listOf("eztvx.to", "eztv.re", "eztv.tf")
        for (domain in mirrors) {
            try {
                val collected = mutableListOf<TorrentSource>()
                var respondedOk = false
                for (page in 1..2) {
                    val url = "https://$domain/api/get-torrents?imdb_id=$numericId&limit=100&page=$page"
                    val request = Request.Builder().url(url).build()
                    val pageResult = httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use null
                        val body = response.body?.string() ?: return@use null
                        val root = JSONObject(body)
                        val torrents = root.optJSONArray("torrents") ?: return@use Pair(emptyList<TorrentSource>(), false)
                        val totalCount = root.optInt("torrents_count", torrents.length())

                        val list = mutableListOf<TorrentSource>()
                        for (j in 0 until torrents.length()) {
                            val t = torrents.getJSONObject(j)
                            val magnet = t.optString("magnet_url")
                            val seeds = t.optInt("seeds", 0)
                            if (magnet.isBlank() || seeds == 0) continue

                            val rawTitle = t.optString("title", "Episode")
                            val jsonSeason = t.optString("season", "").toIntOrNull()?.takeIf { it > 0 }
                            val jsonEpisode = t.optString("episode", "").toIntOrNull()?.takeIf { it > 0 }
                            val parsedInfo = TorrentEpisodeParser.parse(rawTitle, jsonSeason, jsonEpisode)

                            val qualityMatch = QUALITY_REGEX.matcher(rawTitle)
                            val quality = if (qualityMatch.find()) qualityMatch.group(1)!!.uppercase() else "720P"

                            val sizeBytes = t.optLong("size_bytes", 0L)
                            val sizeStr = formatBytes(sizeBytes)
                            val isHindi = HINDI_REGEX.matcher(rawTitle).find()
                            val isTamil = TAMIL_REGEX.matcher(rawTitle).find()
                            val isTelugu = TELUGU_REGEX.matcher(rawTitle).find()
                            val isKannada = KANNADA_REGEX.matcher(rawTitle).find()
                            val isBengali = BENGALI_REGEX.matcher(rawTitle).find()
                            val isMalayalam = MALAYALAM_REGEX.matcher(rawTitle).find()
                            val isKorean = KOREAN_REGEX.matcher(rawTitle).find()
                            val isIndonesian = INDONESIAN_REGEX.matcher(rawTitle).find()
                            val isHevc = HEVC_REGEX.matcher(rawTitle).find()

                            val source = TorrentSource(
                                title = rawTitle,
                                quality = quality,
                                size = sizeStr,
                                sizeBytes = sizeBytes,
                                magnet = magnet,
                                seeds = seeds,
                                peers = t.optInt("peers", 0),
                                type = "web",
                                provider = "EZTV",
                                isHindi = isHindi,
                                isTamil = isTamil,
                                isTelugu = isTelugu,
                                isKannada = isKannada,
                                isBengali = isBengali,
                                isMalayalam = isMalayalam,
                                isEnglish = true,
                                isKorean = isKorean,
                                isIndonesian = isIndonesian,
                                isHevc = isHevc,
                                parsedSeason = parsedInfo.primarySeason,
                                parsedEpisode = parsedInfo.primaryEpisode,
                                parsedEpisodeEnd = parsedInfo.episodeEnd,
                                parsedSeasons = parsedInfo.seasons,
                                isSeasonPack = parsedInfo.isPack,
                                isCompleteSeries = parsedInfo.isCompleteSeries
                            )

                            if (season != null && episode != null) {
                                if (!TorrentEpisodeParser.matchesRequestedEpisode(source, season, episode, allowUntagged = false)) {
                                    continue
                                }
                            }
                            list.add(source)
                        }
                        val hasMore = totalCount > page * 100 && torrents.length() >= 100
                        Pair(list, hasMore)
                    } ?: break

                    respondedOk = true
                    collected.addAll(pageResult.first)
                    if (collected.isNotEmpty() || !pageResult.second || season == null || episode == null) {
                        break
                    }
                }
                if (respondedOk) return@withContext collected
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
        emptyList()
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L * 1024L) return "—"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
        val index = Math.min(digitGroups, units.size - 1)
        val value = bytes / Math.pow(1024.0, index.toDouble())
        return String.format(java.util.Locale.US, "%.1f %s", value, units[index])
    }
}
