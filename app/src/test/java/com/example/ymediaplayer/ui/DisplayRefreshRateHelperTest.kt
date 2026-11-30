package com.example.ymediaplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayRefreshRateHelperTest {

    private val panel6090120 = listOf(60f, 90f, 120f)
    private val panel60120 = listOf(60f, 120f)

    @Test
    fun resolveMaxAllowedRefreshRate_respects60HzAndPowerSaveLimits() {
        assertEquals(
            120f,
            DisplayRefreshRateHelper.resolveMaxAllowedRefreshRate(panel6090120, systemPeakRefreshRate = 120f, isPowerSaveMode = false),
            0.01f
        )
        assertEquals(
            120f,
            DisplayRefreshRateHelper.resolveMaxAllowedRefreshRate(panel6090120, systemPeakRefreshRate = 0f, isPowerSaveMode = false),
            0.01f
        )
        assertEquals(
            90f,
            DisplayRefreshRateHelper.resolveMaxAllowedRefreshRate(panel6090120, systemPeakRefreshRate = 90f, isPowerSaveMode = false),
            0.01f
        )
        assertEquals(
            60f,
            DisplayRefreshRateHelper.resolveMaxAllowedRefreshRate(panel6090120, systemPeakRefreshRate = 60f, isPowerSaveMode = false),
            0.01f
        )
        assertEquals(
            60f,
            DisplayRefreshRateHelper.resolveMaxAllowedRefreshRate(panel6090120, systemPeakRefreshRate = 120f, isPowerSaveMode = true),
            0.01f
        )
    }

    @Test
    fun resolvePreferredPlaybackRefreshRate_picksJudderFreeIntegerMultiples() {
        // 24fps, 30fps, 60fps all divide 120Hz cleanly on 120Hz panels
        assertEquals(
            120f,
            DisplayRefreshRateHelper.resolvePreferredPlaybackRefreshRate(
                videoFps = 23.976f,
                supportedRates = panel60120,
                systemPeakRefreshRate = 120f,
                isPowerSaveMode = false
            ),
            0.01f
        )
        assertEquals(
            120f,
            DisplayRefreshRateHelper.resolvePreferredPlaybackRefreshRate(
                videoFps = 30f,
                supportedRates = panel6090120,
                systemPeakRefreshRate = 120f,
                isPowerSaveMode = false
            ),
            0.01f
        )
        assertEquals(
            120f,
            DisplayRefreshRateHelper.resolvePreferredPlaybackRefreshRate(
                videoFps = 60f,
                supportedRates = panel6090120,
                systemPeakRefreshRate = 120f,
                isPowerSaveMode = false
            ),
            0.01f
        )
        // 45fps matches 90Hz cleanly when 90Hz is supported
        assertEquals(
            90f,
            DisplayRefreshRateHelper.resolvePreferredPlaybackRefreshRate(
                videoFps = 45f,
                supportedRates = panel6090120,
                systemPeakRefreshRate = 120f,
                isPowerSaveMode = false
            ),
            0.01f
        )
        // User locked display to 60Hz -> stay strictly at 60Hz even for 24fps
        assertEquals(
            60f,
            DisplayRefreshRateHelper.resolvePreferredPlaybackRefreshRate(
                videoFps = 24f,
                supportedRates = panel6090120,
                systemPeakRefreshRate = 60f,
                isPowerSaveMode = false
            ),
            0.01f
        )
    }

    @Test
    fun resolvePreferredPlaybackRefreshRate_accountsForPlaybackSpeed() {
        // 24fps at 1.25x = 30fps -> 120Hz (4x) or 60Hz (2x) -> picks 120Hz when allowed
        assertEquals(
            120f,
            DisplayRefreshRateHelper.resolvePreferredPlaybackRefreshRate(
                videoFps = 24f,
                playbackSpeed = 1.25f,
                supportedRates = panel6090120,
                systemPeakRefreshRate = 120f,
                isPowerSaveMode = false
            ),
            0.01f
        )
    }
}
