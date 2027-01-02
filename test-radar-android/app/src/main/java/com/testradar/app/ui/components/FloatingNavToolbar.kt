package com.testradar.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

enum class AppTab {
    SCHEDULE,
    SETTINGS
}

internal data class TabBoundsPx(
    val left: Float,
    val width: Float
) {
    val right: Float get() = left + width
}

/**
 * Pure-Kotlin geometry helper for the fluid elastic-stretch tab indicator.
 * Ensures animated left/right edges never invert or produce a negative width
 * even during lively spring overshoot.
 */
internal object FluidTabIndicatorMath {

    fun safeIndicatorRect(
        animatedLeftPx: Float,
        animatedRightPx: Float,
        minWidthPx: Float = 1f
    ): TabBoundsPx {
        val left = minOf(animatedLeftPx, animatedRightPx).coerceAtLeast(0f)
        val right = maxOf(animatedLeftPx, animatedRightPx)
        val width = (right - left).coerceAtLeast(minWidthPx)
        return TabBoundsPx(left = left, width = width)
    }

    /**
     * Returns `(leftStiffness, rightStiffness)` so the leading edge of the pill
     * accelerates ahead of the trailing edge, producing a fluid liquid stretch.
     */
    fun edgeStiffnesses(movingRight: Boolean): Pair<Float, Float> {
        val lead = 560f
        val trail = 310f
        return if (movingRight) trail to lead else lead to trail
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatingNavToolbar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    onScanScreenshots: () -> Unit,
    onAddManual: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
    val haptics = LocalHapticFeedback.current
    val fabInteraction = remember { MutableInteractionSource() }
    val addInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                toolbarContainerColor = cs.surfaceContainerHighest,
                toolbarContentColor = cs.onSurface
            ),
            floatingActionButton = {
                FloatingToolbarDefaults.VibrantFloatingActionButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onScanScreenshots()
                    },
                    interactionSource = fabInteraction,
                    modifier = Modifier.pressScale(fabInteraction, pressedScale = 0.91f),
                    shape = RoundedCornerShape(20.dp),
                    containerColor = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = s.cdScanScreenshots,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        ) {
            FluidToolbarTabGroup(
                selectedTab = selectedTab,
                onSelectTab = { tab ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTab(tab)
                }
            )
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddManual()
                },
                interactionSource = addInteraction,
                modifier = Modifier.pressScale(addInteraction, pressedScale = 0.88f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = s.cdAddTest,
                    tint = cs.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FluidToolbarTabGroup(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()

    val tabBounds = remember { mutableStateMapOf<AppTab, TabBoundsPx>() }
    val activeBounds = tabBounds[selectedTab]
    val leftAnim = remember { Animatable(0f) }
    val rightAnim = remember { Animatable(0f) }
    var hasSnapped by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab, activeBounds) {
        val target = activeBounds ?: return@LaunchedEffect
        if (target.width <= 0f) return@LaunchedEffect
        if (!hasSnapped) {
            leftAnim.snapTo(target.left)
            rightAnim.snapTo(target.right)
            hasSnapped = true
        } else {
            val movingRight = target.left >= leftAnim.value
            val (leftStiffness, rightStiffness) = FluidTabIndicatorMath.edgeStiffnesses(movingRight)
            launch {
                leftAnim.animateTo(
                    targetValue = target.left,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = leftStiffness)
                )
            }
            launch {
                rightAnim.animateTo(
                    targetValue = target.right,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = rightStiffness)
                )
            }
        }
    }

    val pillColor = cs.secondaryContainer

    Box(
        modifier = Modifier
            .height(44.dp)
            .drawBehind {
                if (hasSnapped) {
                    val rect = FluidTabIndicatorMath.safeIndicatorRect(leftAnim.value, rightAnim.value)
                    val radius = size.height / 2f
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(rect.left, 0f),
                        size = Size(rect.width, size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarTabItem(
                label = s.navRadar,
                selected = selectedTab == AppTab.SCHEDULE,
                selectedIcon = Icons.AutoMirrored.Rounded.EventNote,
                unselectedIcon = Icons.AutoMirrored.Outlined.EventNote,
                rotateOnSelect = false,
                onMeasured = { bounds ->
                    if (tabBounds[AppTab.SCHEDULE] != bounds) tabBounds[AppTab.SCHEDULE] = bounds
                },
                onClick = { onSelectTab(AppTab.SCHEDULE) }
            )
            Spacer(Modifier.width(4.dp))
            ToolbarTabItem(
                label = s.navSettings,
                selected = selectedTab == AppTab.SETTINGS,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                rotateOnSelect = true,
                onMeasured = { bounds ->
                    if (tabBounds[AppTab.SETTINGS] != bounds) tabBounds[AppTab.SETTINGS] = bounds
                },
                onClick = { onSelectTab(AppTab.SETTINGS) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToolbarTabItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    rotateOnSelect: Boolean,
    onMeasured: (TabBoundsPx) -> Unit,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val fg by animateColorAsState(
        targetValue = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "tabFg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.10f else 0.96f,
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tabIconScale"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (rotateOnSelect && selected) 60f else 0f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tabIconRot"
    )

    Box(
        modifier = Modifier
            .height(44.dp)
            .onGloballyPositioned { coords ->
                val left = coords.positionInParent().x
                val width = coords.size.width.toFloat()
                if (width > 0f) {
                    onMeasured(TabBoundsPx(left = left, width = width))
                }
            }
            .pressScale(interactionSource, pressedScale = 0.94f)
            .clip(RoundedCornerShape(22.dp))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.80f,
                        animationSpec = spring(0.58f, Spring.StiffnessMedium)
                    )) togetherWith (fadeOut(tween(100)) + scaleOut(targetScale = 0.85f))
                },
                label = "tabIcon"
            ) { isSelected ->
                Icon(
                    imageVector = if (isSelected) selectedIcon else unselectedIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                            rotationZ = iconRotation
                        }
                )
            }
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
