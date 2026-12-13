package com.example.ymediaplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoZoomMathTest {

    @Test
    fun pinchZoomAnchorsFocalPointUnderFingers() {
        val initial = VideoZoomMath.ZoomState(scale = 1.0f, panX = 0f, panY = 0f)
        // 1000x2000 viewport, center = (500, 1000). Pinch centered at (700, 800) to 2.0x.
        val result = VideoZoomMath.applyPinchStep(
            current = initial,
            zoomFactor = 2.0f,
            previousCentroidX = 700f,
            previousCentroidY = 800f,
            currentCentroidX = 700f,
            currentCentroidY = 800f,
            viewportWidth = 1000f,
            viewportHeight = 2000f
        )

        assertEquals(2.0f, result.scale, 0.001f)
        // Point (700 - 500, 800 - 1000) = (+200, -200) stays stationary -> pan = (-200, +200).
        assertEquals(-200f, result.panX, 0.01f)
        assertEquals(200f, result.panY, 0.01f)
    }

    @Test
    fun pinchAndPanStayClampedWithinViewportBounds() {
        val zoomed = VideoZoomMath.ZoomState(scale = 2.0f, panX = 0f, panY = 0f)
        // Max pan at 2.0x on 1000x2000 is +/-500 horizontally, +/-1000 vertically.
        val panned = VideoZoomMath.applyPanStep(
            current = zoomed,
            deltaX = 999f,
            deltaY = -1500f,
            viewportWidth = 1000f,
            viewportHeight = 2000f
        )

        assertEquals(500f, panned.panX, 0.01f)
        assertEquals(-1000f, panned.panY, 0.01f)
    }

    @Test
    fun releaseNearFitSnapsTo1xAndNeverZoomsBelow1xOrAbove5x() {
        val nearFitLow = VideoZoomMath.ZoomState(scale = 0.72f, panX = 40f, panY = -20f)
        val settledLow = VideoZoomMath.settleAfterRelease(nearFitLow, 1080f, 1920f)
        assertEquals(1.0f, settledLow.scale, 0.001f)
        assertEquals(0f, settledLow.panX, 0.001f)
        assertEquals(0f, settledLow.panY, 0.001f)

        val nearFitHigh = VideoZoomMath.ZoomState(scale = 1.03f, panX = 12f, panY = -8f)
        val settledHigh = VideoZoomMath.settleAfterRelease(nearFitHigh, 1080f, 1920f)
        assertEquals(1.0f, settledHigh.scale, 0.001f)
        assertEquals(0f, settledHigh.panX, 0.001f)
        assertEquals(0f, settledHigh.panY, 0.001f)

        // Pinching inward at 1.0x stays clamped at 1.0x (100%), never shrinking to 0.5x
        val pinchedIn = VideoZoomMath.applyPinchStep(
            current = VideoZoomMath.ZoomState(scale = 1.0f),
            zoomFactor = 0.5f,
            previousCentroidX = 540f,
            previousCentroidY = 960f,
            currentCentroidX = 540f,
            currentCentroidY = 960f,
            viewportWidth = 1080f,
            viewportHeight = 1920f
        )
        assertEquals(1.0f, pinchedIn.scale, 0.001f)
        assertEquals(0f, pinchedIn.panX, 0.001f)
        assertEquals(0f, pinchedIn.panY, 0.001f)

        // Pinching outward allows up to 5.0x (500%) cleanly
        val pinchedOut = VideoZoomMath.applyPinchStep(
            current = VideoZoomMath.ZoomState(scale = 3.0f),
            zoomFactor = 2.5f,
            previousCentroidX = 540f,
            previousCentroidY = 960f,
            currentCentroidX = 540f,
            currentCentroidY = 960f,
            viewportWidth = 1080f,
            viewportHeight = 1920f
        )
        assertEquals(5.0f, pinchedOut.scale, 0.001f)
    }

    @Test
    fun panClampsToActualContentBoundsInsideViewport() {
        // 600x1000 vertical video inside 1920x1000 landscape viewport at 1.5x -> width is 900 <= 1920 (no horizontal pan)
        val slightZoom = VideoZoomMath.ZoomState(scale = 1.5f, panX = 0f, panY = 0f)
        val clamped1 = VideoZoomMath.applyPanStep(
            current = slightZoom,
            deltaX = 200f,
            deltaY = 400f,
            viewportWidth = 1920f,
            viewportHeight = 1000f,
            contentWidth = 600f,
            contentHeight = 1000f
        )
        assertEquals(0f, clamped1.panX, 0.01f)
        assertEquals(250f, clamped1.panY, 0.01f)
    }

    @Test
    fun textOnlySubtitlesNeverHaveBackgroundCardEvenIfBgPreferenceIsTrue() {
        val customDarkBox = (165 shl 24)
        assertEquals(0, VideoZoomMath.resolveSubtitleBackgroundColor(design = 0, isBgEnabled = true, customBgColor = customDarkBox))
        assertEquals(0, VideoZoomMath.resolveSubtitleBackgroundColor(design = 0, isBgEnabled = false, customBgColor = customDarkBox))
        assertEquals(0, VideoZoomMath.resolveSubtitleBackgroundColor(design = 3, isBgEnabled = true, customBgColor = customDarkBox))
        assertEquals(0, VideoZoomMath.resolveSubtitleBackgroundColor(design = 3, isBgEnabled = false, customBgColor = customDarkBox))
        assertEquals(0, VideoZoomMath.resolveSubtitleBackgroundColor(design = 2, isBgEnabled = false, customBgColor = customDarkBox))
        assertEquals(customDarkBox, VideoZoomMath.resolveSubtitleBackgroundColor(design = 2, isBgEnabled = true, customBgColor = customDarkBox))
        assertEquals(true, VideoZoomMath.resolveSubtitleBackgroundColor(design = 1, isBgEnabled = false, customBgColor = customDarkBox) != 0)
    }

    @Test
    fun formatsConciseVideoResolutionFpsAndSize() {
        assertEquals("8K", VideoZoomMath.formatVideoResolutionLabel(7680, 4320))
        assertEquals("4K", VideoZoomMath.formatVideoResolutionLabel(3840, 2160))
        assertEquals("2K", VideoZoomMath.formatVideoResolutionLabel(2560, 1440))
        assertEquals("1080p", VideoZoomMath.formatVideoResolutionLabel(1920, 1080))
        assertEquals("1080p", VideoZoomMath.formatVideoResolutionLabel(1920, 800))
        assertEquals("720p", VideoZoomMath.formatVideoResolutionLabel(1280, 720))
        assertEquals("480p", VideoZoomMath.formatVideoResolutionLabel(854, 480))

        assertEquals("24fps", VideoZoomMath.formatVideoFpsLabel(23.976f))
        assertEquals("30fps", VideoZoomMath.formatVideoFpsLabel(29.97f))
        assertEquals("60fps", VideoZoomMath.formatVideoFpsLabel(59.94f))
        assertEquals(null, VideoZoomMath.formatVideoFpsLabel(-1f))

        assertEquals("10MB", VideoZoomMath.formatCompactVideoSize(10L * 1024 * 1024))
        assertEquals("2GB", VideoZoomMath.formatCompactVideoSize(2L * 1024 * 1024 * 1024))
        assertEquals("1.5GB", VideoZoomMath.formatCompactVideoSize((1.5 * 1024 * 1024 * 1024).toLong()))

        assertEquals(
            "1080p · 24fps · 2GB",
            VideoZoomMath.formatVideoSpecLine(1920, 1080, 23.976f, 2L * 1024 * 1024 * 1024)
        )
        assertEquals(
            "720p · 60fps · 10MB",
            VideoZoomMath.formatVideoSpecLine(1280, 720, 59.94f, 10L * 1024 * 1024)
        )
        assertEquals("4K", VideoZoomMath.formatVideoSpecLine(3840, 2160, 0f, 0L))
    }

    @Test
    fun computesElapsedAndRemainingTimestampCorrectly() {
        val elapsed = VideoZoomMath.computeDisplayPositionMs(
            positionMs = 3_600_000L,
            durationMs = 7_200_000L,
            showRemaining = false
        )
        assertEquals(false to 3_600_000L, elapsed)

        val remaining = VideoZoomMath.computeDisplayPositionMs(
            positionMs = 5_525_000L,
            durationMs = 11_840_000L,
            showRemaining = true
        )
        assertEquals(true to 6_315_000L, remaining)

        val clampedAtEnd = VideoZoomMath.computeDisplayPositionMs(
            positionMs = 10_000L,
            durationMs = 8_000L,
            showRemaining = true
        )
        assertEquals(true to 0L, clampedAtEnd)
    }

    @Test
    fun ambientSmoothingSuppressesFlickerSpikesAndMicroShimmer() {
        val base = IntArray(4) { (0xFF shl 24) or (100 shl 16) or (100 shl 8) or 100 }
        // Tiny 2-unit compression shimmer stays completely suppressed by deadband
        val jittered = IntArray(4) { (0xFF shl 24) or (102 shl 16) or (98 shl 8) or 101 }
        val steadyOut = VideoAmbientMath.smoothAmbientPixels(base, jittered)
        assertEquals(base.toList(), steadyOut.toList())

        // Sudden 255 white flash is damped by blendAlpha + maxStepPerChannel so it cannot strobe
        val flash = IntArray(4) { (0xFF shl 24) or (255 shl 16) or (255 shl 8) or 255 }
        val damped = VideoAmbientMath.smoothAmbientPixels(base, flash)
        val r = (damped[0] ushr 16) and 0xFF
        assertEquals(128, r)
    }

    @Test
    fun ambientGaussianBlurSmoothsSharpStepAndPreservesAlpha() {
        val w = 12
        val h = 8
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            if (x < w / 2) (0xFF shl 24) or (240 shl 16) else (0xFF shl 24) or 240
        }
        val blurred = VideoAmbientMath.blurSmallArgbGrid(pixels, w, h, passes = 3)
        assertEquals(pixels.size, blurred.size)
        // Boundary pixel near center blends both red and blue channels smoothly
        val center = blurred[4 * w + 5]
        val alpha = (center ushr 24) and 0xFF
        val red = (center ushr 16) and 0xFF
        val blue = center and 0xFF
        assertEquals(0xFF, alpha)
        assertTrue(red in 40..220)
        assertTrue(blue in 20..200)
    }

    @Test
    fun ambientLayoutAnchorsPeakAtVideoEdgeFor9x16PortraitAndLandscape() {
        // 9:16 portrait video on tall 20:9 phone (1080x2400): top/bottom letterbox bars at y=0..240 and 2160..2400
        val portrait9x16 = VideoAmbientMath.computeAmbientLayout(
            screenW = 1080f,
            screenH = 2400f,
            videoAspect = 9f / 16f,
            spread = 1.34f
        )
        assertTrue(portrait9x16.hasVertBars)
        assertFalse(portrait9x16.hasHorizBars)
        assertEquals(240f, portrait9x16.vidTop, 0.5f)
        assertEquals(2160f, portrait9x16.vidBottom, 0.5f)
        // Peak aligns directly with the video edge (0.10..0.90), NOT deep inside the video (0.40..0.60)
        assertEquals(0.10f, portrait9x16.peakTop, 0.005f)
        assertEquals(0.90f, portrait9x16.peakBottom, 0.005f)
        assertTrue(portrait9x16.fadeTopZero in 0f..0.02f)
        assertTrue(portrait9x16.fadeBottomZero in 0.98f..1.0f)

        // 16:9 landscape video on 20:9 landscape screen (2400x1080): left/right pillarbox bars, no vertical bars
        val landscape16x9 = VideoAmbientMath.computeAmbientLayout(
            screenW = 2400f,
            screenH = 1080f,
            videoAspect = 16f / 9f,
            spread = 1.34f
        )
        assertFalse(landscape16x9.hasVertBars)
        assertTrue(landscape16x9.hasHorizBars)
        assertEquals(240f, landscape16x9.vidLeft, 0.5f)
        assertEquals(2160f, landscape16x9.vidRight, 0.5f)
        assertEquals(0.10f, landscape16x9.peakLeft, 0.005f)
        assertEquals(0.90f, landscape16x9.peakRight, 0.005f)
        assertTrue(landscape16x9.fadeLeftZero in 0f..0.02f)
        assertTrue(landscape16x9.fadeRightZero in 0.98f..1.0f)

        // Exact aspect match has no bars on either axis
        val exactMatch = VideoAmbientMath.computeAmbientLayout(
            screenW = 1920f,
            screenH = 1080f,
            videoAspect = 16f / 9f,
            spread = 1.34f
        )
        assertFalse(exactMatch.hasVertBars)
        assertFalse(exactMatch.hasHorizBars)
    }

    @Test
    fun videoEqualizerCyclesThroughFourMusicModes() {
        var mode = VideoSoundMode.NORMAL
        assertEquals("Balanced", mode.shortName)
        mode = mode.nextEqualizerMode()
        assertEquals("Bass Punch", mode.shortName)
        mode = mode.nextEqualizerMode()
        assertEquals("Vocal Boost", mode.shortName)
        mode = mode.nextEqualizerMode()
        assertEquals("3D Spatial", mode.shortName)
        mode = mode.nextEqualizerMode()
        assertEquals(VideoSoundMode.NORMAL, mode)
    }

    @Test
    fun videoAmbientModeCyclesBrightDarkOffWithBrightDefault() {
        var mode = VideoAmbientMode.fromPref(null)
        assertEquals(VideoAmbientMode.BRIGHT, mode)
        mode = mode.next()
        assertEquals(VideoAmbientMode.DARK, mode)
        mode = mode.next()
        assertEquals(VideoAmbientMode.OFF, mode)
        mode = mode.next()
        assertEquals(VideoAmbientMode.BRIGHT, mode)
    }

    @Test
    fun renderedVideoRectDetectsBarsForVerticalHorizontalZoomAndTabletLayouts() {
        // 16:9 horizontal video on 20:9 Galaxy S24 landscape -> left & right bars
        val s24Landscape = VideoAmbientMath.computeRenderedVideoRect(
            screenW = 2400f,
            screenH = 1080f,
            videoAspect = 16f / 9f
        )
        assertTrue(s24Landscape.hasLeftBar)
        assertTrue(s24Landscape.hasRightBar)
        assertFalse(s24Landscape.hasTopBar)
        assertFalse(s24Landscape.hasBottomBar)

        // 9:16 vertical video on 20:9 portrait -> top & bottom bars
        val verticalPortrait = VideoAmbientMath.computeRenderedVideoRect(
            screenW = 1080f,
            screenH = 2400f,
            videoAspect = 9f / 16f
        )
        assertTrue(verticalPortrait.hasTopBar)
        assertTrue(verticalPortrait.hasBottomBar)
        assertFalse(verticalPortrait.hasLeftBar)
        assertFalse(verticalPortrait.hasRightBar)

        // 9:16 vertical video on tablet landscape (2560x1600) -> left & right bars
        val verticalTablet = VideoAmbientMath.computeRenderedVideoRect(
            screenW = 2560f,
            screenH = 1600f,
            videoAspect = 9f / 16f
        )
        assertTrue(verticalTablet.hasLeftBar)
        assertTrue(verticalTablet.hasRightBar)

        // Pinch-zoomed out (< 1.0x) on exact 16:9 screen -> bars on all 4 sides
        val zoomedOut = VideoAmbientMath.computeRenderedVideoRect(
            screenW = 1920f,
            screenH = 1080f,
            videoAspect = 16f / 9f,
            zoomScale = 0.7f
        )
        assertTrue(zoomedOut.hasTopBar)
        assertTrue(zoomedOut.hasBottomBar)
        assertTrue(zoomedOut.hasLeftBar)
        assertTrue(zoomedOut.hasRightBar)

        // Crop / Zoom (RESIZE_MODE_ZOOM = 4) at 1.0x covers screen -> no bars
        val cropped = VideoAmbientMath.computeRenderedVideoRect(
            screenW = 2400f,
            screenH = 1080f,
            videoAspect = 16f / 9f,
            resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        )
        assertFalse(cropped.hasAnyBars)
    }
}
