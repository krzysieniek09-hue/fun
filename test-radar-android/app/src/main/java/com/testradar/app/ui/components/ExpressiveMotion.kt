package com.testradar.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset

/**
 * Shared Pixel OS / Material 3 Expressive motion building blocks.
 *
 * Spatial transforms (scale, slide, expand/shrink) use lively spring physics;
 * effects (alpha, color) use smooth critically-damped curves so opacity never overshoots.
 */
object ExpressiveMotion {

    fun clampUnitFloat(value: Float): Float = value.coerceIn(0f, 1f)

    fun directionalSlideDirection(fromIndex: Int, toIndex: Int): Int {
        return when {
            toIndex > fromIndex -> 1
            toIndex < fromIndex -> -1
            else -> 0
        }
    }

    /**
     * Expressive horizontal directional slide + subtle depth scale for tab & calendar paging.
     */
    fun directionalHorizontalTransition(
        forward: Boolean,
        slideFraction: Int = 5
    ): ContentTransform {
        val dir = if (forward) 1 else -1
        val spatialInt = spring<IntOffset>(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow
        )
        val scaleSpring = spring<Float>(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMediumLow
        )
        val enter = slideInHorizontally(animationSpec = spatialInt) { width -> dir * (width / slideFraction) } +
            fadeIn(animationSpec = tween(210)) +
            scaleIn(initialScale = 0.97f, animationSpec = scaleSpring)
        val exit = slideOutHorizontally(animationSpec = spatialInt) { width -> -dir * (width / slideFraction) } +
            fadeOut(animationSpec = tween(140)) +
            scaleOut(targetScale = 0.97f, animationSpec = scaleSpring)
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /**
     * Expressive vertical swap for agenda day lists and hero card succession.
     */
    fun verticalCardSwapTransition(): ContentTransform {
        val spatialInt = spring<IntOffset>(
            dampingRatio = 0.80f,
            stiffness = Spring.StiffnessMediumLow
        )
        val enter = slideInVertically(animationSpec = spatialInt) { height -> height / 6 } +
            fadeIn(animationSpec = tween(200)) +
            scaleIn(
                initialScale = 0.96f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
            )
        val exit = slideOutVertically(animationSpec = spatialInt) { height -> -height / 8 } +
            fadeOut(animationSpec = tween(130)) +
            scaleOut(targetScale = 0.96f, animationSpec = tween(130))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }
}

/**
 * Tactile Pixel OS spring press-scale feedback bound to a clickable [interactionSource].
 * Applies only `graphicsLayer` transforms so layout never re-measures during press.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Smooth vertical rolling counter (Pixel Clock / Health Connect style) for numeric stats.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RollingNumberText(
    count: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    format: (Int) -> String = { it.toString() }
) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            val increasing = targetState > initialState
            val slideSpec = spring<IntOffset>(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMedium
            )
            if (increasing) {
                (slideInVertically(slideSpec) { it / 2 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically(slideSpec) { -it / 2 } + fadeOut(tween(130)))
            } else {
                (slideInVertically(slideSpec) { -it / 2 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically(slideSpec) { it / 2 } + fadeOut(tween(130)))
            }.using(SizeTransform(clip = false))
        },
        label = "rollingNumber",
        modifier = modifier
    ) { value ->
        Text(
            text = format(value),
            style = style,
            color = color
        )
    }
}
