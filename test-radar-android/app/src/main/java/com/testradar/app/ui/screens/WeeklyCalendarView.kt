package com.testradar.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.TestItem
import com.testradar.app.ui.components.ExpressiveMotion
import com.testradar.app.ui.components.TestCardItem
import com.testradar.app.ui.components.animateSafeCornerDpAsState
import com.testradar.app.ui.components.pressScale
import com.testradar.app.ui.components.stackedItemShape
import com.testradar.app.ui.components.urgencyContainerColors
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WeeklyCalendarView(
    tests: List<TestItem>,
    today: LocalDate = LocalDate.now(),
    onToggleStudied: (TestItem) -> Unit,
    onUpdateChecklist: (TestItem, List<com.testradar.app.data.model.StudyCheckItem>) -> Unit = { _, _ -> },
    onEdit: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onDelete: (TestItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
    val monday = remember(today, weekOffset) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(weekOffset.toLong())
    }
    val days = remember(monday) { (0..6).map { monday.plusDays(it.toLong()) } }

    var selectedDateIso by rememberSaveable(monday.toString()) {
        mutableStateOf((if (today in days) today else days.first()).toString())
    }
    val selectedDate = remember(selectedDateIso, monday) {
        runCatching { LocalDate.parse(selectedDateIso) }.getOrDefault(days.first())
    }

    val testsByDate = remember(tests) { tests.groupBy { it.dateIso } }
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
    val weekRangeFormatter = remember(s.locale) { DateTimeFormatter.ofPattern("d MMM", s.locale) }
    val haptics = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cs.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val prevInteraction = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            weekOffset--
                        },
                        interactionSource = prevInteraction,
                        modifier = Modifier.pressScale(prevInteraction, pressedScale = 0.88f)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = s.cdPreviousWeek)
                    }

                    AnimatedContent(
                        targetState = weekOffset,
                        transitionSpec = {
                            ExpressiveMotion.directionalHorizontalTransition(
                                forward = targetState > initialState,
                                slideFraction = 4
                            )
                        },
                        label = "weekHeaderTransition"
                    ) { offset ->
                        val headerMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())
                        val headerDays = (0..6).map { headerMonday.plusDays(it.toLong()) }
                        val weekTotal = headerDays.sumOf { testsByDate[it.toString()]?.size ?: 0 }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${headerMonday.format(weekRangeFormatter)} – ${headerMonday.plusDays(6).format(weekRangeFormatter)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = if (weekTotal == 0) s.clearWeek else s.testsThisWeek(weekTotal),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    val nextInteraction = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            weekOffset++
                        },
                        interactionSource = nextInteraction,
                        modifier = Modifier.pressScale(nextInteraction, pressedScale = 0.88f)
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = s.cdNextWeek)
                    }
                }

                Spacer(Modifier.height(14.dp))

                AnimatedContent(
                    targetState = weekOffset,
                    transitionSpec = {
                        ExpressiveMotion.directionalHorizontalTransition(
                            forward = targetState > initialState,
                            slideFraction = 4
                        )
                    },
                    label = "weekStripTransition"
                ) { offset ->
                    val stripMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())
                    val stripDays = (0..6).map { stripMonday.plusDays(it.toLong()) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        stripDays.forEach { day ->
                            val dayTests = testsByDate[day.toString()].orEmpty()
                            val isSelected = day == selectedDate
                            val isToday = day == today
                            val dayInteraction = remember(day) { MutableInteractionSource() }

                            val bg by animateColorAsState(
                                targetValue = when {
                                    isSelected -> cs.primary
                                    isToday -> cs.surfaceContainerHighest
                                    else -> cs.surfaceContainerLow
                                },
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "dayBg"
                            )
                            val fg by animateColorAsState(
                                targetValue = if (isSelected) cs.onPrimary else cs.onSurface,
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "dayFg"
                            )
                            val radius by animateSafeCornerDpAsState(
                                targetValue = if (isSelected) 16.dp else 22.dp,
                                label = "dayRadius"
                            )
                            val selectedScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.035f else 1f,
                                animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMedium),
                                label = "dayScale"
                            )

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressScale(dayInteraction, pressedScale = 0.92f)
                                    .graphicsLayer {
                                        scaleX = selectedScale
                                        scaleY = selectedScale
                                    }
                                    .clip(RoundedCornerShape(radius))
                                    .selectable(
                                        selected = isSelected,
                                        interactionSource = dayInteraction,
                                        indication = ripple(),
                                        role = Role.Tab,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedDateIso = day.toString()
                                        }
                                    ),
                                shape = RoundedCornerShape(radius),
                                color = bg,
                                contentColor = fg
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, s.locale)
                                            .replace(".", "")
                                            .uppercase(s.locale),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fg.copy(alpha = 0.78f),
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.height(7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        dayTests.take(3).forEach { test ->
                                            val (dotColor, _) = urgencyContainerColors(
                                                daysUntil = test.daysUntil(today),
                                                isStudied = test.isStudied
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) cs.onPrimary else dotColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        AnimatedContent(
            targetState = selectedDate,
            transitionSpec = { ExpressiveMotion.verticalCardSwapTransition() },
            label = "weeklyAgendaSwap"
        ) { date ->
            val dayList = testsByDate[date.toString()].orEmpty()
            if (dayList.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = s.noTestsOnDay(date.format(weekRangeFormatter)),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = s.pickAnotherDayHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    dayList.forEachIndexed { index, item ->
                        androidx.compose.runtime.key(item.id) {
                            TestCardItem(
                                item = item,
                                shape = stackedItemShape(index, dayList.size),
                                today = today,
                                onToggleStudied = onToggleStudied,
                                onUpdateChecklist = onUpdateChecklist,
                                onEdit = onEdit,
                                onExportSingle = onExportSingle,
                                onDelete = onDelete
                            )
                        }
                    }
                }
            }
        }
    }
}
