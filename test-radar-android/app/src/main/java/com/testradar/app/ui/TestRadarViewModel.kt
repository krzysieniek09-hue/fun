package com.testradar.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import com.testradar.app.data.model.ThemeMode
import com.testradar.app.data.parser.ParseResult
import com.testradar.app.data.parser.ParserEngine
import com.testradar.app.data.parser.PolishDateParser
import com.testradar.app.data.parser.ScreenshotParserCoordinator
import com.testradar.app.notifications.ReminderScheduler
import com.testradar.app.ui.components.AppTab
import com.testradar.app.util.IcsExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ScheduleViewMode {
    LIST,
    WEEKLY,
    MONTHLY
}

sealed interface ApiKeyTestState {
    data object Idle : ApiKeyTestState
    data object Testing : ApiKeyTestState
    data class Success(val message: String) : ApiKeyTestState
    data class Error(val message: String) : ApiKeyTestState
}

data class TestRadarUiState(
    val tests: List<TestItem> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val selectedTab: AppTab = AppTab.SCHEDULE,
    val viewMode: ScheduleViewMode = ScheduleViewMode.LIST,
    val selectedSubject: String? = null,
    val searchQuery: String = "",
    val hideStudied: Boolean = false,
    val isParsing: Boolean = false,
    val parsingStatus: String = "",
    val reviewDrafts: List<ParsedTestDraft>? = null,
    val lastParserEngine: ParserEngine? = null,
    val editingTest: TestItem? = null,
    val prefillDateIso: String? = null,
    val showAddModal: Boolean = false,
    val snackbarMessage: String? = null,
    val canUndoDelete: Boolean = false,
    val canRetryOfflineOcr: Boolean = false,
    val pendingQuickScan: Boolean = false,
    val apiKeyTestState: ApiKeyTestState = ApiKeyTestState.Idle
)

private data class LocalUiState(
    val selectedTab: AppTab = AppTab.SCHEDULE,
    val viewMode: ScheduleViewMode = ScheduleViewMode.LIST,
    val selectedSubject: String? = null,
    val searchQuery: String = "",
    val hideStudied: Boolean = false,
    val isParsing: Boolean = false,
    val parsingStatus: String = "",
    val reviewDrafts: List<ParsedTestDraft>? = null,
    val lastParserEngine: ParserEngine? = null,
    val editingTest: TestItem? = null,
    val prefillDateIso: String? = null,
    val showAddModal: Boolean = false,
    val snackbarMessage: String? = null,
    val canUndoDelete: Boolean = false,
    val canRetryOfflineOcr: Boolean = false,
    val pendingQuickScan: Boolean = false,
    val apiKeyTestState: ApiKeyTestState = ApiKeyTestState.Idle
)

class TestRadarViewModel(application: Application) : AndroidViewModel(application) {

    private val db = TestRadarDatabase.getInstance(application)
    private val testRepo = TestRepository(db.testDao())
    private val settingsRepo = SettingsRepository(application)
    private val geminiParser = com.testradar.app.data.parser.GeminiVisionParser()
    private val coordinator = ScreenshotParserCoordinator(application, geminiParser)

    private val localState = MutableStateFlow(LocalUiState())
    private var lastDeletedTest: TestItem? = null
    private var lastFailedGeminiUris: List<Uri> = emptyList()

    val uiState: StateFlow<TestRadarUiState> = combine(
        testRepo.observeTests(),
        settingsRepo.settings,
        localState
    ) { tests, settings, local ->
        TestRadarUiState(
            tests = tests,
            settings = settings,
            selectedTab = local.selectedTab,
            viewMode = local.viewMode,
            selectedSubject = local.selectedSubject,
            searchQuery = local.searchQuery,
            hideStudied = local.hideStudied,
            isParsing = local.isParsing,
            parsingStatus = local.parsingStatus,
            reviewDrafts = local.reviewDrafts,
            lastParserEngine = local.lastParserEngine,
            editingTest = local.editingTest,
            prefillDateIso = local.prefillDateIso,
            showAddModal = local.showAddModal,
            snackbarMessage = local.snackbarMessage,
            canUndoDelete = local.canUndoDelete,
            canRetryOfflineOcr = local.canRetryOfflineOcr,
            pendingQuickScan = local.pendingQuickScan,
            apiKeyTestState = local.apiKeyTestState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TestRadarUiState()
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { settingsRepo.migratePlaintextApiKeyIfNeeded() }
            combine(testRepo.observeTests(), settingsRepo.settings) { tests, settings ->
                tests to settings
            }.collect { (tests, settings) ->
                runCatching {
                    ReminderScheduler.syncAll(getApplication(), tests, settings)
                }
                runCatching {
                    com.testradar.app.widget.WidgetUpdater.refreshAll(getApplication())
                }
            }
        }
    }

