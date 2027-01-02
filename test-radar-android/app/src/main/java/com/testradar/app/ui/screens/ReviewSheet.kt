package com.testradar.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import com.testradar.app.data.parser.ParserEngine
import com.testradar.app.data.parser.PolishDateParser
import com.testradar.app.ui.components.CategoryIcons
import com.testradar.app.ui.components.stackedItemShape
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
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
    val s = com.testradar.app.ui.theme.appStrings()
    val validDraftCount = remember(drafts) {
        drafts.count { it.subject.isNotBlank() && PolishDateParser.parseToIso(it.dateIso) != null }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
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
                        text = s.reviewTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = cs.onSurface
                    )
                    val subtitle = buildString {
                        append(s.itemsReady(drafts.size))
                        engineUsed?.let { append(" • ${it.displayLabel}") }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = s.cdClose)
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(3.dp)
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
                    shape = CircleShape,
                    modifier = Modifier.height(50.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.add)
                }

                Button(
                    onClick = onSaveAll,
                    enabled = validDraftCount > 0,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.saveTestsCta(validDraftCount))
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
    val s = com.testradar.app.ui.theme.appStrings()
    var showDatePicker by rememberSaveable(draft.id) { mutableStateOf(false) }
    val dateInvalid = remember(draft.dateIso) {
        draft.dateIso.isNotBlank() && PolishDateParser.parseToIso(draft.dateIso) == null
    }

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = CategoryIcons.iconForSubject(draft.subject),
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    if (draft.matchesExistingId != null) {
                        Surface(
                            shape = CircleShape,
                            color = cs.tertiaryContainer
                        ) {
                            Text(
                                text = s.updatesExisting,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = cs.primaryContainer
                        ) {
                            Text(
                                text = s.newTest,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = s.cdDiscardDraft,
                        tint = cs.error
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft.subject,
                    onValueChange = { onChange(draft.copy(subject = it)) },
                    label = { Text(s.subjectLabel) },
                    isError = draft.subject.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = draft.dateIso,
                    onValueChange = { onChange(draft.copy(dateIso = it)) },
                    label = { Text(s.dateLabel) },
                    placeholder = { Text("YYYY-MM-DD") },
                    isError = dateInvalid || draft.dateIso.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = s.cdPickDate,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1.05f)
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
                        leadingIcon = {
                            Icon(
                                imageVector = CategoryIcons.iconForTestType(t),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(s.testTypeLabel(t), style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            OutlinedTextField(
                value = draft.topic,
                onValueChange = { onChange(draft.copy(topic = it)) },
                label = { Text(s.topicLabel) },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                com.testradar.app.data.model.TestPriority.entries.forEach { p ->
                    FilterChip(
                        selected = draft.priority == p,
                        onClick = { onChange(draft.copy(priority = p)) },
                        label = { Text(s.priorityText(p), style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        NativeDatePickerDialog(
            initialDateIso = draft.dateIso,
            onPicked = { pickedIso ->
                onChange(draft.copy(dateIso = pickedIso))
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTestSheet(
    initialTest: TestItem?,
    prefillDateIso: String? = null,
    onSave: (
        existingId: Long?,
        subject: String,
        type: TestType,
        dateRaw: String,
        topic: String,
        isStudied: Boolean,
        priority: com.testradar.app.data.model.TestPriority,
        customReminderOffsetsCsv: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val s = com.testradar.app.ui.theme.appStrings()
    val defaultDate = remember(prefillDateIso) {
        prefillDateIso ?: LocalDate.now().plusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    val key = initialTest?.id ?: -1L
    var subject by rememberSaveable(key) { mutableStateOf(initialTest?.subject.orEmpty()) }
    var dateRaw by rememberSaveable(key, prefillDateIso) { mutableStateOf(initialTest?.dateIso ?: defaultDate) }
    var type by rememberSaveable(key) { mutableStateOf(initialTest?.type ?: TestType.SPRAWDZIAN) }
    var topic by rememberSaveable(key) { mutableStateOf(initialTest?.topic.orEmpty()) }
    var priority by rememberSaveable(key) {
        mutableStateOf(initialTest?.priority ?: com.testradar.app.data.model.TestPriority.MEDIUM)
    }
    var customRemindersCsv by rememberSaveable(key) { mutableStateOf(initialTest?.customReminderOffsetsCsv) }
    var showDatePicker by rememberSaveable(key) { mutableStateOf(false) }

    val isDateValid = remember(dateRaw) { PolishDateParser.parseToIso(dateRaw) != null }
    val canSave = subject.isNotBlank() && isDateValid

    val submit = {
        if (canSave) {
            onSave(
                initialTest?.id,
                subject,
                type,
                dateRaw,
                topic,
                initialTest?.isStudied ?: false,
                priority,
                customRemindersCsv
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = CategoryIcons.iconForSubject(subject),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = if (initialTest == null) s.addTestManually else s.editTest,
                    style = MaterialTheme.typography.headlineSmall,
                    color = cs.onSurface
                )
            }

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text(s.subjectHint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = dateRaw,
                onValueChange = { dateRaw = it },
                label = { Text(s.dateHint) },
                isError = dateRaw.isNotBlank() && !isDateValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = s.cdPickDate
                        )
                    }
                },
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
                        leadingIcon = {
                            Icon(
                                imageVector = CategoryIcons.iconForTestType(t),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(s.testTypeLabel(t)) }
                    )
                }
            }

            // Difficulty / Priority chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = s.priorityLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.testradar.app.data.model.TestPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(s.priorityText(p)) }
                        )
                    }
                }
            }

            // Per-Test Custom Reminders
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = s.customRemindersLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant
                )
                val selectedCustom = remember(customRemindersCsv) {
                    customRemindersCsv
                        ?.split(",")
                        ?.mapNotNull { it.trim().toIntOrNull() }
                        ?.toSet()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCustom == null,
                        onClick = { customRemindersCsv = null },
                        label = { Text(s.useGlobalSchedule) }
                    )
                    listOf(7, 3, 1, 0).forEach { days ->
                        val isOn = selectedCustom != null && days in selectedCustom
                        val label = if (days == 0) s.dayOf else "${days}d"
                        FilterChip(
                            selected = isOn,
                            onClick = {
                                val next = (selectedCustom ?: emptySet()).toMutableSet()
                                if (days in next) next.remove(days) else next.add(days)
                                customRemindersCsv = if (next.isEmpty()) null else next.sortedDescending().joinToString(",")
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text(s.topicLabel) },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(6.dp))

            Button(
                onClick = submit,
                enabled = canSave,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(if (initialTest == null) s.addToRadar else s.saveChanges)
            }
        }
    }

    if (showDatePicker) {
        NativeDatePickerDialog(
            initialDateIso = dateRaw,
            onPicked = { pickedIso ->
                dateRaw = pickedIso
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeDatePickerDialog(
    initialDateIso: String,
    onPicked: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = com.testradar.app.ui.theme.appStrings()
    val initialMillis = remember(initialDateIso) {
        val parsed = PolishDateParser.parseToIso(initialDateIso)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now()
        parsed.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onPicked(date.format(DateTimeFormatter.ISO_LOCAL_DATE))
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(s.select)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        }
    ) {
        DatePicker(state = pickerState)
    }
}
