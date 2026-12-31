package com.testradar.app.ui.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pixel OS / Material 3 Expressive stacked container geometry:
 * 24dp outer corners, 4dp inner junctions, paired with a 2dp vertical gap.
 */
fun stackedItemShape(
    index: Int,
    count: Int,
    outerRadius: Dp = 24.dp,
    innerRadius: Dp = 4.dp
): RoundedCornerShape {
    val safeOuter = safeCornerDp(outerRadius)
    val safeInner = safeCornerDp(innerRadius)
    if (count <= 1) return RoundedCornerShape(safeOuter)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = safeOuter,
            topEnd = safeOuter,
            bottomStart = safeInner,
            bottomEnd = safeInner
        )
        count - 1 -> RoundedCornerShape(
            topStart = safeInner,
            topEnd = safeInner,
            bottomStart = safeOuter,
            bottomEnd = safeOuter
        )
        else -> RoundedCornerShape(safeInner)
    }
}

/**
 * Clamps any spring-animated corner radius so underdamped expressive springs
 * can never overshoot below 0.dp and trigger IllegalArgumentException in RoundedCornerShape.
 */
fun safeCornerDp(value: Dp): Dp = value.coerceAtLeast(0.dp)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun animateSafeCornerDpAsState(
    targetValue: Dp,
    animationSpec: FiniteAnimationSpec<Dp> = MaterialTheme.motionScheme.fastSpatialSpec(),
    label: String = "safeCornerDp"
): State<Dp> {
    val raw by animateDpAsState(
        targetValue = safeCornerDp(targetValue),
        animationSpec = animationSpec,
        label = label
    )
    return remember { derivedStateOf { safeCornerDp(raw) } }
}
