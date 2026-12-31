package com.testradar.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpressiveMotionTest {

    @Test
    fun `clampUnitFloat clamps spring overshoot safely into unit range`() {
        assertEquals(0f, ExpressiveMotion.clampUnitFloat(-0.08f), 0.0001f)
        assertEquals(0f, ExpressiveMotion.clampUnitFloat(0f), 0.0001f)
        assertEquals(0.62f, ExpressiveMotion.clampUnitFloat(0.62f), 0.0001f)
        assertEquals(1f, ExpressiveMotion.clampUnitFloat(1f), 0.0001f)
        assertEquals(1f, ExpressiveMotion.clampUnitFloat(1.12f), 0.0001f)
    }

    @Test
    fun `directionalSlideDirection returns +1 forward, -1 backward, 0 unchanged`() {
        assertEquals(1, ExpressiveMotion.directionalSlideDirection(0, 1))
        assertEquals(1, ExpressiveMotion.directionalSlideDirection(0, 2))
        assertEquals(-1, ExpressiveMotion.directionalSlideDirection(2, 1))
        assertEquals(-1, ExpressiveMotion.directionalSlideDirection(1, 0))
        assertEquals(0, ExpressiveMotion.directionalSlideDirection(1, 1))
    }
}
