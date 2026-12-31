package com.testradar.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.TestItem
import com.testradar.app.ui.components.TestCardItem
import com.testradar.app.ui.components.animateSafeCornerDpAsState
import com.testradar.app.ui.components.stackedItemShape
import com.testradar.app.ui.components.urgencyContainerColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val polishLocale = Locale.forLanguageTag("pl-PL")
private val weekRangeFormatter = DateTimeFormatter.ofPattern("d MMM", polishLocale)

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
    var weekOffset by remember { mutableIntStateOf(0) }
    val monday = remember(today, weekOffset) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(weekOffset.toLong())
    }
    val days = remember(monday) { (0..6).map { monday.plusDays(it.toLong()) } }

    var selectedDate by remember(monday) {
        mutableStateOf(if (today in days) today else days.first())
    }

    val testsByDate = remember(tests) { tests.groupBy { it.dateIso } }
    val selectedDayTests = testsByDate[selectedDate.toString()].orEmpty()
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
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
                    FilledTonalIconButton(onClick = { weekOffset-- }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous week")
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${monday.format(weekRangeFormatter)} – ${monday.plusDays(6).format(weekRangeFormatter)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        val weekTotal = days.sumOf { testsByDate[it.toString()]?.size ?: 0 }
                        Text(
                            text = if (weekTotal == 0) s.clearWeek else s.testsThisWeek(weekTotal),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                    }

                    FilledTonalIconButton(onClick = { weekOffset++ }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next week")
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    days.forEach { day ->
                        val dayTests = testsByDate[day.toString()].orEmpty()
                        val isSelected = day == selectedDate
                        val isToday = day == today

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

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(radius))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedDate = day
                                },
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
                                    text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, polishLocale)
                                        .replace(".", "")
                                        .uppercase(),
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

        Spacer(Modifier.height(16.dp))

        if (selectedDayTests.isEmpty()) {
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
                        text = s.noTestsOnDay(selectedDate.format(weekRangeFormatter)),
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
                selectedDayTests.forEachIndexed { index, item ->
                    TestCardItem(
                        item = item,
                        shape = stackedItemShape(index, selectedDayTests.size),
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
