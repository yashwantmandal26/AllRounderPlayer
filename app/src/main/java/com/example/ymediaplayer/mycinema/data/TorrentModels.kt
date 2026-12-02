package com.example.ymediaplayer.mycinema.data

import kotlinx.serialization.Serializable

@Serializable
data class TorrentSource(
    val title: String,
    val quality: String,
    val size: String,
    val sizeBytes: Long = 0L,
    val magnet: String,
    val seeds: Int,
    val peers: Int = 0,
    val type: String = "web",
    val provider: String = "Torrentio",
    val isHindi: Boolean = false,
    val isTamil: Boolean = false,
    val isTelugu: Boolean = false,
    val isKannada: Boolean = false,
    val isBengali: Boolean = false,
    val isMalayalam: Boolean = false,
    val isEnglish: Boolean = false,
    val isKorean: Boolean = false,
    val isIndonesian: Boolean = false,
    val isMarathi: Boolean = false,
    val isPunjabi: Boolean = false,
    val isGujarati: Boolean = false,
    val isJapanese: Boolean = false,
    val isSpanish: Boolean = false,
    val isFrench: Boolean = false,
    val isGerman: Boolean = false,
    val isItalian: Boolean = false,
    val isRussian: Boolean = false,
    val isArabic: Boolean = false,
    val isPortuguese: Boolean = false,
    val isChinese: Boolean = false,
    val isTurkish: Boolean = false,
    val isThai: Boolean = false,
    val isHevc: Boolean = false,
    val parsedSeason: Int? = null,
    val parsedEpisode: Int? = null,
    val parsedEpisodeEnd: Int? = null,
    val parsedSeasons: List<Int> = emptyList(),
    val isSeasonPack: Boolean = false,
    val isCompleteSeries: Boolean = false
) {
    val hasHindi: Boolean
        get() = isHindi || title.contains("hindi", ignoreCase = true) || title.contains("hin.", ignoreCase = true) || title.contains("[hin", ignoreCase = true)

    val hasTamil: Boolean
        get() = isTamil ||
            (!title.contains("tamilmv", ignoreCase = true) &&
                !title.contains("tamilblasters", ignoreCase = true) &&
                (title.contains("tamil", ignoreCase = true) || title.contains("tam.", ignoreCase = true) || title.contains("[tam", ignoreCase = true)))

    val hasTelugu: Boolean
        get() = isTelugu ||
            (!title.contains("telugupalaka", ignoreCase = true) &&
                (title.contains("telugu", ignoreCase = true) || title.contains("tel.", ignoreCase = true) || title.contains("[tel", ignoreCase = true)))

    val hasKannada: Boolean
        get() = isKannada || title.contains("kannada", ignoreCase = true) || title.contains("kan.", ignoreCase = true) || title.contains("[kan", ignoreCase = true)

    val hasBengali: Boolean
        get() = isBengali || title.contains("bangla", ignoreCase = true) || title.contains("bengali", ignoreCase = true) || title.contains("ben.", ignoreCase = true) || title.contains("[ben", ignoreCase = true)

    val hasMalayalam: Boolean
        get() = isMalayalam || title.contains("malayalam", ignoreCase = true) || title.contains("mal.", ignoreCase = true) || title.contains("[mal", ignoreCase = true)

    val hasEnglish: Boolean
        get() = isEnglish || title.contains("english", ignoreCase = true) || title.contains("eng.", ignoreCase = true) || title.contains("[eng", ignoreCase = true)

    val hasKorean: Boolean
        get() = isKorean ||
            (!title.contains("kdrama", ignoreCase = true) &&
                (title.contains("korean", ignoreCase = true) || title.contains("kor.", ignoreCase = true) || title.contains("[kor", ignoreCase = true) || title.contains("한국", ignoreCase = true) || title.contains("🇰🇷")))

    val hasIndonesian: Boolean
        get() = isIndonesian ||
            title.contains("indonesian", ignoreCase = true) ||
            title.contains("bahasa", ignoreCase = true) ||
            title.contains("sub indo", ignoreCase = true) ||
            title.contains("sub.indo", ignoreCase = true) ||
            title.contains("sub_indo", ignoreCase = true) ||
            title.contains("indo.", ignoreCase = true) ||
            title.contains("[indo", ignoreCase = true) ||
            title.contains("[id]", ignoreCase = true) ||
            title.contains("🇮🇩") ||
            Regex("(?i)\\bindo\\b").containsMatchIn(title)

    val hasMarathi: Boolean
        get() = isMarathi || title.contains("marathi", ignoreCase = true) || title.contains("मराठी")

    val hasPunjabi: Boolean
        get() = isPunjabi || title.contains("punjabi", ignoreCase = true) || title.contains("ਪੰਜਾਬੀ")

    val hasGujarati: Boolean
        get() = isGujarati || title.contains("gujarati", ignoreCase = true) || title.contains("ગુજરાતી")

    val hasJapanese: Boolean
        get() = isJapanese || title.contains("japanese", ignoreCase = true) || title.contains("jpn.", ignoreCase = true) || title.contains("[jpn", ignoreCase = true) || title.contains("🇯🇵")

    val hasSpanish: Boolean
        get() = isSpanish || title.contains("spanish", ignoreCase = true) || title.contains("español", ignoreCase = true) || title.contains("latino", ignoreCase = true) || title.contains("castellano", ignoreCase = true) || title.contains("spa.", ignoreCase = true) || title.contains("🇪🇸")

    val hasFrench: Boolean
        get() = isFrench || title.contains("french", ignoreCase = true) || title.contains("français", ignoreCase = true) || title.contains("truefrench", ignoreCase = true) || title.contains("fra.", ignoreCase = true) || title.contains("fre.", ignoreCase = true) || title.contains("🇫🇷")

    val hasGerman: Boolean
        get() = isGerman || title.contains("german", ignoreCase = true) || title.contains("deutsch", ignoreCase = true) || title.contains("ger.", ignoreCase = true) || title.contains("deu.", ignoreCase = true) || title.contains("🇩🇪")

    val hasItalian: Boolean
        get() = isItalian || title.contains("italian", ignoreCase = true) || title.contains("italiano", ignoreCase = true) || title.contains("ita.", ignoreCase = true) || title.contains("🇮🇹")

    val hasRussian: Boolean
        get() = isRussian || title.contains("russian", ignoreCase = true) || title.contains("rus.", ignoreCase = true) || title.contains("🇷🇺")

    val hasArabic: Boolean
        get() = isArabic || title.contains("arabic", ignoreCase = true) || title.contains("ara.", ignoreCase = true) || title.contains("🇸🇦")

    val hasPortuguese: Boolean
        get() = isPortuguese || title.contains("portuguese", ignoreCase = true) || title.contains("português", ignoreCase = true) || title.contains("dublado", ignoreCase = true) || title.contains("por.", ignoreCase = true) || title.contains("🇧🇷")

    val hasChinese: Boolean
        get() = isChinese || title.contains("chinese", ignoreCase = true) || title.contains("mandarin", ignoreCase = true) || title.contains("cantonese", ignoreCase = true) || title.contains("🇨🇳")

    val hasTurkish: Boolean
        get() = isTurkish || title.contains("turkish", ignoreCase = true) || title.contains("türkçe", ignoreCase = true) || title.contains("🇹🇷")

    val hasThai: Boolean
        get() = isThai || title.contains("thai", ignoreCase = true) || title.contains("🇹🇭")

    val isIndonesianOnly: Boolean
        get() = hasIndonesian && !hasHindi && !hasEnglish

    val languagePriorityRank: Int
        get() = when {
            hasHindi -> 0
            hasEnglish -> 1
            isDualAudio || hasTamil || hasTelugu || hasMalayalam || hasKannada || hasBengali || hasMarathi || hasPunjabi || hasGujarati -> 2
            !hasIndonesian -> 3
            else -> 4
        }

    val normalizedQuality: String
        get() = when {
            quality.contains("2160", ignoreCase = true) || quality.contains("4k", ignoreCase = true) -> "2160p"
            quality.contains("1080", ignoreCase = true) -> "1080p"
            quality.contains("720", ignoreCase = true) -> "720p"
            quality.contains("480", ignoreCase = true) -> "480p"
            else -> "1080p"
        }

    val isDualAudio: Boolean
        get() = title.contains("dual", ignoreCase = true) || title.contains("multi", ignoreCase = true)

    val isHdr: Boolean
        get() = title.contains("hdr", ignoreCase = true) || title.contains("dovi", ignoreCase = true) || title.contains("dolby", ignoreCase = true)

    val ripType: String?
        get() = when {
            title.contains("remux", ignoreCase = true) -> "REMUX"
            title.contains("bluray", ignoreCase = true) || title.contains("bdrip", ignoreCase = true) -> "BluRay"
            title.contains("web-dl", ignoreCase = true) || title.contains("webrip", ignoreCase = true) || title.contains("web", ignoreCase = true) -> "WEB-DL"
            title.contains("hdrip", ignoreCase = true) -> "HDRip"
            title.contains("cam", ignoreCase = true) || title.contains("hdcam", ignoreCase = true) -> "CAM"
            else -> null
        }

    val parsedSizeBytes: Long
        get() = if (sizeBytes > 0) sizeBytes else parseSizeToBytes(size)

    val speedLabel: String
        get() = when {
            seeds >= 1500 -> "⚡ ULTRA"
            seeds >= 400 -> "🚀 FAST"
            seeds >= 50 -> "🏎️ GOOD"
            seeds >= 15 -> "📶 MODERATE"
            else -> "⏳ SLOW"
        }

    val estimatedSpeedFormatted: String
        get() = when {
            seeds >= 1500 -> "⚡ ~15-25 MB/s"
            seeds >= 500 -> "⚡ ~8-15 MB/s"
            seeds >= 150 -> "🚀 ~4-8 MB/s"
            seeds >= 40 -> "🏎️ ~1.5-4 MB/s"
            seeds >= 15 -> "📶 ~500KB-1.5MB/s"
            else -> "⏳ ~100-400 KB/s"
        }

    val estimatedEtaFormatted: String
        get() {
            val bytes = if (sizeBytes > 0) sizeBytes else parseSizeToBytes(size)
            if (bytes <= 0) return ""
            val estBytesPerSec = when {
                seeds >= 1500 -> 18L * 1024 * 1024
                seeds >= 500 -> 10L * 1024 * 1024
                seeds >= 150 -> 5L * 1024 * 1024
                seeds >= 40 -> 2L * 1024 * 1024
                seeds >= 15 -> 800L * 1024
                else -> 250L * 1024
            }
            val seconds = bytes / estBytesPerSec
            return when {
                seconds < 60 -> "~${seconds}s"
                seconds < 3600 -> "~${(seconds / 60).coerceAtLeast(1)}m"
                else -> {
                    val hrs = seconds / 3600
                    val mins = (seconds % 3600) / 60
                    if (mins > 0) "~${hrs}h ${mins}m" else "~${hrs}h"
                }
            }
        }

    val isSmallAndVeryLowSeed: Boolean
        get() = seeds < 5 && parsedSizeBytes in 1L until (350L * 1024 * 1024)

    /**
     * Tier prioritizing at least 1080p non-CAM sources with viable seeding at the top.
     * 0 = 1080p/2160p non-CAM with >= 3 seeds
     * 1 = 1080p/2160p non-CAM with < 3 seeds
     * 2 = 720p non-CAM
     * 3 = 480p or CAM
     */
    val fastQualityTier: Int
        get() {
            val isCam = ripType == "CAM"
            val is1080OrHigher = normalizedQuality == "1080p" || normalizedQuality == "2160p"
            return when {
                !isCam && is1080OrHigher && seeds >= 3 -> 0
                !isCam && is1080OrHigher -> 1
                !isCam && normalizedQuality == "720p" -> 2
                else -> 3
            }
        }

    /**
     * Size-to-seeding download speed score: rewards high seed counts combined with
     * reasonable file sizes (e.g. 1–4.5 GB 1080p) so fast-downloading quality torrents
     * rank above slow oversized 20–60 GB rips or starved low-seed files.
     */
    val fastDownloadScore: Double
        get() {
            if (seeds <= 0) return 0.0
            val bytes = parsedSizeBytes
            val sizeGb = if (bytes > 0L) bytes.toDouble() / (1024.0 * 1024.0 * 1024.0) else 2.2
            val seedPeerBonus = 1.0 + minOf(0.25, (seeds.toDouble() / maxOf(1, peers).toDouble()) * 0.05)
            val seedingPower = Math.pow(seeds.toDouble(), 1.15) * seedPeerBonus

            var effectiveSizePenalty = maxOf(0.85, sizeGb)
            if (sizeGb > 5.0) {
                // Penalize huge multi-GB rips (e.g. 20-60GB remuxes) so reasonable 1080p wins
                effectiveSizePenalty *= (1.0 + (sizeGb - 5.0) * 0.25)
            }
            val sweetSpotBonus = when {
                normalizedQuality == "1080p" && sizeGb in 0.8..4.5 -> 1.18
                normalizedQuality == "2160p" && sizeGb in 1.5..8.0 -> 1.05
                sizeGb in 0.01..0.45 && (normalizedQuality == "1080p" || normalizedQuality == "2160p") -> 0.75
                else -> 1.0
            }
            return (seedingPower / effectiveSizePenalty) * sweetSpotBonus
        }

    val healthScore: Double
        get() {
            val seedPeerRatio = seeds.toDouble() / maxOf(1, peers).toDouble()
            var score = fastDownloadScore * 10.0 + seedPeerRatio
            if (normalizedQuality == "2160p") score += if (seeds >= 20) 20.0 else 5.0
            if (normalizedQuality == "1080p") score += 30.0
            if (normalizedQuality == "720p") score += 10.0
            if (isHevc) score += 8.0
            if (isHindi) score += 15.0
            if (isEnglish) score += 5.0
            if (ripType == "CAM") score -= 2_000.0
            return score
        }

    private fun parseSizeToBytes(sizeStr: String): Long {
        val clean = sizeStr.trim().uppercase()
        val numStr = clean.filter { it.isDigit() || it == '.' }
        val num = numStr.toDoubleOrNull() ?: return 0L
        return when {
            clean.contains("TB") || clean.contains("TIB") -> (num * 1024 * 1024 * 1024 * 1024).toLong()
            clean.contains("GB") || clean.contains("GIB") -> (num * 1024 * 1024 * 1024).toLong()
            clean.contains("MB") || clean.contains("MIB") -> (num * 1024 * 1024).toLong()
            else -> 0L
        }
    }
}

