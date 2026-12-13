package com.example.ymediaplayer.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VideoQueueNavigationTest {

    @Test
    fun `resolvePreviousIndex never wraps from first video unless repeat all is enabled`() {
        assertEquals(-1, VideoQueueNavigation.resolvePreviousIndex(0, 5, Player.REPEAT_MODE_OFF))
        assertEquals(-1, VideoQueueNavigation.resolvePreviousIndex(0, 5, Player.REPEAT_MODE_ONE))
        assertEquals(0, VideoQueueNavigation.resolvePreviousIndex(1, 5, Player.REPEAT_MODE_OFF))
        assertEquals(2, VideoQueueNavigation.resolvePreviousIndex(3, 5, Player.REPEAT_MODE_OFF))
        assertEquals(4, VideoQueueNavigation.resolvePreviousIndex(0, 5, Player.REPEAT_MODE_ALL))
        assertEquals(-1, VideoQueueNavigation.resolvePreviousIndex(0, 1, Player.REPEAT_MODE_ALL))
    }

    @Test
    fun `resolveNextIndex advances in order and stops at last video unless repeat all`() {
        assertEquals(1, VideoQueueNavigation.resolveNextIndex(0, 5, Player.REPEAT_MODE_OFF))
        assertEquals(4, VideoQueueNavigation.resolveNextIndex(3, 5, Player.REPEAT_MODE_OFF))
        assertEquals(-1, VideoQueueNavigation.resolveNextIndex(4, 5, Player.REPEAT_MODE_OFF))
        assertEquals(-1, VideoQueueNavigation.resolveNextIndex(4, 5, Player.REPEAT_MODE_ONE))
        assertEquals(0, VideoQueueNavigation.resolveNextIndex(4, 5, Player.REPEAT_MODE_ALL))
        assertEquals(-1, VideoQueueNavigation.resolveNextIndex(0, 1, Player.REPEAT_MODE_ALL))
    }

    @Test
    fun `resolveNextIndex with shuffle avoids repeating current index`() {
        val next = VideoQueueNavigation.resolveNextIndex(
            currentIndex = 2,
            size = 4,
            repeatMode = Player.REPEAT_MODE_OFF,
            isShuffleOn = true,
            randomIndexProvider = { 2 }
        )
        assertNotEquals(2, next)
        assertEquals(3, next)
    }
}
