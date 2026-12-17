package com.example.ymediaplayer.mycinema

import android.content.Context
import com.example.ymediaplayer.mycinema.service.TorrentEngine
import com.example.ymediaplayer.mycinema.service.TorrentScreenshotSampler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentScreenshotSamplerTest {
    @Test
    fun firstPreviewTriesPiecesInCompletionOrderEvenLateInTheMovie() {
        val targets = TorrentScreenshotSampler.downloadedScreenshotTargets(
            durationMs = 6_000_000L,
            ranges = listOf(0.6f..0.7f),
            completionFractions = listOf(0.75, 0.5)
        )
        assertEquals(listOf(4_500_000L, 3_000_000L, 0L), targets.take(3))
    }

    @Test
    fun computeScreenshotTimestampsProducesFourPointsWithinFirstTenMinutesForMovie() {
        val twoHoursMs = 2L * 60 * 60 * 1000L
        val points = TorrentScreenshotSampler.computeScreenshotTimestamps(twoHoursMs)

        assertEquals(TorrentScreenshotSampler.TARGET_SCREENSHOT_COUNT, points.size)
        assertEquals(listOf(150_000L, 270_000L, 390_000L, 510_000L), points.map { it.first })
        for (i in 1 until points.size) {
            assertTrue(points[i].first > points[i - 1].first)
        }
        assertTrue(points.last().first <= TorrentScreenshotSampler.FIRST_TEN_MINUTES_MS)
    }

    @Test
    fun computeScreenshotTimestampsFallsBackWithinFirstTenMinutesWhenDurationUnknown() {
        val points = TorrentScreenshotSampler.computeScreenshotTimestamps(0L)
        assertEquals(4, points.size)
        assertTrue(points.all { it.first in 1L..TorrentScreenshotSampler.FIRST_TEN_MINUTES_MS })
    }

    @Test
    fun formatTimestampFormatsMinutesAndHours() {
        assertEquals("00:45", TorrentScreenshotSampler.formatTimestamp(45_000L))
        assertEquals("14:22", TorrentScreenshotSampler.formatTimestamp(862_000L))
        assertEquals("1:05:09", TorrentScreenshotSampler.formatTimestamp(3_909_000L))
    }

    @Test
    fun previewStartupPlanSkipsLookaheadWhenDisabled() {
        val plan = TorrentEngine.computeStartupHeadPlan(
            firstPiece = 0,
            lastPiece = 500,
            baseOffset = 0L,
            fileSize = 500L * 1024 * 1024,
            pieceLength = 1024 * 1024L,
            requiredBytes = TorrentEngine.PREVIEW_BUFFER_BYTES,
            includeLookahead = false
        )
        assertEquals(plan.startupEndPiece, plan.lookaheadEndPiece)
        assertEquals(TorrentEngine.PREVIEW_BUFFER_BYTES, plan.requiredHeadBytes)
    }

    @Test
    fun prioritizePreviewPieceOnlyRequestsTargetAndTwoNextPieces() {
        val hash = "11223344556677889900aabbccddeeff11223344"
        val prioritized = mutableListOf<Int>()
        val controller = object : TorrentEngine.StreamPieceController {
            override val firstPiece: Int = 10
            override val lastPiece: Int = 100
            override val baseOffset: Long = 0L
            override val fileSize: Long = 91L * 1024 * 1024
            override val pieceLength: Long = 1024 * 1024L
            override val numPieces: Int = 101
            override val filePath: String? = null
            override val downloadedBytes: Long = 0L
            override val totalWantedBytes: Long = fileSize
            override fun havePiece(pieceIndex: Int): Boolean = false
            override fun piecePriorityValue(pieceIndex: Int): Int = TorrentEngine.PRIORITY_VALUE_IGNORE
            override fun setPiecePriorityValue(pieceIndex: Int, priorityValue: Int) {
                if (priorityValue == TorrentEngine.PRIORITY_VALUE_TOP) {
                    prioritized.add(pieceIndex)
                }
            }
            override fun setPieceDeadline(pieceIndex: Int, deadlineMs: Int) {}
            override fun clearPieceDeadlines() {}
            override fun setSequential(enabled: Boolean) {}
        }

        val previousGateway = TorrentEngine.testStreamGateway
        try {
            TorrentEngine.testStreamGateway = object : TorrentEngine.StreamSessionGateway {
                override fun getController(context: Context?, cleanHash: String): TorrentEngine.StreamPieceController? {
                    return if (cleanHash == hash) controller else null
                }
            }
            TorrentEngine.prioritizePreviewPiece(hash, 40)
            assertEquals(listOf(40, 41, 42), prioritized)
        } finally {
            TorrentEngine.testStreamGateway = previousGateway
        }
    }
}
