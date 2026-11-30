package com.example.ymediaplayer.ui

internal data class SubtitleLine(val startMs: Long, val endMs: Long, val text: String)

internal object SubtitleTimeline {
    private val timing = Regex("((?:\\d+:)?\\d{2}:\\d{2}[.,]\\d{3})\\s*-->\\s*((?:\\d+:)?\\d{2}:\\d{2}[.,]\\d{3})")

    fun parse(text: String): List<SubtitleLine> = text.removePrefix("\uFEFF").replace("\r\n", "\n")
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

    private fun timestamp(value: String): Long? = try {
        val parts = value.replace(',', '.').split(':', '.')
        val p = parts.map { it.toLong() }
        if (p.size == 4) ((p[0] * 60 + p[1]) * 60 + p[2]) * 1000 + p[3]
        else (p[0] * 60 + p[1]) * 1000 + p[2]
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
