package com.testradar.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.TestItem
import com.testradar.app.ui.ScheduleViewMode
import com.testradar.app.ui.TestRadarUiState
import com.testradar.app.ui.components.TestCardItem
import com.testradar.app.ui.components.stackedItemShape
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val headerDayFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.forLanguageTag("pl-PL"))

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

    val upcomingCount = remember(state.tests, today) {
        state.tests.count { !it.isStudied && it.daysUntil(today) >= 0L }
    }
    val nextDays = remember(state.tests, today) {
        state.tests
            .filter { !it.isStudied && it.daysUntil(today) >= 0L }
            .minOfOrNull { it.daysUntil(today) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Expressive Pixel OS Header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    val subtitle = when {
                        upcomingCount == 0 -> "All clear — scan a Vulcan screenshot to start"
                        nextDays == 0L -> "$upcomingCount upcoming • next test is today"
                        nextDays == 1L -> "$upcomingCount upcoming • next test tomorrow"
                        else -> "$upcomingCount upcoming • next in ${nextDays}d"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }

                FilledTonalIconButton(
                    onClick = onExportAll,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = "Export all upcoming to .ics"
                    )
                }
            }
        }

        // Segmented Pill Toggle (List vs Weekly)
        item(key = "view_toggle") {
            SegmentedViewToggle(
                viewMode = state.viewMode,
                onSelect = onSetViewMode
            )
        }

        // Morphing Subject Filter Chips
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
                        onClick = { onSelectSubject(null) }
                    )
                    MorphingFilterChip(
                        label = if (state.hideStudied) "Hiding studied" else "Hide studied",
                        selected = state.hideStudied,
                        leadingIcon = Icons.Rounded.DoneAll,
                        onClick = onToggleHideStudied
                    )
                    subjects.forEach { subject ->
                        MorphingFilterChip(
                            label = subject,
                            selected = state.selectedSubject == subject,
                            onClick = { onSelectSubject(subject) }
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

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = cs.primary,
                    modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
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
private fun SegmentedViewToggle(
    viewMode: ScheduleViewMode,
    onSelect: (ScheduleViewMode) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = cs.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentOption(
                label = "Timeline",
                icon = Icons.Rounded.FormatListBulleted,
                selected = viewMode == ScheduleViewMode.LIST,
                onClick = { onSelect(ScheduleViewMode.LIST) },
                modifier = Modifier.weight(1f)
            )
            SegmentOption(
                label = "Weekly",
                icon = Icons.Rounded.CalendarViewWeek,
                selected = viewMode == ScheduleViewMode.WEEKLY,
                onClick = { onSelect(ScheduleViewMode.WEEKLY) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SegmentOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) cs.secondaryContainer else cs.surfaceContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "segBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "segFg"
    )
    val corner by animateDpAsState(
        targetValue = if (selected) 16.dp else 999.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "segCorner"
    )

    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(corner))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = fg
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge)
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
    val corner by animateDpAsState(
        targetValue = if (selected) 12.dp else 999.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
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
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun EmptyRadarCard(
    onScanScreenshots: () -> Unit,
    onLoadSampleTests: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Your radar is clear",
                style = MaterialTheme.typography.headlineSmall,
                color = cs.onSurface
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Upload screenshots from Vulcan (Sprawdziany / Terminarz), or share a screenshot directly to TestRadar from your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )

            Spacer(Modifier.height(22.dp))

            Button(
                onClick = onScanScreenshots,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Scan Vulcan Screenshots")
            }

            Spacer(Modifier.height(10.dp))

            FilledTonalButton(
                onClick = onLoadSampleTests,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("Load Sample Schedule")
            }
        }
    }
}
