package com.testradar.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.testradar.app.ui.TestRadarViewModel
import com.testradar.app.ui.components.AppTab
import com.testradar.app.ui.components.FloatingNavToolbar
import com.testradar.app.ui.components.ParsingOverlay
import com.testradar.app.ui.screens.DashboardScreen
import com.testradar.app.ui.screens.EditTestSheet
import com.testradar.app.ui.screens.ReviewSheet
import com.testradar.app.ui.screens.SettingsScreen
import com.testradar.app.ui.theme.TestRadarTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TestRadarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleSharedScreenshots(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val snackbarHostState = remember { SnackbarHostState() }

            val photoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.parseScreenshots(uris)
                }
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* Handled gracefully by ReminderReceiver */ }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            LaunchedEffect(state.snackbarMessage, state.canUndoDelete) {
                val msg = state.snackbarMessage ?: return@LaunchedEffect
                val result = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = if (state.canUndoDelete) "Undo" else null,
                    duration = if (state.canUndoDelete) SnackbarDuration.Long else SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed && state.canUndoDelete) {
                    viewModel.undoLastDelete()
                } else {
                    viewModel.clearSnackbar()
                }
            }

            val launchPicker = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }

            TestRadarTheme(
                themeMode = state.settings.themeMode,
                colorSeed = state.settings.colorSeed,
                language = state.settings.language
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.padding(bottom = 104.dp)
                            ) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                    actionColor = MaterialTheme.colorScheme.inversePrimary
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            Crossfade(
                                targetState = state.selectedTab,
                                label = "tabCrossfade"
                            ) { tab ->
                                when (tab) {
                                    AppTab.SCHEDULE -> DashboardScreen(
                                        state = state,
                                        onSetViewMode = viewModel::setViewMode,
                                        onSetSearchQuery = viewModel::setSearchQuery,
                                        onSelectSubject = viewModel::selectSubjectFilter,
                                        onToggleHideStudied = viewModel::toggleHideStudied,
                                        onToggleStudied = viewModel::toggleStudied,
                                        onUpdateChecklist = viewModel::updateChecklist,
                                        onEditTest = viewModel::openEditModal,
                                        onExportSingle = { item -> viewModel.exportSingleIcs(context, item) },
                                        onExportAll = { viewModel.exportAllUpcomingIcs(context) },
                                        onDeleteTest = viewModel::deleteTest,
                                        onAddOnDate = viewModel::openAddModalForDate,
                                        onScanScreenshots = launchPicker,
                                        onLoadSampleTests = viewModel::seedSampleVulcanTests
                                    )
                                    AppTab.SETTINGS -> SettingsScreen(
                                        settings = state.settings,
                                        totalTestsCount = state.tests.size,
                                        apiKeyTestState = state.apiKeyTestState,
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onSetColorSeed = viewModel::setColorSeed,
                                        onSetLanguage = viewModel::setLanguage,
                                        onSetApiKey = viewModel::setGeminiApiKey,
                                        onTestApiKey = viewModel::testGeminiApiKey,
                                        onSetModel = viewModel::setGeminiModel,
                                        onSetOfflineOcr = viewModel::setUseOfflineOcr,
                                        onSetRemindersEnabled = { enabled ->
                                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                                != PackageManager.PERMISSION_GRANTED
                                            ) {
                                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                            viewModel.setRemindersEnabled(enabled)
                                        },
                                        onToggleReminderOffset = viewModel::toggleReminderOffset,
                                        onSetReminderTime = viewModel::setReminderTime,
                                        onExportAllIcs = { viewModel.exportAllUpcomingIcs(context) },
                                        onClearPastTests = viewModel::clearPastTests,
                                        onClearAllTests = viewModel::clearAllTests
                                    )
                                }
                            }

                            FloatingNavToolbar(
                                selectedTab = state.selectedTab,
                                onSelectTab = viewModel::selectTab,
                                onScanScreenshots = launchPicker,
                                onAddManual = viewModel::openAddModal,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }

                    state.reviewDrafts?.let { drafts ->
                        ReviewSheet(
                            drafts = drafts,
                            engineUsed = state.lastParserEngine,
                            onUpdateDraft = viewModel::updateReviewDraft,
                            onRemoveDraft = viewModel::removeReviewDraft,
                            onAddBlank = viewModel::addEmptyReviewDraft,
                            onSaveAll = viewModel::saveReviewedDrafts,
                            onDismiss = viewModel::dismissReviewSheet
                        )
                    }

                    if (state.showAddModal || state.editingTest != null) {
                        EditTestSheet(
                            initialTest = state.editingTest,
                            prefillDateIso = state.prefillDateIso,
                            onSave = viewModel::saveTestItem,
                            onDismiss = viewModel::dismissEditModal
                        )
                    }

                    ParsingOverlay(
                        visible = state.isParsing,
                        statusText = state.parsingStatus
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSharedScreenshots(intent)
    }

    private fun handleSharedScreenshots(intent: Intent?) {
        if (intent == null) return
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
            }
            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            viewModel.parseScreenshots(uris)
        }
    }
}
