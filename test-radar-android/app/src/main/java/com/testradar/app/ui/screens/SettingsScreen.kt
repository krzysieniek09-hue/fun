package com.testradar.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ThemeMode
import com.testradar.app.ui.components.stackedItemShape
import com.testradar.app.ui.theme.ColorPalettes

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    totalTestsCount: Int,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetColorSeed: (ColorSeed) -> Unit,
    onSetApiKey: (String) -> Unit,
    onSetModel: (String) -> Unit,
    onSetOfflineOcr: (Boolean) -> Unit,
    onSetRemindersEnabled: (Boolean) -> Unit,
    onToggleReminderOffset: (Int) -> Unit,
    onSetReminderTime: (Int, Int) -> Unit,
    onExportAllIcs: () -> Unit,
    onClearPastTests: () -> Unit,
    onClearAllTests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    // Sync initial API key from DataStore once without fighting user keystrokes
    var apiKeyDraft by remember { mutableStateOf(settings.geminiApiKey) }
    var apiKeyInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(settings.geminiApiKey) {
        if (!apiKeyInitialized && settings.geminiApiKey.isNotEmpty()) {
            apiKeyDraft = settings.geminiApiKey
            apiKeyInitialized = true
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
                    text = "Settings",
                    style = MaterialTheme.typography.displayMedium,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Wallpaper & style, Vulcan scanning & reminders",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        // Group 1: Wallpaper & Style (Pixel OS Settings)
        item(key = "appearance_group") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PixelSectionHeader("Wallpaper & style")

                // Row 0: Theme Mode connected toggle group
                Surface(
                    shape = stackedItemShape(0, 2),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        PixelRowHeader(
                            icon = Icons.Rounded.DarkMode,
                            title = "Appearance",
                            subtitle = "Tonal dark surface or light theme"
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
                                    Text(mode.label, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Row 1: Pixel 4-Quadrant Dynamic Color Swatch Picker
                Surface(
                    shape = stackedItemShape(1, 2),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        PixelRowHeader(
                            icon = Icons.Rounded.Palette,
                            title = "Color palette",
                            subtitle = "Match your Pixel wallpaper or choose a seed"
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
                PixelSectionHeader("Vulcan screenshot scanning")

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
                                title = "Offline on-device OCR",
                                subtitle = "Extract tests locally with zero internet or API key"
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

                // Row 1: Gemini Free Tier API Key + Model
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
                                    title = "Gemini Vision key",
                                    subtitle = "Free at aistudio.google.com — stored only on this phone"
                                )
                            }
                            if (settings.geminiApiKey.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = cs.primaryContainer,
                                    contentColor = cs.onPrimaryContainer
                                ) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = {
                                apiKeyDraft = it
                                apiKeyInitialized = true
                                onSetApiKey(it)
                            },
                            label = { Text("Google AI Studio API Key") },
                            placeholder = { Text("AIza...") },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showKey) "Hide key" else "Show key"
                                    )
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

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
                            Text("Vision model", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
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
                PixelSectionHeader("Reminders & calendar")

                // Row 0: Reminders toggle
                Surface(
                    shape = stackedItemShape(0, 3),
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
                                title = "Background alerts",
                                subtitle = "Native Android alarms even when closed or rebooted"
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

                // Row 1: Offsets & Time
                Surface(
                    shape = stackedItemShape(1, 3),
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
                            title = "Alert schedule",
                            subtitle = "Choose days ahead and notification time"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(7 to "7d", 3 to "3d", 2 to "2d", 1 to "1d", 0 to "Day of").forEach { (days, label) ->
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
                    }
                }

                // Row 2: Export .ics
                Surface(
                    shape = stackedItemShape(2, 3),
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
                            title = "Google Calendar export",
                            subtitle = "Export all upcoming tests with built-in alerts (.ics)"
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
                            Text("Export All Upcoming (.ics)")
                        }
                    }
                }
            }
        }

        // Group 4: Data & Cleanup
        item(key = "cleanup_group") {
            var showConfirmClear by remember { mutableStateOf(false) }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PixelSectionHeader("Data & cleanup")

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
                                icon = Icons.Rounded.History,
                                title = "Clear past tests",
                                subtitle = "Remove tests whose date has already passed"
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
                            Text("Clear")
                        }
                    }
                }

                Surface(
                    shape = stackedItemShape(1, 2),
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
                                title = "Clear all tests",
                                subtitle = if (totalTestsCount == 0) "No tests stored"
                                else "$totalTestsCount test${if (totalTestsCount == 1) "" else "s"} on this device"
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
                            Text("Clear all")
                        }
                    }
                }
            }

            if (showConfirmClear) {
                AlertDialog(
                    onDismissRequest = { showConfirmClear = false },
                    title = { Text("Clear all tests?") },
                    text = {
                        Text("This will delete all $totalTestsCount saved tests and cancel their scheduled reminders. Your API key and theme settings will stay untouched.")
                    },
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
                            Text("Clear all")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showConfirmClear = false }) {
                            Text("Cancel")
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

/**
 * Pixel Wallpaper & Style 4-quadrant split Material You color circle.
 */
@Composable
private fun PixelPaletteSwatch(
    seed: ColorSeed,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val previewScheme = remember(seed) { ColorPalettes.schemeFor(seed, darkTheme = true) }
    val topHalf: Color = if (seed == ColorSeed.DYNAMIC) cs.primary else previewScheme.primary
    val bottomLeft: Color = if (seed == ColorSeed.DYNAMIC) cs.secondaryContainer else previewScheme.secondaryContainer
    val bottomRight: Color = if (seed == ColorSeed.DYNAMIC) cs.tertiaryContainer else previewScheme.tertiaryContainer

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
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
            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = cs.surface,
                    contentColor = cs.primary,
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = seed.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) cs.primary else cs.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
