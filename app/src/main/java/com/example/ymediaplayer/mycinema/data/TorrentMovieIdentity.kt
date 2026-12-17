package com.example.ymediaplayer.mycinema.data

import java.text.Normalizer
import kotlin.math.abs

private val leadingReleaseGroup = Regex("^\\s*(?:\\[[^]]+])\\s*")
private val videoExtension = Regex("(?i)\\.(mkv|mp4|avi|mov|m4v|webm|ts|wmv|mpg|mpeg)$")
private val latinAccent = Regex("(?<=\\p{IsLatin})\\p{M}+")
private val wordSeparators = Regex("[^\\p{L}\\p{N}\\p{M}]+")
private val releaseYear = Regex("(?:19|20)\\d{2}")
private val releaseTag = Regex(
    "(?:[0-9]{3,4}p|4k|8k|blu|bluray|bdrip|brrip|web|webrip|webdl|hdrip|dvdrip|uhd|remux|" +
        "hdtv|hevc|hdr|x26[45]|h26[45]|yts|yify|hindi|english|tamil|telugu|dual|multi|dubbed|" +
        "extended|unrated|remastered|proper|repack|aac|ddp|dts|3d)"
)

private fun normalizeMovieTitle(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(latinAccent, "")
        .replace("'", "")
        .replace("’", "")
        .replace("&", " and ")
        .lowercase(java.util.Locale.ROOT)
        .replace(wordSeparators, " ")
        .trim()
        .removePrefix("the ")

internal fun TmdbItem.matchesTorrentMovie(candidate: String): Boolean {
    val fileName = candidate.substringBefore(" / ").substringAfterLast('/').substringAfterLast('\\')
        .replace(leadingReleaseGroup, "")
        .replace(videoExtension, "")
    val normalized = normalizeMovieTitle(fileName)
    val expectedYear = displayYear.toIntOrNull()
    return sequenceOf(baseDisplayName, originalTitle.orEmpty()).any { title ->
        val expected = normalizeMovieTitle(title)
        if (expected.isEmpty()) return@any false
        if (normalized == expected) return@any true
        if (!normalized.startsWith("$expected ")) return@any false
        val suffix = normalized.removePrefix("$expected ")
        val tags = suffix.split(' ')
        val firstTag = tags.first()
        if (!releaseYear.matches(firstTag) && !releaseTag.matches(firstTag)) return@any false
        val listedYear = tags.take(3).firstOrNull(releaseYear::matches)?.toInt()
        listedYear == null || expectedYear == null || abs(expectedYear - listedYear) <= 1
    }
}
