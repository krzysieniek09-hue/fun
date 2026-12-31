package com.testradar.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ParsingOverlay(
    visible: Boolean,
    statusText: String,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(180)),
        modifier = modifier
    ) {
        val cs = MaterialTheme.colorScheme
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cs.scrim.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = cs.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .padding(horizontal = 28.dp)
                    .animateEnterExit(
                        enter = scaleIn(
                            initialScale = 0.86f,
                            animationSpec = spring(
                                dampingRatio = 0.70f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + slideInVertically { it / 10 },
                        exit = scaleOut(
                            targetScale = 0.92f,
                            animationSpec = tween(160)
                        ) + slideOutVertically { it / 12 }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    ContainedLoadingIndicator(
                        modifier = Modifier.size(68.dp),
                        containerColor = cs.primaryContainer,
                        indicatorColor = cs.onPrimaryContainer
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = com.testradar.app.ui.theme.appStrings().scanningTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    AnimatedContent(
                        targetState = statusText,
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically { it / 3 }) togetherWith
                                (fadeOut(tween(120)) + slideOutVertically { -it / 3 })
                        },
                        label = "parsingStatusText"
                    ) { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    LinearWavyProgressIndicator(
                        color = cs.primary,
                        trackColor = cs.surfaceContainerHighest
                    )
                }
            }
        }
    }
}