data class ParsedTorrentEpisodeInfo(
    val primarySeason: Int? = null,
    val primaryEpisode: Int? = null,
    val episodeEnd: Int? = null,
    val seasons: List<Int> = emptyList(),
    val isPack: Boolean = false,
    val isCompleteSeries: Boolean = false
)

object TorrentEpisodeParser {
    private val SXXEXX_REGEX = Regex(
        """(?i)\bS(\d{1,2})[.\s_-]*E(\d{1,3})(?:\s*[-~–to]+\s*[Ee]?(\d{1,3}))?\b"""
    )
    private val SXE_CROSS_REGEX = Regex(
        """(?i)(?<![\dA-Za-z])(\d{1,2})x(\d{1,3})(?:\s*-\s*(\d{1,3}))?\b"""
    )
    private val SEASON_EP_WORD_REGEX = Regex(
        """(?i)\bSeason[.\s_-]*(\d{1,2})[.\s_-]*(?:Episode|Ep)[.\s_-]*(\d{1,3})\b"""
    )
    private val SEASON_RANGE_REGEX = Regex(
        """(?i)\b(?:Seasons?|S)[.\s_-]*(\d{1,2})(?![.\s_-]*[Ee]\d)\s*(?:-|–|to)\s*(?:Seasons?|S)?[.\s_-]*(\d{1,2})\b(?![.\s_-]*[Ee]\d|[pP]|bit|k|mb|gb)"""
    )
    private val SINGLE_S_TOKEN_REGEX = Regex(
        """(?i)\bS(\d{1,2})\b(?![.\s_-]*(?:E\d|\d{1,3}x))"""
    )
    private val SINGLE_SEASON_WORD_REGEX = Regex(
        """(?i)\bSeason[.\s_-]*(\d{1,2})\b"""
    )
    private val STANDALONE_EP_REGEX = Regex(
        """(?i)\b(?:Episode|Ep)[.\s_-]*(\d{1,3})\b"""
    )
    private val COMPLETE_SERIES_REGEX = Regex(
        """(?i)\b(complete\s+series|full\s+series|all\s+seasons|complete\s+collection)\b"""
    )
    private val PACK_KEYWORD_REGEX = Regex(
        """(?i)\b(pack|batch|complete|seasons)\b"""
    )