    fun selectTab(tab: AppTab) = localState.update { it.copy(selectedTab = tab) }

    fun setViewMode(mode: ScheduleViewMode) = localState.update { it.copy(viewMode = mode) }

    fun setSearchQuery(query: String) = localState.update { it.copy(searchQuery = query) }

    fun selectSubjectFilter(subject: String?) = localState.update {
        it.copy(selectedSubject = if (it.selectedSubject == subject) null else subject)
    }

    fun toggleHideStudied() = localState.update { it.copy(hideStudied = !it.hideStudied) }

    fun clearSnackbar() = localState.update {
        it.copy(snackbarMessage = null, canUndoDelete = false, canRetryOfflineOcr = false)
    }

    fun showMessage(message: String) = localState.update {
        it.copy(snackbarMessage = message, canUndoDelete = false, canRetryOfflineOcr = false)
    }

    fun requestQuickScan() = localState.update {
        it.copy(selectedTab = AppTab.SCHEDULE, pendingQuickScan = true)
    }

    fun consumeQuickScan() = localState.update {
        it.copy(pendingQuickScan = false)
    }

    fun retryLastScanWithOfflineOcr() {
        val uris = lastFailedGeminiUris
        lastFailedGeminiUris = emptyList()
        if (uris.isNotEmpty()) {
            parseScreenshots(uris, forceOfflineOcr = true)
        }
    }

    fun sendTestNotification(context: Context) {
        val isPl = uiState.value.settings.language == com.testradar.app.data.model.AppLanguage.PL
        val strings = com.testradar.app.ui.theme.stringsFor(uiState.value.settings.language)
        val ok = ReminderScheduler.sendTestNotification(context, isPl)
        localState.update {
            it.copy(
                snackbarMessage = if (ok) strings.testNotificationSent else strings.testNotificationDenied,
                canUndoDelete = false,
                canRetryOfflineOcr = false
            )
        }
    }

