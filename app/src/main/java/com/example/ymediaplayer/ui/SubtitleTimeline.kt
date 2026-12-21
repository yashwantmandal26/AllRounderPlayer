package com.example.ymediaplayer.ui

import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

internal data class SubtitleLine(val startMs: Long, val endMs: Long, val text: String)

internal object SubtitleTimeline {
    private val timing = Regex("((?:\\d+:)?\\d{2}:\\d{2}[.,]\\d{3})\\s*-->\\s*((?:\\d+:)?\\d{2}:\\d{2}[.,]\\d{3})")

    fun parse(text: String): List<SubtitleLine> {
        val normalized = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        return if (normalized.lineSequence().any { it.equals("[Events]", true) }) parseAss(normalized)
        else parseTimedBlocks(normalized)
    }

    private fun parseTimedBlocks(text: String): List<SubtitleLine> = text
        .split(Regex("\n[ \\t]*\n"))
        .mapNotNull { block ->
            val lines = block.lines()
            val index = lines.indexOfFirst { timing.containsMatchIn(it) }
            if (index < 0) return@mapNotNull null
            val match = timing.find(lines[index]) ?: return@mapNotNull null
            val start = timestamp(match.groupValues[1]) ?: return@mapNotNull null
            val end = timestamp(match.groupValues[2]) ?: return@mapNotNull null
            val content = lines.drop(index + 1).joinToString("\n").replace(Regex("<[^>]*>"), "")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").trim()
            if (end <= start || content.isBlank()) null else SubtitleLine(start, end, content)
        }.take(20_000).sortedBy { it.startMs }

    private fun parseAss(text: String): List<SubtitleLine> {
        var events = false
        var columns = emptyList<String>()
        return text.lineSequence().mapNotNull { line ->
            if (line.startsWith('[')) events = line.equals("[Events]", true)
            if (!events) return@mapNotNull null
            if (line.startsWith("Format:", true)) {
                columns = line.substringAfter(':').split(',').map { it.trim().lowercase() }
            }
            if (!line.startsWith("Dialogue:", true) || columns.lastOrNull() != "text") return@mapNotNull null
            val fields = line.substringAfter(':').split(',', limit = columns.size)
            val start = fields.getOrNull(columns.indexOf("start"))?.trim()?.let(::timestamp) ?: return@mapNotNull null
            val end = fields.getOrNull(columns.indexOf("end"))?.trim()?.let(::timestamp) ?: return@mapNotNull null
            val content = fields.getOrNull(columns.lastIndex)?.replace(Regex("\\{[^}]*}"), "")
                ?.replace("\\N", "\n")?.replace("\\n", "\n")?.replace("\\h", " ")?.trim().orEmpty()
            if (end <= start || content.isBlank()) null else SubtitleLine(start, end, content)
        }.take(20_000).sortedBy { it.startMs }.toList()
    }

    private val languageTags by lazy {
        java.util.Locale.getISOLanguages().flatMap { code ->
            val locale = java.util.Locale(code)
            val name = locale.getDisplayLanguage(java.util.Locale.ENGLISH).lowercase()
            listOf(code, name, runCatching { locale.getISO3Language() }.getOrDefault(code)).map { it to name }
        }.toMap()
    }

