package com.testradar.app.ui

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.testradar.app.ui.components.safeCornerDp
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressiveSpringOvershootTest {

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Test
    fun safeCornerDpPreventsNegativeCornerCrashAcrossAllExpressiveSpringTrajectories() {
        val spec = MotionScheme.expressive().fastSpatialSpec<Dp>()
        val vectorized = spec.vectorize(Dp.VectorConverter)
        val transitions = listOf(
            999f to 16f, // Legacy crash case: even if extreme delta occurs, safeCornerDp clamps >= 0dp
            22f to 14f,  // ToolbarTabItem pill -> squircle
            19f to 10f,  // MorphingFilterChip pill -> squircle
            22f to 16f   // WeeklyCalendarView day pill -> squircle
        )

        val velocity = AnimationVector1D(0f)
        for ((fromDp, toDp) in transitions) {
            val initial = AnimationVector1D(fromDp)
            val target = AnimationVector1D(toDp)
            val durationNanos = vectorized.getDurationNanos(initial, target, velocity)

            for (step in 0..120) {
                val t = (durationNanos * step) / 120L
                val rawDp = vectorized.getValueFromNanos(t, initial, target, velocity).value.dp
                val safeDp = safeCornerDp(rawDp)
                assertTrue("safeCornerDp must never be negative", safeDp >= 0.dp)
                // Must NEVER throw IllegalArgumentException
                RoundedCornerShape(safeDp).createOutline(
                    size = Size(300f, 120f),
                    layoutDirection = LayoutDirection.Ltr,
                    density = Density(3f)
                )
            }
        }
    }
}
