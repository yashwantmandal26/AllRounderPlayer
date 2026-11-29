package com.example.ymediaplayer.data.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineMusicDownloaderTest {

    @Test
    fun `sanitizeFileBaseName strips illegal characters and preserves title artist`() {
        assertEquals(
            "Kesariya From Brahmastra - Arijit Singh",
            OnlineMusicDownloader.sanitizeFileBaseName("Kesariya: From \"Brahmastra\"?", "Arijit/Singh")
        )
        assertEquals(
            "Instrumental Theme",
            OnlineMusicDownloader.sanitizeFileBaseName("Instrumental Theme", "Unknown Artist")
        )
    }

    @Test
    fun `inferAudioFormat maps JioSaavn mp4 AAC and YouTube audio formats to clean audio extensions`() {
        val saavn = OnlineMusicDownloader.inferAudioFormat("https://aac.saavncdn.com/123/abc_320.mp4", "audio/mp4")
        assertEquals("m4a", saavn.extension)
        assertEquals("audio/mp4", saavn.mimeType)

        val ytM4a = OnlineMusicDownloader.inferAudioFormat("https://rr1---sn.googlevideo.com/videoplayback?mime=audio%2Fmp4&itag=140", null)
        assertEquals("m4a", ytM4a.extension)
        assertEquals("audio/mp4", ytM4a.mimeType)

        val ytWebm = OnlineMusicDownloader.inferAudioFormat("https://rr1---sn.googlevideo.com/videoplayback?mime=audio%2Fwebm&itag=251", "audio/webm")
        assertEquals("weba", ytWebm.extension)
        assertEquals("audio/webm", ytWebm.mimeType)

        val mp3 = OnlineMusicDownloader.inferAudioFormat("https://cdn.example.com/song.mp3", "audio/mpeg")
        assertEquals("mp3", mp3.extension)
        assertEquals("audio/mpeg", mp3.mimeType)
    }

    @Test
    fun `offline music subfolder path uses Downloads AllRounderPlayer Offline Music`() {
        val dir = OnlineMusicDownloader.getPublicOfflineMusicDir()
        assertEquals("Offline Music", dir.name)
        assertEquals("AllRounderPlayer", dir.parentFile?.name)
        assertFalse(dir.absolutePath.isBlank())
        assertTrue("offline music" in OnlineMusicDownloader.getPublicOfflineMusicDir().name.lowercase())
    }
}