    fun parseScreenshots(uris: List<Uri>, forceOfflineOcr: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val currentSettings = settingsRepo.current()
            val willUseOffline = forceOfflineOcr || currentSettings.useOfflineOcr || currentSettings.geminiApiKey.isBlank()
            val status = if (willUseOffline) {
                "Running offline OCR on ${uris.size} screenshot${if (uris.size > 1) "s" else ""}..."
            } else {
                "Extracting Polish Vulcan schedule with Gemini Vision..."
            }

            localState.update {
                it.copy(
                    selectedTab = AppTab.SCHEDULE,
                    isParsing = true,
                    parsingStatus = status,
                    canRetryOfflineOcr = false
                )
            }

            val existing = testRepo.getAllTests()
            val result = coordinator.parseUris(
                uris = uris,
                settings = currentSettings,
                existingTests = existing,
                forceOfflineOcr = forceOfflineOcr
            )

            when (result) {
                is ParseResult.Error -> {
                    val offerOfflineRetry = !willUseOffline
                    lastFailedGeminiUris = if (offerOfflineRetry) uris else emptyList()
                    localState.update {
                        it.copy(
                            isParsing = false,
                            snackbarMessage = result.message,
                            canUndoDelete = false,
                            canRetryOfflineOcr = offerOfflineRetry
                        )
                    }
                }
                is ParseResult.Success -> {
                    lastFailedGeminiUris = emptyList()
                    if (result.drafts.isEmpty()) {
                        val hint = if (result.engineUsed == ParserEngine.OFFLINE_OCR && currentSettings.geminiApiKey.isBlank()) {
                            "No tests detected via Offline OCR. Add a free Gemini API key in Settings for higher accuracy."
                        } else {
                            "No upcoming tests found in the selected screenshot(s)."
                        }
                        localState.update {
                            it.copy(
                                isParsing = false,
                                snackbarMessage = hint,
                                canUndoDelete = false,
                                canRetryOfflineOcr = false
                            )
                        }
                    } else {
                        localState.update {
                            it.copy(
                                isParsing = false,
                                reviewDrafts = result.drafts,
                                lastParserEngine = result.engineUsed,
                                canRetryOfflineOcr = false
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateReviewDraft(updated: ParsedTestDraft) {
        localState.update { state ->
            val current = state.reviewDrafts ?: return@update state
            state.copy(reviewDrafts = current.map { if (it.id == updated.id) updated else it })
        }
    }

    fun removeReviewDraft(draftId: String) {
        localState.update { state ->
            val remaining = state.reviewDrafts?.filterNot { it.id == draftId }
            state.copy(reviewDrafts = remaining?.takeIf { it.isNotEmpty() })
        }
    }

    fun addEmptyReviewDraft() {
        val tomorrow = LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val blank = ParsedTestDraft(
            subject = "",
            type = TestType.SPRAWDZIAN,
            dateIso = tomorrow,
            topic = ""
        )
        localState.update { state ->
            val list = state.reviewDrafts.orEmpty() + blank
            state.copy(reviewDrafts = list)
        }
    }

    fun dismissReviewSheet() = localState.update { it.copy(reviewDrafts = null) }

    fun saveReviewedDrafts() {
        val drafts = localState.value.reviewDrafts ?: return
        viewModelScope.launch {
            val normalized = drafts.mapNotNull { draft ->
                val iso = PolishDateParser.parseToIso(draft.dateIso) ?: return@mapNotNull null
                val subject = draft.subject.trim()
                if (subject.isBlank()) return@mapNotNull null
                draft.copy(subject = subject, dateIso = iso, topic = draft.topic.trim())
            }
            val count = testRepo.saveDraftsWithDedupe(normalized)
            localState.update {
                it.copy(
                    reviewDrafts = null,
                    snackbarMessage = if (count > 0) "Saved $count test${if (count == 1) "" else "s"} to your radar"
                    else "No valid tests to save",
                    canUndoDelete = false
                )
            }
        }
    }

    fun openAddModal() = localState.update {
        it.copy(showAddModal = true, editingTest = null, prefillDateIso = null)
    }

    fun openAddModalForDate(date: LocalDate) = localState.update {
        it.copy(
            showAddModal = true,
            editingTest = null,
            prefillDateIso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        )
    }

    fun openEditModal(item: TestItem) = localState.update {
        it.copy(editingTest = item, showAddModal = false, prefillDateIso = null)
    }

    fun dismissEditModal() = localState.update {
        it.copy(editingTest = null, showAddModal = false, prefillDateIso = null)
    }

    fun saveTestItem(
        existingId: Long?,
        subject: String,
        type: TestType,
        rawDate: String,
        topic: String,
        isStudied: Boolean
    ) {
        val cleanSubject = subject.trim()
        val isoDate = PolishDateParser.parseToIso(rawDate)
        if (cleanSubject.isBlank() || isoDate == null) {
            localState.update {
                it.copy(
                    snackbarMessage = "Enter a subject and valid date (YYYY-MM-DD or DD.MM.YYYY).",
                    canUndoDelete = false
                )
            }
            return
        }

        viewModelScope.launch {
            if (existingId != null && existingId > 0L) {
                val existingChecklist = uiState.value.tests.firstOrNull { it.id == existingId }?.checklistJson ?: "[]"
                testRepo.updateTest(
                    TestItem(
                        id = existingId,
                        subject = cleanSubject,
                        type = type,
                        dateIso = isoDate,
                        topic = topic.trim(),
                        isStudied = isStudied,
                        checklistJson = existingChecklist
                    )
                )
            } else {
                testRepo.saveDraftsWithDedupe(
                    listOf(
                        ParsedTestDraft(
                            subject = cleanSubject,
                            type = type,
                            dateIso = isoDate,
                            topic = topic.trim()
                        )
                    )
                )
            }
            localState.update {
                it.copy(
                    editingTest = null,
                    showAddModal = false,
                    prefillDateIso = null,
                    snackbarMessage = "Saved $cleanSubject",
                    canUndoDelete = false
                )
            }
        }
    }

    fun toggleStudied(item: TestItem) {
        viewModelScope.launch {
            testRepo.setStudied(item.id, !item.isStudied)
        }
    }

    fun updateChecklist(item: TestItem, checklist: List<com.testradar.app.data.model.StudyCheckItem>) {
        viewModelScope.launch {
            testRepo.updateChecklist(item.id, checklist)
        }
    }

    fun deleteTest(item: TestItem) {
        viewModelScope.launch {
            lastDeletedTest = item
            testRepo.deleteTest(item.id)
            localState.update {
                it.copy(
                    snackbarMessage = "Removed ${item.subject}",
                    canUndoDelete = true
                )
            }
        }
    }

    fun undoLastDelete() {
        val toRestore = lastDeletedTest ?: return
        lastDeletedTest = null
        viewModelScope.launch {
            testRepo.addManualTest(toRestore.copy(id = 0L))
            localState.update {
                it.copy(
                    snackbarMessage = "Restored ${toRestore.subject}",
                    canUndoDelete = false
                )
            }
        }
    }

    fun clearPastTests() {
        viewModelScope.launch {
            val today = LocalDate.now()
            val past = testRepo.getAllTests().filter { it.daysUntil(today) < 0L }
            past.forEach { testRepo.deleteTest(it.id) }
            localState.update {
                it.copy(
                    snackbarMessage = if (past.isEmpty()) "No past tests to clear"
                    else "Cleared ${past.size} past test${if (past.size == 1) "" else "s"}",
                    canUndoDelete = false
                )
            }
        }
    }

    fun clearAllTests() {
        viewModelScope.launch {
            testRepo.deleteAll()
            lastDeletedTest = null
            localState.update {
                it.copy(
                    selectedSubject = null,
                    searchQuery = "",
                    snackbarMessage = "Cleared all tests from your radar",
                    canUndoDelete = false
                )
            }
        }
    }

    fun seedSampleVulcanTests() {
        viewModelScope.launch {
            val today = LocalDate.now()
            val fmt = DateTimeFormatter.ISO_LOCAL_DATE
            val samples = listOf(
                ParsedTestDraft(
                    subject = "Matematyka",
                    type = TestType.SPRAWDZIAN,
                    dateIso = today.plusDays(1).format(fmt),
                    topic = "Funkcja kwadratowa, postać kanoniczna i równania"
                ),
                ParsedTestDraft(
                    subject = "Fizyka",
                    type = TestType.KARTKOWKA,
                    dateIso = today.plusDays(2).format(fmt),
                    topic = "Zasady dynamiki Newtona i tarcie"
                ),
                ParsedTestDraft(
                    subject = "Język angielski",
                    type = TestType.SPRAWDZIAN,
                    dateIso = today.plusDays(4).format(fmt),
                    topic = "Unit 5: Conditionals, Passive Voice & słownictwo"
                ),
                ParsedTestDraft(
                    subject = "Historia",
                    type = TestType.PRACA_KLASOWA,
                    dateIso = today.plusDays(8).format(fmt),
                    topic = "Dwudziestolecie międzywojenne w Polsce"
                )
            )
            testRepo.saveDraftsWithDedupe(samples)
            localState.update {
                it.copy(
                    snackbarMessage = "Loaded 4 sample Vulcan tests",
                    canUndoDelete = false
                )
            }
        }
    }

    fun exportSingleIcs(context: Context, item: TestItem) {
        val ok = IcsExporter.shareIcs(
            context = context,
            tests = listOf(item),
            settings = uiState.value.settings,
            fileName = "testradar_${item.dateIso}.ics"
        )
        if (!ok) {
            localState.update { it.copy(snackbarMessage = "Unable to export calendar file.", canUndoDelete = false) }
        }
    }

    fun exportAllUpcomingIcs(context: Context) {
        val today = LocalDate.now()
        val upcoming = uiState.value.tests.filter { it.daysUntil(today) >= 0L }
        if (upcoming.isEmpty()) {
            localState.update { it.copy(snackbarMessage = "No upcoming tests to export.", canUndoDelete = false) }
            return
        }
        val ok = IcsExporter.shareIcs(
            context = context,
            tests = upcoming,
            settings = uiState.value.settings,
            fileName = "testradar_upcoming.ics"
        )
        if (!ok) {
            localState.update { it.copy(snackbarMessage = "Unable to export calendar file.", canUndoDelete = false) }
        }
    }

    // Settings updates
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setColorSeed(seed: ColorSeed) = viewModelScope.launch { settingsRepo.setColorSeed(seed) }
    fun setLanguage(language: com.testradar.app.data.model.AppLanguage) = viewModelScope.launch {
        settingsRepo.setLanguage(language)
    }
    fun setGeminiApiKey(key: String) = viewModelScope.launch {
        localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Idle) }
        settingsRepo.setGeminiApiKey(key)
    }

    fun setGeminiModel(model: String) = viewModelScope.launch {
        localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Idle) }
        settingsRepo.setGeminiModel(model)
    }

    fun testGeminiApiKey() = viewModelScope.launch {
        val current = settingsRepo.current()
        localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Testing) }
        when (val result = geminiParser.testApiKey(current.geminiApiKey, current.geminiModel)) {
            is com.testradar.app.data.parser.ApiKeyCheckResult.Success -> {
                if (result.resolvedModel != current.geminiModel &&
                    result.resolvedModel in AppSettings.AVAILABLE_MODELS
                ) {
                    settingsRepo.setGeminiModel(result.resolvedModel)
                }
                localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Success(result.message)) }
            }
            is com.testradar.app.data.parser.ApiKeyCheckResult.Error -> {
                localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Error(result.message)) }
            }
        }
    }
    fun setUseOfflineOcr(enabled: Boolean) = viewModelScope.launch { settingsRepo.setUseOfflineOcr(enabled) }
    fun setRemindersEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRemindersEnabled(enabled) }

    fun toggleReminderOffset(days: Int) = viewModelScope.launch {
        val current = uiState.value.settings.reminderOffsetsDays.toMutableList()
        if (days in current) {
            if (current.size > 1) current.remove(days)
        } else {
            current.add(days)
        }
        settingsRepo.setReminderOffsets(current)
    }

    fun setReminderTime(hour: Int, minute: Int) = viewModelScope.launch {
        settingsRepo.setReminderTime(hour, minute)
    }
}
