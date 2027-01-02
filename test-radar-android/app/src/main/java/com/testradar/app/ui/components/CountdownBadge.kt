package com.testradar.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun urgencyContainerColors(
    daysUntil: Long,
    isStudied: Boolean
): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when {
        isStudied -> cs.secondaryContainer to cs.onSecondaryContainer
        daysUntil <= 2L -> cs.errorContainer to cs.onErrorContainer
        daysUntil in 3L..5L -> cs.tertiaryContainer to cs.onTertiaryContainer
        else -> cs.primaryContainer to cs.onPrimaryContainer
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun expressiveUrgencyShape(
    daysUntil: Long,
    isStudied: Boolean,
    hero: Boolean = false
): Shape {
    return when {
        isStudied -> CircleShape
        hero && daysUntil <= 2L -> MaterialShapes.Cookie9Sided.toShape()
        hero && daysUntil in 3L..5L -> MaterialShapes.Sunny.toShape()
        hero -> MaterialShapes.Clover4Leaf.toShape()
        daysUntil <= 2L -> MaterialShapes.Cookie7Sided.toShape()
        daysUntil in 3L..5L -> MaterialShapes.Cookie4Sided.toShape()
        else -> RoundedCornerShape(18.dp)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CountdownBadge(
    daysUntil: Long,
    isStudied: Boolean,
    size: Dp = 62.dp,
    hero: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val (targetBg, targetFg) = if (hero) {
        when {
            isStudied -> cs.secondary to cs.onSecondary
            daysUntil <= 2L -> cs.error to cs.onError
            daysUntil in 3L..5L -> cs.tertiary to cs.onTertiary
            else -> cs.primary to cs.onPrimary
        }
    } else {
        urgencyContainerColors(daysUntil, isStudied)
    }

    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "badgeBg"
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "badgeFg"
    )
    val shape = expressiveUrgencyShape(daysUntil = daysUntil, isStudied = isStudied, hero = hero)

    // Subtle organic motion on the Hero scalloped shape while keeping countdown numerals rock-steady.
    // Keep as State<Float>? so reads stay strictly in the draw phase (graphicsLayer) with zero recomposition.
    val rotState: androidx.compose.runtime.State<Float>?
    val pulseState: androidx.compose.runtime.State<Float>?
    if (hero && !isStudied) {
        val infinite = rememberInfiniteTransition(label = "heroBadgeInfinite")
        rotState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 36_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "heroBadgeRot"
        )
        pulseState = infinite.animateFloat(
            initialValue = 1f,
            targetValue = if (daysUntil <= 2L) 1.045f else 1.02f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (daysUntil <= 2L) 1400 else 2400),
                repeatMode = RepeatMode.Reverse
            ),
            label = "heroBadgePulse"
        )
    } else {
        rotState = null
        pulseState = null
    }

    val s = com.testradar.app.ui.theme.appStrings()
    val (bigText, subText) = when {
        isStudied -> "" to s.badgeDone
        daysUntil < 0L -> "${-daysUntil}d" to s.badgeAgo
        daysUntil == 0L -> "0d" to s.badgeToday
        daysUntil == 1L -> "1d" to s.badgeTmrw
        else -> "${daysUntil}d" to s.badgeLeft
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Rotating expressive shape layer (draw-phase only)
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = rotState?.value ?: 0f
                    val pulse = pulseState?.value ?: 1f
                    scaleX = pulse
                    scaleY = pulse
                },
            shape = shape,
            color = bg
        ) {}

        // Upright content with spring swap between countdown numeral & studied checkmark
        AnimatedContent(
            targetState = Triple(isStudied, bigText, subText),
            transitionSpec = {
                (scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMedium)
                ) + fadeIn(tween(180))) togetherWith
                    (scaleOut(targetScale = 0.78f, animationSpec = tween(120)) + fadeOut(tween(120)))
            },
            label = "badgeInnerContent"
        ) { (studied, big, sub) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (studied) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(if (hero) 30.dp else 24.dp)
                    )
                } else {
                    Text(
                        text = big,
                        color = fg,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (hero) 26.sp else 20.sp,
                            lineHeight = if (hero) 28.sp else 22.sp,
                            letterSpacing = (-0.8).sp,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
                Text(
                    text = sub,
                    color = fg,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = if (hero) 10.sp else 9.sp,
                        letterSpacing = 0.6.sp
                    )
                )
            }
        }
    }
}