    private fun archiveScore(path: String, language: String, season: Int, episode: Int): Int {
        val name = path.lowercase().substringBeforeLast('.')
        val match = Regex("""s(\d{1,3})[ ._-]*e(\d{1,4})|(\d{1,3})x(\d{1,4})""").find(name)
        var score = 0
        if (episode > 0 && match != null) {
            val (s, e) = match.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toInt() }
            if (episode != e || (season > 0 && s != season)) return -1
            score += 4
        }
        if (language.isNotBlank()) {
            val tags = name.split(Regex("[^a-z]+")).filterIndexed { i, token ->
                token.length >= 3 || i > 0 || name == token || name.startsWith("$token/")
            }.mapNotNull { languageTags[it] }
            if (language.lowercase() in tags) score += 2
            else if (tags.isNotEmpty()) return -1
        }
        return score
    }

    fun readText(input: InputStream, language: String = "", season: Int = 0, episode: Int = 0): String? = input.buffered().use { stream ->
        stream.mark(4)
        val magic = ByteArray(4) { stream.read().toByte() }
        stream.reset()
        when {
            magic.take(2) == listOf(0x1f.toByte(), 0x8b.toByte()) ->
                GZIPInputStream(stream).use { decode(it.readLimited()) }.takeIf { parse(it).isNotEmpty() }
            magic.contentEquals(byteArrayOf(0x50, 0x4b, 0x03, 0x04)) -> ZipInputStream(stream).use archive@{ zip ->
                var best: String? = null
                var highest = -1
                repeat(32) {
                    val entry = zip.nextEntry ?: return@archive best
                    val extension = entry.name.substringAfterLast('.').lowercase()
                    if (!entry.isDirectory && extension in setOf("srt", "vtt", "ass", "ssa")) {
                        val text = decode(zip.readLimited())
                        val score = archiveScore(entry.name, language, season, episode)
                        if (score > highest && parse(text).isNotEmpty()) {
                            best = text
                            highest = score
                            if (language.isBlank() && episode == 0) return@archive best
                        }
                    }
                }
                best
            }
            else -> decode(stream.readLimited()).takeIf { parse(it).isNotEmpty() }
        }
    }

    private fun InputStream.readLimited(): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) return output.toByteArray()
            require(output.size() + count <= 4_000_000) { "Subtitle file is too large" }
            output.write(buffer, 0, count)
        }
    }

    private fun decode(bytes: ByteArray): String {
        val bom = bytes.take(2)
        val charset = when (bom) {
            listOf(0xff.toByte(), 0xfe.toByte()) -> Charsets.UTF_16LE
            listOf(0xfe.toByte(), 0xff.toByte()) -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        val text = bytes.toString(charset)
        return if (charset == Charsets.UTF_8 && '\uFFFD' in text) {
            bytes.toString(Charsets.ISO_8859_1)
        } else text
    }

    private fun timestamp(value: String): Long? = try {
        val parts = value.replace(',', '.').split(':', '.')
        val p = parts.map { it.toLong() }
        val millis = parts.last().take(3).padEnd(3, '0').toLong()
        if (p.size == 4) ((p[0] * 60 + p[1]) * 60 + p[2]) * 1000 + millis
        else (p[0] * 60 + p[1]) * 1000 + millis
    } catch (_: NumberFormatException) { null }

    private val prefixMaxEndCache = java.util.WeakHashMap<List<SubtitleLine>, LongArray>()

    private fun prefixMaxEndFor(lines: List<SubtitleLine>): LongArray {
        synchronized(prefixMaxEndCache) {
            prefixMaxEndCache[lines]?.let { return it }
            val arr = LongArray(lines.size)
            var maxEnd = Long.MIN_VALUE
            for (i in lines.indices) {
                val end = lines[i].endMs
                if (end > maxEnd) maxEnd = end
                arr[i] = maxEnd
            }
            prefixMaxEndCache[lines] = arr
            return arr
        }
    }

    fun active(lines: List<SubtitleLine>, positionMs: Long, delayMs: Long): List<SubtitleLine> {
        if (lines.isEmpty()) return emptyList()
        val time = positionMs - delayMs
        // Binary search upper bound: first index where startMs > time
        var lo = 0
        var hi = lines.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= time) lo = mid + 1 else hi = mid
        }
        val upper = lo
        if (upper <= 0) return emptyList()

        val prefixMaxEnd = prefixMaxEndFor(lines)
        var matches: MutableList<SubtitleLine>? = null
        for (i in upper - 1 downTo 0) {
            if (prefixMaxEnd[i] <= time) break
            val cue = lines[i]
            if (cue.endMs > time) {
                if (matches == null) matches = ArrayList(2)
                matches.add(cue)
            }
        }
        return matches?.asReversed() ?: emptyList()
    }
}
