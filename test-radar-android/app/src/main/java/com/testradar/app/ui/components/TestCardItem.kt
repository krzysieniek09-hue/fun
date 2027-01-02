package com.testradar.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import com.testradar.app.data.model.StudyCheckItem
import com.testradar.app.data.model.StudyChecklistCodec
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestPriority
import com.testradar.app.ui.theme.appStrings
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TestCardItem(
    item: TestItem,
    shape: Shape,
    today: LocalDate = LocalDate.now(),
    onToggleStudied: (TestItem) -> Unit,
    onUpdateChecklist: (TestItem, List<StudyCheckItem>) -> Unit = { _, _ -> },
    onEdit: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onDelete: (TestItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    var newSubtopic by rememberSaveable(item.id) { mutableStateOf("") }
    val checklist = remember(item.checklistJson) { item.checklist() }
    val doneChecklistCount = remember(checklist) { checklist.count { it.done } }
    val daysUntil = remember(item.dateIso, today) { item.daysUntil(today) }
    val cs = MaterialTheme.colorScheme
    val s = appStrings()
    val dateFormatter = remember(s.locale) { DateTimeFormatter.ofPattern("EEE, d MMM", s.locale) }
    val formattedDate = remember(item.dateIso, dateFormatter) {
        item.localDate()?.format(dateFormatter) ?: item.dateIso
    }
    val haptics = LocalHapticFeedback.current
    val cardInteraction = remember { MutableInteractionSource() }
    val checkInteraction = remember { MutableInteractionSource() }

    val cardBg by animateColorAsState(
        targetValue = if (item.isStudied) cs.surfaceContainerLow else cs.surfaceContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "cardBg"
    )
    val checkBg by animateColorAsState(
        targetValue = if (item.isStudied) cs.primary else cs.surfaceContainerHighest,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "checkBg"
    )
    val checkFg by animateColorAsState(
        targetValue = if (item.isStudied) cs.onPrimary else cs.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "checkFg"
    )
    val studiedAlphaState = animateFloatAsState(
        targetValue = if (item.isStudied) 0.62f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "studiedAlpha"
    )

    val checkScale by animateFloatAsState(
        targetValue = if (item.isStudied) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMedium),
        label = "checkScale"
    )
    val checkRotation by animateFloatAsState(
        targetValue = if (item.isStudied) 0f else -14f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "checkRotation"
    )

    val eyebrowTint by animateColorAsState(
        targetValue = when {
            item.isStudied -> cs.onSurfaceVariant
            daysUntil <= 2L -> cs.error
            daysUntil in 3L..5L -> cs.tertiary
            else -> cs.primary
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "eyebrowTint"
    )

    val subjectIcon = remember(item.subject) { CategoryIcons.iconForSubject(item.subject) }
    val typeIcon = remember(item.type) { CategoryIcons.iconForTestType(item.type) }
    val typeLabel = s.testTypeLabel(item.type)

    val currentItem by androidx.compose.runtime.rememberUpdatedState(item)
    val currentOnToggleStudied by androidx.compose.runtime.rememberUpdatedState(onToggleStudied)
    val currentOnDelete by androidx.compose.runtime.rememberUpdatedState(onDelete)

    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnToggleStudied(currentItem)
                    false // snap card back smoothly with studied state animation
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnDelete(currentItem)
                    true
                }
                SwipeToDismissBoxValue.Settled -> true
            }
        }
    )

    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier.fillMaxWidth(),
        backgroundContent = {
            val dir = swipeState.dismissDirection
            val bgColor = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> cs.primaryContainer
                SwipeToDismissBoxValue.EndToStart -> cs.errorContainer
                SwipeToDismissBoxValue.Settled -> androidx.compose.ui.graphics.Color.Transparent
            }
            val iconTint = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> cs.onPrimaryContainer
                SwipeToDismissBoxValue.EndToStart -> cs.onErrorContainer
                SwipeToDismissBoxValue.Settled -> androidx.compose.ui.graphics.Color.Transparent
            }
            val align = if (dir == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart
            val icon = if (dir == SwipeToDismissBoxValue.EndToStart) Icons.Rounded.DeleteOutline else Icons.Rounded.Check
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(bgColor)
                    .padding(horizontal = 22.dp),
                contentAlignment = align
            ) {
                if (dir != SwipeToDismissBoxValue.Settled) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .pressScale(cardInteraction, pressedScale = 0.985f)
                .clip(shape)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .clickable(
                    interactionSource = cardInteraction,
                    indication = ripple()
                ) { expanded = !expanded },
            shape = shape,
            color = cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CountdownBadge(
                        daysUntil = daysUntil,
                        isStudied = item.isStudied,
                        size = 58.dp
                    )

                    Spacer(Modifier.width(14.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                alpha = ExpressiveMotion.clampUnitFloat(studiedAlphaState.value)
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = typeIcon,
                                contentDescription = null,
                                tint = eyebrowTint,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${typeLabel.uppercase(s.locale)} • $formattedDate",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = eyebrowTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (item.priority != TestPriority.MEDIUM) {
                                val (pBg, pFg) = if (item.priority == TestPriority.HIGH) {
                                    cs.errorContainer to cs.onErrorContainer
                                } else {
                                    cs.secondaryContainer to cs.onSecondaryContainer
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = pBg,
                                    contentColor = pFg
                                ) {
                                    Text(
                                        text = s.priorityText(item.priority),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                    Spacer(Modifier.height(3.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cs.secondaryContainer,
                            contentColor = cs.onSecondaryContainer,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = subjectIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = item.subject,
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface,
                            maxLines = if (expanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                            textDecoration = if (item.isStudied) TextDecoration.LineThrough else TextDecoration.None
                        )
                    }

                    if (item.topic.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = item.topic,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = if (expanded) 8 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (checklist.isNotEmpty() && !expanded) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "$doneChecklistCount/${checklist.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary
                            )
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .pressScale(checkInteraction, pressedScale = 0.84f)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                        .clip(CircleShape)
                        .toggleable(
                            value = item.isStudied,
                            interactionSource = checkInteraction,
                            indication = ripple(),
                            role = Role.Checkbox,
                            onValueChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleStudied(item)
                            }
                        ),
                    shape = CircleShape,
                    color = checkBg,
                    contentColor = checkFg
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = s.cdToggleStudied,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = checkRotation }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(200)) + expandVertically(
                    animationSpec = spring<IntSize>(
                        dampingRatio = 0.80f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut(tween(140)) + shrinkVertically(
                    animationSpec = spring<IntSize>(
                        dampingRatio = 0.88f,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            ) {
                Column {
                    Spacer(Modifier.height(14.dp))

                    // Study Checklist & Sub-topics container
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = 0.82f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Checklist,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = if (checklist.isEmpty()) s.studyChecklist
                                        else "${s.studyChecklist} ($doneChecklistCount/${checklist.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = cs.onSurface
                                    )
                                }

                                if (checklist.isEmpty() && item.topic.isNotBlank()) {
                                    Surface(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val suggested = StudyChecklistCodec.suggestFromTopic(item.topic)
                                                if (suggested.isNotEmpty()) {
                                                    onUpdateChecklist(item, suggested)
                                                }
                                            },
                                        shape = CircleShape,
                                        color = cs.secondaryContainer,
                                        contentColor = cs.onSecondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoFixHigh,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(s.splitFromTopic, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }

                            checklist.forEach { check ->
                                val itemTint by animateColorAsState(
                                    targetValue = if (check.done) cs.primary else cs.onSurfaceVariant,
                                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "subCheckTint"
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .toggleable(
                                            value = check.done,
                                            role = Role.Checkbox,
                                            onValueChange = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val updated = checklist.map {
                                                    if (it.id == check.id) it.copy(done = !it.done) else it
                                                }
                                                onUpdateChecklist(item, updated)
                                            }
                                        )
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AnimatedContent(
                                        targetState = check.done,
                                        transitionSpec = {
                                            (scaleIn(
                                                initialScale = 0.72f,
                                                animationSpec = spring(0.55f, Spring.StiffnessMedium)
                                            ) + fadeIn(tween(140))) togetherWith
                                                (scaleOut(targetScale = 0.8f, animationSpec = tween(100)) + fadeOut(tween(100)))
                                        },
                                        label = "subCheckbox"
                                    ) { done ->
                                        Icon(
                                            imageVector = if (done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = itemTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = check.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (check.done) cs.onSurfaceVariant else cs.onSurface,
                                        textDecoration = if (check.done) TextDecoration.LineThrough else TextDecoration.None,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            val updated = checklist.filterNot { it.id == check.id }
                                            onUpdateChecklist(item, updated)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = s.cdRemoveSubtopic,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            val addSubtopic = {
                                val clean = newSubtopic.trim()
                                if (clean.isNotEmpty()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateChecklist(item, checklist + StudyCheckItem(text = clean))
                                    newSubtopic = ""
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newSubtopic,
                                    onValueChange = { newSubtopic = it },
                                    placeholder = {
                                        Text(
                                            s.addSubtopicPlaceholder,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { addSubtopic() }),
                                    shape = CircleShape,
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalIconButton(
                                    onClick = addSubtopic,
                                    enabled = newSubtopic.isNotBlank()
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = s.cdAddSubtopic)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = { onExportSingle(item) },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(s.calendarIcs)
                        }

                        FilledTonalIconButton(
                            onClick = { onEdit(item) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = cs.surfaceContainerHighest,
                                contentColor = cs.onSurface
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = s.cdEditTest
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { onDelete(item) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = cs.errorContainer,
                                contentColor = cs.onErrorContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = s.cdDeleteTest
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