    fun parse(
        title: String,
        fallbackSeason: Int? = null,
        fallbackEpisode: Int? = null
    ): ParsedTorrentEpisodeInfo {
        val seasonsSet = linkedSetOf<Int>()
        var primarySeason: Int? = null
        var primaryEpisode: Int? = null
        var episodeEnd: Int? = null

        val sxxMatch = SXXEXX_REGEX.find(title)
        if (sxxMatch != null) {
            primarySeason = sxxMatch.groupValues[1].toIntOrNull()
            primaryEpisode = sxxMatch.groupValues[2].toIntOrNull()
            episodeEnd = sxxMatch.groupValues.getOrNull(3)?.toIntOrNull()
        } else {
            val crossMatch = SXE_CROSS_REGEX.findAll(title).firstOrNull { m ->
                val ep = m.groupValues[2].toIntOrNull()
                ep != null && ep != 264 && ep != 265
            }
            if (crossMatch != null) {
                primarySeason = crossMatch.groupValues[1].toIntOrNull()
                primaryEpisode = crossMatch.groupValues[2].toIntOrNull()
                episodeEnd = crossMatch.groupValues.getOrNull(3)?.toIntOrNull()
            } else {
                val wordMatch = SEASON_EP_WORD_REGEX.find(title)
                if (wordMatch != null) {
                    primarySeason = wordMatch.groupValues[1].toIntOrNull()
                    primaryEpisode = wordMatch.groupValues[2].toIntOrNull()
                }
            }
        }

        primarySeason?.let { if (it in 1..99) seasonsSet.add(it) }

        SEASON_RANGE_REGEX.findAll(title).forEach { m ->
            val start = m.groupValues[1].toIntOrNull()
            val end = m.groupValues[2].toIntOrNull()
            if (start != null && end != null && start in 1..99 && end in start..99 && (end - start) <= 40) {
                for (s in start..end) seasonsSet.add(s)
            }
        }

        SINGLE_S_TOKEN_REGEX.findAll(title).forEach { m ->
            val s = m.groupValues[1].toIntOrNull()
            if (s != null && s in 1..99) seasonsSet.add(s)
        }

        SINGLE_SEASON_WORD_REGEX.findAll(title).forEach { m ->
            val s = m.groupValues[1].toIntOrNull()
            if (s != null && s in 1..99) seasonsSet.add(s)
        }

        if (primaryEpisode == null) {
            STANDALONE_EP_REGEX.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { ep ->
                primaryEpisode = ep
            }
        }

        if (seasonsSet.isEmpty() && fallbackSeason != null && fallbackSeason > 0) {
            seasonsSet.add(fallbackSeason)
        }
        if (primarySeason == null) {
            primarySeason = seasonsSet.firstOrNull() ?: fallbackSeason?.takeIf { it > 0 }
        }
        if (primaryEpisode == null && fallbackEpisode != null && fallbackEpisode > 0) {
            primaryEpisode = fallbackEpisode
        }

        val isCompleteSeries = COMPLETE_SERIES_REGEX.containsMatchIn(title) ||
            (seasonsSet.isEmpty() && Regex("""(?i)\bcomplete\b""").containsMatchIn(title))
        val hasPackKeyword = PACK_KEYWORD_REGEX.containsMatchIn(title)
        val hasEpisodeRange = primaryEpisode != null && episodeEnd != null && episodeEnd > primaryEpisode
        val isMultiSeason = seasonsSet.size > 1
        val isSeasonWithoutEpisode = seasonsSet.isNotEmpty() && primaryEpisode == null

        val isPack = isCompleteSeries || isMultiSeason || hasEpisodeRange || isSeasonWithoutEpisode ||
            (hasPackKeyword && primaryEpisode == null)

        return ParsedTorrentEpisodeInfo(
            primarySeason = primarySeason,
            primaryEpisode = primaryEpisode,
            episodeEnd = episodeEnd,
            seasons = seasonsSet.toList().sorted(),
            isPack = isPack,
            isCompleteSeries = isCompleteSeries
        )
    }

