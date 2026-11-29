package com.example.ymediaplayer.mycinema

import com.example.ymediaplayer.mycinema.service.TorrentEngine
import com.example.ymediaplayer.mycinema.service.formatTorrentBytes
import org.junit.Assert.*
import org.junit.Test

class TorrentEngineStreamingTest {

    @Test
    fun defaultStreamBufferIsEightMegabytes() {
        assertEquals(8 * 1024 * 1024L, TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES)
    }

    @Test
    fun requiredBufferBytesReturnsEightMegabytesForNormalMovies() {
        val bufferConnecting = TorrentEngine.getRequiredBufferBytes("nonexistent_hash")
        assertEquals(TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES, bufferConnecting)
    }

    @Test
    fun pieceRangeCalculatesRelativeTargetPieceCorrectly() {
        val range = TorrentEngine.PieceRange(firstPiece = 50, lastPiece = 1050)
        val numPieces = range.lastPiece - range.firstPiece + 1
        assertEquals(1001, numPieces)

        // At 0% playback (start of movie)
        val startTarget = (range.firstPiece + 0.0 * (numPieces - 1)).toInt().coerceIn(range.firstPiece, range.lastPiece)
        assertEquals(50, startTarget)

        // At 50% playback (middle of movie)
        val midTarget = (range.firstPiece + 0.5 * (numPieces - 1)).toInt().coerceIn(range.firstPiece, range.lastPiece)
        assertEquals(550, midTarget)

        // At 100% playback (end of movie)
        val endTarget = (range.firstPiece + 1.0 * (numPieces - 1)).toInt().coerceIn(range.firstPiece, range.lastPiece)
        assertEquals(1050, endTarget)
    }

    @Test
    fun pieceRangeHandlesSinglePieceVideoFile() {
        val range = TorrentEngine.PieceRange(firstPiece = 12, lastPiece = 12)
        val numPieces = range.lastPiece - range.firstPiece + 1
        assertEquals(1, numPieces)

        val target = (range.firstPiece + 0.5 * (numPieces - 1)).toInt().coerceIn(range.firstPiece, range.lastPiece)
        assertEquals(12, target)
    }

