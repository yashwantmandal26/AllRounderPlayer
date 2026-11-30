package com.example.ymediaplayer.data.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioFileTagWriterTest {

    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(8 + payload.size)
        val header = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
            .putInt(8 + payload.size)
        out.write(header.array())
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(payload)
        return out.toByteArray()
    }

    @Test
    fun embedIntoMp4_fastStartShiftsStcoAndWritesCoverAndTextAtoms() {
        val tmp = File.createTempFile("tag_test_", ".m4a")
        try {
            val ftyp = box("ftyp", "M4A \u0000\u0000\u0000\u0000M4A mp42isom".toByteArray(Charsets.ISO_8859_1))
            val mdatPayload = ByteArray(128) { 0x55 }
            val mdat = box("mdat", mdatPayload)

            // Construct a minimal moov containing stco pointing into mdatPayload
            // stco payload: version/flags (4 bytes) + count=1 (4 bytes) + offset (4 bytes)
            val placeholderStco = box("stco", ByteArray(12))
            val stbl = box("stbl", placeholderStco)
            val minf = box("minf", stbl)
            val mdia = box("mdia", minf)
            val trak = box("trak", mdia)
            val moovInitial = box("moov", trak)

            val expectedMdatDataOffset = ftyp.size + moovInitial.size + 8
            val patchedMoov = moovInitial.copyOf()
            val stcoMarker = "stco".toByteArray(Charsets.ISO_8859_1)
            val stcoIdx = (0..(patchedMoov.size - 16)).first { i ->
                patchedMoov[i] == stcoMarker[0] &&
                    patchedMoov[i + 1] == stcoMarker[1] &&
                    patchedMoov[i + 2] == stcoMarker[2] &&
                    patchedMoov[i + 3] == stcoMarker[3]
            }
            // Write entryCount=1 and initial mdat data offset into stco
            ByteBuffer.wrap(patchedMoov, stcoIdx + 8, 4).order(ByteOrder.BIG_ENDIAN).putInt(1)
            ByteBuffer.wrap(patchedMoov, stcoIdx + 12, 4).order(ByteOrder.BIG_ENDIAN).putInt(expectedMdatDataOffset)

            tmp.writeBytes(ftyp + patchedMoov + mdat)

            val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
            val ok = AudioFileTagWriter.embedMetadata(
                audioFile = tmp,
                title = "Midnight Melody",
                artist = "Arijit Singh",
                album = "Offline Hits",
                artworkBytes = fakeJpeg
            )
            assertTrue("embedMetadata should succeed on M4A", ok)

            val outBytes = tmp.readBytes()
            val outText = String(outBytes, Charsets.ISO_8859_1)
            assertTrue("Output must contain covr atom", outText.contains("covr"))
            assertTrue("Output must contain ©nam atom", outText.contains("\u00A9nam"))
            assertTrue("Output must contain ©ART atom", outText.contains("\u00A9ART"))
            assertTrue("Output must contain Midnight Melody", outText.contains("Midnight Melody"))

            // Verify shifted stco offset now points directly to mdat payload after moov expansion
            val mdatIdx = (0..(outBytes.size - 4)).first { i ->
                outBytes[i] == 'm'.code.toByte() &&
                    outBytes[i + 1] == 'd'.code.toByte() &&
                    outBytes[i + 2] == 'a'.code.toByte() &&
                    outBytes[i + 3] == 't'.code.toByte()
            }
            val newMdatDataOffset = mdatIdx + 4
            val newStcoIdx = (0..(outBytes.size - 16)).first { i ->
                outBytes[i] == stcoMarker[0] &&
                    outBytes[i + 1] == stcoMarker[1] &&
                    outBytes[i + 2] == stcoMarker[2] &&
                    outBytes[i + 3] == stcoMarker[3]
            }
            val shiftedOffset = ByteBuffer.wrap(outBytes, newStcoIdx + 12, 4).order(ByteOrder.BIG_ENDIAN).int
            assertEquals("stco offset must shift by exact moov growth", newMdatDataOffset, shiftedOffset)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun embedIntoMp3_writesId3v2FramesAndFrontCover() {
        val tmp = File.createTempFile("tag_test_", ".mp3")
        try {
            val mp3Frames = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00) + ByteArray(64)
            tmp.writeBytes(mp3Frames)

            val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 9, 8, 7, 6)
            val ok = AudioFileTagWriter.embedMetadata(
                audioFile = tmp,
                title = "Starlight",
                artist = "The Artist",
                album = "Night",
                artworkBytes = fakeJpeg
            )
            assertTrue("embedMetadata should succeed on MP3", ok)

            val outBytes = tmp.readBytes()
            val ascii = String(outBytes, Charsets.ISO_8859_1)
            assertTrue(ascii.startsWith("ID3"))
            assertTrue(ascii.contains("TIT2"))
            assertTrue(ascii.contains("TPE1"))
            assertTrue(ascii.contains("TALB"))
            assertTrue(ascii.contains("APIC"))
            assertTrue(ascii.contains("image/jpeg"))
        } finally {
            tmp.delete()
        }
    }
}
