package com.testradar.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ThemeMode
import com.testradar.app.ui.components.stackedItemShape
import com.testradar.app.ui.theme.ColorPalettes

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetColorSeed: (ColorSeed) -> Unit,
    onSetApiKey: (String) -> Unit,
    onSetModel: (String) -> Unit,
    onSetOfflineOcr: (Boolean) -> Unit,
    onSetRemindersEnabled: (Boolean) -> Unit,
    onToggleReminderOffset: (Int) -> Unit,
    onSetReminderTime: (Int, Int) -> Unit,
    onExportAllIcs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    var apiKeyDraft by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "settings_header") {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displayMedium,
                    color = cs.onSurface
                )
                Text(
                    text = "Dynamic color, screenshot scanning & reminders",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        // Group 1: Appearance (Pixel OS stacked container)
        item(key = "appearance_group") {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SectionLabel("Appearance")

                // Row 0: Theme Mode
                Surface(
                    shape = stackedItemShape(0, 2),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Theme", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = settings.themeMode == mode
                                val bg by animateColorAsState(
                                    if (selected) cs.primaryContainer else cs.surfaceContainerLow,
                                    label = "themeBtnBg"
                                )
                                val fg by animateColorAsState(
                                    if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                    label = "themeBtnFg"
                                )
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onSetThemeMode(mode) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = bg,
                                    contentColor = fg
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(mode.label, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }

                // Row 1: Dynamic Color Seed Picker
                Surface(
                    shape = stackedItemShape(1, 2),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Dynamic Color", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Text(
                            "Match your Pixel wallpaper or pick a curated palette",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ColorSeed.entries.forEach { seed ->
                                val selected = settings.colorSeed == seed
                                val swatch = ColorPalettes.previewSwatch(seed)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onSetColorSeed(seed) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .then(
                                                if (selected) Modifier.border(3.dp, cs.onSurface, CircleShape)
                                                else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = cs.surface,
                                                modifier = Modifier.size(22.dp)
                                            )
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
                        }
                    }
                }
            }
        }

        // Group 2: Screenshot Extraction
        item(key = "scanning_group") {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SectionLabel("Vulcan Screenshot Scanning")

                // Row 0: Offline OCR Toggle
                Surface(
                    shape = stackedItemShape(0, 2),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Offline On-Device OCR", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                            Text(
                                "Parse screenshots without internet or an API key",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.useOfflineOcr,
                            onCheckedChange = onSetOfflineOcr
                        )
                    }
                }

                // Row 1: Gemini Free Tier API Key + Model
                Surface(
                    shape = stackedItemShape(1, 2),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Gemini Vision API Key (Free Tier)", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Text(
                            "Stored only on this device. Create a free key at aistudio.google.com — no credit card needed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = {
                                apiKeyDraft = it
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
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Model", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppSettings.AVAILABLE_MODELS.forEach { model ->
                                FilterChip(
                                    selected = settings.geminiModel == model,
                                    onClick = { onSetModel(model) },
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
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SectionLabel("Reminders & Calendar")

                // Row 0: Reminders toggle
                Surface(
                    shape = stackedItemShape(0, 3),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Background Notifications", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                            Text(
                                "Fires native Android alerts even when TestRadar is closed",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.remindersEnabled,
                            onCheckedChange = onSetRemindersEnabled
                        )
                    }
                }

                // Row 1: Offsets & Time
                Surface(
                    shape = stackedItemShape(1, 3),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Remind Me Before", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(7 to "7d", 3 to "3d", 2 to "2d", 1 to "1d", 0 to "Day of").forEach { (days, label) ->
                                FilterChip(
                                    selected = days in settings.reminderOffsetsDays,
                                    onClick = { onToggleReminderOffset(days) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text("Reminder Time", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(16 to "16:00", 17 to "17:00", 18 to "18:00", 19 to "19:00", 20 to "20:00").forEach { (hour, label) ->
                                FilterChip(
                                    selected = settings.reminderHour == hour && settings.reminderMinute == 0,
                                    onClick = { onSetReminderTime(hour, 0) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                // Row 2: Export .ics
                Surface(
                    shape = stackedItemShape(2, 3),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Google Calendar Export", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Text(
                            "Export all upcoming tests with built-in calendar alerts as a standard .ics file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Button(
                            onClick = onExportAllIcs,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export All Upcoming (.ics)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
    )
}
