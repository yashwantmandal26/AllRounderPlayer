package com.example.ymediaplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpandableSheetAndSeekBarMathTest {
    @Test
    fun yellowRangesKeepTappedTimeAndGapsChoosePreviousStart() {
        val ranges = listOf(0f..0.12f, 0.3f..0.45f, 0.7f..0.8f)
        fun seek(ms: Long) = SeekBarMath.downloadedTargetMs(ms, 100_000L, ranges)
        assertEquals(36_123L, seek(36_123L))
        assertEquals(30_000L, seek(45_000L))
        assertEquals(30_000L, seek(69_000L))
        assertEquals(70_000L, seek(70_000L))
        assertEquals(70_000L, seek(99_000L))
        assertEquals(null, SeekBarMath.downloadedTargetMs(100L, 100_000L, ranges.drop(1)))
        assertEquals(null, SeekBarMath.downloadedTargetMs(100L, 100_000L, emptyList()))
    }

    @Test
    fun expandableSheetInterpolatesContinuouslyWithoutBreak() {
        val collapsed = 600
        val full = 2000

        assertEquals(600, ExpandableSheetMath.computeInterpolatedHeightPx(collapsed, full, 0f))
        assertEquals(1300, ExpandableSheetMath.computeInterpolatedHeightPx(collapsed, full, 0.5f))
        assertEquals(2000, ExpandableSheetMath.computeInterpolatedHeightPx(collapsed, full, 1f))
        assertEquals(2000, ExpandableSheetMath.computeInterpolatedHeightPx(collapsed, full, 1.4f))
        assertEquals(600, ExpandableSheetMath.computeInterpolatedHeightPx(collapsed, full, -0.3f))
    }

    @Test
    fun expandableSheetDragDeltaAndSettleTargetsWorkSmoothly() {
        // Negative deltaY (dragging upward) expands fraction toward 1f
        val afterUp = ExpandableSheetMath.applyDragDelta(0f, deltaY = -350f, dragRangePx = 1000f)
        assertEquals(0.35f, afterUp, 0.001f)

        // Positive deltaY (dragging downward) collapses fraction back toward 0f
        val afterDown = ExpandableSheetMath.applyDragDelta(afterUp, deltaY = 150f, dragRangePx = 1000f)
        assertEquals(0.20f, afterDown, 0.001f)

        // Settle targets for velocity & position thresholds
        assertEquals(1f, ExpandableSheetMath.resolveSettleTarget(0.05f, velocityY = -500f, startedExpanded = false), 0.001f)
        assertEquals(0f, ExpandableSheetMath.resolveSettleTarget(0.95f, velocityY = 500f, startedExpanded = true), 0.001f)
        assertEquals(1f, ExpandableSheetMath.resolveSettleTarget(0.25f, velocityY = 0f, startedExpanded = false), 0.001f)
        assertEquals(0f, ExpandableSheetMath.resolveSettleTarget(0.20f, velocityY = 0f, startedExpanded = false), 0.001f)
        assertEquals(0f, ExpandableSheetMath.resolveSettleTarget(0.75f, velocityY = 0f, startedExpanded = true), 0.001f)
        assertEquals(1f, ExpandableSheetMath.resolveSettleTarget(0.85f, velocityY = 0f, startedExpanded = true), 0.001f)
    }

    @Test
    fun seekBarTapPositionComputesAccurateCoordinatesAcrossWidthAndRtl() {
        val duration = 120_000f
        val width = 1020f
        val thumbRadius = 10f // usable track = 10..1010 (1000px)

        assertEquals(0L, SeekBarMath.positionMsFromTouchX(0f, width, duration, thumbRadius))
        assertEquals(0L, SeekBarMath.positionMsFromTouchX(10f, width, duration, thumbRadius))
        assertEquals(30_000L, SeekBarMath.positionMsFromTouchX(260f, width, duration, thumbRadius))
        assertEquals(60_000L, SeekBarMath.positionMsFromTouchX(510f, width, duration, thumbRadius))
        assertEquals(90_000L, SeekBarMath.positionMsFromTouchX(760f, width, duration, thumbRadius))
        assertEquals(120_000L, SeekBarMath.positionMsFromTouchX(1010f, width, duration, thumbRadius))
        assertEquals(120_000L, SeekBarMath.positionMsFromTouchX(1200f, width, duration, thumbRadius))

        // RTL flips left and right edges
        assertEquals(120_000L, SeekBarMath.positionMsFromTouchX(10f, width, duration, thumbRadius, isRtl = true))
        assertEquals(90_000L, SeekBarMath.positionMsFromTouchX(260f, width, duration, thumbRadius, isRtl = true))
        assertEquals(0L, SeekBarMath.positionMsFromTouchX(1010f, width, duration, thumbRadius, isRtl = true))
    }
}
