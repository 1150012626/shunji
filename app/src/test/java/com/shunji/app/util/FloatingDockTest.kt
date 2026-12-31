package com.shunji.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FloatingDockTest {

    private val screenWidth = 1080
    private val ballSize = 168
    private val snapDistance = 168
    private val peekWidth = 66
    private val edgeMargin = 18

    @Test
    fun snapsToNearestSideWithinThreshold() {
        assertEquals(
            DockSide.LEFT,
            FloatingDockGeometry.nearestSide(20, screenWidth, ballSize, snapDistance)
        )
        assertEquals(
            DockSide.RIGHT,
            FloatingDockGeometry.nearestSide(1080 - 168 - 20, screenWidth, ballSize, snapDistance)
        )
    }

    @Test
    fun middleDropStaysFloatingWithoutDocking() {
        assertNull(FloatingDockGeometry.nearestSide(480, screenWidth, ballSize, snapDistance))
    }

    @Test
    fun thresholdBoundaryIsInclusive() {
        assertEquals(
            DockSide.LEFT,
            FloatingDockGeometry.nearestSide(snapDistance, screenWidth, ballSize, snapDistance)
        )
        assertNull(
            FloatingDockGeometry.nearestSide(snapDistance + 1, screenWidth, ballSize, snapDistance)
        )
    }

    @Test
    fun outOfRangePositionsClampBeforeChoosingSide() {
        assertEquals(
            DockSide.LEFT,
            FloatingDockGeometry.nearestSide(-400, screenWidth, ballSize, snapDistance)
        )
        assertEquals(
            DockSide.RIGHT,
            FloatingDockGeometry.nearestSide(5000, screenWidth, ballSize, snapDistance)
        )
    }

    @Test
    fun hiddenWindowLeavesOnlyPeekStripOnScreen() {
        val leftX = FloatingDockGeometry.hiddenX(DockSide.LEFT, screenWidth, ballSize, peekWidth)
        val rightX = FloatingDockGeometry.hiddenX(DockSide.RIGHT, screenWidth, ballSize, peekWidth)

        assertEquals(-(ballSize - peekWidth), leftX)
        assertEquals(peekWidth, leftX + ballSize)
        assertEquals(screenWidth - peekWidth, rightX)
        assertEquals(peekWidth, screenWidth - rightX)
    }

    @Test
    fun expandedPositionKeepsMarginAndStaysInsideScreen() {
        val leftX = FloatingDockGeometry.expandedX(DockSide.LEFT, 1080, ballSize, edgeMargin)
        val rightX = FloatingDockGeometry.expandedX(DockSide.RIGHT, 1080, ballSize, edgeMargin)

        assertEquals(edgeMargin, leftX)
        assertEquals(1080 - ballSize - edgeMargin, rightX)
    }
}
