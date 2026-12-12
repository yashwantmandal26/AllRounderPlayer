package com.example.ymediaplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BootBrightnessAndDownloadScannerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var storage: FakeSharedPreferences
    private lateinit var prefs: AppPreferences

    @Before
    fun setup() {
        AppPreferences.clearCache()
        storage = FakeSharedPreferences()
        prefs = AppPreferences(storage)
    }

    @Test
    fun resetPlayerBrightnessToSystemRestoresAutoAndClearsLastBrightness() {
        prefs.setAutoBrightnessEnabled(false)
        prefs.setLastPlayerBrightness(0.82f)
        assertFalse(prefs.isAutoBrightnessEnabled())
        assertEquals(0.82f, prefs.getLastPlayerBrightness(), 0.001f)

        prefs.resetPlayerBrightnessToSystem()

        assertTrue("Boot reset should enable system auto brightness", prefs.isAutoBrightnessEnabled())
        assertEquals("Boot reset should clear saved manual brightness", -1f, prefs.getLastPlayerBrightness(), 0.001f)
    }

    @Test
    fun activeDownloadNamingAndStrippingCoversBrowserAndPendingPatterns() {
        assertTrue(ActiveDownloadScanner.hasActiveDownloadNaming("Fall.2-Deadpoint.2026.mkv.crdownload"))
        assertTrue(ActiveDownloadScanner.hasActiveDownloadNaming("movie.mp4.part"))
        assertTrue(ActiveDownloadScanner.hasActiveDownloadNaming(".pending-1797070884-clip.mkv"))
        assertFalse(ActiveDownloadScanner.hasActiveDownloadNaming("completed_movie.mkv"))

        assertEquals("Fall.2.mkv" to true, ActiveDownloadScanner.stripDownloadWrapper("Fall.2.mkv.crdownload"))
        assertEquals("clip.mp4" to true, ActiveDownloadScanner.stripDownloadWrapper(".pending-12345-clip.mp4"))
        assertEquals("movie.mp4" to true, ActiveDownloadScanner.stripDownloadWrapper("movie.mp4.part.tmp"))
        assertEquals("regular.mp4" to false, ActiveDownloadScanner.stripDownloadWrapper("regular.mp4"))
    }

    @Test
    fun magicHeaderDetectionIdentifiesContainersAndSkipsUnknownBytes() {
        val mkvHeader = byteArrayOf(
            0x1A.toByte(), 0x45.toByte(), 0xDF.toByte(), 0xA3.toByte(),
            0, 0, 0, 0, 'm'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'r'.code.toByte()
        )
        assertEquals("mkv", ActiveDownloadScanner.detectVideoContainerFromHeader(mkvHeader, mkvHeader.size))

        val webmHeader = byteArrayOf(
            0x1A.toByte(), 0x45.toByte(), 0xDF.toByte(), 0xA3.toByte(),
            0, 0, 0, 0, 'w'.code.toByte(), 'e'.code.toByte(), 'b'.code.toByte(), 'm'.code.toByte()
        )
        assertEquals("webm", ActiveDownloadScanner.detectVideoContainerFromHeader(webmHeader, webmHeader.size))

        val mp4Header = ByteArray(16).apply {
            this[4] = 'f'.code.toByte()
            this[5] = 't'.code.toByte()
            this[6] = 'y'.code.toByte()
            this[7] = 'p'.code.toByte()
        }
        assertEquals("mp4", ActiveDownloadScanner.detectVideoContainerFromHeader(mp4Header, mp4Header.size))

        val tsHeader = ByteArray(200).apply {
            this[0] = 0x47
            this[188] = 0x47
        }
        assertEquals("ts", ActiveDownloadScanner.detectVideoContainerFromHeader(tsHeader, tsHeader.size))

        val noise = ByteArray(32) { 0x55 }
        assertNull(ActiveDownloadScanner.detectVideoContainerFromHeader(noise, noise.size))
    }

    @Test
    fun classifyCandidateFileHandlesBrowserTempAndFinalizedRename() {
        val namedTemp = tempFolder.newFile("Fall.2-Deadpoint.2026.mkv.crdownload")
        namedTemp.writeBytes(ByteArray(128))
        val namedResult = ActiveDownloadScanner.classifyCandidateFile(namedTemp)
        assertNotNull(namedResult)
        assertEquals("Fall.2-Deadpoint.2026", namedResult?.first)
        assertEquals("mkv", namedResult?.second)

        val emptyTemp = tempFolder.newFile("zero.mkv.part")
        assertNull("Zero-byte temp files should be skipped", ActiveDownloadScanner.classifyCandidateFile(emptyTemp))

        val unconfirmed = tempFolder.newFile("Unconfirmed 778899.crdownload")
        val payload = ByteArray(20 * 1024).apply {
            this[0] = 0x1A.toByte()
            this[1] = 0x45.toByte()
            this[2] = 0xDF.toByte()
            this[3] = 0xA3.toByte()
        }
        unconfirmed.writeBytes(payload)
        val sniffedResult = ActiveDownloadScanner.classifyCandidateFile(unconfirmed)
        assertEquals("Unconfirmed 778899" to "mkv", sniffedResult)

        // Simulate atomic browser rename .crdownload -> .mkv
        val finalizedFile = File(tempFolder.root, "Fall.2-Deadpoint.2026.mkv")
        assertTrue(namedTemp.renameTo(finalizedFile))
        val resolved = ActiveDownloadScanner.resolveCurrentOrFinalizedFile(namedTemp.absolutePath)
        assertEquals(finalizedFile.absolutePath, resolved.absolutePath)
    }
}
