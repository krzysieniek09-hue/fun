package com.testradar.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.TestItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val polishDateLabelFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.forLanguageTag("pl-PL"))

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TestCardItem(
    item: TestItem,
    shape: Shape,
    today: LocalDate = LocalDate.now(),
    onToggleStudied: (TestItem) -> Unit,
    onEdit: (TestItem) -> Unit,
    onExportSingle: (TestItem) -> Unit,
    onDelete: (TestItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val daysUntil = item.daysUntil(today)
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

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

    val eyebrowTint = when {
        item.isStudied -> cs.onSurfaceVariant
        daysUntil <= 2L -> cs.error
        daysUntil in 3L..5L -> cs.tertiary
        else -> cs.primary
    }

    val subjectIcon = CategoryIcons.iconForSubject(item.subject)
    val typeIcon = CategoryIcons.iconForTestType(item.type)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
            .clickable { expanded = !expanded },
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
                        .alpha(if (item.isStudied) 0.62f else 1f)
                ) {
                    val formattedDate = item.localDate()
                        ?.format(polishDateLabelFormatter)
                        ?: item.dateIso
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = typeIcon,
                            contentDescription = item.type.labelPl,
                            tint = eyebrowTint,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${item.type.labelPl.uppercase()} • $formattedDate",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = eyebrowTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                                    contentDescription = item.subject,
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
                }

                Spacer(Modifier.width(10.dp))

                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleStudied(item)
                        },
                    shape = CircleShape,
                    color = checkBg,
                    contentColor = checkFg
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = if (item.isStudied) "Unmark studied" else "Mark studied",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    Spacer(Modifier.height(14.dp))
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
                            Text("Calendar .ics")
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
                                contentDescription = "Edit test"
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
                                contentDescription = "Delete test"
                            )
                        }
                    }
                }
            }
        }
    }
}
