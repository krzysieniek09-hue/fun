package com.testradar.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ThemeMode
import com.testradar.app.ui.ApiKeyTestState
import com.testradar.app.ui.components.pressScale
import com.testradar.app.ui.components.stackedItemShape
import com.testradar.app.ui.theme.ColorPalettes
import com.testradar.app.ui.theme.appStrings

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    totalTestsCount: Int,
    apiKeyTestState: ApiKeyTestState,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetColorSeed: (ColorSeed) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetApiKey: (String) -> Unit,
    onTestApiKey: () -> Unit,
    onSetModel: (String) -> Unit,
    onSetOfflineOcr: (Boolean) -> Unit,
    onSetRemindersEnabled: (Boolean) -> Unit,
    onToggleReminderOffset: (Int) -> Unit,
    onSetReminderTime: (Int, Int) -> Unit,
    onSetMorningBriefingEnabled: (Boolean) -> Unit,
    onSetMorningBriefingTime: (Int, Int) -> Unit,
    onSendTestNotification: () -> Unit,
    onExportAllIcs: () -> Unit,
    onExportBackupJson: () -> Unit,
    onImportBackupJson: () -> Unit,
    onClearPastTests: () -> Unit,
    onClearAllTests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val s = appStrings()
    val haptics = LocalHapticFeedback.current

    var apiKeyDraft by remember { mutableStateOf(settings.geminiApiKey) }
    var lastSavedApiKey by remember { mutableStateOf(settings.geminiApiKey) }
    LaunchedEffect(settings.geminiApiKey) {
        if (settings.geminiApiKey != lastSavedApiKey) {
            apiKeyDraft = settings.geminiApiKey
            lastSavedApiKey = settings.geminiApiKey
        }
    }
    LaunchedEffect(apiKeyDraft) {
        if (apiKeyDraft != lastSavedApiKey) {
            kotlinx.coroutines.delay(500L)
            lastSavedApiKey = apiKeyDraft
            onSetApiKey(apiKeyDraft)
        }
    }
    var showKey by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item(key = "settings_header") {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = s.settingsTitle,
                    style = MaterialTheme.typography.displayMedium,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = s.settingsSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        // Group 1: Wallpaper & Style + Language (3 stacked rows)
        item(key = "appearance_group") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PixelSectionHeader(s.sectionWallpaperStyle)

                // Row 0: Theme Mode
                Surface(
                    shape = stackedItemShape(0, 3),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        PixelRowHeader(
                            icon = Icons.Rounded.DarkMode,
                            title = s.appearanceTitle,
                            subtitle = s.appearanceSubtitle
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            ThemeMode.entries.forEachIndexed { idx, mode ->
                                val shapes = when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    ThemeMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                                val label = when (mode) {
                                    ThemeMode.DARK -> s.themeDark
                                    ThemeMode.LIGHT -> s.themeLight
                                    ThemeMode.SYSTEM -> s.themeSystem
                                }
                                ToggleButton(
                                    checked = settings.themeMode == mode,
                                    onCheckedChange = {
                                        if (it) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetThemeMode(mode)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shapes = shapes,
                                    colors = ToggleButtonDefaults.tonalToggleButtonColors()
                                ) {
                                    Text(label, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Row 1: Language Toggle (English / Polski)
                Surface(
                    shape = stackedItemShape(1, 3),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        PixelRowHeader(
                            icon = Icons.Rounded.Language,
                            title = s.languageTitle,
                            subtitle = s.languageSubtitle
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            AppLanguage.entries.forEachIndexed { idx, lang ->
                                val shapes = if (idx == 0) {
                                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                                } else {
                                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                                }
                                ToggleButton(
                                    checked = settings.language == lang,
                                    onCheckedChange = {
                                        if (it) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetLanguage(lang)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shapes = shapes,
                                    colors = ToggleButtonDefaults.tonalToggleButtonColors()
                                ) {
                                    Text(lang.label, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Row 2: Pixel 4-Quadrant Dynamic Color Swatch Picker
                Surface(
                    shape = stackedItemShape(2, 3),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        PixelRowHeader(
                            icon = Icons.Rounded.Palette,
                            title = s.paletteTitle,
                            subtitle = s.paletteSubtitle
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ColorSeed.entries.forEach { seed ->
                                val selected = settings.colorSeed == seed
                                PixelPaletteSwatch(
                                    seed = seed,
                                    selected = selected,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetColorSeed(seed)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Group 2: Screenshot Extraction
        item(key = "scanning_group") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PixelSectionHeader(s.sectionScanning)

                // Row 0: Offline OCR Toggle
                Surface(
                    shape = stackedItemShape(0, 2),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            PixelRowHeader(
                                icon = Icons.Rounded.DocumentScanner,
                                title = s.offlineOcrTitle,
                                subtitle = s.offlineOcrSubtitle
                            )
                        }
                        PixelSwitch(
                            checked = settings.useOfflineOcr,
                            onCheckedChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetOfflineOcr(it)
                            }
                        )
                    }
                }

                // Row 1: Gemini Free Tier API Key + Test Button + Model
                Surface(
                    shape = stackedItemShape(1, 2),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                PixelRowHeader(
                                    icon = Icons.Rounded.Key,
                                    title = s.geminiKeyTitle,
                                    subtitle = s.geminiKeySubtitle
                                )
                            }
                            if (settings.geminiApiKey.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = cs.primaryContainer,
                                    contentColor = cs.onPrimaryContainer
                                ) {
                                    Text(
                                        text = s.active,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = { apiKeyDraft = it },
                            label = { Text(s.geminiKeyFieldLabel) },
                            placeholder = { Text("AIza...") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                                autoCorrectEnabled = false,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onDone = {
                                    if (apiKeyDraft != lastSavedApiKey) {
                                        lastSavedApiKey = apiKeyDraft
                                        onSetApiKey(apiKeyDraft)
                                    }
                                }
                            ),
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = s.cdToggleKeyVisibility
                                    )
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        FilledTonalButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (apiKeyDraft != lastSavedApiKey) {
                                    lastSavedApiKey = apiKeyDraft
                                    onSetApiKey(apiKeyDraft)
                                }
                                onTestApiKey()
                            },
                            enabled = apiKeyDraft.isNotBlank() && apiKeyTestState !is ApiKeyTestState.Testing,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            if (apiKeyTestState is ApiKeyTestState.Testing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(s.testingApiKey)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(s.testApiKey)
                            }
                        }

                        AnimatedContent(
                            targetState = apiKeyTestState,
                            transitionSpec = {
                                (fadeIn(tween(200)) + expandVertically(
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                                )) togetherWith (fadeOut(tween(130)) + shrinkVertically())
                            },
                            label = "apiKeyTestBanner"
                        ) { testState ->
                            when (testState) {
                                is ApiKeyTestState.Success -> {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = cs.primaryContainer,
                                        contentColor = cs.onPrimaryContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = testState.message,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                                is ApiKeyTestState.Error -> {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = cs.errorContainer,
                                        contentColor = cs.onErrorContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ErrorOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = testState.message,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                                else -> Spacer(Modifier.height(0.dp))
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(s.visionModelLabel, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppSettings.AVAILABLE_MODELS.forEach { model ->
                                FilterChip(
                                    selected = settings.geminiModel == model,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetModel(model)
                                    },
                                    label = { Text(model) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Group 3: Reminders & Calendar Export
        item(key = "reminders_group") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PixelSectionHeader(s.sectionReminders)

                Surface(
                    shape = stackedItemShape(0, 4),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            PixelRowHeader(
                                icon = Icons.Rounded.NotificationsActive,
                                title = s.bgAlertsTitle,
                                subtitle = s.bgAlertsSubtitle
                            )
                        }
                        PixelSwitch(
                            checked = settings.remindersEnabled,
                            onCheckedChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetRemindersEnabled(it)
                            }
                        )
                    }
                }

                Surface(
                    shape = stackedItemShape(1, 4),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PixelRowHeader(
                            icon = Icons.Rounded.Schedule,
                            title = s.alertScheduleTitle,
                            subtitle = s.alertScheduleSubtitle
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(7 to "7d", 3 to "3d", 2 to "2d", 1 to "1d", 0 to s.dayOf).forEach { (days, label) ->
                                FilterChip(
                                    selected = days in settings.reminderOffsetsDays,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleReminderOffset(days)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(16 to "16:00", 17 to "17:00", 18 to "18:00", 19 to "19:00", 20 to "20:00").forEach { (hour, label) ->
                                FilterChip(
                                    selected = settings.reminderHour == hour && settings.reminderMinute == 0,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetReminderTime(hour, 0)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSendTestNotification()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(s.testNotificationCta)
                        }
                    }
                }

                // Row 2: Morning Daily Briefing
                Surface(
                    shape = stackedItemShape(2, 4),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                PixelRowHeader(
                                    icon = Icons.Rounded.WbSunny,
                                    title = s.morningBriefingTitle,
                                    subtitle = s.morningBriefingSubtitle
                                )
                            }
                            PixelSwitch(
                                checked = settings.morningBriefingEnabled,
                                onCheckedChange = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSetMorningBriefingEnabled(it)
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = settings.morningBriefingEnabled,
                            enter = expandVertically(
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                            ) + fadeIn(tween(160)),
                            exit = shrinkVertically() + fadeOut(tween(110))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    Triple(7, 0, "07:00"),
                                    Triple(7, 30, "07:30"),
                                    Triple(8, 0, "08:00"),
                                    Triple(8, 30, "08:30")
                                ).forEach { (hour, minute, label) ->
                                    FilterChip(
                                        selected = settings.morningBriefingHour == hour &&
                                            settings.morningBriefingMinute == minute,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetMorningBriefingTime(hour, minute)
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Row 3: Calendar export (.ics)
                Surface(
                    shape = stackedItemShape(3, 4),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PixelRowHeader(
                            icon = Icons.Rounded.CalendarMonth,
                            title = s.calendarExportTitle,
                            subtitle = s.calendarExportSubtitle
                        )
                        Button(
                            onClick = onExportAllIcs,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(s.exportAllIcsCta)
                        }
                    }
                }
            }
        }

        // Group 4: Data & Cleanup
        item(key = "cleanup_group") {
            var showConfirmClear by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PixelSectionHeader(s.sectionCleanup)

                // Row 0: JSON Backup & Restore
                Surface(
                    shape = stackedItemShape(0, 3),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PixelRowHeader(
                            icon = Icons.Rounded.Backup,
                            title = s.backupRestoreTitle,
                            subtitle = s.backupRestoreSubtitle
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExportBackupJson()
                                },
                                enabled = totalTestsCount > 0,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Upload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(s.exportBackupJson, maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onImportBackupJson()
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(s.importBackupJson, maxLines = 1)
                            }
                        }
                    }
                }

                // Row 1: Clear past tests
                Surface(
                    shape = stackedItemShape(1, 3),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            PixelRowHeader(
                                icon = Icons.Rounded.History,
                                title = s.clearPastTitle,
                                subtitle = s.clearPastSubtitle
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClearPastTests()
                            },
                            enabled = totalTestsCount > 0,
                            shape = CircleShape
                        ) {
                            Text(s.clear)
                        }
                    }
                }

                // Row 2: Clear all tests
                Surface(
                    shape = stackedItemShape(2, 3),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            PixelRowHeader(
                                icon = Icons.Rounded.DeleteSweep,
                                title = s.clearAllTitle,
                                subtitle = if (totalTestsCount == 0) s.noTestsStored
                                else s.testsStoredCount(totalTestsCount)
                            )
                        }
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                showConfirmClear = true
                            },
                            enabled = totalTestsCount > 0,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.errorContainer,
                                contentColor = cs.onErrorContainer
                            )
                        ) {
                            Text(s.clearAll)
                        }
                    }
                }
            }

            if (showConfirmClear) {
                AlertDialog(
                    onDismissRequest = { showConfirmClear = false },
                    title = { Text(s.clearAllDialogTitle) },
                    text = { Text(s.clearAllDialogBody(totalTestsCount)) },
                    confirmButton = {
                        Button(
                            onClick = {
                                showConfirmClear = false
                                onClearAllTests()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.error,
                                contentColor = cs.onError
                            )
                        ) {
                            Text(s.clearAll)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showConfirmClear = false }) {
                            Text(s.cancel)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PixelSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun PixelRowHeader(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val cs = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = cs.secondaryContainer,
            contentColor = cs.onSecondaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PixelSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else {
            null
        }
    )
}

@Composable
private fun PixelPaletteSwatch(
    seed: ColorSeed,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = appStrings()
    val darkTheme = com.testradar.app.ui.theme.LocalDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val previewScheme = remember(seed, darkTheme) { ColorPalettes.schemeFor(seed, darkTheme = darkTheme) }
    val topHalf: Color = if (seed == ColorSeed.DYNAMIC) cs.primary else previewScheme.primary
    val bottomLeft: Color = if (seed == ColorSeed.DYNAMIC) cs.secondaryContainer else previewScheme.secondaryContainer
    val bottomRight: Color = if (seed == ColorSeed.DYNAMIC) cs.tertiaryContainer else previewScheme.tertiaryContainer
    val swatchScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "swatchScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pressScale(interactionSource, pressedScale = 0.90f)
            .clip(RoundedCornerShape(18.dp))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = ripple(),
                role = androidx.compose.ui.semantics.Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .graphicsLayer {
                    scaleX = swatchScale
                    scaleY = swatchScale
                }
                .then(
                    if (selected) Modifier.border(2.5.dp, cs.primary, CircleShape)
                    else Modifier
                )
                .padding(4.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val halfH = size.height / 2f
                val halfW = size.width / 2f
                drawRect(color = topHalf, topLeft = Offset.Zero, size = Size(size.width, halfH))
                drawRect(color = bottomLeft, topLeft = Offset(0f, halfH), size = Size(halfW, halfH))
                drawRect(color = bottomRight, topLeft = Offset(halfW, halfH), size = Size(halfW, halfH))
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = scaleIn(
                    initialScale = 0.45f,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
                ) + fadeIn(tween(140)),
                exit = scaleOut(targetScale = 0.5f, animationSpec = tween(100)) + fadeOut(tween(100))
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.surface,
                    contentColor = cs.primary,
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = s.colorSeedLabel(seed),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) cs.primary else cs.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
