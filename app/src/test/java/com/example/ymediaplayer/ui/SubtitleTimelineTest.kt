package com.example.ymediaplayer.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SubtitleTimelineTest {
    @Test fun zipMatchesEpisodeAndLanguage() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                for (name in listOf("Show.S02E01.hin", "Show.S02E02.eng", "Show.S02E02.hi")) {
                    zip.putNextEntry(ZipEntry("$name.srt"))
                    zip.write("1\n00:00:01,000 --> 00:00:02,000\n$name".toByteArray())
                    zip.closeEntry()
                }
            }
        }.toByteArray()
        assertTrue(SubtitleTimeline.readText(bytes.inputStream(), "Hindi", 2, 2)!!.endsWith(".hi"))
        assertNull(SubtitleTimeline.readText(bytes.inputStream(), "Hindi", 2, 3))
        assertNull(SubtitleTimeline.readText(bytes.inputStream(), "French", 2, 2))
    }

    @Test fun readsZippedUtf16SubtitleAndRejectsDownloadErrorPage() {
        val srt = "\uFEFF1\n00:00:01,000 --> 00:00:03,000\nनमस्ते"
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("readme.txt"))
                zip.write("Subtitle archive".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("movie.srt"))
                zip.write(srt.toByteArray(Charsets.UTF_16LE))
            }
        }.toByteArray()
        val text = requireNotNull(SubtitleTimeline.readText(bytes.inputStream()))
        assertEquals(listOf(SubtitleLine(1000, 3000, "नमस्ते")), SubtitleTimeline.parse(text))
        assertNull(SubtitleTimeline.readText("<html>Download expired</html>".byteInputStream()))
    }

    @Test fun parsesAssTimingDialogueAndLineBreaks() {
        val text = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:01:02.34,0:01:04.50,Default,,0,0,0,,{\i1}Hello, friend\NSecond line
        """.trimIndent()
        assertEquals(
            listOf(SubtitleLine(62_340, 64_500, "Hello, friend\nSecond line")),
            SubtitleTimeline.parse(text)
        )
    }

    @Test fun parsesSrtAndKeepsMultilineUnicodeText() {
        val lines = SubtitleTimeline.parse("\uFEFF1\r\n00:00:01,250 --> 00:00:03,000\r\n<b>Hello</b> &amp; नमस्ते\r\nSecond line\r\n")
        assertEquals(listOf(SubtitleLine(1250, 3000, "Hello & नमस्ते\nSecond line")), lines)
    }

    @Test fun parsesVttWithCueSettingsAndSkipsHeader() {
        val lines = SubtitleTimeline.parse("WEBVTT\n\nintro\n00:01.000 --> 00:02.500 align:start\nFirst\n\n00:03.000 --> 00:04.000\nSecond")
        assertEquals(2, lines.size)
        assertEquals(2500L, lines.first().endMs)
    }

    @Test fun positiveAndNegativeDelayUseTheSameSearchTimeline() {
        val lines = listOf(SubtitleLine(1000, 2000, "Dialogue"))
        assertTrue(SubtitleTimeline.active(lines, 1000, 500).isEmpty())
        assertEquals(lines, SubtitleTimeline.active(lines, 1500, 500))
        assertEquals(lines, SubtitleTimeline.active(lines, 500, -500))
        assertTrue(SubtitleTimeline.active(lines, 2000, 0).isEmpty())
    }

    @Test fun preservesOverlappingCuesAndRejectsInvalidIntervals() {
        val lines = SubtitleTimeline.parse("1\n00:00:01,000 --> 00:00:04,000\nA\n\n2\n00:00:02,000 --> 00:00:03,000\nB\n\n3\n00:00:04,000 --> 00:00:02,000\nInvalid")
        assertEquals(2, lines.size)
        assertEquals(2, SubtitleTimeline.active(lines, 2500, 0).size)
    }

    @Test fun findsLongWatermarkCueAcrossLaterShortCuesInOrder() {
        val lines = SubtitleTimeline.parse(
            "1\n00:00:00,500 --> 00:01:00,000\nWatermark\n\n" +
            "2\n00:00:05,000 --> 00:00:07,000\nFirst\n\n" +
            "3\n00:00:20,000 --> 00:00:22,000\nCurrent"
        )
        val active = SubtitleTimeline.active(lines, 21_000, 0)
        assertEquals(listOf("Watermark", "Current"), active.map { it.text })
    }
}
