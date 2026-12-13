package com.example.ymediaplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoAmbientMathTest {

    @Test
    fun `trimDeadBlackBorders replaces asymmetric right black strip with live edge color`() {
        val w = 20
        val h = 10
        val liveColor = 0xFFE07020.toInt()
        val black = 0xFF000000.toInt()
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            if (x >= w - 2) black else liveColor
        }

        val trimmed = VideoAmbientMath.trimDeadBlackBorders(pixels, w, h)
        for (y in 0 until h) {
            assertEquals(liveColor, trimmed[y * w + (w - 1)])
            assertEquals(liveColor, trimmed[y * w + (w - 2)])
        }
    }

    @Test
    fun `trimDeadBlackBorders leaves genuinely pitch dark scenes untouched`() {
        val w = 16
        val h = 10
        val darkScene = 0xFF0A0C10.toInt()
        val black = 0xFF000000.toInt()
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            if (x == w - 1) black else darkScene
        }

        val result = VideoAmbientMath.trimDeadBlackBorders(pixels, w, h)
        assertEquals(black, result[w - 1])
        assertEquals(darkScene, result[0])
    }
}
