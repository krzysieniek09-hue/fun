package com.testradar.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.parser.PolishDateParser
import com.testradar.app.ui.ScheduleViewMode
import com.testradar.app.ui.TestRadarUiState
import com.testradar.app.ui.components.CategoryIcons
import com.testradar.app.ui.components.CountdownBadge
import com.testradar.app.ui.components.ExpressiveMotion
import com.testradar.app.ui.components.RollingNumberText
import com.testradar.app.ui.components.TestCardItem
import com.testradar.app.ui.components.animateSafeCornerDpAsState
import com.testradar.app.ui.components.pressScale
import com.testradar.app.ui.components.stackedItemShape
import com.testradar.app.ui.components.urgencyContainerColors
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardScreen(
    state: TestRadarUiState,
    onSetViewMode: (ScheduleViewMode) -> Unit,
    onSetSearchQuery: (String) -> Unit,
    onSelectSubject: (String?) -> Unit,
    onToggleHideStudied: () -> Unit,
    onToggleHighPriority: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onShareClassChat: () -> Unit = {},
    onToggleStudied: (TestItem) -> Unit,
    onUpdateChecklist: (TestItem, List<com.testradar.app.data.model.StudyCheckItem>) -> Unit = { _, _ -> },
    onEditTest: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onExportAll: () -> Unit,
    onDeleteTest: (TestItem) -> Unit,
    onAddOnDate: (LocalDate) -> Unit,
    onScanScreenshots: () -> Unit,
    onLoadSampleTests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = state.today
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
    val heroDateFormatter = remember(s.locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM", s.locale) }
    val haptics = LocalHapticFeedback.current
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    val subjects = remember(state.tests) {
        state.tests.map { it.subject }.distinct().sorted()
    }

    val normalizedQuery = remember(state.searchQuery) {
        PolishDateParser.stripDiacritics(state.searchQuery).lowercase().trim()
    }

    val filteredTests = remember(
        state.tests,
        state.selectedSubject,
        state.hideStudied,
        state.onlyHighPriority,
        normalizedQuery
    ) {
        state.tests.filter { item ->
            val subjectOk = state.selectedSubject == null || item.subject == state.selectedSubject
            val studiedOk = !state.hideStudied || !item.isStudied
            val priorityOk = !state.onlyHighPriority || item.priority == com.testradar.app.data.model.TestPriority.HIGH
            val queryOk = normalizedQuery.isEmpty() ||
                PolishDateParser.stripDiacritics(item.subject).lowercase().contains(normalizedQuery) ||
                PolishDateParser.stripDiacritics(item.topic).lowercase().contains(normalizedQuery) ||
                PolishDateParser.stripDiacritics(item.type.labelPl).lowercase().contains(normalizedQuery) ||
                item.type.labelEn.lowercase().contains(normalizedQuery)
            subjectOk && studiedOk && priorityOk && queryOk
        }.sortedWith(
            compareBy<TestItem> { it.isStudied }
                .thenBy { it.dateIso }
                .thenByDescending { it.priority.rank }
                .thenBy { it.subject }
        )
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
        // Pixel OS Large Expressive Header + Search & Export buttons
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "TestRadar",
                        style = MaterialTheme.typography.displayMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val dateStr = today.format(heroDateFormatter)
                            .replaceFirstChar { it.titlecase(s.locale) }
                        Text(
                            text = dateStr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.tests.isNotEmpty()) {
                                val searchBtnInteraction = remember { MutableInteractionSource() }
                                val searchContainerBg by animateColorAsState(
                                    targetValue = if (searchExpanded || state.searchQuery.isNotEmpty()) cs.primaryContainer else cs.surfaceContainerHigh,
                                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "searchBtnBg"
                                )
                                val searchContainerFg by animateColorAsState(
                                    targetValue = if (searchExpanded || state.searchQuery.isNotEmpty()) cs.onPrimaryContainer else cs.onSurface,
                                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "searchBtnFg"
                                )
                                FilledTonalIconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (searchExpanded) {
                                            onSetSearchQuery("")
                                        }
                                        searchExpanded = !searchExpanded
                                    },
                                    interactionSource = searchBtnInteraction,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = searchContainerBg,
                                        contentColor = searchContainerFg
                                    ),
                                    modifier = Modifier
                                        .size(40.dp)
                                        .pressScale(searchBtnInteraction, pressedScale = 0.90f)
                                ) {
                                    AnimatedContent(
                                        targetState = searchExpanded,
                                        transitionSpec = {
                                            (scaleIn(initialScale = 0.7f, animationSpec = spring(0.6f, Spring.StiffnessMedium)) + fadeIn(tween(150))) togetherWith
                                                (scaleOut(targetScale = 0.75f, animationSpec = tween(100)) + fadeOut(tween(100)))
                                        },
                                        label = "searchIconSwap"
                                    ) { isOpen ->
                                        Icon(
                                            imageVector = if (isOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                            contentDescription = if (isOpen) s.cdClose else s.searchPlaceholder,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                val statsBtnInteraction = remember { MutableInteractionSource() }
                                FilledTonalIconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenStats()
                                    },
                                    interactionSource = statsBtnInteraction,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = cs.surfaceContainerHigh,
                                        contentColor = cs.onSurface
                                    ),
                                    modifier = Modifier
                                        .size(40.dp)
                                        .pressScale(statsBtnInteraction, pressedScale = 0.90f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BarChart,
                                        contentDescription = s.cdOpenStats,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                val shareBtnInteraction = remember { MutableInteractionSource() }
                                FilledTonalIconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onShareClassChat()
                                    },
                                    interactionSource = shareBtnInteraction,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = cs.surfaceContainerHigh,
                                        contentColor = cs.onSurface
                                    ),
                                    modifier = Modifier
                                        .size(40.dp)
                                        .pressScale(shareBtnInteraction, pressedScale = 0.90f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = s.cdShareClassChat,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            val exportBtnInteraction = remember { MutableInteractionSource() }
                            FilledTonalIconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExportAll()
                                },
                                interactionSource = exportBtnInteraction,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = cs.surfaceContainerHigh,
                                    contentColor = cs.onSurface
                                ),
                                modifier = Modifier
                                    .size(40.dp)
                                    .pressScale(exportBtnInteraction, pressedScale = 0.90f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = s.cdExportAll,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = searchExpanded,
                    enter = fadeIn(tween(180)) + expandVertically(
                        animationSpec = spring<IntSize>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                    ),
                    exit = fadeOut(tween(140)) + shrinkVertically(
                        animationSpec = spring<IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
                    )
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSetSearchQuery,
                        placeholder = { Text(s.searchPlaceholder) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = if (state.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { onSetSearchQuery("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = s.cdClearSearch)
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = cs.surfaceContainerHigh,
                            unfocusedContainerColor = cs.surfaceContainerHigh,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Pixel OS Hero "Next Up" Card (glides smoothly to the next test when studied)
        item(key = "hero_next_up") {
            AnimatedVisibility(
                visible = nextUpTest != null && normalizedQuery.isEmpty(),
                enter = fadeIn(tween(220)) + expandVertically(
                    animationSpec = spring<IntSize>(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                ),
                exit = fadeOut(tween(160)) + shrinkVertically(
                    animationSpec = spring<IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
                )
            ) {
                AnimatedContent(
                    targetState = nextUpTest,
                    contentKey = { it?.id },
                    transitionSpec = { ExpressiveMotion.verticalCardSwapTransition() },
                    label = "heroNextUpSwap"
                ) { heroItem ->
                    if (heroItem != null) {
                        NextUpHeroCard(
                            item = heroItem,
                            today = today,
                            onMarkStudied = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleStudied(heroItem)
                            },
                            onClick = { onEditTest(heroItem) }
                        )
                    }
                }
            }
        }

        if (totalCount > 0 && normalizedQuery.isEmpty()) {
            item(key = "stats_bento") {
                QuickStatsBentoRow(
                    thisWeekCount = thisWeekCount,
                    studiedCount = studiedCount,
                    totalCount = totalCount
                )
            }
        }

        // 3-Way Connected Material 3 Expressive Toggle Group (List | Week | Month)
        item(key = "view_toggle") {
            ExpressiveViewModeToggle(
                viewMode = state.viewMode,
                onSelect = { mode ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSetViewMode(mode)
                }
            )
        }

        // Morphing Subject Filter Chips with Category Icons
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
                        label = s.filterAll,
                        selected = state.selectedSubject == null,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectSubject(null)
                        }
                    )
                    MorphingFilterChip(
                        label = if (state.hideStudied) s.hidingStudied else s.hideStudied,
                        selected = state.hideStudied,
                        leadingIcon = Icons.Rounded.DoneAll,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleHideStudied()
                        }
                    )
                    MorphingFilterChip(
                        label = s.hardOnlyFilter,
                        selected = state.onlyHighPriority,
                        leadingIcon = Icons.Rounded.PriorityHigh,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleHighPriority()
                        }
                    )
                    subjects.forEach { subject ->
                        MorphingFilterChip(
                            label = subject,
                            selected = state.selectedSubject == subject,
                            leadingIcon = CategoryIcons.iconForSubject(subject),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSubject(subject)
                            }
                        )
                    }
                }
            }
        }

        // Main Content: Empty state, Timeline, Weekly, or Monthly Calendar View
        if (state.tests.isEmpty() && state.viewMode == ScheduleViewMode.LIST) {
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
                    transitionSpec = {
                        ExpressiveMotion.directionalHorizontalTransition(
                            forward = targetState.ordinal > initialState.ordinal,
                            slideFraction = 5
                        )
                    },
                    label = "viewModeSwitcher"
                ) { mode ->
                    when (mode) {
                        ScheduleViewMode.MONTHLY -> {
                            MonthlyCalendarView(
                                tests = filteredTests,
                                today = today,
                                onToggleStudied = onToggleStudied,
                                onUpdateChecklist = onUpdateChecklist,
                                onEdit = onEditTest,
                                onExportSingle = onExportSingle,
                                onDelete = onDeleteTest,
                                onAddOnDate = onAddOnDate
                            )
                        }
                        ScheduleViewMode.WEEKLY -> {
                            WeeklyCalendarView(
                                tests = filteredTests,
                                today = today,
                                onToggleStudied = onToggleStudied,
                                onUpdateChecklist = onUpdateChecklist,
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
                                onUpdateChecklist = onUpdateChecklist,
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
    val s = com.testradar.app.ui.theme.appStrings()
    val daysUntil = item.daysUntil(today)
    val (targetBg, targetFg) = urgencyContainerColors(daysUntil, isStudied = false)
    val containerBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "heroBg"
    )
    val containerFg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "heroFg"
    )
    val subjectIcon = CategoryIcons.iconForSubject(item.subject)
    val typeIcon = CategoryIcons.iconForTestType(item.type)
    val cardInteraction = remember { MutableInteractionSource() }
    val pillInteraction = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(cardInteraction, pressedScale = 0.975f)
            .clip(RoundedCornerShape(28.dp))
            .clickable(
                interactionSource = cardInteraction,
                indication = ripple(),
                onClick = onClick
            ),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = containerFg.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${s.nextUpPrefix} • ${s.testTypeLabel(item.type).uppercase(s.locale)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = containerFg.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = subjectIcon,
                        contentDescription = null,
                        tint = containerFg,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = item.subject,
                        style = MaterialTheme.typography.headlineSmall,
                        color = containerFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
                        .minimumInteractiveComponentSize()
                        .pressScale(pillInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = pillInteraction,
                            indication = ripple(),
                            onClick = onMarkStudied
                        ),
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
                            text = s.markStudied,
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
    val s = com.testradar.app.ui.theme.appStrings()
    val targetProgress = if (totalCount > 0) studiedCount.toFloat() / totalCount.toFloat() else 0f
    val animatedProgressRaw by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessLow
        ),
        label = "readyProgress"
    )
    val animatedProgress = ExpressiveMotion.clampUnitFloat(animatedProgressRaw)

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
                    text = s.thisWeekLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                RollingNumberText(
                    count = thisWeekCount,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = cs.onSurface
                )
                Text(
                    text = s.upcomingTestsLabel(thisWeekCount),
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
                        text = s.readyLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    RollingNumberText(
                        count = studiedCount,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = cs.primary,
                        format = { done -> "$done / $totalCount" }
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearWavyProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = cs.primary,
                    trackColor = cs.surfaceContainerHighest
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (studiedCount == totalCount) s.allPrepared else s.leftToStudy(totalCount - studiedCount),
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
    val s = com.testradar.app.ui.theme.appStrings()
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
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(s.viewList, maxLines = 1)
        }

        ToggleButton(
            checked = viewMode == ScheduleViewMode.WEEKLY,
            onCheckedChange = { if (it) onSelect(ScheduleViewMode.WEEKLY) },
            modifier = Modifier.weight(1f),
            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
            colors = ToggleButtonDefaults.tonalToggleButtonColors()
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarViewWeek,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(s.viewWeek, maxLines = 1)
        }

        ToggleButton(
            checked = viewMode == ScheduleViewMode.MONTHLY,
            onCheckedChange = { if (it) onSelect(ScheduleViewMode.MONTHLY) },
            modifier = Modifier.weight(1f),
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            colors = ToggleButtonDefaults.tonalToggleButtonColors()
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarMonth,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(s.viewMonth, maxLines = 1)
        }
    }
}

