package com.testradar.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.testradar.app.data.model.TestItem
import com.testradar.app.ui.ScheduleViewMode
import com.testradar.app.ui.TestRadarUiState
import com.testradar.app.ui.components.CountdownBadge
import com.testradar.app.ui.components.TestCardItem
import com.testradar.app.ui.components.animateSafeCornerDpAsState
import com.testradar.app.ui.components.stackedItemShape
import com.testradar.app.ui.components.urgencyContainerColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val headerDayFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.forLanguageTag("pl-PL"))
private val heroDateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl-PL"))

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardScreen(
    state: TestRadarUiState,
    onSetViewMode: (ScheduleViewMode) -> Unit,
    onSelectSubject: (String?) -> Unit,
    onToggleHideStudied: () -> Unit,
    onToggleStudied: (TestItem) -> Unit,
    onEditTest: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onExportAll: () -> Unit,
    onDeleteTest: (TestItem) -> Unit,
    onScanScreenshots: () -> Unit,
    onLoadSampleTests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    val subjects = remember(state.tests) {
        state.tests.map { it.subject }.distinct().sorted()
    }

    val filteredTests = remember(state.tests, state.selectedSubject, state.hideStudied) {
        state.tests.filter { item ->
            val subjectOk = state.selectedSubject == null || item.subject == state.selectedSubject
            val studiedOk = !state.hideStudied || !item.isStudied
            subjectOk && studiedOk
        }.sortedWith(compareBy<TestItem> { it.isStudied }.thenBy { it.dateIso }.thenBy { it.subject })
    }

    val nextUpTest = remember(state.tests, today) {
        state.tests
            .filter { !it.isStudied && it.daysUntil(today) >= 0L }
            .minByOrNull { it.dateIso }
    }
    val thisWeekCount = remember(state.tests, today) {
        state.tests.count { !it.isStudied && it.daysUntil(today) in 0L..7L }
    }
    val studiedCount = remember(state.tests) { state.tests.count { it.isStudied } }
    val totalCount = state.tests.size

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Pixel OS Large Expressive Header
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TestRadar",
                        style = MaterialTheme.typography.displayMedium,
                        color = cs.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    val dateStr = today.format(heroDateFormatter)
                        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("pl-PL")) }
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExportAll()
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = cs.surfaceContainerHigh,
                        contentColor = cs.onSurface
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = "Export all upcoming to .ics"
                    )
                }
            }
        }

        // Pixel OS Hero "Next Up" Card + Expressive Stats Row
        if (nextUpTest != null) {
            item(key = "hero_next_up") {
                NextUpHeroCard(
                    item = nextUpTest,
                    today = today,
                    onMarkStudied = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleStudied(nextUpTest)
                    },
                    onClick = { onEditTest(nextUpTest) }
                )
            }
        }

        if (totalCount > 0) {
            item(key = "stats_bento") {
                QuickStatsBentoRow(
                    thisWeekCount = thisWeekCount,
                    studiedCount = studiedCount,
                    totalCount = totalCount
                )
            }
        }

        // Official Material 3 Expressive Connected Toggle Group (Timeline | Weekly)
        item(key = "view_toggle") {
            ExpressiveViewModeToggle(
                viewMode = state.viewMode,
                onSelect = { mode ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSetViewMode(mode)
                }
            )
        }

        // Morphing Subject Filter Chips (crash-free clamped 20dp -> 10dp)
        if (state.tests.isNotEmpty()) {
            item(key = "filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MorphingFilterChip(
                        label = "All",
                        selected = state.selectedSubject == null,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectSubject(null)
                        }
                    )
                    MorphingFilterChip(
                        label = if (state.hideStudied) "Hiding studied" else "Hide studied",
                        selected = state.hideStudied,
                        leadingIcon = Icons.Rounded.DoneAll,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleHideStudied()
                        }
                    )
                    subjects.forEach { subject ->
                        MorphingFilterChip(
                            label = subject,
                            selected = state.selectedSubject == subject,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSubject(subject)
                            }
                        )
                    }
                }
            }
        }

        // Main Content: Empty state, List View, or Weekly Calendar View
        if (state.tests.isEmpty()) {
            item(key = "empty") {
                EmptyRadarCard(
                    onScanScreenshots = onScanScreenshots,
                    onLoadSampleTests = onLoadSampleTests
                )
            }
        } else {
            item(key = "content_switcher") {
                AnimatedContent(
                    targetState = state.viewMode,
                    label = "viewModeSwitcher"
                ) { mode ->
                    when (mode) {
                        ScheduleViewMode.WEEKLY -> {
                            WeeklyCalendarView(
                                tests = filteredTests,
                                today = today,
                                onToggleStudied = onToggleStudied,
                                onEdit = onEditTest,
                                onExportSingle = onExportSingle,
                                onDelete = onDeleteTest
                            )
                        }
                        ScheduleViewMode.LIST -> {
                            GroupedTimelineList(
                                tests = filteredTests,
                                today = today,
                                onToggleStudied = onToggleStudied,
                                onEdit = onEditTest,
                                onExportSingle = onExportSingle,
                                onDelete = onDeleteTest
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NextUpHeroCard(
    item: TestItem,
    today: LocalDate,
    onMarkStudied: () -> Unit,
    onClick: () -> Unit
) {
    val daysUntil = item.daysUntil(today)
    val (containerBg, containerFg) = urgencyContainerColors(daysUntil, isStudied = false)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = containerBg,
        contentColor = containerFg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CountdownBadge(
                daysUntil = daysUntil,
                isStudied = false,
                size = 76.dp,
                hero = true
            )

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NEXT UP • ${item.type.labelPl.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = containerFg.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.subject,
                    style = MaterialTheme.typography.headlineSmall,
                    color = containerFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.topic.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.topic,
                        style = MaterialTheme.typography.bodySmall,
                        color = containerFg.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onMarkStudied),
                    shape = CircleShape,
                    color = containerFg.copy(alpha = 0.14f),
                    contentColor = containerFg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Mark studied",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuickStatsBentoRow(
    thisWeekCount: Int,
    studiedCount: Int,
    totalCount: Int
) {
    val cs = MaterialTheme.colorScheme
    val progress = if (totalCount > 0) studiedCount.toFloat() / totalCount.toFloat() else 0f

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.weight(0.9f),
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainer
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "THIS WEEK",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$thisWeekCount",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = cs.onSurface
                )
                Text(
                    text = if (thisWeekCount == 1) "upcoming test" else "upcoming tests",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }

        Surface(
            modifier = Modifier.weight(1.3f),
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainer
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "READY",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = "$studiedCount / $totalCount",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = cs.primary
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = cs.primary,
                    trackColor = cs.surfaceContainerHighest
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (studiedCount == totalCount) "All prepared!" else "${totalCount - studiedCount} left to study",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveViewModeToggle(
    viewMode: ScheduleViewMode,
    onSelect: (ScheduleViewMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        ToggleButton(
            checked = viewMode == ScheduleViewMode.LIST,
            onCheckedChange = { if (it) onSelect(ScheduleViewMode.LIST) },
            modifier = Modifier.weight(1f),
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            colors = ToggleButtonDefaults.tonalToggleButtonColors()
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Timeline")
        }

        ToggleButton(
            checked = viewMode == ScheduleViewMode.WEEKLY,
            onCheckedChange = { if (it) onSelect(ScheduleViewMode.WEEKLY) },
            modifier = Modifier.weight(1f),
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            colors = ToggleButtonDefaults.tonalToggleButtonColors()
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarViewWeek,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Weekly")
        }
    }
}

@Composable
private fun GroupedTimelineList(
    tests: List<TestItem>,
    today: LocalDate,
    onToggleStudied: (TestItem) -> Unit,
    onEdit: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onDelete: (TestItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    if (tests.isEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow
        ) {
            Text(
                text = "No tests match the active filter.",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    val grouped = remember(tests) {
        tests.groupBy { it.dateIso }.toList().sortedBy { it.first }
    }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        grouped.forEach { (dateIso, dayItems) ->
            val date = runCatching { LocalDate.parse(dateIso) }.getOrNull()
            val headerTitle = date?.format(headerDayFormatter)
                ?.replaceFirstChar { it.titlecase(Locale.forLanguageTag("pl-PL")) }
                ?: dateIso

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    ),
                    color = cs.primary,
                    modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
                )

                dayItems.forEachIndexed { index, item ->
                    TestCardItem(
                        item = item,
                        shape = stackedItemShape(index, dayItems.size),
                        today = today,
                        onToggleStudied = onToggleStudied,
                        onEdit = onEdit,
                        onExportSingle = onExportSingle,
                        onDelete = onDelete
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphingFilterChip(
    label: String,
    selected: Boolean,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) cs.primaryContainer else cs.surfaceContainerHigh,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "chipFg"
    )
    // Safe clamped morph (19dp true pill -> 10dp squircle, NEVER 999dp)
    val corner by animateSafeCornerDpAsState(
        targetValue = if (selected) 10.dp else 19.dp,
        label = "chipCorner"
    )

    Surface(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(corner))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = fg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(imageVector = leadingIcon, contentDescription = null, modifier = Modifier.size(16.dp))
            } else if (selected) {
                Icon(imageVector = Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyRadarCard(
    onScanScreenshots: () -> Unit,
    onLoadSampleTests: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = cs.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = MaterialShapes.SoftBurst.toShape(),
                color = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer,
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Your radar is clear",
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onSurface
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Upload screenshots from Vulcan (Sprawdziany / Terminarz), or share any screenshot straight to TestRadar.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = onScanScreenshots,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Scan Vulcan Screenshots")
            }

            Spacer(Modifier.height(10.dp))

            FilledTonalButton(
                onClick = onLoadSampleTests,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Load Sample Schedule")
            }
        }
    }
}
