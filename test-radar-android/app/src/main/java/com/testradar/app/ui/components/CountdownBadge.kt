package com.testradar.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
        else -> cs.surfaceContainerHighest to cs.onSurface
    }
}

@Composable
fun CountdownBadge(
    daysUntil: Long,
    isStudied: Boolean,
    modifier: Modifier = Modifier
) {
    val (targetBg, targetFg) = urgencyContainerColors(daysUntil, isStudied)
    val bg by animateColorAsState(targetBg, label = "badgeBg")
    val fg by animateColorAsState(targetFg, label = "badgeFg")

    val (bigText, subText) = when {
        isStudied -> "" to "DONE"
        daysUntil < 0L -> "${-daysUntil}d" to "PAST"
        daysUntil == 0L -> "0d" to "TODAY"
        daysUntil == 1L -> "1d" to "TMRW"
        else -> "${daysUntil}d" to "LEFT"
    }

    Surface(
        modifier = modifier.defaultMinSize(minWidth = 64.dp, minHeight = 64.dp),
        shape = RoundedCornerShape(20.dp),
        color = bg,
        contentColor = fg
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isStudied) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Studied",
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Text(
                    text = bigText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        letterSpacing = (-0.8).sp,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
            Text(
                text = subText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            )
        }
    }
}