    fun isPackSource(title: String): Boolean = parse(title).isPack

    fun isPackSource(source: TorrentSource): Boolean {
        return source.isSeasonPack || source.isCompleteSeries || source.parsedSeasons.size > 1 ||
            parse(source.title, source.parsedSeason, source.parsedEpisode).isPack
    }

    fun detectedSeasons(source: TorrentSource): List<Int> {
        if (source.parsedSeasons.isNotEmpty()) return source.parsedSeasons
        val parsed = parse(source.title, source.parsedSeason, source.parsedEpisode)
        return parsed.seasons
    }

    fun matchesSeason(source: TorrentSource, targetSeason: Int): Boolean {
        if (source.isCompleteSeries) return true
        val parsed = if (source.parsedSeasons.isNotEmpty() || source.parsedSeason != null || source.isSeasonPack) {
            ParsedTorrentEpisodeInfo(
                primarySeason = source.parsedSeason,
                primaryEpisode = source.parsedEpisode,
                episodeEnd = source.parsedEpisodeEnd,
                seasons = if (source.parsedSeasons.isNotEmpty()) source.parsedSeasons else listOfNotNull(source.parsedSeason),
                isPack = source.isSeasonPack,
                isCompleteSeries = source.isCompleteSeries
            )
        } else {
            parse(source.title)
        }
        if (parsed.isCompleteSeries) return true
        return targetSeason in parsed.seasons
    }

