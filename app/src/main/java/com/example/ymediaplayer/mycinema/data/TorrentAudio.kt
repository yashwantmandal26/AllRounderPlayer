package com.example.ymediaplayer.mycinema.data

import java.util.Locale

private val hindiToken = Regex("""(?i)(?<![\p{L}\p{N}])(?:hindi|hin|हिंदी|हिन्दी)(?![\p{L}\p{N}])""")
private val subtitleTag = Regex("""(?i)\b(?:subtitles?|subs?|srt|vtt|captions?)\b""")
private const val UNKNOWN = "Unknown language"

internal fun hasHindiAudioHint(name: String): Boolean {
    val text = name.substringBefore('\n').replace('_', ' ')
    return hindiToken.findAll(text).any { match ->
        val before = text.take(match.range.first).trimEnd(' ', '.', ':', '-', '[')
        val after = text.drop(match.range.last + 1).trimStart(' ', '.', ':', '-', ']')
        !subtitleTag.matches(before.substringAfterLast(' ').substringAfterLast('.')) &&
            !subtitleTag.containsMatchIn(after.takeWhile { it.isLetter() })
    }
}

private val isoLanguages by lazy {
    Locale.getISOLanguages().associateBy { Locale.forLanguageTag(it).getISO3Language() }
}

internal fun audioLanguageName(language: String?): String {
    val code = language?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-')?.substringBefore('_')
        ?: return UNKNOWN
    val normalized = when (code) {
        "hin", "hi" -> "hi"
        "eng", "en" -> "en"
        "fre" -> "fr"
        "ger" -> "de"
        "chi" -> "zh"
        else -> if (code.length == 3) isoLanguages[code] ?: return UNKNOWN else code
    }
    if (normalized.length != 2) return UNKNOWN
    return Locale.forLanguageTag(normalized).getDisplayLanguage(Locale.ENGLISH)
        .takeIf { it.isNotBlank() && !it.equals(normalized, true) } ?: UNKNOWN
}

internal fun matchesRequestedAudio(requested: String?, tracks: List<String>?): Boolean {
    if (requested == null) return true
    val known = tracks.orEmpty().filterNot { it == UNKNOWN }
    if (requested == "dual") return known.distinct().size >= 2
    return audioLanguageName(requested) in known
}
