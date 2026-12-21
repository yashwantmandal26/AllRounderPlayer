package com.example.ymediaplayer.mycinema.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentOwnershipTest {
    @Test fun previewCannotRedirectPermanentDownload() {
        val download = TorrentDownloadState("hash", "episode", "magnet")
        assertTrue(download.conflictsWithFile(2, 1))
        assertTrue(download.conflictsWithFile(2, null))
        assertFalse(download.conflictsWithFile(2, 2))
        assertFalse(download.conflictsWithFile(null, 2))
        assertFalse(download.copy(isStream = true).conflictsWithFile(2, 1))
    }
}