    @Test
    fun formatTorrentBytesFormatsAccurately() {
        assertEquals("0 B", formatTorrentBytes(0L))
        assertEquals("0 KB", formatTorrentBytes(500L))
        assertEquals("1 KB", formatTorrentBytes(1024L))
        assertEquals("8.0 MB", formatTorrentBytes(8 * 1024 * 1024L))
        assertEquals("1.50 GB", formatTorrentBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun testTorrentHandleHavePieceMethod() {
        val method = org.libtorrent4j.TorrentHandle::class.java.getMethod("havePiece", Int::class.javaPrimitiveType)
        assertNotNull(method)
        assertEquals(Boolean::class.javaPrimitiveType, method.returnType)
    }

    @Test
    fun testMatroskaExtractorFlagDisableSeekForCues() {
        val flag = androidx.media3.extractor.mkv.MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES
        assertTrue(flag > 0)
        val factory = androidx.media3.extractor.DefaultExtractorsFactory()
        factory.setMatroskaExtractorFlags(flag)
    }

    @Test
    fun testFileStorageMethods() {
        val methods = org.libtorrent4j.FileStorage::class.java.methods.map { it.name }
        assertTrue(methods.contains("fileOffset"))
        val offsetMethod = org.libtorrent4j.FileStorage::class.java.getMethod("fileOffset", Int::class.javaPrimitiveType)
        assertNotNull(offsetMethod)
        assertEquals(Long::class.javaPrimitiveType, offsetMethod.returnType)
    }

    @Test
    fun testIsStreamTorrentDefaultsToFalseForUnknownHash() {
        assertFalse(TorrentEngine.isStreamTorrent("unknown_hash"))
    }

    @Test
    fun testIsPieceDownloadedReturnsFalseForUnknownHash() {
        assertFalse(TorrentEngine.isPieceDownloaded("unknown_hash", 0))
    }

    @Test
    fun testGetPieceForFileOffsetReturnsNullWhenNotInitialized() {
        assertNull(TorrentEngine.getPieceForFileOffset("unknown_hash", 1024L))
    }

    @Test
    fun testGetAvailableDownloadedBytesFromReturnsZeroForUnknownHash() {
        assertEquals(0L, TorrentEngine.getAvailableDownloadedBytesFrom("unknown_hash", 0L))
    }

    @Test
    fun testSelectedFileIndexTracking() {
        val testHash = "4a5b6c7d8e9f0123456789abcdef0123456789ab"
        assertNull(TorrentEngine.getSelectedFileIndex(testHash))

        TorrentEngine.setSelectedFileIndex(testHash, 3)
        assertEquals(3, TorrentEngine.getSelectedFileIndex(testHash))
        // Case-insensitive lookup
        assertEquals(3, TorrentEngine.getSelectedFileIndex(testHash.uppercase()))

        TorrentEngine.setSelectedFileIndex(testHash, 7)
        assertEquals(7, TorrentEngine.getSelectedFileIndex(testHash))
    }

    @Test
    fun base32InfoHashAndSelectedFileIndexNormalizeToHex() {
        val base32Hash = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
        val hexHash = "0".repeat(40)

        assertEquals(hexHash, TorrentEngine.normalizeInfoHash(base32Hash))
        TorrentEngine.setSelectedFileIndex(base32Hash, 5)
        assertEquals(5, TorrentEngine.getSelectedFileIndex(hexHash))
    }

    @Test
    fun malformedInfoHashIsRejected() {
        assertNull(TorrentEngine.normalizeInfoHash("not-a-valid-hash"))
    }

    @Test
    fun testTorrentFileInfoSizeFormatting() {
        val fileInfo = TorrentEngine.TorrentFileInfo(
            index = 2,
            name = "Series.S01E03.1080p.mkv",
            path = "Series/Series.S01E03.1080p.mkv",
            sizeBytes = 1_500_000_000L,
            isVideo = true
        )
        assertEquals(2, fileInfo.index)
        assertEquals("Series.S01E03.1080p.mkv", fileInfo.name)
        assertTrue(fileInfo.isVideo)
        assertTrue(fileInfo.sizeFormatted.contains("GB") || fileInfo.sizeFormatted.contains("MB"))
    }

    @Test
    fun startupHeadPlanCoversAlignedRequiredBytesForMultiFileOffset() {
        val pieceLen = 1024L * 1024L // 1 MB
        val baseOffset = 500_000L // Unaligned offset inside piece 0 (preceded by .txt/.nfo or earlier episode)
        val fileSize = 1_500_000_000L
        val required = TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES // 8 MB

        val plan = TorrentEngine.computeStartupHeadPlan(
            firstPiece = 0,
            lastPiece = 1430,
            baseOffset = baseOffset,
            fileSize = fileSize,
            pieceLength = pieceLen,
            requiredBytes = required
        )

        val contiguousProvided = (plan.startupEndPiece + 1).toLong() * pieceLen - baseOffset
        assertTrue(
            "Startup pieces must supply full required head bytes despite unaligned baseOffset",
            contiguousProvided >= plan.requiredHeadBytes
        )
        assertEquals(8, plan.startupEndPiece)
        assertTrue(plan.lookaheadEndPiece > plan.startupEndPiece)
        assertTrue(plan.tailStartPiece > plan.lookaheadEndPiece)
        assertTrue(plan.tailStartPiece <= plan.lastPiece)
    }

    @Test
    fun startupHeadPlanCoversFullEightMegabytesOnSmallPieceTorrents() {
        val pieceLen = 512L * 1024L // 512 KB pieces (previously capped at 4 pieces = 2 MB!)
        val plan = TorrentEngine.computeStartupHeadPlan(
            firstPiece = 0,
            lastPiece = 3000,
            baseOffset = 0L,
            fileSize = 1_500_000_000L,
            pieceLength = pieceLen,
            requiredBytes = TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES
        )

        assertEquals(15, plan.startupEndPiece) // 16 pieces * 512 KB = 8 MB
        assertEquals(TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES, plan.requiredHeadBytes)
        assertEquals(63, plan.lookaheadEndPiece) // 8 MB + 24 MB = 32 MB -> 64 pieces (0..63)
    }

    @Test
    fun slidingWindowPlanClampsStrictlyWithinTargetFileRange() {
        val plan = TorrentEngine.computeSlidingWindowPlan(
            firstPiece = 500,
            lastPiece = 750,
            progressFraction = 0.99,
            totalDurationSec = 3600L,
            pieceLength = 1024L * 1024L
        )

        assertTrue(plan.targetPiece in 500..750)
        assertTrue(plan.immediateEndPiece in plan.targetPiece..750)
        assertTrue(plan.windowEndPiece in plan.immediateEndPiece..750)
        assertTrue(plan.tailKeepStartPiece >= plan.windowEndPiece + 1 || plan.windowEndPiece == 750)
    }

    @Test
    fun mp4InspectorDetectsFaststartAndTrailingMoovLayouts() {
        fun boxHeader(size: Long, type: String): ByteArray = byteArrayOf(
            ((size ushr 24) and 0xFF).toByte(),
            ((size ushr 16) and 0xFF).toByte(),
            ((size ushr 8) and 0xFF).toByte(),
            (size and 0xFF).toByte(),
            type[0].code.toByte(),
            type[1].code.toByte(),
            type[2].code.toByte(),
            type[3].code.toByte()
        )

        val ftyp = boxHeader(24L, "ftyp") + ByteArray(16)
        val fastMoov = boxHeader(1024L, "moov")
        val fastHeader = ftyp + fastMoov
        val fastResult = TorrentEngine.inspectMp4ContainerLayout(fastHeader, fastHeader.size, 1_000_000_000L)
        assertTrue(fastResult is TorrentEngine.Mp4ContainerLayout.MoovAtStart)
        assertEquals(24L + 1024L, (fastResult as TorrentEngine.Mp4ContainerLayout.MoovAtStart).moovEndOffset)

        val trailingMdatSize = 995_000_000L
        val nonFastHeader = ftyp + boxHeader(trailingMdatSize, "mdat")
        val nonFastResult = TorrentEngine.inspectMp4ContainerLayout(nonFastHeader, nonFastHeader.size, 1_000_000_000L)
        assertTrue(nonFastResult is TorrentEngine.Mp4ContainerLayout.MoovAfterMdat)
        assertEquals(
            24L + trailingMdatSize,
            (nonFastResult as TorrentEngine.Mp4ContainerLayout.MoovAfterMdat).moovStartOffset
        )

        val mkvHeader = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + ByteArray(20)
        val mkvResult = TorrentEngine.inspectMp4ContainerLayout(mkvHeader, mkvHeader.size, 1_000_000_000L)
        assertEquals(TorrentEngine.Mp4ContainerLayout.NotMp4OrUnknown, mkvResult)
    }
}
