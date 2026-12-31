package com.testradar.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import com.testradar.app.data.parser.ParserEngine
import com.testradar.app.ui.components.stackedItemShape
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSheet(
    drafts: List<ParsedTestDraft>,
    engineUsed: ParserEngine?,
    onUpdateDraft: (ParsedTestDraft) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onAddBlank: () -> Unit,
    onSaveAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Review Extracted Tests",
                        style = MaterialTheme.typography.headlineSmall,
                        color = cs.onSurface
                    )
                    val subtitle = buildString {
                        append("${drafts.size} item${if (drafts.size == 1) "" else "s"} ready")
                        engineUsed?.let { append(" • ${it.displayLabel}") }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(drafts, key = { _, d -> d.id }) { index, draft ->
                    ReviewDraftCard(
                        draft = draft,
                        shape = stackedItemShape(index, drafts.size),
                        onChange = onUpdateDraft,
                        onDelete = { onRemoveDraft(draft.id) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onAddBlank,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }

                Button(
                    onClick = onSaveAll,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save ${drafts.size} Test${if (drafts.size == 1) "" else "s"}")
                }
            }
        }
    }
}

@Composable
private fun ReviewDraftCard(
    draft: ParsedTestDraft,
    shape: RoundedCornerShape,
    onChange: (ParsedTestDraft) -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = cs.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (draft.matchesExistingId != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.tertiaryContainer
                    ) {
                        Text(
                            text = "Updates existing entry",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.primaryContainer
                    ) {
                        Text(
                            text = "New test",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Discard entry",
                        tint = cs.error
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft.subject,
                    onValueChange = { onChange(draft.copy(subject = it)) },
                    label = { Text("Subject") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1.25f)
                )
                OutlinedTextField(
                    value = draft.dateIso,
                    onValueChange = { onChange(draft.copy(dateIso = it)) },
                    label = { Text("Date") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TestType.entries.forEach { t ->
                    FilterChip(
                        selected = draft.type == t,
                        onClick = { onChange(draft.copy(type = t)) },
                        label = { Text(t.labelPl, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            OutlinedTextField(
                value = draft.topic,
                onValueChange = { onChange(draft.copy(topic = it)) },
                label = { Text("Topic / Scope (optional)") },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTestSheet(
    initialTest: TestItem?,
    onSave: (existingId: Long?, subject: String, type: TestType, dateRaw: String, topic: String, isStudied: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val defaultDate = remember { LocalDate.now().plusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE) }

    var subject by remember(initialTest) { mutableStateOf(initialTest?.subject.orEmpty()) }
    var dateRaw by remember(initialTest) { mutableStateOf(initialTest?.dateIso ?: defaultDate) }
    var type by remember(initialTest) { mutableStateOf(initialTest?.type ?: TestType.SPRAWDZIAN) }
    var topic by remember(initialTest) { mutableStateOf(initialTest?.topic.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialTest == null) "Add Test Manually" else "Edit Test",
                style = MaterialTheme.typography.headlineSmall,
                color = cs.onSurface
            )

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Subject (e.g., Matematyka)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = dateRaw,
                onValueChange = { dateRaw = it },
                label = { Text("Date (YYYY-MM-DD or DD.MM.YYYY)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TestType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t },
                        label = { Text(t.labelPl) }
                    )
                }
            }

            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text("Topic / Scope (optional)") },
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(6.dp))

            Button(
                onClick = {
                    onSave(
                        initialTest?.id,
                        subject,
                        type,
                        dateRaw,
                        topic,
                        initialTest?.isStudied ?: false
                    )
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(if (initialTest == null) "Add to Radar" else "Save Changes")
            }
        }
    }
}