@Composable
private fun GroupedTimelineList(
    tests: List<TestItem>,
    today: LocalDate,
    onToggleStudied: (TestItem) -> Unit,
    onUpdateChecklist: (TestItem, List<com.testradar.app.data.model.StudyCheckItem>) -> Unit,
    onEdit: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onDelete: (TestItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
    if (tests.isEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow
        ) {
            Text(
                text = s.noTestsMatchFilter,
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    val (upcoming, past) = remember(tests, today) {
        tests.partition { it.daysUntil(today) >= 0L }
    }
    var showPast by rememberSaveable { mutableStateOf(upcoming.isEmpty()) }
    val pastChevronRotation by animateFloatAsState(
        targetValue = if (showPast) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
        label = "pastChevronRot"
    )

    val groupedUpcoming = remember(upcoming) {
        upcoming.groupBy { it.dateIso }.toList().sortedBy { it.first }
    }
    val groupedPast = remember(past) {
        past.groupBy { it.dateIso }.toList().sortedByDescending { it.first }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.animateContentSize(
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
        )
    ) {
        groupedUpcoming.forEach { (dateIso, dayItems) ->
            DayGroupBlock(
                dateIso = dateIso,
                dayItems = dayItems,
                today = today,
                onToggleStudied = onToggleStudied,
                onUpdateChecklist = onUpdateChecklist,
                onEdit = onEdit,
                onExportSingle = onExportSingle,
                onDelete = onDelete
            )
        }

        if (past.isNotEmpty()) {
            val pastInteraction = remember { MutableInteractionSource() }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(pastInteraction, pressedScale = 0.98f)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = pastInteraction,
                        indication = ripple()
                    ) { showPast = !showPast },
                shape = RoundedCornerShape(20.dp),
                color = cs.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = s.pastTests(past.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { rotationZ = pastChevronRotation }
                    )
                }
            }

            AnimatedVisibility(
                visible = showPast,
                enter = fadeIn(tween(200)) + expandVertically(
                    animationSpec = spring<IntSize>(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                ),
                exit = fadeOut(tween(140)) + shrinkVertically(
                    animationSpec = spring<IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
                )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    groupedPast.forEach { (dateIso, dayItems) ->
                        DayGroupBlock(
                            dateIso = dateIso,
                            dayItems = dayItems,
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

@Composable
private fun DayGroupBlock(
    dateIso: String,
    dayItems: List<TestItem>,
    today: LocalDate,
    onToggleStudied: (TestItem) -> Unit,
    onUpdateChecklist: (TestItem, List<com.testradar.app.data.model.StudyCheckItem>) -> Unit,
    onEdit: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onDelete: (TestItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
    val headerDayFormatter = remember(s.locale) { DateTimeFormatter.ofPattern("EEEE, d MMM", s.locale) }
    val date = remember(dateIso) { runCatching { LocalDate.parse(dateIso) }.getOrNull() }
    val headerTitle = remember(date, headerDayFormatter, s.locale) {
        date?.format(headerDayFormatter)
            ?.replaceFirstChar { it.titlecase(s.locale) }
            ?: dateIso
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.animateContentSize(
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
        )
    ) {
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
            androidx.compose.runtime.key(item.id) {
                TestCardItem(
                    item = item,
                    shape = stackedItemShape(index, dayItems.size),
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphingFilterChip(
    label: String,
    selected: Boolean,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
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
    val corner by animateSafeCornerDpAsState(
        targetValue = if (selected) 10.dp else 19.dp,
        label = "chipCorner"
    )

    Surface(
        modifier = Modifier
            .height(40.dp)
            .pressScale(interactionSource, pressedScale = 0.93f)
            .clip(RoundedCornerShape(corner))
            .animateContentSize(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec())
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Checkbox,
                onClick = onClick
            ),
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
            } else {
                AnimatedVisibility(
                    visible = selected,
                    enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.6f, animationSpec = spring(0.55f, Spring.StiffnessMedium)) + expandHorizontally(),
                    exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.6f) + shrinkHorizontally()
                ) {
                    Icon(imageVector = Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                }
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
    val s = com.testradar.app.ui.theme.appStrings()
    val infinite = rememberInfiniteTransition(label = "emptyRadarBurst")
    val burstRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "emptyBurstRot"
    )
    val burstPulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emptyBurstPulse"
    )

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
            Box(
                modifier = Modifier.size(86.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialShapes.SoftBurst.toShape(),
                    color = cs.primaryContainer,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = burstRotation
                            scaleX = burstPulse
                            scaleY = burstPulse
                        }
                ) {}
                Icon(
                    imageVector = Icons.Rounded.Radar,
                    contentDescription = null,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = s.emptyTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onSurface
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = s.emptyBody,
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
                Text(s.scanScreenshotsCta)
            }

            Spacer(Modifier.height(10.dp))

            FilledTonalButton(
                onClick = onLoadSampleTests,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(s.loadSampleSchedule)
            }
        }
    }
}
