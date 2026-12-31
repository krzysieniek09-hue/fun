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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val plLocale = Locale.forLanguageTag("pl-PL")
private val monthTitleFormatter = DateTimeFormatter.ofPattern("LLLL yyyy", plLocale)
private val selectedDayFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", plLocale)
private val polishWeekdaysShort = listOf("PN", "WT", "ŚR", "CZ", "PT", "SO", "ND")

object MonthlyCalendarGrid {
    /**
     * Returns Monday-first weeks for [month]. Each inner list has 7 nullable [LocalDate] slots
     * (null for leading/trailing out-of-month cells).
     */
    fun weeksFor(month: YearMonth): List<List<LocalDate?>> {
        val firstDay = month.atDay(1)
        val leadingEmpty = firstDay.dayOfWeek.value - 1 // Monday=1 -> 0, Sunday=7 -> 6
        val daysInMonth = month.lengthOfMonth()
        val cells = ArrayList<LocalDate?>(leadingEmpty + daysInMonth + 6)
        repeat(leadingEmpty) { cells.add(null) }
        for (day in 1..daysInMonth) {
            cells.add(month.atDay(day))
        }
        while (cells.size % 7 != 0) {
            cells.add(null)
        }
        return cells.chunked(7)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonthlyCalendarView(
    tests: List<TestItem>,
    today: LocalDate = LocalDate.now(),
    onToggleStudied: (TestItem) -> Unit,
    onUpdateChecklist: (TestItem, List<com.testradar.app.data.model.StudyCheckItem>) -> Unit = { _, _ -> },
    onEdit: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onDelete: (TestItem) -> Unit,
    onAddOnDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentMonth = remember(today) { YearMonth.from(today) }
    var visibleMonth by remember { mutableStateOf(currentMonth) }
    var selectedDate by remember { mutableStateOf(today) }

    val testsByDate = remember(tests) { tests.groupBy { it.dateIso } }
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
    val haptics = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth()) {
        // Pixel OS Monthly Grid Container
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
                            visibleMonth = visibleMonth.minusMonths(1)
                            if (YearMonth.from(selectedDate) != visibleMonth) {
                                selectedDate = visibleMonth.atDay(1)
                            }
                        },
                        interactionSource = prevInteraction,
                        modifier = Modifier.pressScale(prevInteraction, pressedScale = 0.88f)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                    }

                    AnimatedContent(
                        targetState = visibleMonth,
                        transitionSpec = {
                            ExpressiveMotion.directionalHorizontalTransition(
                                forward = targetState.isAfter(initialState),
                                slideFraction = 4
                            )
                        },
                        label = "monthTitleTransition"
                    ) { month ->
                        val monthTestCount = tests.count { item ->
                            val d = item.localDate() ?: return@count false
                            d.year == month.year && d.month == month.month
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val title = month.atDay(1)
                                .format(monthTitleFormatter)
                                .replaceFirstChar { it.titlecase(plLocale) }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (monthTestCount == 0) s.clearMonth else s.testsCount(monthTestCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurfaceVariant
                                )
                                if (month != currentMonth) {
                                    Surface(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                visibleMonth = currentMonth
                                                selectedDate = today
                                            },
                                        shape = CircleShape,
                                        color = cs.secondaryContainer,
                                        contentColor = cs.onSecondaryContainer
                                    ) {
                                        Text(
                                            text = s.today,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val nextInteraction = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            visibleMonth = visibleMonth.plusMonths(1)
                            if (YearMonth.from(selectedDate) != visibleMonth) {
                                selectedDate = visibleMonth.atDay(1)
                            }
                        },
                        interactionSource = nextInteraction,
                        modifier = Modifier.pressScale(nextInteraction, pressedScale = 0.88f)
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Weekday headers (Monday -> Sunday)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    polishWeekdaysShort.forEachIndexed { idx, label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (idx >= 5) cs.primary.copy(alpha = 0.78f) else cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Animated Monthly Calendar Grid
                AnimatedContent(
                    targetState = visibleMonth,
                    transitionSpec = {
                        ExpressiveMotion.directionalHorizontalTransition(
                            forward = targetState.isAfter(initialState),
                            slideFraction = 4
                        )
                    },
                    label = "monthGridTransition"
                ) { month ->
                    val weeks = remember(month) { MonthlyCalendarGrid.weeksFor(month) }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        weeks.forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                week.forEach { day ->
                                    if (day == null) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                        )
                                    } else {
                                        val dayTests = testsByDate[day.toString()].orEmpty()
                                        val isSelected = day == selectedDate
                                        val isToday = day == today
                                        val cellInteraction = remember(day) { MutableInteractionSource() }

                                        val bg by animateColorAsState(
                                            targetValue = when {
                                                isSelected -> cs.primary
                                                isToday -> cs.primaryContainer
                                                dayTests.isNotEmpty() -> cs.surfaceContainerHigh
                                                else -> Color.Transparent
                                            },
                                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                            label = "monthDayBg"
                                        )
                                        val fg by animateColorAsState(
                                            targetValue = when {
                                                isSelected -> cs.onPrimary
                                                isToday -> cs.onPrimaryContainer
                                                else -> cs.onSurface
                                            },
                                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                            label = "monthDayFg"
                                        )
                                        val radius by animateSafeCornerDpAsState(
                                            targetValue = if (isSelected) 14.dp else 20.dp,
                                            label = "monthDayRadius"
                                        )
                                        val selectedScale by animateFloatAsState(
                                            targetValue = if (isSelected) 1.05f else 1f,
                                            animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
                                            label = "monthDayScale"
                                        )

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .pressScale(cellInteraction, pressedScale = 0.90f)
                                                .graphicsLayer {
                                                    scaleX = selectedScale
                                                    scaleY = selectedScale
                                                }
                                                .clip(RoundedCornerShape(radius))
                                                .clickable(
                                                    interactionSource = cellInteraction,
                                                    indication = ripple()
                                                ) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedDate = day
                                                },
                                            shape = RoundedCornerShape(radius),
                                            color = bg,
                                            contentColor = fg
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = day.dayOfMonth.toString(),
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                                        fontFeatureSettings = "tnum"
                                                    )
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                    modifier = Modifier.height(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    dayTests.take(3).forEach { test ->
                                                        val (dotColor, _) = urgencyContainerColors(
                                                            daysUntil = test.daysUntil(today),
                                                            isStudied = test.isStudied
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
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
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Selected day header + quick Add button for this date
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = selectedDate.format(selectedDayFormatter)
                    .replaceFirstChar { it.titlecase(plLocale) },
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface
            )

            FilledTonalButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddOnDate(selectedDate)
                },
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.addTestShort)
            }
        }

        Spacer(Modifier.height(8.dp))

        AnimatedContent(
            targetState = selectedDate,
            transitionSpec = { ExpressiveMotion.verticalCardSwapTransition() },
            label = "monthlyAgendaSwap"
        ) { date ->
            val dayList = testsByDate[date.toString()].orEmpty()
            if (dayList.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfaceContainerLow
                ) {
                    Text(
                        text = s.noTestsScheduledDay,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    dayList.forEachIndexed { index, item ->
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
