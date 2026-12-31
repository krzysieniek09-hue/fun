package com.testradar.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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

    val s = com.testradar.app.ui.theme.appStrings()
    val (bigText, subText) = when {
        isStudied -> "" to s.badgeDone
        daysUntil < 0L -> "${-daysUntil}d" to s.badgeAgo
        daysUntil == 0L -> "0d" to s.badgeToday
        daysUntil == 1L -> "1d" to s.badgeTmrw
        else -> "${daysUntil}d" to s.badgeLeft
    }

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = bg,
        contentColor = fg
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (isStudied) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Studied",
                        modifier = Modifier.size(if (hero) 30.dp else 24.dp)
                    )
                } else {
                    Text(
                        text = bigText,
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
                    text = subText,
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
