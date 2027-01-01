package com.testradar.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FluidTabIndicatorMathTest {

    @Test
    fun `safeIndicatorRect never returns negative width even if edges invert during overshoot`() {
        val normal = FluidTabIndicatorMath.safeIndicatorRect(10f, 120f)
        assertEquals(10f, normal.left, 0.001f)
        assertEquals(110f, normal.width, 0.001f)

        val inverted = FluidTabIndicatorMath.safeIndicatorRect(85f, 40f)
        assertEquals(40f, inverted.left, 0.001f)
        assertEquals(45f, inverted.width, 0.001f)

        val negativeOvershoot = FluidTabIndicatorMath.safeIndicatorRect(-12f, 80f)
        assertEquals(0f, negativeOvershoot.left, 0.001f)
        assertEquals(80f, negativeOvershoot.width, 0.001f)
    }

    @Test
    fun `edgeStiffnesses makes leading edge faster than trailing edge in both directions`() {
        val (leftWhenRight, rightWhenRight) = FluidTabIndicatorMath.edgeStiffnesses(movingRight = true)
        assertTrue("Right edge should lead when moving right", rightWhenRight > leftWhenRight)

        val (leftWhenLeft, rightWhenLeft) = FluidTabIndicatorMath.edgeStiffnesses(movingRight = false)
        assertTrue("Left edge should lead when moving left", leftWhenLeft > rightWhenLeft)
    }
}