    fun matchesRequestedEpisode(
        source: TorrentSource,
        targetSeason: Int,
        targetEpisode: Int,
        allowUntagged: Boolean = false
    ): Boolean {
        val parsed = parse(source.title, source.parsedSeason, source.parsedEpisode)
        val effectiveComplete = source.isCompleteSeries || parsed.isCompleteSeries
        val effectiveSeasons = (source.parsedSeasons + parsed.seasons + listOfNotNull(source.parsedSeason, parsed.primarySeason))
            .filter { it > 0 }.distinct()
        val effectiveEp = source.parsedEpisode ?: parsed.primaryEpisode
        val effectiveEpEnd = source.parsedEpisodeEnd ?: parsed.episodeEnd
        val effectivePack = source.isSeasonPack || parsed.isPack

        if (effectiveComplete) return true

        if (effectiveSeasons.isNotEmpty()) {
            if (targetSeason !in effectiveSeasons) return false
            if (effectiveSeasons.size > 1 && effectiveEp == null) return true
            if (effectiveEp != null) {
                return if (effectiveEpEnd != null && effectiveEpEnd >= effectiveEp) {
                    targetEpisode in effectiveEp..effectiveEpEnd
                } else {
                    effectiveEp == targetEpisode
                }
            }
            // Single season pack (e.g. S02 complete without E01)
            return true
        }

        // No season explicitly parsed
        return effectivePack || allowUntagged
    }

    /**
     * Parses (season, episode) from a file path inside a pack (checks filename first, then path folders).
     */
    fun parseFileEpisode(pathOrName: String): Pair<Int?, Int?> {
        val parsedFull = parse(pathOrName)
        if (parsedFull.primaryEpisode != null) {
            return Pair(parsedFull.primarySeason, parsedFull.primaryEpisode)
        }
        // Fallback: leading episode digits in filename like "01 - Pilot.mkv" or "02.mp4"
        val fileName = pathOrName.substringAfterLast('/').substringAfterLast('\\')
        val leadingNum = Regex("""^(\d{1,3})[\s._-]""").find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return Pair(parsedFull.primarySeason, leadingNum)
    }
}
