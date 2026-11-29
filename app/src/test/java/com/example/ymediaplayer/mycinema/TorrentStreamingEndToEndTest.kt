@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.mycinema

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.Mp4Extractor
import com.example.ymediaplayer.mycinema.service.TorrentEngine
import com.example.ymediaplayer.mycinema.service.TorrentStreamDataSource
import org.junit.After
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TorrentStreamingEndToEndTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun initAndroidBuildStubForMedia3() {
            // Media3 1.11 ParsableByteArray$IsRunningInTestHolder reads android.os.Build.FINGERPRINT,
            // which is null in mockable android.jar under unitTests.isReturnDefaultValues = true.
            if (android.os.Build.FINGERPRINT == null) {
                val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
                unsafeField.isAccessible = true
                val unsafe = unsafeField.get(null) as sun.misc.Unsafe
                val fpField = android.os.Build::class.java.getDeclaredField("FINGERPRINT")
                @Suppress("DEPRECATION")
                val base = unsafe.staticFieldBase(fpField)
                @Suppress("DEPRECATION")
                val offset = unsafe.staticFieldOffset(fpField)
                unsafe.putObject(base, offset, "junit")
            }
        }
    }

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        TorrentEngine.testStreamGateway = null
    }

    private class FakeTorrentController(
        private val file: File,
        private val rawImageBytes: ByteArray,
        override val pieceLength: Long,
        override val baseOffset: Long,
        override val fileSize: Long
    ) : TorrentEngine.StreamPieceController {

        val totalTorrentBytes: Long = baseOffset + fileSize
        override val numPieces: Int = ((totalTorrentBytes + pieceLength - 1L) / pieceLength).toInt()
        override val firstPiece: Int = (baseOffset / pieceLength).toInt()
        override val lastPiece: Int = ((totalTorrentBytes - 1L) / pieceLength).toInt()
        override val filePath: String = file.absolutePath

        private val haveSet = ConcurrentHashMap.newKeySet<Int>()
        private val priorities = ConcurrentHashMap<Int, Int>()
        val deadlines = ConcurrentHashMap<Int, Int>()

        override val downloadedBytes: Long
            get() = haveSet.size.toLong() * pieceLength
        override val totalWantedBytes: Long
            get() = fileSize

        override fun havePiece(pieceIndex: Int): Boolean = haveSet.contains(pieceIndex)
        override fun piecePriorityValue(pieceIndex: Int): Int =
            priorities[pieceIndex] ?: TorrentEngine.PRIORITY_VALUE_DEFAULT

        override fun setPiecePriorityValue(pieceIndex: Int, priorityValue: Int) {
            priorities[pieceIndex] = priorityValue
        }

        override fun setPieceDeadline(pieceIndex: Int, deadlineMs: Int) {
            deadlines[pieceIndex] = deadlineMs
        }

        override fun clearPieceDeadlines() {
            deadlines.clear()
        }

        override fun setSequential(enabled: Boolean) = Unit

        fun deliverPiece(pieceIndex: Int) {
            val pieceStartTorrent = pieceIndex.toLong() * pieceLength
            val pieceEndTorrent = ((pieceIndex + 1).toLong() * pieceLength).coerceAtMost(totalTorrentBytes)
            val fileStart = (pieceStartTorrent - baseOffset).coerceAtLeast(0L)
            val fileEnd = (pieceEndTorrent - baseOffset).coerceAtMost(fileSize)
            if (fileEnd > fileStart) {
                val len = (fileEnd - fileStart).toInt()
                RandomAccessFile(file, "rw").use { raf ->
                    if (raf.length() < fileEnd) {
                        raf.setLength(fileEnd)
                    }
                    raf.seek(fileStart)
                    val chunk = ByteArray(len)
                    val copyStart = fileStart.toInt().coerceAtMost(rawImageBytes.size)
                    val copyEnd = fileEnd.toInt().coerceAtMost(rawImageBytes.size)
                    if (copyEnd > copyStart) {
                        System.arraycopy(rawImageBytes, copyStart, chunk, 0, copyEnd - copyStart)
                    }
                    raf.write(chunk)
                }
            }
            haveSet.add(pieceIndex)
        }
    }

    private class CapturingExtractorOutput : ExtractorOutput {
        val createdTrackIds = mutableListOf<Int>()
        val tracks = mutableListOf<Format>()
        var endedTracks = false
        var seekMap: SeekMap? = null
        val sampleSizes = mutableListOf<Int>()

        override fun track(id: Int, type: Int): TrackOutput {
            createdTrackIds += id
            return object : TrackOutput {
                override fun format(format: Format) {
                    tracks += format
                }

                override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
                    val skipBuf = ByteArray(minOf(length, 4096))
                    val read = input.read(skipBuf, 0, skipBuf.size)
                    if (read > 0) sampleSizes += read
                    return read
                }

                override fun sampleData(data: androidx.media3.common.util.ParsableByteArray, length: Int, sampleDataPart: Int) {
                    data.skipBytes(length)
                }

                override fun sampleMetadata(
                    timeUs: Long,
                    flags: Int,
                    size: Int,
                    offset: Int,
                    cryptoData: TrackOutput.CryptoData?
                ) {
                    sampleSizes += size
                }
            }
        }

        override fun endTracks() {
            endedTracks = true
        }

        override fun seekMap(seekMap: SeekMap) {
            this.seekMap = seekMap
        }
    }

    private fun box(type: String, payload: ByteArray): ByteArray {
        val total = 8 + payload.size
        return byteArrayOf(
            ((total ushr 24) and 0xFF).toByte(),
            ((total ushr 16) and 0xFF).toByte(),
            ((total ushr 8) and 0xFF).toByte(),
            (total and 0xFF).toByte(),
            type[0].code.toByte(),
            type[1].code.toByte(),
            type[2].code.toByte(),
            type[3].code.toByte()
        ) + payload
    }

    private fun int32(v: Int): ByteArray = byteArrayOf(
        ((v ushr 24) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte()
    )

    private fun int16(v: Int): ByteArray = byteArrayOf(
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte()
    )

    private fun matrix(): ByteArray =
        int32(0x00010000) + ByteArray(12) + int32(0x00010000) + ByteArray(12) + int32(0x40000000)

    private fun buildTrailingMoovMp4(totalSize: Int): ByteArray {
        val ftyp = box(
            "ftyp",
            "isom".toByteArray() + int32(512) + "isom".toByteArray() + "iso2".toByteArray() + "avc1".toByteArray() + "mp41".toByteArray()
        )
        val sampleData = byteArrayOf(0x00, 0x00, 0x00, 0x02, 0x65, 0x88.toByte())
        val sampleFileOffset = ftyp.size + 8

        val sps = byteArrayOf(0x67, 0x42, 0xC0.toByte(), 0x1E, 0xF4.toByte(), 0x4B, 0x20)
        val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
        val avcC = box(
            "avcC",
            byteArrayOf(
                1, 0x42, 0xC0.toByte(), 0x1E, 0xFF.toByte(), 0xE1.toByte(), 0, sps.size.toByte()
            ) + sps + byteArrayOf(1, 0, pps.size.toByte()) + pps
        )
        val avc1Payload = ByteArray(6) + int16(1) + ByteArray(16) +
            int16(1920) + int16(1080) + int32(0x00480000) + int32(0x00480000) +
            int32(0) + int16(1) + ByteArray(32) + int16(24) + int16(-1) + avcC
        val stsd = box("stsd", ByteArray(4) + int32(1) + box("avc1", avc1Payload))
        val stts = box("stts", ByteArray(4) + int32(1) + int32(1) + int32(1000))
        val stss = box("stss", ByteArray(4) + int32(1) + int32(1))
        val stsc = box("stsc", ByteArray(4) + int32(1) + int32(1) + int32(1) + int32(1))
        val stsz = box("stsz", ByteArray(4) + int32(0) + int32(1) + int32(sampleData.size))
        val stco = box("stco", ByteArray(4) + int32(1) + int32(sampleFileOffset))
        val stbl = box("stbl", stsd + stts + stss + stsc + stsz + stco)

        val dref = box("dref", ByteArray(4) + int32(1) + box("url ", byteArrayOf(0, 0, 0, 1)))
        val dinf = box("dinf", dref)
        val vmhd = box("vmhd", byteArrayOf(0, 0, 0, 1) + ByteArray(8))
        val minf = box("minf", vmhd + dinf + stbl)

        val mdhd = box("mdhd", ByteArray(4) + int32(0) + int32(0) + int32(1000) + int32(1000) + int16(0x55C4) + int16(0))
        val hdlr = box("hdlr", ByteArray(4) + int32(0) + "vide".toByteArray() + ByteArray(12) + "Video\u0000".toByteArray())
        val mdia = box("mdia", mdhd + hdlr + minf)

        val tkhd = box(
            "tkhd",
            byteArrayOf(0, 0, 0, 3) + int32(0) + int32(0) + int32(1) + int32(0) + int32(1000) +
                ByteArray(8) + int16(0) + int16(0) + int16(0) + int16(0) +
                matrix() + int32(1920 shl 16) + int32(1080 shl 16)
        )
        val trak = box("trak", tkhd + mdia)

        val mvhd = box(
            "mvhd",
            ByteArray(4) + int32(0) + int32(0) + int32(1000) + int32(1000) +
                int32(0x00010000) + int16(0x0100) + ByteArray(10) + matrix() + ByteArray(24) + int32(2)
        )
        val moov = box("moov", mvhd + trak)

        val mdatTotalSize = totalSize - ftyp.size - moov.size
        assertTrue(mdatTotalSize > 16)
        val out = ByteArray(totalSize)
        System.arraycopy(ftyp, 0, out, 0, ftyp.size)
        val mdatHdr = int32(mdatTotalSize) + "mdat".toByteArray()
        System.arraycopy(mdatHdr, 0, out, ftyp.size, 8)
        System.arraycopy(sampleData, 0, out, sampleFileOffset, sampleData.size)
        System.arraycopy(moov, 0, out, totalSize - moov.size, moov.size)
        return out
    }

    private fun ebmlElement(idHex: Int, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        when {
            idHex <= 0xFF -> out.write(idHex)
            idHex <= 0xFFFF -> {
                out.write((idHex ushr 8) and 0xFF)
                out.write(idHex and 0xFF)
            }
            idHex <= 0xFFFFFF -> {
                out.write((idHex ushr 16) and 0xFF)
                out.write((idHex ushr 8) and 0xFF)
                out.write(idHex and 0xFF)
            }
            else -> {
                out.write((idHex ushr 24) and 0xFF)
                out.write((idHex ushr 16) and 0xFF)
                out.write((idHex ushr 8) and 0xFF)
                out.write(idHex and 0xFF)
            }
        }
        val len = payload.size.toLong()
        when {
            len < 0x7E -> out.write((0x80 or len.toInt()))
            len < 0x3FFE -> {
                out.write((0x40 or ((len ushr 8).toInt() and 0x3F)))
                out.write((len and 0xFF).toInt())
            }
            else -> {
                out.write(0x10 or ((len ushr 24).toInt() and 0x0F))
                out.write(((len ushr 16) and 0xFF).toInt())
                out.write(((len ushr 8) and 0xFF).toInt())
                out.write((len and 0xFF).toInt())
            }
        }
        out.write(payload)
        return out.toByteArray()
    }

    private fun buildMkvWithEofCuesSeek(totalSize: Int): ByteArray {
        val ebml = ebmlElement(
            0x1A45DFA3,
            ebmlElement(0x4286, byteArrayOf(1)) +
                ebmlElement(0x42F7, byteArrayOf(1)) +
                ebmlElement(0x42F2, byteArrayOf(4)) +
                ebmlElement(0x42F3, byteArrayOf(8)) +
                ebmlElement(0x4282, "matroska".toByteArray()) +
                ebmlElement(0x4287, byteArrayOf(4)) +
                ebmlElement(0x4285, byteArrayOf(2))
        )

        // Point SeekHead -> Cues near EOF (inside missing tail piece!)
        val eofCueOffset = totalSize - 64 * 1024
        val seekToCues = ebmlElement(
            0x114D9B74,
            ebmlElement(
                0x4DBB,
                ebmlElement(0x53AB, byteArrayOf(0x1C, 0x53, 0xBB.toByte(), 0x6B)) +
                    ebmlElement(0x53AC, int32(eofCueOffset))
            )
        )
        val info = ebmlElement(0x1549A966, ebmlElement(0x2AD7B1, int32(1_000_000)))
        val sps = byteArrayOf(0x67, 0x42, 0xC0.toByte(), 0x1E, 0xF4.toByte(), 0x4B, 0x20)
        val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
        val codecPrivate = byteArrayOf(
            1, 0x42, 0xC0.toByte(), 0x1E, 0xFF.toByte(), 0xE1.toByte(), 0, sps.size.toByte()
        ) + sps + byteArrayOf(1, 0, pps.size.toByte()) + pps
        val trackEntry = ebmlElement(
            0xAE,
            ebmlElement(0xD7, byteArrayOf(1)) +
                ebmlElement(0x73C5, byteArrayOf(1)) +
                ebmlElement(0x83, byteArrayOf(1)) +
                ebmlElement(0x86, "V_MPEG4/ISO/AVC".toByteArray()) +
                ebmlElement(0x63A2, codecPrivate) +
                ebmlElement(0xE0, ebmlElement(0xB0, int16(1920)) + ebmlElement(0xBA, int16(1080)))
        )
        val tracks = ebmlElement(0x1654AE6B, trackEntry)
        val simpleBlock = byteArrayOf(0x81.toByte(), 0x00, 0x00, 0x80.toByte(), 0x00, 0x00, 0x00, 0x02, 0x65, 0x88.toByte())
        val cluster = ebmlElement(0x1F43B675, ebmlElement(0xE7, byteArrayOf(0)) + ebmlElement(0xA3, simpleBlock))

        val segmentBodyPrefix = seekToCues + info + tracks + cluster
        val segmentIdAndUnknownSize = byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67, 0x01, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
        val out = ByteArray(totalSize)
        System.arraycopy(ebml, 0, out, 0, ebml.size)
        System.arraycopy(segmentIdAndUnknownSize, 0, out, ebml.size, segmentIdAndUnknownSize.size)
        System.arraycopy(segmentBodyPrefix, 0, out, ebml.size + segmentIdAndUnknownSize.size, segmentBodyPrefix.size)
        return out
    }

    private fun runExtractorThroughTorrentSource(
        hash: String,
        movieFile: File,
        totalSize: Long,
        extractor: Extractor
    ): CapturingExtractorOutput {
        val uri = mock(Uri::class.java)
        `when`(uri.toString()).thenReturn(movieFile.toURI().toString())
        val output = CapturingExtractorOutput()
        extractor.init(output)

        val holder = PositionHolder()
        var pos = 0L
        var steps = 0
        while (steps++ < 16) {
            val ds = TorrentStreamDataSource(hash, movieFile.absolutePath)
            try {
                val len = ds.open(DataSpec.Builder().setUri(uri).setPosition(pos).setLength(C.LENGTH_UNSET.toLong()).build())
                val input = DefaultExtractorInput(ds, pos, pos + len)
                if (pos == 0L && steps == 1) {
                    assertTrue("Extractor must sniff container cleanly via TorrentStreamDataSource", extractor.sniff(input))
                    input.resetPeekPosition()
                }
                var res = Extractor.RESULT_CONTINUE
                var reads = 0
                while (res == Extractor.RESULT_CONTINUE && reads++ < 32) {
                    res = extractor.read(input, holder)
                    if (output.endedTracks && output.sampleSizes.isNotEmpty() && output.seekMap != null) {
                        return output
                    }
                }
                if (res == Extractor.RESULT_SEEK) {
                    pos = holder.position
                    continue
                }
                break
            } finally {
                ds.close()
            }
        }
        return output
    }

    @Test
    fun endToEndNonFaststartMp4MultiFilePackPrioritizesMoovAndParsesWithoutMiddlePieces() {
        val hash = "a1b2c3d4e5f60718293a4b5c6d7e8f9012345678"
        val pieceLen = 1024L * 1024L // 1 MB
        val baseOffset = 500_000L // Non-aligned preceding sample/nfo file
        val movieBytes = buildTrailingMoovMp4(40 * 1024 * 1024)
        val movieFile = tempFolder.newFile("Pack.Movie.1080p.mp4")

        val ctrl = FakeTorrentController(
            file = movieFile,
            rawImageBytes = movieBytes,
            pieceLength = pieceLen,
            baseOffset = baseOffset,
            fileSize = movieBytes.size.toLong()
        )
        TorrentEngine.testStreamGateway = object : TorrentEngine.StreamSessionGateway {
            override fun getController(context: Context?, cleanHash: String): TorrentEngine.StreamPieceController? =
                if (cleanHash == hash) ctrl else null
        }

        val ctx = mock(Context::class.java)
        val required = TorrentEngine.getRequiredBufferBytes(hash)
        assertEquals(TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES, required)

        TorrentEngine.applyStreamStartupPriorities(ctrl, required)
        // Startup head covers 0..8 (because baseOffset = 500 KB pushes 8 MB into piece 8), body is IGNORE!
        for (p in 0..8) {
            assertEquals(TorrentEngine.PRIORITY_VALUE_TOP, ctrl.piecePriorityValue(p))
        }
        assertEquals(TorrentEngine.PRIORITY_VALUE_IGNORE, ctrl.piecePriorityValue(34))

        // Pieces 0..7 alone yield only 7.5 MB (< 8 MB): must stay not-ready
        for (p in 0..7) ctrl.deliverPiece(p)
        assertFalse(TorrentEngine.isStreamBufferReady(ctx, hash))

        // Piece 8 completes 8.5 MB contiguous head, but trailing moov at lastPiece hasn't arrived yet!
        ctrl.deliverPiece(8)
        assertFalse(
            "Non-faststart MP4 must detect trailing moov and wait before starting ExoPlayer",
            TorrentEngine.isStreamBufferReady(ctx, hash)
        )
        assertEquals(TorrentEngine.PRIORITY_VALUE_TOP, ctrl.piecePriorityValue(ctrl.lastPiece))

        // Deliver ONLY the trailing moov piece (leaving middle body 9..lastPiece-2 completely missing!)
        ctrl.deliverPiece(ctrl.lastPiece)
        assertTrue(
            "Buffer must become ready immediately once aligned head + trailing moov arrive",
            TorrentEngine.isStreamBufferReady(ctx, hash)
        )

        // Slide window to 0.0 and verify far-ahead piece remains IGNORE
        TorrentEngine.updateStreamSlidingWindow(hash, 0.0, 6600L)
        assertEquals(TorrentEngine.PRIORITY_VALUE_IGNORE, ctrl.piecePriorityValue(ctrl.lastPiece - 3))

        // Execute REAL Media3 Mp4Extractor against TorrentStreamDataSource!
        val output = runExtractorThroughTorrentSource(
            hash,
            movieFile,
            movieBytes.size.toLong(),
            Mp4Extractor(androidx.media3.extractor.text.SubtitleParser.Factory.UNSUPPORTED)
        )
        assertTrue("Mp4Extractor must finish discovering tracks", output.endedTracks)
        assertEquals("avc1 / H264 video track must be extracted", "video/avc", output.tracks.firstOrNull()?.sampleMimeType)
        assertNotNull("Mp4Extractor must emit SeekMap", output.seekMap)
        assertTrue("Mp4Extractor must read first video sample cleanly", output.sampleSizes.isNotEmpty())
        assertFalse("Middle body pieces were never needed for instant start", ctrl.havePiece(20))
    }

    @Test
    fun endToEndMkvStreamStartsWithMissingTailCuesAndAsyncNextPiece() {
        val hash = "0f1e2d3c4b5a69788796a5b4c3d2e1f001234567"
        val pieceLen = 512L * 1024L // 512 KB pieces (previously suffered 2 MB 4-piece cap)
        val mkvBytes = buildMkvWithEofCuesSeek(36 * 1024 * 1024)
        val mkvFile = tempFolder.newFile("Movie.Remux.1080p.mkv")

        val ctrl = FakeTorrentController(
            file = mkvFile,
            rawImageBytes = mkvBytes,
            pieceLength = pieceLen,
            baseOffset = 0L,
            fileSize = mkvBytes.size.toLong()
        )
        TorrentEngine.testStreamGateway = object : TorrentEngine.StreamSessionGateway {
            override fun getController(context: Context?, cleanHash: String): TorrentEngine.StreamPieceController? =
                if (cleanHash == hash) ctrl else null
        }

        val ctx = mock(Context::class.java)
        TorrentEngine.applyStreamStartupPriorities(ctrl, TorrentEngine.DEFAULT_STREAM_BUFFER_BYTES)
        for (p in 0..15) ctrl.deliverPiece(p) // Full 8 MB startup head; tail piece intentionally NOT downloaded!

        assertFalse("Tail Cues piece is un-downloaded", ctrl.havePiece(ctrl.lastPiece))
        assertTrue("MKV head 8 MB must be immediately ready without waiting for EOF Cues", TorrentEngine.isStreamBufferReady(ctx, hash))

        val mkvExtractor = MatroskaExtractor(
            androidx.media3.extractor.text.SubtitleParser.Factory.UNSUPPORTED,
            MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES
        )
        val mkvUri = mock(Uri::class.java)
        `when`(mkvUri.toString()).thenReturn(mkvFile.toURI().toString())
        val mkvOutput = CapturingExtractorOutput()
        mkvExtractor.init(mkvOutput)
        val mkvDs = TorrentStreamDataSource(hash, mkvFile.absolutePath)
        try {
            val len = mkvDs.open(DataSpec.Builder().setUri(mkvUri).setPosition(0L).setLength(C.LENGTH_UNSET.toLong()).build())
            val input = DefaultExtractorInput(mkvDs, 0L, len)
            assertTrue("MatroskaExtractor must sniff MKV cleanly via TorrentStreamDataSource", mkvExtractor.sniff(input))
            input.resetPeekPosition()
            val holder = PositionHolder()
            try {
                // Local JVM android.jar stubs SparseArray (tracks.size() == 0), so after initializeFormat()
                // calls extractorOutput.track(1, ...), endMasterElement(ID_TRACKS) throws "No valid tracks were found".
                while (mkvExtractor.read(input, holder) == Extractor.RESULT_CONTINUE) {
                    // Continue until end of Tracks box
                }
            } catch (e: androidx.media3.common.ParserException) {
                assertTrue(e.message.orEmpty().contains("No valid tracks"))
            }
            assertEquals("MatroskaExtractor must initialize track 1 cleanly before Tracks end", listOf(1), mkvOutput.createdTrackIds)
        } finally {
            mkvDs.close()
        }
        assertFalse("Missing tail piece stayed un-downloaded during startup extraction", ctrl.havePiece(ctrl.lastPiece))

        // Verify async piece arrival mid-playback wakes TorrentStreamDataSource.read() without throwing
        val targetPiece = 24
        val ds = TorrentStreamDataSource(hash, mkvFile.absolutePath)
        val uri = mock(Uri::class.java)
        `when`(uri.toString()).thenReturn(mkvFile.toURI().toString())
        val deliveredLatch = CountDownLatch(1)
        val worker = Thread {
            Thread.sleep(150)
            ctrl.deliverPiece(targetPiece)
            deliveredLatch.countDown()
        }
        try {
            ds.open(DataSpec.Builder().setUri(uri).setPosition(targetPiece * pieceLen).setLength(4096).build())
            worker.start()
            val buf = ByteArray(1024)
            val bytesRead = ds.read(buf, 0, buf.size)
            assertTrue("Async piece arrival should unblock TorrentStreamDataSource.read", bytesRead > 0)
            assertTrue(deliveredLatch.await(2, TimeUnit.SECONDS))
            assertEquals(TorrentEngine.PRIORITY_VALUE_TOP, ctrl.piecePriorityValue(targetPiece))
        } finally {
            ds.close()
        }
    }
}
