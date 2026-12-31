package com.testradar.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.TestItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val polishDateLabelFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.forLanguageTag("pl-PL"))

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) {
                onToggleStudied(item)
            }
            // Snap back with spring animation so the item stays visible in place
            false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.clip(shape),
        enableDismissFromEndToStart = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(cs.primaryContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (item.isStudied) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (item.isStudied) "Mark pending" else "Mark studied",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onPrimaryContainer
                    )
                }
            }
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
                .clickable { expanded = !expanded },
            shape = shape,
            color = if (item.isStudied) cs.surfaceContainerLow else cs.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CountdownBadge(
                        daysUntil = daysUntil,
                        isStudied = item.isStudied
                    )

                    Spacer(Modifier.width(14.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (item.isStudied) 0.65f else 1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.secondaryContainer
                            ) {
                                Text(
                                    text = item.type.labelPl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            val formattedDate = item.localDate()
                                ?.format(polishDateLabelFormatter)
                                ?: item.dateIso
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = item.subject,
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface,
                            maxLines = if (expanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                            textDecoration = if (item.isStudied) TextDecoration.LineThrough else TextDecoration.None
                        )

                        if (item.topic.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.topic,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                maxLines = if (expanded) 8 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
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
                                onClick = { onToggleStudied(item) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.isStudied) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (item.isStudied) "Unmark" else "Studied")
                            }

                            FilledTonalIconButton(
                                onClick = { onExportSingle(item) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = cs.surfaceContainerHighest
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = "Export .ics"
                                )
                            }

                            FilledTonalIconButton(
                                onClick = { onEdit(item) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = cs.surfaceContainerHighest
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
}
