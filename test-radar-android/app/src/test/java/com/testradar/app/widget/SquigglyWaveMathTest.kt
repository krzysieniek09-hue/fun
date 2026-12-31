package com.testradar.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class SquigglyWaveMathTest {

    @Test
    fun `phaseRadiansForFrame distributes seamlessly across 0 to 2pi`() {
        assertEquals(0f, SquigglyWaveMath.phaseRadiansForFrame(0, 6), 0.0001f)
        assertEquals(PI.toFloat(), SquigglyWaveMath.phaseRadiansForFrame(3, 6), 0.001f)
        // Wrapping back to frame 6 equals frame 0 for seamless looping
        assertEquals(0f, SquigglyWaveMath.phaseRadiansForFrame(6, 6), 0.0001f)
    }

    @Test
    fun `thumbCenterX clamps safely inside horizontal insets`() {
        assertEquals(12f, SquigglyWaveMath.thumbCenterX(360f, 12f, -10), 0.001f)
        assertEquals(12f, SquigglyWaveMath.thumbCenterX(360f, 12f, 0), 0.001f)
        assertEquals(180f, SquigglyWaveMath.thumbCenterX(360f, 12f, 50), 0.001f)
        assertEquals(348f, SquigglyWaveMath.thumbCenterX(360f, 12f, 100), 0.001f)
        assertEquals(348f, SquigglyWaveMath.thumbCenterX(360f, 12f, 150), 0.001f)
    }

    @Test
    fun `waveY tapers cleanly to centerY at both endpoints and stays within amplitude bounds`() {
        val centerY = 16f
        val startX = 12f
        val endX = 200f
        assertEquals(centerY, SquigglyWaveMath.waveY(startX, startX, endX, centerY, 0.7f), 0.001f)
        assertEquals(centerY, SquigglyWaveMath.waveY(endX, startX, endX, centerY, 0.7f), 0.001f)

        for (x in 12..200 step 2) {
            val y = SquigglyWaveMath.waveY(x.toFloat(), startX, endX, centerY, 1.2f)
            assertTrue(
                "Wave amplitude exceeded bounds at x=$x: y=$y",
                abs(y - centerY) <= SquigglyWaveMath.MAX_AMPLITUDE_PX + 0.01f
            )
        }
    }

    @Test
    fun `total animated frame bitmap payload stays well below Android 1MB Binder limit`() {
        val bytes = SquigglyWaveMath.estimatedTotalBinderBytes()
        assertTrue("Expected < 400KB for Binder IPC safety, got $bytes", bytes < 400_000)
    }
}
