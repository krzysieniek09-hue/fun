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
import androidx.compose.animation.AnimatedContent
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.testradar.app.ui.TestRadarViewModel
import com.testradar.app.ui.UiEffect
import com.testradar.app.ui.components.AppTab
import com.testradar.app.ui.components.ExpressiveMotion
import com.testradar.app.ui.components.FloatingNavToolbar
import com.testradar.app.ui.components.ParsingOverlay
import com.testradar.app.ui.screens.DashboardScreen
import com.testradar.app.ui.screens.EditTestSheet
import com.testradar.app.ui.screens.ReviewSheet
import com.testradar.app.ui.screens.SettingsScreen
import com.testradar.app.ui.theme.TestRadarTheme
import com.testradar.app.ui.theme.stringsFor
import com.testradar.app.util.IcsExporter
import com.testradar.app.util.ShareIntentValidator

class MainActivity : ComponentActivity() {

    private val viewModel: TestRadarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Guard against re-processing share/shortcut intents across screen rotations
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val snackbarHostState = remember { SnackbarHostState() }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                viewModel.refreshToday()
            }

            LaunchedEffect(Unit) {
                viewModel.effects.collect { effect ->
                    when (effect) {
                        is UiEffect.ShareIcsUri -> {
                            IcsExporter.launchShareChooser(context, effect.uri, effect.isPolish)
                        }
                        is UiEffect.SharePlainText -> {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, effect.text)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, effect.chooserTitle))
                            }
                        }
                    }
                }
            }

            val photoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = ShareIntentValidator.MAX_SHARED_IMAGES)
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.parseScreenshots(uris)
                }
            }

            val backupExportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) viewModel.exportBackupToUri(uri)
            }

            val backupImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) viewModel.importBackupFromUri(uri)
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* Handled gracefully by ReminderReceiver */ }

            val launchPicker = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            LaunchedEffect(state.pendingQuickScan) {
                if (state.pendingQuickScan) {
                    viewModel.consumeQuickScan()
                    launchPicker()
                }
            }

            LaunchedEffect(state.snackbarId) {
                val msg = state.snackbarMessage ?: return@LaunchedEffect
                val strings = stringsFor(state.settings.language)
                val actionLabel = when {
                    state.canUndoDelete -> strings.undo
                    state.canRetryOfflineOcr -> strings.tryOfflineOcr
                    else -> null
                }
                val result = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = actionLabel,
                    duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
                )
                when {
                    result == SnackbarResult.ActionPerformed && state.canUndoDelete -> {
                        viewModel.undoLastDelete()
                    }
                    result == SnackbarResult.ActionPerformed && state.canRetryOfflineOcr -> {
                        viewModel.retryLastScanWithOfflineOcr()
                    }
                    else -> {
                        viewModel.clearSnackbar()
                    }
                }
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
                            AnimatedContent(
                                targetState = state.selectedTab,
                                transitionSpec = {
                                    ExpressiveMotion.directionalHorizontalTransition(
                                        forward = ExpressiveMotion.directionalSlideDirection(
                                            initialState.ordinal,
                                            targetState.ordinal
                                        ) >= 0,
                                        slideFraction = 7
                                    )
                                },
                                label = "tabTransition"
                            ) { tab ->
                                when (tab) {
                                    AppTab.SCHEDULE -> DashboardScreen(
                                        state = state,
                                        onSetViewMode = viewModel::setViewMode,
                                        onSetSearchQuery = viewModel::setSearchQuery,
                                        onSelectSubject = viewModel::selectSubjectFilter,
                                        onToggleHideStudied = viewModel::toggleHideStudied,
                                        onToggleHighPriority = viewModel::toggleHighPriorityFilter,
                                        onOpenStats = viewModel::openStatsSheet,
                                        onShareClassChat = viewModel::shareScheduleToClassChat,
                                        onToggleStudied = viewModel::toggleStudied,
                                        onUpdateChecklist = viewModel::updateChecklist,
                                        onEditTest = viewModel::openEditModal,
                                        onExportSingle = viewModel::exportSingleIcs,
                                        onExportAll = viewModel::exportAllUpcomingIcs,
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
                                        onSetMorningBriefingEnabled = { enabled ->
                                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                                != PackageManager.PERMISSION_GRANTED
                                            ) {
                                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                            viewModel.setMorningBriefingEnabled(enabled)
                                        },
                                        onSetMorningBriefingTime = viewModel::setMorningBriefingTime,
                                        onSendTestNotification = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                                != PackageManager.PERMISSION_GRANTED
                                            ) {
                                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                            viewModel.sendTestNotification()
                                        },
                                        onExportAllIcs = viewModel::exportAllUpcomingIcs,
                                        onExportBackupJson = {
                                            backupExportLauncher.launch("testradar_backup_${state.today}.json")
                                        },
                                        onImportBackupJson = {
                                            backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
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

                    if (state.showStatsSheet) {
                        com.testradar.app.ui.screens.StudyStatsSheet(
                            tests = state.tests,
                            today = state.today,
                            onDismiss = viewModel::dismissStatsSheet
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
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        // Never re-process an old share/shortcut intent when launched from Recents
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return

        when (intent.action) {
            ACTION_QUICK_SCAN -> {
                intent.action = null
                viewModel.requestQuickScan()
            }
            ACTION_QUICK_ADD -> {
                intent.action = null
                viewModel.openAddModal()
            }
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                intent.action = null
                val valid = ShareIntentValidator.filterSharedUris(this, listOfNotNull(uri))
                if (valid.isNotEmpty()) {
                    viewModel.parseScreenshots(valid)
                } else if (uri != null) {
                    viewModel.showUnsupportedShareError(multiple = false)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
                intent.action = null
                val valid = ShareIntentValidator.filterSharedUris(this, raw)
                if (valid.isNotEmpty()) {
                    viewModel.parseScreenshots(valid)
                } else if (raw.isNotEmpty()) {
                    viewModel.showUnsupportedShareError(multiple = true)
                }
            }
        }
    }

    companion object {
        const val ACTION_QUICK_SCAN = "com.testradar.app.ACTION_QUICK_SCAN"
        const val ACTION_QUICK_ADD = "com.testradar.app.ACTION_QUICK_ADD"
    }
}
